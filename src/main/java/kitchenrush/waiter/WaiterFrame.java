package kitchenrush.waiter;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.ExecutionException;
import java.util.stream.Collectors;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.WindowConstants;
import javax.swing.table.DefaultTableCellRenderer;

import com.formdev.flatlaf.FlatClientProperties;

import kitchenrush.model.Dish;
import kitchenrush.model.OrderStatus;
import kitchenrush.net.Protocol;
import kitchenrush.ui.Choice;
import kitchenrush.ui.StatusCellRenderer;
import kitchenrush.ui.Theme;

/**
 * The waiter's window: connect to the kitchen, claim tables, send orders, and watch
 * them get cooked. Every message from the kitchen arrives on the connection's reading
 * thread and is handed to the Swing thread with invokeLater before touching the window.
 */
public class WaiterFrame extends JFrame {

    private final JTextField nameField = new JTextField(8);
    private final JTextField serverField = new JTextField("localhost:" + Protocol.DEFAULT_PORT, 9);
    private final JButton connectButton = Theme.primaryButton("Connect");
    private final JLabel statusLabel = Theme.muted("Not connected");

    private final JComboBox<Choice<Integer>> tableBox = new JComboBox<>();
    private final JButton claimButton = Theme.primaryButton("Claim table");
    private final JButton releaseButton = Theme.secondaryButton("Release");
    private final JLabel myTablesLabel = Theme.muted("Your tables: none");
    private final JButton[] dishButtons = new JButton[Dish.values().length];

    private final WaiterOrdersModel ordersModel = new WaiterOrdersModel();
    private final JLabel ordersSummary = Theme.muted(" ");

    private final Set<Integer> myTables = new TreeSet<>();
    private WaiterConnection connection; // null while disconnected; only touched on the Swing thread

