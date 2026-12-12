package kitchenrush.ui;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.stream.Collectors;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;

import com.formdev.flatlaf.FlatClientProperties;

import kitchenrush.net.OrderServer;
import kitchenrush.net.WaiterInfo;

/**
 * The small popup that opens when you click "x waiters online" in the sidebar.
 * It lists each connected waiter: name, tables, orders, when they connected, and from where.
 *
 * A JPopupMenu closes by itself when you click anywhere else or press Escape.
 * Only used on the Swing thread.
 */
class WaiterPopup extends JPopupMenu {

    private static final int POPUP_WIDTH = 300;

    // Fixed width; the height grows with the number of waiters.
    private final JPanel content = new JPanel() {
        @Override
        public Dimension getPreferredSize() {
            return new Dimension(POPUP_WIDTH, super.getPreferredSize().height);
        }
    };

    WaiterPopup() {
        content.setLayout(new BoxLayout(content, BoxLayout.Y_AXIS));
        content.setOpaque(false);
        content.setBorder(BorderFactory.createEmptyBorder(14, 16, 14, 16));
        setLayout(new BorderLayout());
        add(content, BorderLayout.CENTER);
        setFocusable(false); // don't take the keyboard away from the main window
    }

    /**
     * Rebuilds the list from a fresh snapshot.
     * @param server     the waiter server, or null if it isn't running
     * @param offMessage why the server isn't running (only used when server is null)
     */
    void fill(OrderServer server, String offMessage) {
        content.removeAll();
        if (server == null) {
            addRow(Theme.heading("Waiter server is off"), 4);
            addRow(Theme.muted(offMessage), 0);
        } else {
            List<WaiterInfo> waiters = server.waiters();
            addRow(Theme.heading("Waiters online"), 2);
            addRow(Theme.muted("Port " + server.getPort() + " | "
                    + (server.allowsNetwork() ? "other computers allowed" : "this computer only")), 10);
            if (waiters.isEmpty()) {
                addRow(line(), 10);
                addRow(new JLabel("No waiters connected yet."), 2);
                addRow(Theme.muted("Start the waiter app and press Connect."), 0);
            }
            for (WaiterInfo waiter : waiters) {
                addRow(line(), 10);
                addRow(nameRow(waiter), 4);
                addRow(new JLabel(tablesText(waiter.tables()) + "  |  " + waiter.ordersInKitchen()
                        + " in the kitchen  |  " + waiter.ordersSent() + " sent"), 2);
                addRow(Theme.muted("From " + waiter.from()), 10);
            }
        }
        content.revalidate();
        content.repaint();
    }

    /** Name on the left, "connected 3 min ago" on the right. */
    private static JComponent nameRow(WaiterInfo waiter) {
        JLabel name = new JLabel(waiter.name());
        name.putClientProperty(FlatClientProperties.STYLE, "font:bold");
        JPanel row = new JPanel(new BorderLayout(8, 0));
        row.setOpaque(false);
        row.add(name, BorderLayout.WEST);
        row.add(Theme.muted(ago(waiter.connectedAt())), BorderLayout.EAST);
        return row;
    }

    private static String tablesText(List<Integer> tables) {
        if (tables.isEmpty()) {
            return "No tables";
        }
        return (tables.size() == 1 ? "Table " : "Tables ")
                + tables.stream().map(String::valueOf).collect(Collectors.joining(", "));
    }

    /** "just now", "12 min ago", "1 h 5 min ago" */
    static String ago(Instant time) {
        long minutes = Duration.between(time, Instant.now()).toMinutes();
        if (minutes < 1) {
            return "connected just now";
        }
        if (minutes < 60) {
            return "connected " + minutes + " min ago";
        }
        return "connected " + minutes / 60 + " h " + minutes % 60 + " min ago";
    }

    /** A thin divider line in the theme's border color. */
    private static JComponent line() {
        JPanel line = new JPanel();
        line.putClientProperty(FlatClientProperties.STYLE, "background:$KitchenRush.border");
        line.setPreferredSize(new Dimension(POPUP_WIDTH, 1));
        line.setMaximumSize(new Dimension(Integer.MAX_VALUE, 1));
        return line;
    }

    private void addRow(JComponent component, int spaceAfter) {
        component.setAlignmentX(Component.LEFT_ALIGNMENT);
        if (component instanceof JPanel panel && panel.getLayout() instanceof BorderLayout) {
            component.setMaximumSize(new Dimension(Integer.MAX_VALUE, component.getPreferredSize().height));
        }
        content.add(component);
        if (spaceAfter > 0) {
            content.add(Box.createVerticalStrut(spaceAfter));
        }
    }
}
