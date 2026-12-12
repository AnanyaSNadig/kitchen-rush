package kitchenrush.ui;

import java.awt.Color;
import java.awt.Insets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.prefs.Preferences;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.UIManager;
import javax.swing.plaf.ColorUIResource;

import com.formdev.flatlaf.FlatClientProperties;
import com.formdev.flatlaf.FlatDarkLaf;
import com.formdev.flatlaf.FlatLaf;
import com.formdev.flatlaf.FlatLightLaf;

/**
 * Colors and small helpers so every screen looks the same, in a dark and a light theme.
 *
 * How theming works: every color has a name, like "KitchenRush.card". Each theme puts
 * its own color under each name into UIManager, and components only ever refer to the
 * name (in FlatLaf style strings as "$KitchenRush.card"). When the theme changes, we
 * swap the colors behind the names and tell FlatLaf to restyle every window, so nothing
 * has to be rebuilt. That's why no component should call setForeground/setBackground
 * with a fixed Color: that color would stay the same after a theme switch.
 */
public final class Theme {

    public enum Mode { DARK, LIGHT }

    private static final Preferences PREFS = Preferences.userNodeForPackage(Theme.class);
    private static final String PREF_KEY = "theme";

    private static Mode current = Mode.DARK;

    private Theme() {
    }

    /** Must run before any window is created. Uses the last theme picked (dark the first time). */
    public static void install() {
        Mode saved = Mode.DARK;
        try {
            saved = Mode.valueOf(PREFS.get(PREF_KEY, Mode.DARK.name()));
        } catch (IllegalArgumentException e) {
            // Unknown value in the saved settings: keep the default.
        }
        // macOS draws the window title bar itself; ask for the matching light/dark version.
        System.setProperty("apple.awt.application.appearance",
                saved == Mode.DARK ? "NSAppearanceNameDarkAqua" : "NSAppearanceNameAqua");
        setLookAndFeel(saved);
    }

    public static Mode current() {
        return current;
    }

    /** Switches theme while the app is running and remembers the choice for next time. */
    public static void switchTo(Mode mode) {
        setLookAndFeel(mode);
        FlatLaf.updateUI(); // restyle every open window with the new colors
        PREFS.put(PREF_KEY, mode.name());
    }

    private static void setLookAndFeel(Mode mode) {
        current = mode;
        if (mode == Mode.DARK) {
            FlatDarkLaf.setup();
        } else {
            FlatLightLaf.setup();
        }
        // Shapes and sizes: the same in both themes.
        UIManager.put("Component.arc", 10);
        UIManager.put("Button.arc", 10);
        UIManager.put("ScrollBar.thumbArc", 999);
        UIManager.put("ScrollBar.thumbInsets", new Insets(2, 2, 2, 2));
        UIManager.put("ScrollBar.width", 10);
        UIManager.put("Table.cellMargins", new Insets(0, 12, 0, 12));
        UIManager.put("TableHeader.height", 34);
        UIManager.put("TableHeader.cellMargins", new Insets(0, 12, 0, 12));

        // Colors: different per theme.
        for (Map.Entry<String, String> color : colors(mode).entrySet()) {
            UIManager.put(color.getKey(), new ColorUIResource(Color.decode(color.getValue())));
        }
    }

