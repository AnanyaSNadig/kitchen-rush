package kitchenrush.ui;

import java.time.Duration;
import java.time.format.DateTimeFormatter;
import java.util.List;

import javax.swing.table.AbstractTableModel;

import kitchenrush.db.HistoryRow;
import kitchenrush.model.OrderStatus;

/** The data behind the History table: rows that were read from the database. */
public class HistoryTableModel extends AbstractTableModel {

    private static final String[] COLUMNS = {"Order", "Dish", "From", "Cook", "Result", "Placed", "Notes"};
    private static final int RESULT_COLUMN = 4;
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("MMM d, h:mm a"); // no seconds, so the From column fits

    private List<HistoryRow> rows = List.of();

    public void setRows(List<HistoryRow> rows) {
        this.rows = rows;
        fireTableDataChanged();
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
        return column == RESULT_COLUMN ? OrderStatus.class : String.class; // reuse the pill renderer
    }

    @Override
    public Object getValueAt(int rowIndex, int column) {
        HistoryRow row = rows.get(rowIndex);
        return switch (column) {
            case 0 -> "#" + row.orderNumber();
            case 1 -> row.dish().getDisplayName();
            case 2 -> row.placedBy() == null ? "—" : row.placedBy(); // "Counter" or "Table 4 | Ana"
            case 3 -> row.cook() == null ? "—" : row.cook();
            case 4 -> row.status();
            case 5 -> row.placedAt().format(TIME);
            case 6 -> row.status() == OrderStatus.REJECTED
                    ? row.rejectReason()
                    : String.format("Took %.1f s",
                            Duration.between(row.placedAt(), row.finishedAt()).toMillis() / 1000.0);
            default -> "";
        };
    }
}
