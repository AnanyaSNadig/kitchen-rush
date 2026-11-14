package kitchenrush.kitchen;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import kitchenrush.model.Dish;
import kitchenrush.model.Ingredient;

/**
 * The shared ingredient stock.
 *
 * reserveIngredients() is all-or-nothing: it checks every ingredient first and only
 * then takes them. Because the method is synchronized, no other cook can change the
 * stock between the check and the take, so two cooks can never both get the last patty.
 */
public class Pantry {

    private final EnumMap<Ingredient, Integer> stock = new EnumMap<>(Ingredient.class);

    public Pantry(Map<Ingredient, Integer> startingStock) {
        for (Ingredient ingredient : Ingredient.values()) {
            stock.put(ingredient, startingStock.getOrDefault(ingredient, 0));
        }
    }

    /**
     * Tries to take everything the dish needs.
     *
     * @return an empty list if it worked (the stock has been taken),
     *         otherwise the list of missing ingredients (nothing was taken).
     */
    public synchronized List<Ingredient> reserveIngredients(Dish dish) {
        // Step 1: check everything, take nothing yet.
        List<Ingredient> missing = new ArrayList<>();
        for (Map.Entry<Ingredient, Integer> need : dish.getRecipe().entrySet()) {
            if (stock.get(need.getKey()) < need.getValue()) {
                missing.add(need.getKey());
            }
        }
        if (!missing.isEmpty()) {
            return missing;
        }

        // Step 2: everything is there, so take it all.
        for (Map.Entry<Ingredient, Integer> need : dish.getRecipe().entrySet()) {
            stock.merge(need.getKey(), -need.getValue(), Integer::sum);
        }
        return List.of();
    }

    public synchronized void restock(Ingredient ingredient, int amount) {
        if (amount < 0) {
            throw new IllegalArgumentException("Restock amount cannot be negative");
        }
        stock.merge(ingredient, amount, Integer::sum);
    }

    /** Sets every ingredient back to the given amounts (missing ones become 0). */
    public synchronized void resetTo(Map<Ingredient, Integer> amounts) {
        for (Ingredient ingredient : Ingredient.values()) {
            stock.put(ingredient, amounts.getOrDefault(ingredient, 0));
        }
    }

    public synchronized int getQuantity(Ingredient ingredient) {
        return stock.get(ingredient);
    }

    /** A copy of the current stock, safe to read from another thread (e.g. the GUI). */
    public synchronized Map<Ingredient, Integer> snapshot() {
        return new EnumMap<>(stock);
    }
}
