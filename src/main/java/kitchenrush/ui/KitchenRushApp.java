package kitchenrush.ui;

import java.util.Map;

import javax.swing.SwingUtilities;

import kitchenrush.kitchen.Kitchen;
import kitchenrush.model.Ingredient;

/** Starts the GUI version of Kitchen Rush. */
public class KitchenRushApp {

    public static void main(String[] args) {
        System.setProperty("apple.awt.application.name", "Kitchen Rush"); // macOS menu bar name

        Kitchen kitchen = new Kitchen(startingStock());

        // All Swing work has to happen on the Swing event thread.
        SwingUtilities.invokeLater(() -> {
            Theme.install();
            MainFrame frame = new MainFrame(kitchen);
            frame.setVisible(true);
            kitchen.start();
        });
    }

    /** Small on purpose, so a lunch rush runs out of something and you see rejections. */
    public static Map<Ingredient, Integer> startingStock() {
        return Map.of(
                Ingredient.BUN, 10,
                Ingredient.PATTY, 6,
                Ingredient.CHEESE, 12,
                Ingredient.POTATO, 12,
                Ingredient.OIL, 8,
                Ingredient.DOUGH, 6,
                Ingredient.SAUCE, 6);
    }
}
