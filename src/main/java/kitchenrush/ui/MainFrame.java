package kitchenrush.ui;

import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Insets;
import java.awt.Point;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.Map;
import java.util.stream.Collectors;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.ButtonGroup;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JToggleButton;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.WindowConstants;
import javax.swing.event.PopupMenuEvent;
import javax.swing.event.PopupMenuListener;

import com.formdev.flatlaf.FlatClientProperties;

import kitchenrush.db.OrderHistoryDao;
import kitchenrush.kitchen.Kitchen;
import kitchenrush.net.OrderServer;

/**
 * The main window: a dark sidebar on the left and the current page on the right.
 * CardLayout stacks all pages in one spot and shows one at a time, like browser tabs.
 */
public class MainFrame extends JFrame {

    private final CardLayout cardLayout = new CardLayout();
    private final JPanel pages = new JPanel(cardLayout);
    private final JPanel navList = new JPanel();
    private final ButtonGroup navGroup = new ButtonGroup(); // only one nav button selected at a time
    private final HistoryPanel historyPanel;
    private final ManagerGate gate;
    private final JLabel managerStatus = new JLabel();
    private final JButton managerButton = Theme.sidebarButton("");
    private final JButton themeButton = Theme.sidebarButton("");
    private final JLabel waiterStatus = new JLabel("Waiter server off");
    private final JLabel tableStatus = new JLabel(" ");
    private OrderServer waiterServer; // null until showWaiterServer() is called
    private String waiterServerError = "It hasn't started yet.";
    private final WaiterPopup waiterPopup = new WaiterPopup(); // opens when you click waiterStatus
    private long waiterPopupClosedAt = 0;
    private JComponent sidebar;
    // Once a second: the manager session and table claims both run out on their own.
    private final Timer managerTimer = new Timer(1000, e -> {
        refreshManagerStatus();
        refreshWaiterStatus();
    });

