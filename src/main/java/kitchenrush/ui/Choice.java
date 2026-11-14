package kitchenrush.ui;

/**
 * One option in a dropdown: the text the user sees, and the value behind it.
 * A null value means "no filter" (for example "All dishes").
 */
public record Choice<T>(String label, T value) {
    @Override
    public String toString() {
        return label; // JComboBox shows toString()
    }
}
