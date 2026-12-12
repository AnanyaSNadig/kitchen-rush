package kitchenrush.db;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import kitchenrush.model.Dish;
import kitchenrush.model.Ingredient;
import kitchenrush.model.Order;
import kitchenrush.model.OrderStatus;

/**
 * Saves finished orders to SQLite and reads them back for the History page.
 *
 * Two tables:
 *   orders            one row per DONE or REJECTED order
 *   ingredient_usage  one row per ingredient a DONE order used
 *
 * SQL injection: every value goes in through a PreparedStatement "?" placeholder.
 * The driver sends those values separately from the SQL, so text like
 * "'; DROP TABLE orders; --" is stored or searched as plain text, never run.
 */
public class OrderHistoryDao {

    // Fixed-width format, so sorting the text also sorts by time.
    private static final DateTimeFormatter STORED = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS");

    private final Database db;

    public OrderHistoryDao(Database db) throws SQLException {
        this.db = db;
        createTables();
    }

    private void createTables() throws SQLException {
        // Fixed SQL with no user input, so a plain Statement is fine here.
        try (Connection conn = db.connect(); Statement st = conn.createStatement()) {
            st.execute("PRAGMA journal_mode = WAL"); // readers don't block the writer
            st.execute("""
                    CREATE TABLE IF NOT EXISTS orders (
                        id            INTEGER PRIMARY KEY AUTOINCREMENT,
                        order_number  INTEGER NOT NULL,
                        dish          TEXT    NOT NULL,
                        placed_by     TEXT,
                        cook          TEXT,
                        status        TEXT    NOT NULL CHECK (status IN ('DONE', 'REJECTED')),
                        reject_reason TEXT,
                        placed_at     TEXT    NOT NULL,
                        finished_at   TEXT    NOT NULL
                    )""");
            st.execute("""
                    CREATE TABLE IF NOT EXISTS ingredient_usage (
                        order_id   INTEGER NOT NULL REFERENCES orders(id) ON DELETE CASCADE,
                        ingredient TEXT    NOT NULL,
                        quantity   INTEGER NOT NULL CHECK (quantity > 0),
                        PRIMARY KEY (order_id, ingredient)
                    )""");
            st.execute("CREATE INDEX IF NOT EXISTS idx_orders_finished ON orders(finished_at)");

            // A database made by an older version has no placed_by column, and
            // CREATE TABLE IF NOT EXISTS never changes a table that's already there.
            // So add the column if it's missing. Old rows get NULL (shown as "—").
            if (!hasColumn(st, "orders", "placed_by")) {
                st.execute("ALTER TABLE orders ADD COLUMN placed_by TEXT");
            }
        }
    }

    /** True if the table has a column with this name. Only called with fixed names from our own code. */
    private static boolean hasColumn(Statement st, String table, String column) throws SQLException {
        try (ResultSet rs = st.executeQuery("PRAGMA table_info(" + table + ")")) {
            while (rs.next()) {
                if (rs.getString("name").equalsIgnoreCase(column)) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * Saves one finished order and the ingredients it used as a single transaction:
     * either every row is written, or (if anything fails) none of them are.
     */
    public void save(Order order) throws SQLException {
        OrderStatus status = order.getStatus();
        if (status != OrderStatus.DONE && status != OrderStatus.REJECTED) {
            throw new IllegalArgumentException("Only DONE or REJECTED orders are saved, not " + status);
        }

        try (Connection conn = db.connect()) {
            conn.setAutoCommit(false); // start the transaction
            try {
                long orderRowId = insertOrder(conn, order, status);
                if (status == OrderStatus.DONE) {
                    insertUsage(conn, orderRowId, order.getDish()); // rejected orders took nothing
                }
                conn.commit(); // everything worked: make it permanent
            } catch (SQLException | RuntimeException e) {
                try {
                    conn.rollback(); // something failed: undo the half-finished work
                } catch (SQLException rollbackError) {
                    e.addSuppressed(rollbackError);
                }
                throw e;
            }
        }
    }

    private long insertOrder(Connection conn, Order order, OrderStatus status) throws SQLException {
        String sql = """
                INSERT INTO orders (order_number, dish, placed_by, cook, status, reject_reason, placed_at, finished_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)""";
        try (PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setInt(1, order.getId());
            ps.setString(2, order.getDish().name());
            ps.setString(3, order.getPlacedBy()); // "Counter" or e.g. "Table 4 | Ana" (a waiter's name goes in as a value, never as SQL)
            ps.setString(4, order.getCookName());
            ps.setString(5, status.name());
            ps.setString(6, order.getRejectReason());
            ps.setString(7, order.getCreatedAt().format(STORED));
            ps.setString(8, order.getCompletedAt().format(STORED));
            ps.executeUpdate();

            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) {
                    return keys.getLong(1);
                }
            }
            throw new SQLException("The database did not return an id for the new order");
        }
    }

    private void insertUsage(Connection conn, long orderRowId, Dish dish) throws SQLException {
        String sql = "INSERT INTO ingredient_usage (order_id, ingredient, quantity) VALUES (?, ?, ?)";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            for (Map.Entry<Ingredient, Integer> need : dish.getRecipe().entrySet()) {
                ps.setLong(1, orderRowId);
                ps.setString(2, need.getKey().name());
                ps.setInt(3, need.getValue());
                ps.addBatch();
            }
            ps.executeBatch(); // send all the rows in one go
        }
    }

