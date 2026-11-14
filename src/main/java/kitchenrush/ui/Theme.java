package kitchenrush.ui;

import java.awt.Color;
import java.awt.Insets;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.UIManager;

import com.formdev.flatlaf.FlatClientProperties;
import com.formdev.flatlaf.FlatLightLaf;

/**
 * Colors and small helpers so every screen looks the same.
 * The look comes from FlatLaf; the "style" strings are FlatLaf's way of styling
 * one component (rounded corners, colors) without writing a custom painter.
 */
public final class Theme {

    public static final Color PAGE_BG = new Color(0xF4F5F7);
    public static final Color CARD_BG = Color.WHITE;
    public static final Color TEXT = new Color(0x111827);
    public static final Color TEXT_MUTED = new Color(0x6B7280);
    public static final Color SIDEBAR_BG = new Color(0x1E2230);
    public static final Color SIDEBAR_TEXT = new Color(0xB8BDCC);
    public static final Color ACCENT = new Color(0xE8590C);

    private Theme() {
    }

    /** Must run before any window is created. */
    public static void install() {
        FlatLightLaf.setup();
        UIManager.put("Component.arc", 10);
        UIManager.put("Button.arc", 10);
        UIManager.put("ScrollBar.thumbArc", 999);
        UIManager.put("ScrollBar.thumbInsets", new Insets(2, 2, 2, 2));
        UIManager.put("ScrollBar.width", 10);
        UIManager.put("Table.cellMargins", new Insets(0, 12, 0, 12));
        UIManager.put("TableHeader.height", 34);
        UIManager.put("TableHeader.cellMargins", new Insets(0, 12, 0, 12));
        Color selected = new Color(0xFFF1E8);
        UIManager.put("Table.selectionBackground", selected);
        UIManager.put("Table.selectionInactiveBackground", selected);
        UIManager.put("Table.selectionForeground", TEXT);
        UIManager.put("Table.selectionInactiveForeground", TEXT);
    }

    /** A white panel with rounded corners and padding, like a card on a web dashboard. */
    public static JPanel card() {
        JPanel card = new JPanel();
        styleCard(card);
        return card;
    }

    /** Same card look for a panel subclass we create ourselves. */
    public static void styleCard(JPanel panel) {
        panel.putClientProperty(FlatClientProperties.STYLE, "arc:16; background:#FFFFFF");
        panel.setBorder(BorderFactory.createEmptyBorder(18, 20, 18, 20));
    }

    public static JLabel pageTitle(String text) {
        JLabel label = new JLabel(text);
        label.setForeground(TEXT);
        label.putClientProperty(FlatClientProperties.STYLE, "font:bold +10");
        return label;
    }

    public static JLabel heading(String text) {
        JLabel label = new JLabel(text);
        label.setForeground(TEXT);
        label.putClientProperty(FlatClientProperties.STYLE, "font:bold +2");
        return label;
    }

    public static JLabel muted(String text) {
        JLabel label = new JLabel(text);
        label.setForeground(TEXT_MUTED);
        return label;
    }

    /** Orange filled button for the main action. */
    public static JButton primaryButton(String text) {
        JButton button = new JButton(text);
        button.putClientProperty(FlatClientProperties.STYLE,
                "background:#E8590C; foreground:#FFFFFF; hoverBackground:#D9480F; pressedBackground:#C2410C;"
                + "borderWidth:0; focusWidth:0; innerFocusWidth:0; font:bold;"
                // Same colors when it's a dialog's default (Enter) button, which FlatLaf styles separately.
                + "default.background:#E8590C; default.foreground:#FFFFFF; default.hoverBackground:#D9480F;"
                + "default.pressedBackground:#C2410C; default.borderWidth:0; default.focusedBorderColor:#E8590C");
        button.setMargin(new Insets(6, 18, 6, 18));
        button.setFocusPainted(false);
        return button;
    }

    /** White outlined button for less important actions. */
    public static JButton secondaryButton(String text) {
        JButton button = new JButton(text);
        button.putClientProperty(FlatClientProperties.STYLE,
                "background:#FFFFFF; foreground:#1F2937; hoverBackground:#F3F4F6; borderColor:#D1D5DB;"
                + "focusWidth:0; innerFocusWidth:0; font:bold");
        button.setMargin(new Insets(6, 16, 6, 16));
        button.setFocusPainted(false);
        return button;
    }
}
