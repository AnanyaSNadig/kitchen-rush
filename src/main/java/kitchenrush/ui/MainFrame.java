package kitchenrush.ui;

import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Insets;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.ButtonGroup;
import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JToggleButton;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.WindowConstants;

import com.formdev.flatlaf.FlatClientProperties;

import kitchenrush.db.OrderHistoryDao;
import kitchenrush.kitchen.Kitchen;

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

    public MainFrame(Kitchen kitchen, OrderHistoryDao history) {
        super("Kitchen Rush");
        setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
        setSize(1180, 740);
        setMinimumSize(new Dimension(980, 620));
        setLocationRelativeTo(null);

        navList.setLayout(new BoxLayout(navList, BoxLayout.Y_AXIS));
        navList.setOpaque(false);

        OrdersPanel ordersPanel = new OrdersPanel(kitchen);
        addPage("Orders", ordersPanel);
        addPage("Stations", new StationsPanel(kitchen));
        PantryPanel pantryPanel = new PantryPanel(kitchen);
        addPage("Pantry", pantryPanel);
        historyPanel = new HistoryPanel(history);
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
    public void orderSaved() {
        SwingUtilities.invokeLater(historyPanel::reloadIfShowing);
    }

    /** Called by the history writer thread when a save fails. */
    public void saveFailed(Exception e) {
        SwingUtilities.invokeLater(() -> historyPanel.showSaveError(e));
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
                + "background:#1E2230; foreground:#B8BDCC; hoverBackground:#2A3042;"
                + "selectedBackground:#E8590C; selectedForeground:#FFFFFF");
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
        name.setForeground(Color.WHITE);
        name.putClientProperty(FlatClientProperties.STYLE, "font:bold +6");
        JLabel tagline = new JLabel("Kitchen dashboard");
        tagline.setForeground(Theme.SIDEBAR_TEXT);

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
        shift.setForeground(Theme.SIDEBAR_TEXT);

        JPanel sidebar = new JPanel(new BorderLayout());
        sidebar.setBackground(Theme.SIDEBAR_BG);
        sidebar.setPreferredSize(new Dimension(220, 0));
        sidebar.setBorder(BorderFactory.createEmptyBorder(24, 16, 20, 16));
        sidebar.add(top, BorderLayout.NORTH);
        sidebar.add(shift, BorderLayout.SOUTH);
        return sidebar;
    }
}
