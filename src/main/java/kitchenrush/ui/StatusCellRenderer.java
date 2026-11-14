package kitchenrush.ui;

import java.awt.Color;
import java.awt.Component;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.RenderingHints;

import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTable;
import javax.swing.table.TableCellRenderer;

import com.formdev.flatlaf.FlatClientProperties;

import kitchenrush.model.OrderStatus;

/**
 * Draws the status column as a colored rounded "pill" instead of plain text.
 *
 * A renderer is like a rubber stamp: the table calls getTableCellRendererComponent for
 * each visible cell, we set the text and colors, and the table paints the result.
 */
public class StatusCellRenderer implements TableCellRenderer {

    private final JPanel cell = new JPanel(new GridBagLayout());
    private final PillLabel pill = new PillLabel();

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
            case WAITING -> pill.show("Waiting", new Color(0xFFF4E0), new Color(0xB35C00));
            case COOKING -> pill.show("Cooking", new Color(0xE7F0FF), new Color(0x1D4ED8));
            case DONE -> pill.show("Done", new Color(0xE6F6EC), new Color(0x1A7F45));
            case REJECTED -> pill.show("Rejected", new Color(0xFDECEC), new Color(0xC62828));
        }
        return cell;
    }

    /** A label that paints a rounded background behind its text. */
    private static class PillLabel extends JLabel {
        private Color fill = Color.LIGHT_GRAY;

        PillLabel() {
            setBorder(BorderFactory.createEmptyBorder(3, 10, 3, 10));
            putClientProperty(FlatClientProperties.STYLE, "font:bold -1");
        }

        void show(String text, Color background, Color foreground) {
            setText(text);
            fill = background;
            setForeground(foreground);
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(fill);
            g2.fillRoundRect(0, 0, getWidth(), getHeight(), getHeight(), getHeight());
            g2.dispose();
            super.paintComponent(g); // then the text on top
        }
    }
}