    private static Map<String, String> colors(Mode mode) {
        boolean dark = mode == Mode.DARK;
        Map<String, String> c = new LinkedHashMap<>();

        // Our own names
        c.put("KitchenRush.page", dark ? "#16181F" : "#F4F5F7");
        c.put("KitchenRush.card", dark ? "#1F232D" : "#FFFFFF");
        c.put("KitchenRush.text", dark ? "#E5E7EB" : "#111827");
        c.put("KitchenRush.muted", dark ? "#9CA3AF" : "#6B7280");
        c.put("KitchenRush.border", dark ? "#2E3440" : "#E5E7EB");
        c.put("KitchenRush.track", dark ? "#2E3440" : "#EEF0F3");   // empty part of progress bars
        c.put("KitchenRush.input", dark ? "#262B36" : "#FFFFFF");
        c.put("KitchenRush.inputBorder", dark ? "#3A4150" : "#D1D5DB");
        c.put("KitchenRush.hover", dark ? "#2E3440" : "#F3F4F6");
        c.put("KitchenRush.accent", "#E8590C");                        // orange works on both
        c.put("KitchenRush.success", dark ? "#4ADE80" : "#1A7F45");
        c.put("KitchenRush.warning", dark ? "#FBBF24" : "#E8A10C");
        c.put("KitchenRush.danger", dark ? "#F87171" : "#C62828");

        // The sidebar is dark in both themes, just a bit deeper in dark mode.
        c.put("KitchenRush.sidebar", dark ? "#0F1117" : "#1E2230");
        c.put("KitchenRush.sidebarTitle", "#FFFFFF");
        c.put("KitchenRush.sidebarText", dark ? "#9AA0AE" : "#B8BDCC");
        c.put("KitchenRush.sidebarHover", dark ? "#1C2030" : "#2A3042");
        c.put("KitchenRush.sidebarButton", dark ? "#1C2030" : "#2A3042");
        c.put("KitchenRush.sidebarButtonHover", dark ? "#262B3B" : "#353C52");

        // Status pills: soft background + strong text of the same color
        c.put("KitchenRush.pill.gray.background", dark ? "#2E3440" : "#EEF0F3");
        c.put("KitchenRush.pill.gray.foreground", dark ? "#C9CED8" : "#4B5563");
        c.put("KitchenRush.pill.amber.background", dark ? "#3D2E12" : "#FFF4E0");
        c.put("KitchenRush.pill.amber.foreground", dark ? "#FBBF24" : "#B35C00");
        c.put("KitchenRush.pill.blue.background", dark ? "#1E2B47" : "#E7F0FF");
        c.put("KitchenRush.pill.blue.foreground", dark ? "#93B4FF" : "#1D4ED8");
        c.put("KitchenRush.pill.green.background", dark ? "#16332A" : "#E6F6EC");
        c.put("KitchenRush.pill.green.foreground", dark ? "#4ADE80" : "#1A7F45");
        c.put("KitchenRush.pill.red.background", dark ? "#3F1D1D" : "#FDECEC");
        c.put("KitchenRush.pill.red.foreground", dark ? "#F87171" : "#C62828");

        // Standard Swing/FlatLaf names, so plain components follow the theme too
        c.put("Panel.background", c.get("KitchenRush.page"));
        c.put("Label.foreground", c.get("KitchenRush.text"));
        c.put("Table.background", c.get("KitchenRush.card"));
        c.put("Table.foreground", c.get("KitchenRush.text"));
        c.put("Table.gridColor", c.get("KitchenRush.border"));
        c.put("Table.selectionBackground", dark ? "#3A2A20" : "#FFF1E8");
        c.put("Table.selectionInactiveBackground", dark ? "#3A2A20" : "#FFF1E8");
        c.put("Table.selectionForeground", c.get("KitchenRush.text"));
        c.put("Table.selectionInactiveForeground", c.get("KitchenRush.text"));
        c.put("TableHeader.background", c.get("KitchenRush.card"));
        c.put("TableHeader.foreground", c.get("KitchenRush.muted"));
        c.put("TableHeader.separatorColor", c.get("KitchenRush.border"));
        c.put("TableHeader.bottomSeparatorColor", c.get("KitchenRush.border"));
        c.put("Viewport.background", c.get("KitchenRush.card"));
        c.put("Component.borderColor", c.get("KitchenRush.inputBorder"));
        for (String input : new String[] {"TextField", "PasswordField", "FormattedTextField", "Spinner", "ComboBox"}) {
            c.put(input + ".background", c.get("KitchenRush.input"));
        }
        c.put("ComboBox.buttonBackground", c.get("KitchenRush.input"));
        c.put("ComboBox.popupBackground", c.get("KitchenRush.input"));
        c.put("PopupMenu.background", c.get("KitchenRush.card"));       // the "waiters online" popup
        c.put("PopupMenu.borderColor", c.get("KitchenRush.inputBorder"));
        return c;
    }

    /** A rounded panel with padding, like a card on a web dashboard. */
    public static JPanel card() {
        JPanel card = new JPanel();
        styleCard(card);
        return card;
    }

    /** Same card look for a panel subclass we create ourselves. */
    public static void styleCard(JPanel panel) {
        panel.putClientProperty(FlatClientProperties.STYLE, "arc:16; background:$KitchenRush.card");
        panel.setBorder(BorderFactory.createEmptyBorder(18, 20, 18, 20));
    }

    public static JLabel pageTitle(String text) {
        JLabel label = new JLabel(text); // color comes from Label.foreground
        label.putClientProperty(FlatClientProperties.STYLE, "font:bold +10");
        return label;
    }

    public static JLabel heading(String text) {
        JLabel label = new JLabel(text);
        label.putClientProperty(FlatClientProperties.STYLE, "font:bold +2");
        return label;
    }

    public static JLabel muted(String text) {
        JLabel label = new JLabel(text);
        textColor(label, "muted");
        return label;
    }

    /**
     * Gives a component one of our named text colors ("muted", "success", "danger", ...).
     * Replaces the component's style, so only use it on plain labels.
     */
    public static void textColor(JComponent component, String colorName) {
        component.putClientProperty(FlatClientProperties.STYLE, "foreground:$KitchenRush." + colorName);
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

    /** Outlined button for less important actions. */
    public static JButton secondaryButton(String text) {
        JButton button = new JButton(text);
        button.putClientProperty(FlatClientProperties.STYLE,
                "background:$KitchenRush.input; foreground:$KitchenRush.text; hoverBackground:$KitchenRush.hover;"
                + "borderColor:$KitchenRush.inputBorder; focusWidth:0; innerFocusWidth:0; font:bold");
        button.setMargin(new Insets(6, 16, 6, 16));
        button.setFocusPainted(false);
        return button;
    }

    /** Small button for the dark sidebar (manager login, theme switch). */
    public static JButton sidebarButton(String text) {
        JButton button = new JButton(text);
        button.setFocusable(false);
        button.setMargin(new Insets(4, 12, 4, 12));
        button.putClientProperty(FlatClientProperties.STYLE,
                "background:$KitchenRush.sidebarButton; foreground:$KitchenRush.sidebarTitle;"
                + "hoverBackground:$KitchenRush.sidebarButtonHover; pressedBackground:$KitchenRush.sidebarButtonHover;"
                + "borderWidth:0; focusWidth:0; innerFocusWidth:0; arc:8; font:-1");
        return button;
    }
}
