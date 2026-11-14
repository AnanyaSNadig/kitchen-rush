package kitchenrush.ui;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.DefaultListCellRenderer;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.JSpinner;
import javax.swing.SpinnerNumberModel;

import com.formdev.flatlaf.FlatClientProperties;

import kitchenrush.kitchen.Kitchen;
import kitchenrush.model.Dish;
import kitchenrush.model.Ingredient;

/**
 * The Pantry page: how much of each ingredient is left, how many more of each dish
 * we could still make, and a form to restock.
 *
 * The cooks change the stock on their own threads, so this page always works from
 * pantry.snapshot(): one copy taken under the pantry's lock, so all the numbers on
 * screen belong to the same moment.
 */
public class PantryPanel extends JPanel {

    private static final int FULL_SHELF = 20; // what a "full" bar means
    private static final int LOW_AT = 3;      // 3 or fewer counts as running low
    private static final int MAX_RESTOCK = 50;

    private final Kitchen kitchen;
    private final ManagerGate gate;
    private final Map<Ingredient, IngredientCard> ingredientCards = new EnumMap<>(Ingredient.class);
    private final Map<Dish, Pill> canMakePills = new EnumMap<>(Dish.class);

    private final JComboBox<Ingredient> ingredientBox = new JComboBox<>(Ingredient.values());
    private final JSpinner amountSpinner = new JSpinner(new SpinnerNumberModel(5, 1, MAX_RESTOCK, 1));
    private final JLabel restockMessage = Theme.muted(" ");

    public PantryPanel(Kitchen kitchen, ManagerGate gate) {
        super(new BorderLayout(0, 20));
        this.kitchen = kitchen;
        this.gate = gate;
        setBackground(Theme.PAGE_BG);
        setBorder(BorderFactory.createEmptyBorder(28, 32, 28, 32));

        JPanel header = column();
        header.add(Theme.pageTitle("Pantry"));
        header.add(Box.createVerticalStrut(4));
        header.add(Theme.muted("Shared by all cooks. An order takes everything it needs, or nothing at all."));
        add(header, BorderLayout.NORTH);

        JPanel grid = new JPanel(new GridLayout(0, 4, 16, 16));
        grid.setOpaque(false);
        for (Ingredient ingredient : Ingredient.values()) {
            IngredientCard card = new IngredientCard(ingredient);
            ingredientCards.put(ingredient, card);
            grid.add(card);
        }

        JPanel bottomRow = new JPanel(new GridLayout(1, 2, 16, 0));
        bottomRow.setOpaque(false);
        bottomRow.add(buildRestockCard());
        bottomRow.add(buildCanMakeCard());

        JPanel body = new JPanel(new BorderLayout(0, 20));
        body.setOpaque(false);
        body.add(grid, BorderLayout.NORTH);
        body.add(bottomRow, BorderLayout.CENTER);

        JPanel bodyWrap = new JPanel(new BorderLayout()); // keeps cards at their natural height
        bodyWrap.setOpaque(false);
        bodyWrap.add(body, BorderLayout.NORTH);
        add(bodyWrap, BorderLayout.CENTER);

        refresh();
    }

    /** Redraws every number from one fresh snapshot. Call on the Swing thread. */
    public void refresh() {
        Map<Ingredient, Integer> stock = kitchen.getPantry().snapshot();
        for (Map.Entry<Ingredient, IngredientCard> entry : ingredientCards.entrySet()) {
            entry.getValue().show(stock.get(entry.getKey()));
        }
        for (Map.Entry<Dish, Pill> entry : canMakePills.entrySet()) {
            int count = canMake(entry.getKey(), stock);
            entry.getValue().show(count == 0 ? "None" : count + " more",
                    count == 0 ? Pill.Tone.RED : count <= LOW_AT ? Pill.Tone.AMBER : Pill.Tone.GREEN);
        }
    }

    private JComponent buildRestockCard() {
        // Show "Patty" instead of the enum name "PATTY" in the dropdown.
        ingredientBox.setRenderer(new DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent(JList<?> list, Object value, int index,
                                                          boolean isSelected, boolean cellHasFocus) {
                super.getListCellRendererComponent(list, value, index, isSelected, cellHasFocus);
                if (value instanceof Ingredient ingredient) {
                    setText(ingredient.getDisplayName());
                }
                return this;
            }
        });

        // The spinner model only allows 1..MAX_RESTOCK, so a bad amount can't get through.
        JSpinner.DefaultEditor editor = (JSpinner.DefaultEditor) amountSpinner.getEditor();
        editor.getTextField().setColumns(3);
        editor.getTextField().addActionListener(e -> restock()); // Enter in the amount box restocks

        JButton restockButton = Theme.primaryButton("Restock");
        restockButton.addActionListener(e -> restock());
        JButton resetButton = Theme.secondaryButton("Reset pantry");
        resetButton.setToolTipText("Put every ingredient back to its starting amount");
        resetButton.addActionListener(e -> resetPantry());

        JPanel form = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        form.setOpaque(false);
        form.add(ingredientBox);
        form.add(Box.createHorizontalStrut(10));
        form.add(amountSpinner);
        form.add(Box.createHorizontalStrut(10));
        form.add(restockButton);
        form.add(Box.createHorizontalStrut(8));
        form.add(resetButton);