    public WaiterFrame() {
        super("Kitchen Rush | Waiter");
        setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
        setSize(860, 680);
        setMinimumSize(new Dimension(760, 600));
        setLocationRelativeTo(null);

        JPanel header = column();
        header.add(Theme.pageTitle("Waiter"));
        header.add(Box.createVerticalStrut(4));
        header.add(Theme.muted("Claim a table, take the order, and send it to the kitchen over the network."));

        JPanel topRow = new JPanel(new GridLayout(1, 2, 16, 0));
        topRow.setOpaque(false);
        topRow.add(buildConnectionCard());
        topRow.add(buildTableCard());

        JPanel body = new JPanel(new BorderLayout(0, 16));
        body.setOpaque(false);
        JPanel upper = new JPanel(new BorderLayout(0, 16));
        upper.setOpaque(false);
        upper.add(topRow, BorderLayout.NORTH);
        upper.add(buildMenuCard(), BorderLayout.CENTER);
        body.add(upper, BorderLayout.NORTH);
        body.add(buildOrdersCard(), BorderLayout.CENTER);

        JPanel page = new JPanel(new BorderLayout(0, 20)); // background comes from the theme
        page.setBorder(BorderFactory.createEmptyBorder(24, 28, 24, 28));
        page.add(header, BorderLayout.NORTH);
        page.add(body, BorderLayout.CENTER);
        setContentPane(page);

        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                if (connection != null) {
                    connection.close(); // say QUIT so the kitchen frees our tables right away
                }
            }
        });
        updateEnabled();
        refreshSummary();
    }

    // ---------- building the window ----------

    private JComponent buildConnectionCard() {
        nameField.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, "Your name");
        serverField.setToolTipText("Kitchen address as host:port");
        connectButton.addActionListener(e -> {
            if (connection == null) {
                connect();
            } else {
                connection.close();
            }
        });
        nameField.addActionListener(e -> connectButton.doClick()); // Enter in the name box connects

        JPanel form = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        form.setOpaque(false);
        form.add(nameField);
        form.add(Box.createHorizontalStrut(8));
        form.add(serverField);
        form.add(Box.createHorizontalStrut(8));
        form.add(connectButton);

        return card("Connection", form, statusLabel);
    }

    private JComponent buildTableCard() {
        for (int table = 1; table <= Protocol.TABLE_COUNT; table++) {
            tableBox.addItem(new Choice<>("Table " + table, table));
        }
        claimButton.addActionListener(e -> connection.send("CLAIM " + selectedTable()));
        releaseButton.addActionListener(e -> connection.send("RELEASE " + selectedTable()));

        JPanel form = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        form.setOpaque(false);
        form.add(tableBox);
        form.add(Box.createHorizontalStrut(8));
        form.add(claimButton);
        form.add(Box.createHorizontalStrut(8));
        form.add(releaseButton);

        return card("Tables", form, myTablesLabel);
    }

    private JComponent buildMenuCard() {
        JPanel buttons = new JPanel(new GridLayout(1, 0, 12, 0));
        buttons.setOpaque(false);
        Dish[] menu = Dish.values();
        for (int i = 0; i < menu.length; i++) {
            Dish dish = menu[i];
            JButton button = Theme.primaryButton(dish.getDisplayName());
            button.addActionListener(e -> connection.send("ORDER " + selectedTable() + " " + dish.name()));
            dishButtons[i] = button;
            buttons.add(button);
        }
        return card("Order for the selected table", buttons,
                Theme.muted("Claim the table first. A table stays yours for 5 minutes after its last order."));
    }

    private JComponent buildOrdersCard() {
        JTable table = new JTable(ordersModel);
        table.setRowHeight(36);
        table.setShowVerticalLines(false);
        table.setShowHorizontalLines(true);
        table.setIntercellSpacing(new Dimension(0, 1));
        table.setFillsViewportHeight(true);
        table.getTableHeader().setReorderingAllowed(false);
        if (table.getTableHeader().getDefaultRenderer() instanceof DefaultTableCellRenderer headerRenderer) {
            headerRenderer.setHorizontalAlignment(SwingConstants.LEFT);
        }
        table.setDefaultRenderer(OrderStatus.class, new StatusCellRenderer());
        int[] widths = {60, 80, 80, 110, 220};
        for (int i = 0; i < widths.length; i++) {
            table.getColumnModel().getColumn(i).setPreferredWidth(widths[i]);
        }
        JScrollPane scroll = new JScrollPane(table);
        scroll.setBorder(BorderFactory.createEmptyBorder());

        JPanel titleRow = new JPanel(new BorderLayout());
        titleRow.setOpaque(false);
        titleRow.add(Theme.heading("My orders"), BorderLayout.WEST);
        titleRow.add(ordersSummary, BorderLayout.EAST);

        JPanel card = Theme.card();
        card.setLayout(new BorderLayout(0, 12));
        card.add(titleRow, BorderLayout.NORTH);
        card.add(scroll, BorderLayout.CENTER);
        return card;
    }

    private static JComponent card(String title, JComponent content, JComponent footer) {
        JLabel heading = Theme.heading(title);
        for (JComponent c : new JComponent[] {heading, content, footer}) {
            c.setAlignmentX(Component.LEFT_ALIGNMENT);
        }
        JPanel inner = column();
        inner.add(heading);
        inner.add(Box.createVerticalStrut(12));
        inner.add(content);
        inner.add(Box.createVerticalStrut(10));
        inner.add(footer);

        JPanel card = Theme.card();
        card.setLayout(new BorderLayout());
        card.add(inner, BorderLayout.NORTH);
        return card;
    }

    private static JPanel column() {
        JPanel panel = new JPanel();
        panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
        panel.setOpaque(false);
        return panel;
    }

    // ---------- connecting ----------

    private void connect() {
        String name = nameField.getText().trim();
        if (!Protocol.isValidName(name)) {
            showStatus("Enter a name: 1 to 20 letters, digits or spaces.", "danger");
            return;
        }
        String address = serverField.getText().trim();
        int colon = address.lastIndexOf(':');
        String host = colon == -1 ? address : address.substring(0, colon);
        int port;
        try {
            port = colon == -1 ? Protocol.DEFAULT_PORT : Integer.parseInt(address.substring(colon + 1));
        } catch (NumberFormatException e) {
            port = -1;
        }
        if (host.isEmpty() || port < 1 || port > 65535) {
            showStatus("Kitchen address should look like localhost:5050", "danger");
            return;
        }

        showStatus("Connecting to " + host + ":" + port + "...", "muted");
        connectButton.setEnabled(false);
        String finalHost = host;
        int finalPort = port;
        // Connecting can take a few seconds, so do it off the Swing thread.
        new SwingWorker<WaiterConnection, Void>() {
            @Override
            protected WaiterConnection doInBackground() throws Exception {
                return WaiterConnection.open(finalHost, finalPort, name, new WaiterConnection.Listener() {
                    @Override
                    public void lineReceived(String line) {
                        SwingUtilities.invokeLater(() -> handle(line));
                    }

                    @Override
                    public void connectionClosed(String reason) {
                        SwingUtilities.invokeLater(() -> disconnected(reason));
                    }
                });
            }

            @Override
            protected void done() {
                connectButton.setEnabled(true);
                try {
                    WaiterConnection opened = get();
                    if (!opened.isClosed()) { // the kitchen may have refused us straight away
                        connection = opened;
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException e) {
                    showStatus("Can't reach the kitchen at " + finalHost + ":" + finalPort
                            + ". Is Kitchen Rush running?", "danger");
                }
                updateEnabled();
            }
        }.execute();
    }

    private void disconnected(String reason) {
        connection = null;
        myTables.clear();
        refreshTables();
        showStatus(reason, "muted");
        updateEnabled();
    }

    // ---------- messages from the kitchen (always on the Swing thread) ----------

    private void handle(String line) {
        String[] words = line.split(" ", 4);
        try {
            switch (words[0]) {
                // Use the name from the kitchen's reply. WELCOME can arrive before done() above has run.
                case "WELCOME" -> showStatus("Connected as " + line.substring("WELCOME".length()).trim() + ".", "success");
                case "CLAIMED" -> {
                    int table = Integer.parseInt(words[1]);
                    myTables.add(table);
                    refreshTables();
                    showStatus("Table " + table + " is yours.", "success");
                }
                case "TAKEN" -> showStatus("Table " + words[1] + " is taken by "
                        + line.split(" ", 3)[2] + ".", "danger");
                case "RELEASED" -> {
                    myTables.remove(Integer.parseInt(words[1]));
                    refreshTables();
                    showStatus("Released table " + words[1] + ".", "muted");
                }
                case "ACCEPTED" -> {
                    ordersModel.add(Integer.parseInt(words[1]), Integer.parseInt(words[2]), Dish.valueOf(words[3]));
                    refreshSummary();
                }
                case "STATUS" -> {
                    String reason = words.length > 3 ? words[3] : "";
                    ordersModel.update(Integer.parseInt(words[1]), OrderStatus.valueOf(words[2]), reason);
                    refreshSummary();
                }
                case "ERROR" -> showStatus(line.substring("ERROR".length()).trim(), "danger");
                default -> { } // BYE or something newer we don't know: ignore
            }
        } catch (RuntimeException badLine) {
            // A line we couldn't understand. Don't crash the waiter app over it.
            System.err.println("Ignored message from kitchen: " + line);
        }
    }

    // ---------- small helpers ----------

    private int selectedTable() {
        @SuppressWarnings("unchecked")
        Choice<Integer> choice = (Choice<Integer>) tableBox.getSelectedItem();
        return choice.value();
    }

    private void updateEnabled() {
        boolean connected = connection != null;
        connectButton.setText(connected ? "Disconnect" : "Connect");
        nameField.setEnabled(!connected);
        serverField.setEnabled(!connected);
        tableBox.setEnabled(connected);
        claimButton.setEnabled(connected);
        releaseButton.setEnabled(connected);
        for (JButton button : dishButtons) {
            button.setEnabled(connected);
        }
    }

    private void refreshTables() {
        myTablesLabel.setText(myTables.isEmpty() ? "Your tables: none"
                : "Your tables: " + myTables.stream().map(String::valueOf).collect(Collectors.joining(", ")));
    }

    private void refreshSummary() {
        ordersSummary.setText(String.format(Locale.ROOT, "%d waiting  |  %d cooking  |  %d ready  |  %d rejected",
                ordersModel.count(OrderStatus.WAITING), ordersModel.count(OrderStatus.COOKING),
                ordersModel.count(OrderStatus.DONE), ordersModel.count(OrderStatus.REJECTED)));
    }

    private void showStatus(String message, String colorName) {
        statusLabel.setText(message);
        Theme.textColor(statusLabel, colorName);
    }
}
