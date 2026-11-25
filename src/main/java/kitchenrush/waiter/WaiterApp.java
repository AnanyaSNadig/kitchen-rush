package kitchenrush.waiter;

import javax.swing.SwingUtilities;

import kitchenrush.ui.Theme;

/**
 * Starts the waiter app (stretch goal). Run Kitchen Rush first, then start this one or
 * more times; each window is one waiter.
 */
public class WaiterApp {

    public static void main(String[] args) {
        System.setProperty("apple.awt.application.name", "Kitchen Rush Waiter");
        SwingUtilities.invokeLater(() -> {
            Theme.install(); // same dark/light theme the kitchen app last used
            new WaiterFrame().setVisible(true);
        });
    }
}
