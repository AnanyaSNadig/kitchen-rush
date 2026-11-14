package kitchenrush.ui;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.ItemEvent;
import java.awt.event.ItemListener;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutionException;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.SwingConstants;
import javax.swing.SwingWorker;
import javax.swing.Timer;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.table.DefaultTableCellRenderer;

import com.formdev.flatlaf.FlatClientProperties;

import kitchenrush.db.HistoryRow;
import kitchenrush.db.HistorySort;
import kitchenrush.db.OrderHistoryDao;
import kitchenrush.model.Dish;
import kitchenrush.model.Ingredient;
import kitchenrush.model.OrderStatus;

/**
 * The History page: every saved order from the database, with filters, plus how much
 * of each ingredient has been used in total.
 *
 * Database reads run in a SwingWorker. doInBackground() runs on a worker thread so a
 * slow query can't freeze the window, and done() runs back on the Swing thread, where
 * it's safe to update the table.
 */
public class HistoryPanel extends JPanel {

    private static final int LIMIT = 200; // newest 200 is plenty for one screen

    private final OrderHistoryDao history;
    private final ManagerGate gate;
    private final HistoryTableModel tableModel = new HistoryTableModel();

    private final JComboBox<Choice<Dish>> dishFilter = new JComboBox<>();
    private final JComboBox<Choice<OrderStatus>> resultFilter = new JComboBox<>();
    private final JComboBox<HistorySort> sortBox = new JComboBox<>(HistorySort.values());
    private final JTextField cookSearch = new JTextField(12);
    private final JLabel statusLabel = Theme.muted(" ");
    private final Map<Ingredient, JLabel> usageLabels = new EnumMap<>(Ingredient.class);

    // Waits until the user stops typing for 300 ms before searching.
    private final Timer searchDelay = new Timer(300, e -> reload());
    private int latestRequest = 0;

    public HistoryPanel(OrderHistoryDao history, ManagerGate gate) {
        super(new BorderLayout(0, 20));
        this.history = history;
        this.gate = gate;
        setBackground(Theme.PAGE_BG);
        setBorder(BorderFactory.createEmptyBorder(28, 32, 28, 32));

        JPanel header = column();
        header.add(Theme.pageTitle("History"));
        header.add(Box.createVerticalStrut(4));
        header.add(Theme.muted("Every finished or rejected order, saved in SQLite. It's still here after you close the app."));
        add(header, BorderLayout.NORTH);

        JPanel body = new JPanel(new BorderLayout(16, 0));
        body.setOpaque(false);
        body.add(buildTableCard(), BorderLayout.CENTER);
        body.add(buildUsageCard(), BorderLayout.EAST);
        add(body, BorderLayout.CENTER);

        // Load fresh data every time the page is opened.
        addComponentListener(new ComponentAdapter() {
            @Override
            public void componentShown(ComponentEvent e) {
                reload();
            }
        });
    }

    private JComponent buildTableCard() {
        dishFilter.addItem(new Choice<>("All dishes", null));
        for (Dish dish : Dish.values()) {
            dishFilter.addItem(new Choice<>(dish.getDisplayName(), dish));
        }
        resultFilter.addItem(new Choice<>("Any result", null));
        resultFilter.addItem(new Choice<>("Done", OrderStatus.DONE));
        resultFilter.addItem(new Choice<>("Rejected", OrderStatus.REJECTED));

        cookSearch.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, "Search cook");
        cookSearch.putClientProperty(FlatClientProperties.TEXT_FIELD_SHOW_CLEAR_BUTTON, true);

        // ItemListener: reload when a dropdown changes. Each change fires twice
        // (old item DESELECTED, new item SELECTED), so only react to SELECTED.
        ItemListener reloadOnChange = e -> {
            if (e.getStateChange() == ItemEvent.SELECTED) {
                reload();
            }
        };
        dishFilter.addItemListener(reloadOnChange);
        resultFilter.addItemListener(reloadOnChange);
        sortBox.addItemListener(reloadOnChange);

