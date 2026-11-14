package kitchenrush.ui;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.GridLayout;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.Timer;

import com.formdev.flatlaf.FlatClientProperties;

import kitchenrush.kitchen.CookWorker;
import kitchenrush.kitchen.Kitchen;
import kitchenrush.kitchen.Station;
import kitchenrush.model.Order;
import kitchenrush.model.OrderStatus;
import kitchenrush.model.StationType;

/**
 * The Stations page: one card per station with a progress bar, and one card per cook.
 *
 * Instead of reacting to events, this page asks the kitchen for its state 10 times a
 * second with a javax.swing.Timer. That timer runs its code on the Swing thread, so it
 * is safe to change labels and progress bars from it.
 */
public class StationsPanel extends JPanel {

    private static final int REFRESH_MS = 100;

    private final Kitchen kitchen;
    private final List<StationCard> stationCards = new ArrayList<>();
    private final List<CookCard> cookCards = new ArrayList<>();
    private final Timer timer = new Timer(REFRESH_MS, e -> refresh());

    public StationsPanel(Kitchen kitchen) {
        super(new BorderLayout(0, 20));
        this.kitchen = kitchen;
        setBackground(Theme.PAGE_BG);
        setBorder(BorderFactory.createEmptyBorder(28, 32, 28, 32));

        JPanel header = column();
        header.add(Theme.pageTitle("Stations"));
        header.add(Box.createVerticalStrut(4));
        header.add(Theme.muted("Each station cooks one dish at a time. A cook whose station is busy waits for it."));
        add(header, BorderLayout.NORTH);

        JPanel stationRow = new JPanel(new GridLayout(1, 0, 16, 0));
        stationRow.setOpaque(false);
        for (Station station : kitchen.getStations().values()) {
            StationCard card = new StationCard(station);
            stationCards.add(card);
            stationRow.add(card);
        }

        JPanel cookRow = new JPanel(new GridLayout(1, 0, 16, 0));
        cookRow.setOpaque(false);
        for (CookWorker cook : kitchen.getCooks()) {
            CookCard card = new CookCard(cook);
            cookCards.add(card);
            cookRow.add(card);
        }

        JLabel cooksHeading = Theme.heading("Cooks");
        alignLeft(stationRow, cooksHeading, cookRow); // BoxLayout needs every child aligned the same way

        JPanel body = column();
        body.add(stationRow);
        body.add(Box.createVerticalStrut(28));
        body.add(cooksHeading);
        body.add(Box.createVerticalStrut(10));
        body.add(cookRow);

        JPanel bodyWrap = new JPanel(new BorderLayout()); // keeps the cards at their natural height
        bodyWrap.setOpaque(false);
        bodyWrap.add(body, BorderLayout.NORTH);
        add(bodyWrap, BorderLayout.CENTER);

        // CardLayout shows and hides pages, which fires these events.
        // No point refreshing 10 times a second when nobody can see the page.
        addComponentListener(new ComponentAdapter() {
            @Override
            public void componentShown(ComponentEvent e) {
                refresh();
                timer.start();
            }

            @Override
            public void componentHidden(ComponentEvent e) {
                timer.stop();
            }
        });
        refresh();
    }

    /**
     * Called when the window is disposed. A running Swing Timer keeps the event thread
     * busy, which would keep the program alive after the window is gone, so stop it here.
     */
    @Override
    public void removeNotify() {
        timer.stop();
        super.removeNotify();
    }

    private void refresh() {
        for (StationCard card : stationCards) {
            card.refresh();
        }
        for (CookCard card : cookCards) {
            card.refresh();
        }
    }

