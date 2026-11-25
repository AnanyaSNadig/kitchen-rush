package kitchenrush.ui;

import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.IOException;
import java.sql.SQLException;
import java.util.Map;

import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;

import kitchenrush.db.Database;
import kitchenrush.db.HistoryRecorder;
import kitchenrush.db.ManagerStore;
import kitchenrush.db.OrderHistoryDao;
import kitchenrush.kitchen.Kitchen;
import kitchenrush.model.Ingredient;
import kitchenrush.net.OrderServer;
import kitchenrush.net.Protocol;
import kitchenrush.security.ManagerAuth;

/** Starts the GUI version of Kitchen Rush. */
public class KitchenRushApp {

    /** The SQLite file, created next to where the app runs (ignored by git). */
    private static final String DATABASE_FILE = "kitchenrush.db";

    public static void main(String[] args) {
        System.setProperty("apple.awt.application.name", "Kitchen Rush"); // macOS menu bar name

        Kitchen kitchen = new Kitchen(startingStock());

        // All Swing work has to happen on the Swing event thread.
        SwingUtilities.invokeLater(() -> {
            Theme.install();

            Database database = new Database(DATABASE_FILE);
            OrderHistoryDao history;
            ManagerAuth auth;
            try {
                history = new OrderHistoryDao(database);
                auth = new ManagerAuth(new ManagerStore(database));
            } catch (SQLException e) {
                JOptionPane.showMessageDialog(null, "Could not open the database:\n" + e.getMessage(),
                        "Kitchen Rush", JOptionPane.ERROR_MESSAGE);
                return;
            }

            MainFrame frame = new MainFrame(kitchen, history, new ManagerGate(auth));
            HistoryRecorder recorder = new HistoryRecorder(history, frame::orderSaved, frame::saveFailed);
            kitchen.addListener(recorder);

            frame.addWindowListener(new WindowAdapter() {
                @Override
                public void windowClosed(WindowEvent e) {
                    recorder.close(); // finish any saves still in the queue
                }
            });

            // Stretch goal: waiters on other windows/computers send orders over TCP.
            // Only this computer can connect unless the app is started with -Dkitchenrush.lan=true
            OrderServer waiterServer = new OrderServer(kitchen, Protocol.DEFAULT_PORT, Boolean.getBoolean("kitchenrush.lan"));
            kitchen.addListener(waiterServer);
            try {
                waiterServer.start();
                frame.showWaiterServer(waiterServer);
            } catch (IOException e) {
                frame.showWaiterServerError("Port " + Protocol.DEFAULT_PORT + " is busy");
            }
            frame.addWindowListener(new WindowAdapter() {
                @Override
                public void windowClosed(WindowEvent e) {
                    waiterServer.stop();
                }
            });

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
