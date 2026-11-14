package kitchenrush.ui;

import java.awt.Component;
import java.sql.SQLException;
import java.time.Duration;
import java.util.Arrays;

import kitchenrush.security.ManagerAuth;

/**
 * Stands in front of every manager-only button. Call requireManager() first; it shows
 * the right dialog (create a password the first time, otherwise log in) and returns
 * whether the action may go ahead.
 */
public class ManagerGate {

    private final ManagerAuth auth;

    public ManagerGate(ManagerAuth auth) {
        this.auth = auth;
    }

    public ManagerAuth auth() {
        return auth;
    }

    /**
     * @param action finishes the sentence "Enter the manager password to ...", e.g. "restock the pantry"
     * @return true if the manager is logged in (already, or after the dialog)
     */
    public boolean requireManager(Component parent, String action) {
        if (auth.isUnlocked()) {
            return true;
        }
        return auth.hasPassword() ? logIn(parent, action) : createPassword(parent);
    }

    private boolean createPassword(Component parent) {
        PasswordDialog dialog = new PasswordDialog(parent, "Create manager password",
                "There's no manager password yet. Choose one now. You'll need it to restock, "
                + "reset the pantry, or clear the history.",
                true,
                (password, confirm) -> {
                    if (password.length < ManagerAuth.MIN_LENGTH) {
                        return "Use at least " + ManagerAuth.MIN_LENGTH + " characters.";
                    }
                    if (!Arrays.equals(password, confirm)) {
                        return "The two passwords don't match.";
                    }
                    try {
                        auth.setPassword(password);
                        return null;
                    } catch (SQLException e) {
                        return "Could not save the password: " + e.getMessage();
                    }
                });
        return dialog.ask();
    }

    private boolean logIn(Component parent, String action) {
        PasswordDialog dialog = new PasswordDialog(parent, "Manager login",
                "Enter the manager password to " + action + ".",
                false,
                (password, ignored) -> switch (auth.unlock(password)) {
                    case OK -> null;
                    case WRONG -> "Wrong password. " + auth.triesLeft()
                            + (auth.triesLeft() == 1 ? " try" : " tries") + " left.";
                    case LOCKED_OUT -> lockoutMessage();
                });
        if (auth.isLockedOut()) {
            dialog.showError(lockoutMessage());
        }
        return dialog.ask();
    }

    private String lockoutMessage() {
        return "Too many wrong tries. Try again in " + wholeSeconds(auth.lockoutLeft()) + " s.";
    }

    static long wholeSeconds(Duration duration) {
        return Math.max(1, (duration.toMillis() + 999) / 1000); // round up, never show 0
    }
}
