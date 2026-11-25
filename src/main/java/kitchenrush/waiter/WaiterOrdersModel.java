package kitchenrush.waiter;

import java.util.ArrayList;
import java.util.List;

import javax.swing.table.AbstractTableModel;

import kitchenrush.model.Dish;
import kitchenrush.model.OrderStatus;

/** The waiter's own orders and their live status. Only used on the Swing thread. */
class WaiterOrdersModel extends AbstractTableModel {

    private static final String[] COLUMNS = {"Order", "Table", "Dish", "Status", "Notes"};
    private static final int STATUS_COLUMN = 3;

    private static class Row {
        final int id;
        final int table;
        final Dish dish;
        OrderStatus status = OrderStatus.WAITING;
        String note = "Sent to the kitchen";

        Row(int id, int table, Dish dish) {
            this.id = id;
            this.table = table;
            this.dish = dish;
        }
    }

    private final List<Row> rows = new ArrayList<>(); // newest first

    void add(int id, int table, Dish dish) {
        rows.add(0, new Row(id, table, dish));
        fireTableRowsInserted(0, 0);
    }

    void update(int id, OrderStatus status, String reason) {
        for (int i = 0; i < rows.size(); i++) {
            Row row = rows.get(i);
            if (row.id == id) {
                row.status = status;
                row.note = switch (status) {
                    case COOKING -> "A cook is on it";
                    case DONE -> "Ready to serve!";
                    case REJECTED -> reason;
                    case WAITING -> "Sent to the kitchen";
                };
                fireTableRowsUpdated(i, i);
                return;
            }
        }
    }

    int count(OrderStatus status) {
        int count = 0;
        for (Row row : rows) {
            if (row.status == status) {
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
        return column == STATUS_COLUMN ? OrderStatus.class : String.class;
    }

    @Override
    public Object getValueAt(int rowIndex, int column) {
        Row row = rows.get(rowIndex);
        return switch (column) {
            case 0 -> "#" + row.id;
            case 1 -> "Table " + row.table;
            case 2 -> row.dish.getDisplayName();
            case 3 -> row.status;
            case 4 -> row.note;
            default -> "";
        };
    }
}
