package kitchenrush.model;

/** Everything the pantry can hold. */
public enum Ingredient {
    BUN("Bun"),
    PATTY("Patty"),
    CHEESE("Cheese"),
    POTATO("Potato"),
    OIL("Oil"),
    DOUGH("Dough"),
    SAUCE("Sauce");

    private final String displayName;

    Ingredient(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }
}