    /**
     * Reads saved orders. Every filter is optional (pass null or blank to skip it).
     *
     * The WHERE clause is built from fixed pieces of SQL. Only the values are dynamic,
     * and those always go through "?".
     */
    public List<HistoryRow> find(Dish dish, OrderStatus status, String cookSearch,
                                 HistorySort sort, int limit) throws SQLException {
        StringBuilder sql = new StringBuilder("""
                SELECT id, order_number, dish, placed_by, cook, status, reject_reason, placed_at, finished_at
                FROM orders WHERE 1 = 1""");
        List<Object> params = new ArrayList<>();

        if (dish != null) {
            sql.append(" AND dish = ?");
            params.add(dish.name());
        }
        if (status != null) {
            sql.append(" AND status = ?");
            params.add(status.name());
        }
        if (cookSearch != null && !cookSearch.isBlank()) {
            // % and _ are wildcards in LIKE, so escape them to search for them literally.
            sql.append(" AND cook LIKE ? ESCAPE '\\'");
            params.add("%" + escapeLike(cookSearch.trim()) + "%");
        }
        sql.append(" ORDER BY ").append(sort.orderBy()); // fixed text from the enum, see HistorySort
        sql.append(" LIMIT ?");
        params.add(limit);

        List<HistoryRow> rows = new ArrayList<>();
        try (Connection conn = db.connect(); PreparedStatement ps = conn.prepareStatement(sql.toString())) {
            for (int i = 0; i < params.size(); i++) {
                ps.setObject(i + 1, params.get(i));
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    rows.add(new HistoryRow(
                            rs.getLong("id"),
                            rs.getInt("order_number"),
                            Dish.valueOf(rs.getString("dish")),
                            rs.getString("placed_by"),
                            rs.getString("cook"),
                            OrderStatus.valueOf(rs.getString("status")),
                            rs.getString("reject_reason"),
                            LocalDateTime.parse(rs.getString("placed_at"), STORED),
                            LocalDateTime.parse(rs.getString("finished_at"), STORED)));
                }
            }
        }
        return rows;
    }

    public int countAll() throws SQLException {
        try (Connection conn = db.connect();
             PreparedStatement ps = conn.prepareStatement("SELECT COUNT(*) FROM orders");
             ResultSet rs = ps.executeQuery()) {
            return rs.next() ? rs.getInt(1) : 0;
        }
    }

    /** How much of each ingredient all saved orders used, all time. */
    public Map<Ingredient, Integer> usageTotals() throws SQLException {
        Map<Ingredient, Integer> totals = new EnumMap<>(Ingredient.class);
        for (Ingredient ingredient : Ingredient.values()) {
            totals.put(ingredient, 0);
        }
        String sql = "SELECT ingredient, SUM(quantity) FROM ingredient_usage GROUP BY ingredient";
        try (Connection conn = db.connect();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                totals.put(Ingredient.valueOf(rs.getString(1)), rs.getInt(2));
            }
        }
        return totals;
    }

    /**
     * Deletes every saved order and its ingredient rows, as one transaction.
     * @return how many orders were deleted
     */
    public int clearAll() throws SQLException {
        try (Connection conn = db.connect()) {
            conn.setAutoCommit(false);
            try (PreparedStatement usage = conn.prepareStatement("DELETE FROM ingredient_usage");
                 PreparedStatement orders = conn.prepareStatement("DELETE FROM orders")) {
                usage.executeUpdate();
                int deleted = orders.executeUpdate();
                conn.commit();
                return deleted;
            } catch (SQLException | RuntimeException e) {
                try {
                    conn.rollback();
                } catch (SQLException rollbackError) {
                    e.addSuppressed(rollbackError);
                }
                throw e;
            }
        }
    }

    private static String escapeLike(String text) {
        return text.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
