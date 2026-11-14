package kitchenrush.ui;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.event.ActionEvent;
import java.util.Map;
import java.util.Random;
import java.util.stream.Collectors;

import javax.swing.AbstractAction;
import javax.swing.ActionMap;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.InputMap;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.KeyStroke;
import javax.swing.SwingConstants;
import javax.swing.table.DefaultTableCellRenderer;

import com.formdev.flatlaf.FlatClientProperties;

import kitchenrush.kitchen.Kitchen;
import kitchenrush.model.Dish;
import kitchenrush.model.Order;
import kitchenrush.model.OrderStatus;

/**
 * The Orders page: a card for each dish on the menu, and a live table of every order.
 */
public class OrdersPanel extends JPanel {

    private static final Dish[] MENU = Dish.values();
    private static final int RUSH_SIZE = 6;

    private final Kitchen kitchen;
    private final OrderTableModel tableModel = new OrderTableModel();
    private final JLabel summary = Theme.muted("");
    private final Random random = new Random();

    public OrdersPanel(Kitchen kitchen) {
        super(new BorderLayout(0, 20));
        this.kitchen = kitchen;
        setBackground(Theme.PAGE_BG);
        setBorder(BorderFactory.createEmptyBorder(28, 32, 28, 32));

        add(buildHeader(), BorderLayout.NORTH);

        JPanel body = new JPanel(new BorderLayout(0, 20));
        body.setOpaque(false);
        body.add(buildMenuRow(), BorderLayout.NORTH);
        body.add(buildOrderBoard(), BorderLayout.CENTER);
        add(body, BorderLayout.CENTER);

        bindShortcutKeys();
        refreshSummary();
    }

    /** Called on the Swing thread whenever an order is placed or changes status. */
    public void orderUpdated(Order order) {
        tableModel.orderUpdated(order);
        refreshSummary();
    }

    private JComponent buildHeader() {
        JPanel text = new JPanel();
        text.setLayout(new BoxLayout(text, BoxLayout.Y_AXIS));
        text.setOpaque(false);
        text.add(Theme.pageTitle("Orders"));
        text.add(Box.createVerticalStrut(4));
        text.add(Theme.muted("Send dishes to the kitchen. Shortcut keys: " + shortcutHint()));

        JButton rush = Theme.secondaryButton("Lunch rush (" + RUSH_SIZE + " orders)");
        rush.addActionListener(e -> lunchRush());
        JPanel right = new JPanel(new GridBagLayout()); // GridBagLayout centers the button vertically
        right.setOpaque(false);
        right.add(rush);

        JPanel header = new JPanel(new BorderLayout());
        header.setOpaque(false);
        header.add(text, BorderLayout.WEST);
        header.add(right, BorderLayout.EAST);
        return header;
    }

    private JComponent buildMenuRow() {
        JPanel row = new JPanel(new GridLayout(1, MENU.length, 16, 0));
        row.setOpaque(false);
        for (int i = 0; i < MENU.length; i++) {
            row.add(buildMenuCard(MENU[i], i + 1));
        }
        return row;
    }

    private JComponent buildMenuCard(Dish dish, int shortcut) {
        JLabel name = new JLabel(dish.getDisplayName());
        name.setForeground(Theme.TEXT);
        name.putClientProperty(FlatClientProperties.STYLE, "font:bold +4");

        JPanel info = new JPanel();
        info.setLayout(new BoxLayout(info, BoxLayout.Y_AXIS));
        info.setOpaque(false);
        info.add(name);
        info.add(Box.createVerticalStrut(4));
        info.add(Theme.muted(dish.getStation().getDisplayName() + " · "
                + dish.getCookTimeMillis() / 1000 + " sec"));
        info.add(Box.createVerticalStrut(2));
        info.add(Theme.muted(recipeText(dish)));

        JButton add = Theme.primaryButton("Add");
        add.setToolTipText("Add a " + dish.getDisplayName() + " order (key " + shortcut + ")");
        add.addActionListener(e -> kitchen.placeOrder(dish));
        JPanel buttonWrap = new JPanel(new GridBagLayout());
        buttonWrap.setOpaque(false);
        buttonWrap.add(add);

        JPanel card = Theme.card();
        card.setLayout(new BorderLayout(12, 0));
        card.add(info, BorderLayout.CENTER);
        card.add(buttonWrap, BorderLayout.EAST);
        return card;
    }

    private JComponent buildOrderBoard() {
        JPanel top = new JPanel(new BorderLayout());
        top.setOpaque(false);
        top.add(Theme.heading("Order board"), BorderLayout.WEST);
        top.add(summary, BorderLayout.EAST);

        JTable table = new JTable(tableModel);
        table.setRowHeight(38);
        table.setShowVerticalLines(false);
        table.setShowHorizontalLines(true);
        table.setIntercellSpacing(new Dimension(0, 1)); // leave 1px under each cell for the row line
        table.setFillsViewportHeight(true);
        table.getTableHeader().setReorderingAllowed(false);
        if (table.getTableHeader().getDefaultRenderer() instanceof DefaultTableCellRenderer header) {
            header.setHorizontalAlignment(SwingConstants.LEFT); // line headers up with the cells
        }
        table.setDefaultRenderer(OrderStatus.class, new StatusCellRenderer());
        int[] widths = {70, 110, 90, 90, 120, 110, 260};
        for (int i = 0; i < widths.length; i++) {
            table.getColumnModel().getColumn(i).setPreferredWidth(widths[i]);
        }

        JScrollPane scroll = new JScrollPane(table);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        scroll.getViewport().setBackground(Theme.CARD_BG);

        JPanel card = Theme.card();
        card.setLayout(new BorderLayout(0, 12));
        card.add(top, BorderLayout.NORTH);
        card.add(scroll, BorderLayout.CENTER);
        return card;
    }

    /** Key bindings: pressing 1, 2 or 3 anywhere in the window places that dish. */
    private void bindShortcutKeys() {
        InputMap keys = getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW);
        ActionMap actions = getActionMap();
        for (int i = 0; i < MENU.length; i++) {
            Dish dish = MENU[i];
            String actionName = "order-" + dish.name();
            keys.put(KeyStroke.getKeyStroke(Character.forDigit(i + 1, 10)), actionName);
            actions.put(actionName, new AbstractAction() {
                @Override
                public void actionPerformed(ActionEvent e) {
                    kitchen.placeOrder(dish);
                }
            });
        }
    }

    private void lunchRush() {
        for (int i = 0; i < RUSH_SIZE; i++) {
            kitchen.placeOrder(MENU[random.nextInt(MENU.length)]);
        }
    }

    private void refreshSummary() {
        summary.setText(String.format("%d waiting  ·  %d cooking  ·  %d done  ·  %d rejected",
                tableModel.count(OrderStatus.WAITING), tableModel.count(OrderStatus.COOKING),
                tableModel.count(OrderStatus.DONE), tableModel.count(OrderStatus.REJECTED)));
    }

    private static String shortcutHint() {
        StringBuilder hint = new StringBuilder();
        for (int i = 0; i < MENU.length; i++) {
            if (i > 0) {
                hint.append(", ");
            }
            hint.append(i + 1).append(' ').append(MENU[i].getDisplayName());
        }
        return hint.toString();
    }

    private static String recipeText(Dish dish) {
        return dish.getRecipe().entrySet().stream()
                .sorted(Map.Entry.comparingByKey())
                .map(e -> e.getValue() > 1
                        ? e.getValue() + "x " + e.getKey().getDisplayName()
                        : e.getKey().getDisplayName())
                .collect(Collectors.joining(", "));
    }
}