    public MainFrame(Kitchen kitchen, OrderHistoryDao history, ManagerGate gate) {
        super("Kitchen Rush");
        this.gate = gate;
        setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
        setSize(1180, 740);
        setMinimumSize(new Dimension(980, 620));
        setLocationRelativeTo(null);

        navList.setLayout(new BoxLayout(navList, BoxLayout.Y_AXIS));
        navList.setOpaque(false);

        OrdersPanel ordersPanel = new OrdersPanel(kitchen);
        addPage("Orders", ordersPanel);
        addPage("Stations", new StationsPanel(kitchen));
        PantryPanel pantryPanel = new PantryPanel(kitchen, gate);
        addPage("Pantry", pantryPanel);
        historyPanel = new HistoryPanel(history, gate);
        addPage("History", historyPanel);

        // Kitchen events arrive on cook threads, but Swing components may only be changed
        // on the Swing event thread. invokeLater hands each update over to that thread.
        // The pantry only changes when a cook takes ingredients, which always comes with
        // an order event, so refreshing it here keeps it up to date without a timer.
        kitchen.addListener(order -> SwingUtilities.invokeLater(() -> {
            ordersPanel.orderUpdated(order);
            pantryPanel.refresh();
        }));

        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                kitchen.shutdown(); // stop the cook threads when the window closes
            }
        });

        JPanel root = new JPanel(new BorderLayout());
        root.add(buildSidebar(kitchen), BorderLayout.WEST);
        root.add(pages, BorderLayout.CENTER);
        setContentPane(root);
    }

    /** Called by the history writer thread after each save. */
    /** Shows the waiter server's status in the sidebar from now on. */
    public void showWaiterServer(OrderServer server) {
        waiterServer = server;
        // Waiters connect and claim tables on network threads: hop to the Swing thread.
        server.setOnChange(() -> SwingUtilities.invokeLater(this::refreshWaiterStatus));
        refreshWaiterStatus();
    }

    public void showWaiterServerError(String message) {
        waiterStatus.setText("Waiter server off");
        tableStatus.setText(message);
        waiterServerError = message + ", so waiters can't connect.";
    }

    private void refreshWaiterStatus() {
        if (waiterServer == null) {
            return;
        }
        if (waiterPopup.isVisible()) {
            refreshWaiterPopup(); // keep the open popup up to date
        }
        int count = waiterServer.waiterCount();
        waiterStatus.setText(count + (count == 1 ? " waiter" : " waiters") + " online | port " + waiterServer.getPort());
        Map<Integer, String> taken = waiterServer.takenTables();
        tableStatus.setText(taken.isEmpty() ? "No tables taken"
                : "Tables taken: " + taken.keySet().stream().map(String::valueOf).collect(Collectors.joining(", ")));
        tableStatus.setToolTipText(taken.isEmpty() ? null : "Table -> waiter: " + taken);
    }

    /** Click on "x waiters online": open the popup, or close it if it's already open. */
    private void toggleWaiterPopup() {
        // Clicking the label while the popup is open first closes the popup (Swing does that
        // on any click outside it), and then this runs. Don't reopen it straight away.
        if (System.currentTimeMillis() - waiterPopupClosedAt < 250) {
            return;
        }
        SwingUtilities.updateComponentTreeUI(waiterPopup); // pick up a theme switch made while it was closed
        waiterPopup.fill(waiterServer, waiterServerError);
        placeWaiterPopup();
    }

    /** Refills the open popup; moves it only if its size changed (a waiter joined or left). */
    private void refreshWaiterPopup() {
        Dimension before = waiterPopup.getPreferredSize();
        waiterPopup.fill(waiterServer, waiterServerError);
        if (!waiterPopup.getPreferredSize().equals(before)) {
            waiterPopup.pack();
            placeWaiterPopup();
        }
    }

    /** Just right of the sidebar, with its bottom edge level with the label. */
    private void placeWaiterPopup() {
        Point rightOfSidebar = SwingUtilities.convertPoint(sidebar, sidebar.getWidth() + 8, 0, waiterStatus);
        int height = waiterPopup.getPreferredSize().height;
        waiterPopup.show(waiterStatus, rightOfSidebar.x, waiterStatus.getHeight() - height);
    }

    public void orderSaved() {
        SwingUtilities.invokeLater(historyPanel::reloadIfShowing);
    }

    /** Called by the history writer thread when a save fails. */
    public void saveFailed(Exception e) {
        SwingUtilities.invokeLater(() -> historyPanel.showSaveError(e));
    }

    @Override
    public void dispose() {
        managerTimer.stop(); // a running Timer would keep the program alive after closing
        super.dispose();
    }

    private void refreshManagerStatus() {
        if (gate.auth().isUnlocked()) {
            long seconds = ManagerGate.wholeSeconds(gate.auth().sessionLeft());
            managerStatus.setText(String.format("Manager | %d:%02d left", seconds / 60, seconds % 60));
            managerButton.setText("Lock now");
        } else {
            managerStatus.setText("Manager locked");
            managerButton.setText("Manager login");
        }
    }

    private void refreshThemeButton() {
        themeButton.setText(Theme.current() == Theme.Mode.DARK ? "Switch to light" : "Switch to dark");
    }

    private void addPage(String name, JComponent page) {
        pages.add(page, name);

        JToggleButton button = new JToggleButton(name);
        button.setHorizontalAlignment(SwingConstants.LEFT);
        button.setFocusable(false);
        button.setMargin(new Insets(9, 14, 9, 14));
        button.setAlignmentX(Component.LEFT_ALIGNMENT);
        button.setMaximumSize(new Dimension(Integer.MAX_VALUE, 40));
        button.putClientProperty(FlatClientProperties.STYLE,
                "arc:10; borderWidth:0; focusWidth:0; innerFocusWidth:0; font:+1;"
                + "background:$KitchenRush.sidebar; foreground:$KitchenRush.sidebarText;"
                + "hoverBackground:$KitchenRush.sidebarHover; selectedBackground:$KitchenRush.accent;"
                + "selectedForeground:#FFFFFF");
        button.addActionListener(e -> cardLayout.show(pages, name));

        navGroup.add(button);
        if (navList.getComponentCount() == 0) {
            button.setSelected(true); // the first page is the one shown at start
        } else {
            navList.add(Box.createVerticalStrut(4));
        }
        navList.add(button);
    }

    private JComponent buildSidebar(Kitchen kitchen) {
        JLabel name = new JLabel("Kitchen Rush");
        name.putClientProperty(FlatClientProperties.STYLE, "font:bold +6; foreground:$KitchenRush.sidebarTitle");
        JLabel tagline = new JLabel("Kitchen dashboard");
        Theme.textColor(tagline, "sidebarText");

        JPanel brand = new JPanel();
        brand.setLayout(new BoxLayout(brand, BoxLayout.Y_AXIS));
        brand.setOpaque(false);
        brand.add(name);
        brand.add(Box.createVerticalStrut(2));
        brand.add(tagline);
        brand.add(Box.createVerticalStrut(28));

        JPanel top = new JPanel(new BorderLayout());
        top.setOpaque(false);
        top.add(brand, BorderLayout.NORTH);
        top.add(navList, BorderLayout.CENTER);

        JLabel shift = new JLabel(kitchen.getCookCount() + " cooks on shift");
        Theme.textColor(shift, "sidebarText");
        Theme.textColor(waiterStatus, "sidebarText");
        Theme.textColor(tableStatus, "sidebarText");

        // "x waiters online" is clickable: it opens a popup with each waiter's details.
        waiterStatus.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        waiterStatus.setToolTipText("Click to see who is connected");
        waiterStatus.addMouseListener(new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent e) {
                toggleWaiterPopup();
            }

            @Override
            public void mouseEntered(MouseEvent e) {
                Theme.textColor(waiterStatus, "sidebarTitle"); // brighter on hover, like a link
            }

            @Override
            public void mouseExited(MouseEvent e) {
                Theme.textColor(waiterStatus, "sidebarText");
            }
        });
        waiterPopup.addPopupMenuListener(new PopupMenuListener() {
            @Override
            public void popupMenuWillBecomeInvisible(PopupMenuEvent e) {
                waiterPopupClosedAt = System.currentTimeMillis();
            }

            @Override
            public void popupMenuWillBecomeVisible(PopupMenuEvent e) {
            }

            @Override
            public void popupMenuCanceled(PopupMenuEvent e) {
            }
        });

        // Manager area: shows whether the manager is logged in and for how long.
        Theme.textColor(managerStatus, "sidebarTitle");
        managerButton.addActionListener(e -> {
            if (gate.auth().isUnlocked()) {
                gate.auth().lock();
            } else {
                gate.requireManager(this, "log in as manager");
            }
            refreshManagerStatus();
        });
        // The session runs out on its own, so check once a second.
        managerTimer.start();
        refreshManagerStatus();

        // Dark/light switch. The whole window restyles itself; nothing is rebuilt.
        themeButton.addActionListener(e -> {
            Theme.switchTo(Theme.current() == Theme.Mode.DARK ? Theme.Mode.LIGHT : Theme.Mode.DARK);
            refreshThemeButton();
        });
        refreshThemeButton();

        JPanel bottom = new JPanel();
        bottom.setLayout(new BoxLayout(bottom, BoxLayout.Y_AXIS));
        bottom.setOpaque(false);
        for (JComponent c : new JComponent[] {managerStatus, managerButton, themeButton, waiterStatus, tableStatus, shift}) {
            c.setAlignmentX(Component.LEFT_ALIGNMENT);
        }
        bottom.add(managerStatus);
        bottom.add(Box.createVerticalStrut(8));
        bottom.add(managerButton);
        bottom.add(Box.createVerticalStrut(20));
        bottom.add(themeButton);
        bottom.add(Box.createVerticalStrut(14));
        bottom.add(waiterStatus);
        bottom.add(Box.createVerticalStrut(2));
        bottom.add(tableStatus);
        bottom.add(Box.createVerticalStrut(2));
        bottom.add(shift);

        JPanel sidebar = new JPanel(new BorderLayout());
        this.sidebar = sidebar; // the waiter popup opens just to the right of it
        sidebar.putClientProperty(FlatClientProperties.STYLE, "background:$KitchenRush.sidebar");
        sidebar.setPreferredSize(new Dimension(220, 0));
        sidebar.setBorder(BorderFactory.createEmptyBorder(24, 16, 20, 16));
        sidebar.add(top, BorderLayout.NORTH);
        sidebar.add(bottom, BorderLayout.SOUTH);
        return sidebar;
    }
}
