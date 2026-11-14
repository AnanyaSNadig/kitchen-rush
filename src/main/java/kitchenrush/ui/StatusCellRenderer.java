package kitchenrush.ui;

import java.awt.Component;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;

import javax.swing.JPanel;
import javax.swing.JTable;
import javax.swing.table.TableCellRenderer;

import kitchenrush.model.OrderStatus;

/**
 * Draws the status column as a colored pill instead of plain text.
 *
 * A renderer is like a rubber stamp: the table calls getTableCellRendererComponent for
 * each visible cell, we set the text and colors, and the table paints the result.
 */
public class StatusCellRenderer implements TableCellRenderer {

    private final JPanel cell = new JPanel(new GridBagLayout());
    private final Pill pill = new Pill();

    public StatusCellRenderer() {
        GridBagConstraints c = new GridBagConstraints();
        c.anchor = GridBagConstraints.WEST;
        c.weightx = 1;
        c.insets = new Insets(0, 12, 0, 0);
        cell.add(pill, c);
    }

    @Override
    public Component getTableCellRendererComponent(JTable table, Object value, boolean isSelected,
                                                   boolean hasFocus, int row, int column) {
        cell.setBackground(isSelected ? table.getSelectionBackground() : table.getBackground());

        OrderStatus status = (OrderStatus) value;
        switch (status) {
            case WAITING -> pill.show("Waiting", Pill.Tone.AMBER);
            case COOKING -> pill.show("Cooking", Pill.Tone.BLUE);
            case DONE -> pill.show("Done", Pill.Tone.GREEN);
            case REJECTED -> pill.show("Rejected", Pill.Tone.RED);
        }
        return cell;
    }
}
