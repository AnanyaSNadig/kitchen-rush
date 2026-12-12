package kitchenrush.ui;

import java.time.Duration;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

import javax.swing.table.AbstractTableModel;

import kitchenrush.model.Order;
import kitchenrush.model.OrderStatus;

/**
 * The data behind the order table. JTable asks this class what to show in each cell.
 *
 * Only the Swing thread touches this class (cook threads go through invokeLater first),
 * so the list does not need to be synchronized.
 */
public class OrderTableModel extends AbstractTableModel {

    public static final int STATUS_COLUMN = 5;

    private static final String[] COLUMNS = {"Order", "Dish", "From", "Station", "Cook", "Status", "Placed", "Notes"};
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("h:mm:ss a");

    private final List<Order> rows = new ArrayList<>(); // newest order first

    /** Adds the order if it is new, otherwise repaints its row. */
    public void orderUpdated(Order order) {
        int row = rows.indexOf(order);
        if (row == -1) {
            rows.add(0, order);
            fireTableRowsInserted(0, 0);
        } else {
            fireTableRowsUpdated(row, row);
        }
    }

    public int count(OrderStatus status) {
        int count = 0;
        for (Order order : rows) {
            if (order.getStatus() == status) {
                count++;
            }
        }
        return count;
    }

    @Override
    public int getRowCount() {
        return rows.size();
    }

    @Override
    public int getColumnCount() {
        return COLUMNS.length;
    }

    @Override
    public String getColumnName(int column) {
        return COLUMNS[column];
    }

    @Override
    public Class<?> getColumnClass(int column) {
        // Lets the table pick our pill renderer for the status column.
        return column == STATUS_COLUMN ? OrderStatus.class : String.class;
    }

    @Override
    public Object getValueAt(int row, int column) {
        Order order = rows.get(row);
        return switch (column) {
            case 0 -> "#" + order.getId();
            case 1 -> order.getDish().getDisplayName();
            case 2 -> order.getPlacedBy(); // "Counter" or "Table 4 | Ana"
            case 3 -> order.getDish().getStation().getDisplayName();
            case 4 -> order.getCookName() == null ? "—" : order.getCookName();
            case 5 -> order.getStatus();
            case 6 -> order.getCreatedAt().format(TIME);
            case 7 -> notes(order);
            default -> "";
        };
    }

    private static String notes(Order order) {
        return switch (order.getStatus()) {
            case REJECTED -> order.getRejectReason();
            case DONE -> {
                Duration total = Duration.between(order.getCreatedAt(), order.getCompletedAt());
                yield String.format("Ready in %.1f s", total.toMillis() / 1000.0);
            }
            case WAITING -> order.getCookName() == null
                    ? ""
                    : "Waiting for the " + order.getDish().getStation().getDisplayName();
            default -> "";
        };
    }
}
