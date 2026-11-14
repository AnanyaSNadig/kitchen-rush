package kitchenrush.ui;

import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.GridBagLayout;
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

    public MainFrame(Kitchen kitchen) {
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
        addPage("History", comingSoon("History", "Saved orders from the SQLite database will show up here."));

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

    /** Temporary page for screens we haven't built yet. */
    private static JComponent comingSoon(String title, String message) {
        JPanel header = new JPanel();
        header.setLayout(new BoxLayout(header, BoxLayout.Y_AXIS));
        header.setOpaque(false);
        header.add(Theme.pageTitle(title));
        header.add(Box.createVerticalStrut(4));
        header.add(Theme.muted(message));

        JPanel card = Theme.card();
        card.setLayout(new GridBagLayout());
        card.add(Theme.muted("Coming soon"));

        JPanel page = new JPanel(new BorderLayout(0, 20));
        page.setBackground(Theme.PAGE_BG);
        page.setBorder(BorderFactory.createEmptyBorder(28, 32, 28, 32));
        page.add(header, BorderLayout.NORTH);
        page.add(card, BorderLayout.CENTER);
        return page;
    }
}
