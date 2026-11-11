package kitchenrush.app;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import kitchenrush.kitchen.CookWorker;
import kitchenrush.kitchen.KitchenListener;
import kitchenrush.kitchen.OrderQueue;
import kitchenrush.kitchen.Pantry;
import kitchenrush.kitchen.Station;
import kitchenrush.model.Dish;
import kitchenrush.model.Ingredient;
import kitchenrush.model.Order;
import kitchenrush.model.OrderStatus;
import kitchenrush.model.StationType;

/**
 * Step 1 test: the kitchen with no GUI and no database.
 *
 * Three cooks share one pantry and three stations. The pantry only has 2 patties,
 * so the third burger must be rejected without taking any other ingredients.
 */
public class ConsoleDemo {

    private static final long START = System.currentTimeMillis();

    public static void main(String[] args) throws InterruptedException {
        Pantry pantry = new Pantry(Map.of(
                Ingredient.BUN, 10,
                Ingredient.PATTY, 2,      // deliberately low
                Ingredient.CHEESE, 10,
                Ingredient.POTATO, 10,
                Ingredient.OIL, 10,
                Ingredient.DOUGH, 8,
                Ingredient.SAUCE, 8));

        Map<StationType, Station> stations = new EnumMap<>(StationType.class);
        for (StationType type : StationType.values()) {
            stations.put(type, new Station(type));
        }

        OrderQueue queue = new OrderQueue();
        KitchenListener printer = order -> log(order.getCookName(), describe(order));

        // Start three cooks, each on its own thread.
        List<Thread> cooks = new ArrayList<>();
        for (int i = 1; i <= 3; i++) {
            CookWorker cook = new CookWorker("Cook " + i, queue, pantry, stations, printer);
            Thread thread = new Thread(cook, cook.getName());
            cooks.add(thread);
            thread.start();
        }

        // A burst of orders, like a rush at the counter.
        List<Order> orders = new ArrayList<>();
        for (Dish dish : List.of(Dish.BURGER, Dish.FRIES, Dish.PIZZA, Dish.BURGER,
                                 Dish.PIZZA, Dish.BURGER, Dish.FRIES)) {
            Order order = new Order(dish);
            orders.add(order);
            queue.addOrder(order);
            log("Counter", "placed " + order);
        }

        // No more orders: cooks finish the queue and stop.
        queue.close();
        for (Thread cook : cooks) {
            cook.join();
        }

        System.out.println();
        System.out.println("=== Summary ===");
        for (OrderStatus status : OrderStatus.values()) {
            long count = orders.stream().filter(o -> o.getStatus() == status).count();
            System.out.printf("%-9s %d%n", status, count);
        }
        System.out.println("Pantry left: " + pantry.snapshot());
    }

    private static String describe(Order order) {
        return switch (order.getStatus()) {
            case COOKING -> "started " + order + " on the " + order.getDish().getStation().getDisplayName();
            case DONE -> "finished " + order;
            case REJECTED -> "REJECTED " + order + " (" + order.getRejectReason() + ")";
            case WAITING -> "waiting " + order;
        };
    }

    private static void log(String who, String what) {
        double seconds = (System.currentTimeMillis() - START) / 1000.0;
        System.out.printf("[%5.1fs] %-8s %s%n", seconds, who, what);
    }
}