        JPanel content = column();
        JLabel heading = Theme.heading("Restock");
        JLabel hint = Theme.muted("Manager only. Changes the shared pantry right away.");
        alignLeft(heading, hint, form, restockMessage);
        content.add(heading);
        content.add(Box.createVerticalStrut(4));
        content.add(hint);
        content.add(Box.createVerticalStrut(14));
        content.add(form);
        content.add(Box.createVerticalStrut(10));
        content.add(restockMessage);

        JPanel card = Theme.card();
        card.setLayout(new BorderLayout());
        card.add(content, BorderLayout.NORTH);
        return card;
    }

    private JComponent buildCanMakeCard() {
        JPanel rows = new JPanel(new GridLayout(0, 2, 0, 8));
        rows.setOpaque(false);
        for (Dish dish : Dish.values()) {
            JLabel name = new JLabel(dish.getDisplayName());
            name.setForeground(Theme.TEXT);
            Pill pill = new Pill();
            canMakePills.put(dish, pill);
            JPanel pillWrap = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 0));
            pillWrap.setOpaque(false);
            pillWrap.add(pill);
            rows.add(name);
            rows.add(pillWrap);
        }

        JPanel content = column();
        JLabel heading = Theme.heading("Can still make");
        JLabel hint = Theme.muted("With what is left right now.");
        alignLeft(heading, hint, rows);
        content.add(heading);
        content.add(Box.createVerticalStrut(4));
        content.add(hint);
        content.add(Box.createVerticalStrut(14));
        content.add(rows);

        JPanel card = Theme.card();
        card.setLayout(new BorderLayout());
        card.add(content, BorderLayout.NORTH);
        return card;
    }

    private void restock() {
        if (!gate.requireManager(this, "restock the pantry")) {
            return;
        }
        Ingredient ingredient = (Ingredient) ingredientBox.getSelectedItem();
        int amount = (Integer) amountSpinner.getValue();
        kitchen.getPantry().restock(ingredient, amount);
        restockMessage.setForeground(new Color(0x1A7F45));
        restockMessage.setText("Added " + amount + " " + ingredient.getDisplayName() + ".");
        refresh();
    }

    private void resetPantry() {
        if (!gate.requireManager(this, "reset the pantry")) {
            return;
        }
        kitchen.resetPantry();
        restockMessage.setForeground(new Color(0x1A7F45));
        restockMessage.setText("Pantry reset to the starting amounts.");
        refresh();
    }

    /** How many more of this dish the given stock could make. */
    private static int canMake(Dish dish, Map<Ingredient, Integer> stock) {
        int most = Integer.MAX_VALUE;
        for (Map.Entry<Ingredient, Integer> need : dish.getRecipe().entrySet()) {
            most = Math.min(most, stock.get(need.getKey()) / need.getValue());
        }
        return most;
    }

    private static String usedIn(Ingredient ingredient) {
        List<String> dishes = new ArrayList<>();
        for (Dish dish : Dish.values()) {
            if (dish.getRecipe().containsKey(ingredient)) {
                dishes.add(dish.getDisplayName());
            }
        }
        return "Used in " + String.join(", ", dishes);
    }

    private static JPanel column() {
        JPanel panel = new JPanel();
        panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
        panel.setOpaque(false);
        return panel;
    }

    private static void alignLeft(JComponent... components) {
        for (JComponent c : components) {
            c.setAlignmentX(Component.LEFT_ALIGNMENT);
        }
    }

    /** One ingredient: name, badge, amount left and a level bar. */
    private static class IngredientCard extends JPanel {
        private final Pill pill = new Pill();
        private final JLabel amount = new JLabel();
        private final JProgressBar level = new JProgressBar(0, FULL_SHELF);

        IngredientCard(Ingredient ingredient) {
            Theme.styleCard(this);
            setLayout(new BorderLayout(0, 10));

            JLabel name = new JLabel(ingredient.getDisplayName());
            name.setForeground(Theme.TEXT);
            name.putClientProperty(FlatClientProperties.STYLE, "font:bold +2");
            JPanel top = new JPanel(new BorderLayout());
            top.setOpaque(false);
            top.add(name, BorderLayout.WEST);
            top.add(pill, BorderLayout.EAST);

            amount.setForeground(Theme.TEXT);
            amount.putClientProperty(FlatClientProperties.STYLE, "font:bold +12");
            level.putClientProperty(FlatClientProperties.STYLE, "arc:999; horizontalSize:100,6");
            level.setBackground(new Color(0xEEF0F3));
            JLabel used = Theme.muted(usedIn(ingredient));

            JPanel middle = column();
            alignLeft(amount, level, used);
            middle.add(amount);
            middle.add(Box.createVerticalStrut(6));
            middle.add(level);
            middle.add(Box.createVerticalStrut(8));
            middle.add(used);

            add(top, BorderLayout.NORTH);
            add(middle, BorderLayout.CENTER);
        }

        void show(int quantity) {
            amount.setText(String.valueOf(quantity));
            level.setValue(Math.min(quantity, FULL_SHELF));
            if (quantity == 0) {
                pill.show("Out", Pill.Tone.RED);
                level.setForeground(new Color(0xC62828));
            } else if (quantity <= LOW_AT) {
                pill.show("Low", Pill.Tone.AMBER);
                level.setForeground(new Color(0xE8A10C));
            } else {
                pill.show("In stock", Pill.Tone.GREEN);
                level.setForeground(new Color(0x1A7F45));
            }
        }
    }
}
