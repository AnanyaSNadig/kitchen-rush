package kitchenrush.ui;

import java.awt.Color;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;

import javax.swing.BorderFactory;
import javax.swing.JLabel;

import com.formdev.flatlaf.FlatClientProperties;

/** A small label with a colored rounded background, like a status badge on a website. */
public class Pill extends JLabel {

    /** The color pairs we use: light background with darker text of the same color. */
    public enum Tone {
        GRAY(0xEEF0F3, 0x4B5563),
        AMBER(0xFFF4E0, 0xB35C00),
        BLUE(0xE7F0FF, 0x1D4ED8),
        GREEN(0xE6F6EC, 0x1A7F45),
        RED(0xFDECEC, 0xC62828);

        private final Color background;
        private final Color foreground;

        Tone(int background, int foreground) {
            this.background = new Color(background);
            this.foreground = new Color(foreground);
        }
    }

    private Color fill = Tone.GRAY.background;

    public Pill() {
        setBorder(BorderFactory.createEmptyBorder(3, 10, 3, 10));
        putClientProperty(FlatClientProperties.STYLE, "font:bold -1");
    }

    public void show(String text, Tone tone) {
        setText(text);
        fill = tone.background;
        setForeground(tone.foreground);
        repaint();
    }

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setColor(fill);
        g2.fillRoundRect(0, 0, getWidth(), getHeight(), getHeight(), getHeight());
        g2.dispose();
        super.paintComponent(g); // then the text on top
    }
}