        // DocumentListener: fires on every keystroke in the search box.
        searchDelay.setRepeats(false);
        cookSearch.getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent e) {
                searchDelay.restart();
            }

            @Override
            public void removeUpdate(DocumentEvent e) {
                searchDelay.restart();
            }

            @Override
            public void changedUpdate(DocumentEvent e) {
                searchDelay.restart();
            }
        });

        JPanel filters = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        filters.setOpaque(false);
        filters.add(dishFilter);
        filters.add(Box.createHorizontalStrut(8));
        filters.add(resultFilter);
        filters.add(Box.createHorizontalStrut(8));
        filters.add(cookSearch);
        filters.add(Box.createHorizontalStrut(16));
        filters.add(Theme.muted("Sort"));
        filters.add(Box.createHorizontalStrut(6));
        filters.add(sortBox);

        JButton clearButton = Theme.secondaryButton("Clear history");
        clearButton.addActionListener(e -> clearHistory());
        JPanel titleRight = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 0));
        titleRight.setOpaque(false);
        titleRight.add(statusLabel);
        titleRight.add(Box.createHorizontalStrut(12));
        titleRight.add(clearButton);

        JPanel titleRow = new JPanel(new BorderLayout());
        titleRow.setOpaque(false);
        titleRow.add(Theme.heading("Saved orders"), BorderLayout.WEST);
        titleRow.add(titleRight, BorderLayout.EAST);

        JPanel top = column();
        alignLeft(titleRow, filters);
        top.add(titleRow);
        top.add(Box.createVerticalStrut(12));
        top.add(filters);

        JTable table = new JTable(tableModel);
        table.setRowHeight(38);
        table.setShowVerticalLines(false);
        table.setShowHorizontalLines(true);
        table.setIntercellSpacing(new Dimension(0, 1));
        table.setFillsViewportHeight(true);
        table.getTableHeader().setReorderingAllowed(false);
        if (table.getTableHeader().getDefaultRenderer() instanceof DefaultTableCellRenderer headerRenderer) {
            headerRenderer.setHorizontalAlignment(SwingConstants.LEFT);
        }
        table.setDefaultRenderer(OrderStatus.class, new StatusCellRenderer());
        int[] widths = {55, 70, 70, 105, 150, 150};
        for (int i = 0; i < widths.length; i++) {
            table.getColumnModel().getColumn(i).setPreferredWidth(widths[i]);
        }

        JScrollPane scroll = new JScrollPane(table);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        scroll.getViewport().setBackground(Theme.CARD_BG);

        JPanel card = Theme.card();
        card.setLayout(new BorderLayout(0, 14));
        card.add(top, BorderLayout.NORTH);
        card.add(scroll, BorderLayout.CENTER);
        return card;
    }

    private JComponent buildUsageCard() {
        JPanel rows = new JPanel(new GridLayout(0, 2, 0, 10));
        rows.setOpaque(false);
        for (Ingredient ingredient : Ingredient.values()) {
            JLabel name = new JLabel(ingredient.getDisplayName());
            name.setForeground(Theme.TEXT);
            JLabel count = new JLabel("0", SwingConstants.RIGHT);
            count.setForeground(Theme.TEXT);
            count.putClientProperty(FlatClientProperties.STYLE, "font:bold");
            usageLabels.put(ingredient, count);
            rows.add(name);
            rows.add(count);
        }

        JPanel content = column();
        JLabel heading = Theme.heading("Ingredients used");
        JLabel hint = Theme.muted("Across all saved orders");
        alignLeft(heading, hint, rows);
        content.add(heading);
        content.add(Box.createVerticalStrut(4));
        content.add(hint);
        content.add(Box.createVerticalStrut(16));
        content.add(rows);

        JPanel card = Theme.card();
        card.setLayout(new BorderLayout());
        card.setPreferredSize(new Dimension(200, 0));
        card.add(content, BorderLayout.NORTH);
        return card;
    }

    /** Called (on the Swing thread) after an order is saved. */
    public void reloadIfShowing() {
        if (isShowing()) {
            reload();
        }
    }

    /** Called (on the Swing thread) if the background writer could not save an order. */
    public void showSaveError(Exception e) {
        showError("Could not save an order: " + e.getMessage());
    }

    /** Reads the database in the background, then fills the table on the Swing thread. */
    public void reload() {
        int request = ++latestRequest;

        // Read the filters now, on the Swing thread. The worker thread must not touch Swing.
        Dish dish = selectedValue(dishFilter);
        OrderStatus result = selectedValue(resultFilter);
        String cook = cookSearch.getText();
        HistorySort sort = (HistorySort) sortBox.getSelectedItem();

        new SwingWorker<Result, Void>() {
            @Override
            protected Result doInBackground() throws Exception {
                return new Result(history.find(dish, result, cook, sort, LIMIT),
                        history.countAll(), history.usageTotals());
            }

            @Override
            protected void done() {
                if (request != latestRequest) {
                    return; // the user changed a filter again while we were loading; skip old results
                }
                try {
                    displayResult(get());
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException e) {
                    showError("Could not load history: " + e.getCause().getMessage());
                }
            }
        }.execute();
    }

    /** Manager only: deletes every saved order after asking "are you sure?". */
    private void clearHistory() {
        if (!gate.requireManager(this, "clear the order history")) {
            return;
        }
        int answer = JOptionPane.showConfirmDialog(this,
                "Delete every saved order? This can't be undone.",
                "Clear history", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
        if (answer != JOptionPane.YES_OPTION) {
            return;
        }
        new SwingWorker<Integer, Void>() {
            @Override
            protected Integer doInBackground() throws Exception {
                return history.clearAll();
            }

            @Override
            protected void done() {
                try {
                    get();
                    reload();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException e) {
                    showError("Could not clear history: " + e.getCause().getMessage());
                }
            }
        }.execute();
    }

    private void displayResult(Result result) {
        tableModel.setRows(result.rows());
        statusLabel.setForeground(Theme.TEXT_MUTED);
        if (result.total() == 0) {
            statusLabel.setText("No saved orders yet");
        } else {
            statusLabel.setText("Showing " + result.rows().size() + " of " + result.total() + " saved orders");
        }
        for (Map.Entry<Ingredient, JLabel> entry : usageLabels.entrySet()) {
            entry.getValue().setText(String.valueOf(result.usage().get(entry.getKey())));
        }
    }

    private void showError(String message) {
        statusLabel.setForeground(new Color(0xC62828));
        statusLabel.setText(message);
    }

    private static <T> T selectedValue(JComboBox<Choice<T>> box) {
        @SuppressWarnings("unchecked")
        Choice<T> choice = (Choice<T>) box.getSelectedItem();
        return choice == null ? null : choice.value();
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

    /** Everything one reload reads from the database. */
    private record Result(List<HistoryRow> rows, int total, Map<Ingredient, Integer> usage) {
    }
}
