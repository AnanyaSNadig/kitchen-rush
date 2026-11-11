package kitchenrush.model;

/** The three kinds of cooking station. The kitchen has exactly one of each. */
public enum StationType {
    GRILL("Grill"),
    FRYER("Fryer"),
    OVEN("Oven");

    private final String displayName;

    StationType(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }
}
