package kitchenrush.model;

import java.util.Map;

/**
 * A menu item: which station it needs, which ingredients (and how many),
 * and how long it takes to cook.
 */
public enum Dish {
    BURGER("Burger", StationType.GRILL, 3000,
            Map.of(Ingredient.BUN, 1, Ingredient.PATTY, 1, Ingredient.CHEESE, 1)),
    FRIES("Fries", StationType.FRYER, 2000,
            Map.of(Ingredient.POTATO, 2, Ingredient.OIL, 1)),
    PIZZA("Pizza", StationType.OVEN, 4000,
            Map.of(Ingredient.DOUGH, 1, Ingredient.CHEESE, 1, Ingredient.SAUCE, 1));

    private final String displayName;
    private final StationType station;
    private final int cookTimeMillis;
    private final Map<Ingredient, Integer> recipe;

    Dish(String displayName, StationType station, int cookTimeMillis, Map<Ingredient, Integer> recipe) {
        this.displayName = displayName;
        this.station = station;
        this.cookTimeMillis = cookTimeMillis;
        this.recipe = recipe; // Map.of(...) is already unmodifiable
    }

    public String getDisplayName() {
        return displayName;
    }

    public StationType getStation() {
        return station;
    }

    public int getCookTimeMillis() {
        return cookTimeMillis;
    }

    /** Ingredient -> quantity needed for one portion. */
    public Map<Ingredient, Integer> getRecipe() {
        return recipe;
    }
}
