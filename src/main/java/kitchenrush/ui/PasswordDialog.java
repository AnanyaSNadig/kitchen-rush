package kitchenrush.ui;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.FlowLayout;
import java.awt.event.KeyEvent;
import java.util.Arrays;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;

import com.formdev.flatlaf.FlatClientProperties;

/**
 * A small modal window that asks for a password (and optionally asks again to confirm).
 *
 * It stays open until the validator accepts the input or the user cancels, so a wrong
 * password shows an error in the same window instead of popping up a new one.
 */
class PasswordDialog extends JDialog {

    /** Checks what was typed. Returns null if accepted, otherwise the error to show. */
    interface Validator {
        String check(char[] password, char[] confirm);
    }

    private final JPasswordField passwordField = new JPasswordField(20);
    private final JPasswordField confirmField; // null when we don't ask twice
    private final JLabel errorLabel = new JLabel(" ");
    private final Validator validator;
    private boolean accepted = false;

    PasswordDialog(Component parent, String title, String message, boolean askTwice, Validator validator) {
        super(parent == null ? null : SwingUtilities.getWindowAncestor(parent), title,
                ModalityType.APPLICATION_MODAL); // blocks the rest of the app until closed
        this.validator = validator;
        this.confirmField = askTwice ? new JPasswordField(20) : null;

        JLabel heading = Theme.heading(title);
        // Our own fixed text (no user input), so simple HTML for line wrapping is fine.
        JLabel text = Theme.muted("<html><body style='width:260px'>" + message + "</body></html>");
        Theme.textColor(errorLabel, "danger");

        JPanel form = new JPanel();
        form.setLayout(new BoxLayout(form, BoxLayout.Y_AXIS));
        form.setOpaque(false);
        addRow(form, heading, 6);
        addRow(form, text, 16);
        addRow(form, new JLabel(askTwice ? "New password" : "Password"), 4);
        addRow(form, passwordField, askTwice ? 10 : 6);
        if (askTwice) {
            addRow(form, new JLabel("Type it again"), 4);
            addRow(form, confirmField, 6);
        }
        addRow(form, errorLabel, 14);

        JButton cancel = Theme.secondaryButton("Cancel");
        cancel.addActionListener(e -> dispose());
        JButton ok = Theme.primaryButton(askTwice ? "Save password" : "Log in");
        ok.addActionListener(e -> submit());
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        buttons.setOpaque(false);
        buttons.add(cancel);
        buttons.add(ok);

        JPanel content = new JPanel(new BorderLayout());
        content.putClientProperty(FlatClientProperties.STYLE, "background:$KitchenRush.card");
        content.setBorder(BorderFactory.createEmptyBorder(20, 24, 18, 24));
        content.add(form, BorderLayout.CENTER);
        content.add(buttons, BorderLayout.SOUTH);
        setContentPane(content);

        getRootPane().setDefaultButton(ok); // Enter presses "Log in"
        getRootPane().registerKeyboardAction(e -> dispose(),   // Escape cancels
                KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), JComponent.WHEN_IN_FOCUSED_WINDOW);

        setResizable(false);
        pack();
        setLocationRelativeTo(parent);
    }

    /** Shows the dialog and waits until it closes. @return true if the input was accepted */
    boolean ask() {
        setVisible(true); // modal: this line waits here until dispose() is called
        return accepted;
    }

    void showError(String message) {
        errorLabel.setText(message);
    }

    private void submit() {
        // getPassword() returns char[] instead of String so we can wipe it afterwards.
        char[] password = passwordField.getPassword();
        char[] confirm = confirmField == null ? null : confirmField.getPassword();
        try {
            String error = validator.check(password, confirm);
            if (error == null) {
                accepted = true;
                dispose();
            } else {
                showError(error);
                passwordField.setText("");
                if (confirmField != null) {
                    confirmField.setText("");
                }
                passwordField.requestFocusInWindow();
            }
        } finally {
            Arrays.fill(password, '\0');
            if (confirm != null) {
                Arrays.fill(confirm, '\0');
            }
        }
    }

    private static void addRow(JPanel form, JComponent component, int spaceAfter) {
        component.setAlignmentX(Component.LEFT_ALIGNMENT);
        form.add(component);
        form.add(Box.createVerticalStrut(spaceAfter));
    }
}
