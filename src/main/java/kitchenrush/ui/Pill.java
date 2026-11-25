package kitchenrush.ui;

import java.awt.Color;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;

import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.UIManager;

import com.formdev.flatlaf.FlatClientProperties;

/** A small label with a colored rounded background, like a status badge on a website. */
public class Pill extends JLabel {

    /**
     * The color pairs we use: soft background with stronger text of the same color.
     * Each tone only stores a name; the actual colors are looked up from the current
     * theme every time the pill is painted, so pills follow a theme switch.
     */
    public enum Tone {
        GRAY("gray"), AMBER("amber"), BLUE("blue"), GREEN("green"), RED("red");

        private final String key;

        Tone(String name) {
            this.key = "KitchenRush.pill." + name;
        }

        Color background() {
            return UIManager.getColor(key + ".background");
        }

        Color foreground() {
            return UIManager.getColor(key + ".foreground");
        }
    }

    private Tone tone = Tone.GRAY;

    public Pill() {
        setBorder(BorderFactory.createEmptyBorder(3, 10, 3, 10));
        putClientProperty(FlatClientProperties.STYLE, "font:bold -1");
    }

    public void show(String text, Tone tone) {
        setText(text);
        this.tone = tone;
        repaint();
    }

    @Override
    public Color getForeground() {
        // JLabel paints its text in getForeground(), so this makes the text follow the theme.
        // (tone is still null while the JLabel constructor runs.)
        Color color = tone == null ? null : tone.foreground();
        return color != null ? color : super.getForeground();
    }

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setColor(tone.background());
        g2.fillRoundRect(0, 0, getWidth(), getHeight(), getHeight(), getHeight());
        g2.dispose();
        super.paintComponent(g); // then the text on top
    }
}