    /** How many cooks are standing in line for this station right now. */
    private int cooksWaitingFor(StationType type) {
        int count = 0;
        for (CookWorker cook : kitchen.getCooks()) {
            CookWorker.Status status = cook.getStatus(); // read once, then use the copy
            if (status.state() == CookWorker.State.WAITING_FOR_STATION
                    && status.order().getDish().getStation() == type) {
                count++;
            }
        }
        return count;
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

    /** One station: name, status pill, the dish on it, and how far along it is. */
    private class StationCard extends JPanel {
        private final Station station;
        private final Pill pill = new Pill();
        private final JLabel current = new JLabel();
        private final JProgressBar progress = new JProgressBar(0, 100);
        private final JLabel timeLeft = Theme.muted(" ");
        private final JLabel queue = Theme.muted(" ");

        StationCard(Station station) {
            this.station = station;
            Theme.styleCard(this);
            setLayout(new BorderLayout(0, 14));

            JLabel name = new JLabel(station.getType().getDisplayName());
            name.setForeground(Theme.TEXT);
            name.putClientProperty(FlatClientProperties.STYLE, "font:bold +4");
            JPanel top = new JPanel(new BorderLayout());
            top.setOpaque(false);
            top.add(name, BorderLayout.WEST);
            top.add(pill, BorderLayout.EAST);

            current.setForeground(Theme.TEXT);
            progress.setForeground(Theme.ACCENT);
            progress.setBackground(new Color(0xEEF0F3));
            progress.putClientProperty(FlatClientProperties.STYLE, "arc:999; horizontalSize:100,8");
            progress.setMaximumSize(new Dimension(Integer.MAX_VALUE, 8));

            JPanel bottom = new JPanel(new BorderLayout());
            bottom.setOpaque(false);
            bottom.add(timeLeft, BorderLayout.WEST);
            bottom.add(queue, BorderLayout.EAST);

            JPanel middle = column();
            alignLeft(current, progress, bottom);
            middle.add(current);
            middle.add(Box.createVerticalStrut(10));
            middle.add(progress);
            middle.add(Box.createVerticalStrut(8));
            middle.add(bottom);

            add(top, BorderLayout.NORTH);
            add(middle, BorderLayout.CENTER);
        }

        void refresh() {
            Order order = station.getCurrentOrder();
            if (order == null) {
                pill.show("Free", Pill.Tone.GRAY);
                current.setText("Nothing on the " + station.getType().getDisplayName().toLowerCase());
                progress.setValue(0);
                timeLeft.setText(" ");
            } else if (order.getStatus() == OrderStatus.COOKING) {
                long total = order.getDish().getCookTimeMillis();
                long elapsed = Duration.between(order.getStartedAt(), LocalDateTime.now()).toMillis();
                elapsed = Math.min(elapsed, total);
                pill.show("Cooking", Pill.Tone.BLUE);
                current.setText(order + "  ·  " + order.getCookName());
                progress.setValue((int) (elapsed * 100 / total));
                timeLeft.setText(String.format("%.1f s left", (total - elapsed) / 1000.0));
            } else {
                // The cook holds the station but is still checking the pantry (a split second).
                pill.show("Checking pantry", Pill.Tone.AMBER);
                current.setText(order + "  ·  " + order.getCookName());
                progress.setValue(0);
                timeLeft.setText(" ");
            }

            int waiting = cooksWaitingFor(station.getType());
            queue.setText(waiting == 0 ? "No one waiting"
                    : waiting + (waiting == 1 ? " cook" : " cooks") + " waiting");
        }
    }

    /** One cook: what they are doing right now. */
    private static class CookCard extends JPanel {
        private final CookWorker cook;
        private final Pill pill = new Pill();
        private final JLabel detail = Theme.muted(" ");

        CookCard(CookWorker cook) {
            this.cook = cook;
            Theme.styleCard(this);
            setLayout(new BorderLayout(0, 8));

            JLabel name = new JLabel(cook.getName());
            name.setForeground(Theme.TEXT);
            name.putClientProperty(FlatClientProperties.STYLE, "font:bold +2");
            JPanel top = new JPanel(new BorderLayout());
            top.setOpaque(false);
            top.add(name, BorderLayout.WEST);
            top.add(pill, BorderLayout.EAST);

            add(top, BorderLayout.NORTH);
            add(detail, BorderLayout.CENTER);
        }

        void refresh() {
            CookWorker.Status status = cook.getStatus(); // one read: state and order always match
            Order order = status.order();
            switch (status.state()) {
                case IDLE -> {
                    pill.show("Free", Pill.Tone.GRAY);
                    detail.setText("Waiting for the next order");
                }
                case WAITING_FOR_STATION -> {
                    pill.show("Waiting", Pill.Tone.AMBER);
                    detail.setText("Has " + order + ", needs the "
                            + order.getDish().getStation().getDisplayName().toLowerCase());
                }
                case COOKING -> {
                    pill.show("Cooking", Pill.Tone.BLUE);
                    detail.setText(order + " on the "
                            + order.getDish().getStation().getDisplayName().toLowerCase());
                }
            }
        }
    }
}
