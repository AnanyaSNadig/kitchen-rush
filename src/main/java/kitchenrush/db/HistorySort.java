package kitchenrush.db;

/**
 * The ways the history can be sorted.
 *
 * ORDER BY can't use a ? placeholder (placeholders only work for values, not column
 * names), so this is the one place where text is added to the SQL directly. That's
 * only safe because the text comes from this fixed list in our own code. The user
 * picks an enum constant from a dropdown and never types any SQL.
 */
public enum HistorySort {
    NEWEST("Newest first", "finished_at DESC, id DESC"),
    OLDEST("Oldest first", "finished_at ASC, id ASC"),
    DISH("Dish", "dish ASC, finished_at DESC"),
    COOK("Cook", "cook ASC, finished_at DESC");

    private final String label;
    private final String orderBy;

    HistorySort(String label, String orderBy) {
        this.label = label;
        this.orderBy = orderBy;
    }

    String orderBy() {
        return orderBy;
    }

    @Override
    public String toString() {
        return label; // what the dropdown shows
    }
}
