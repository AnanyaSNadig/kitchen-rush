package kitchenrush.kitchen;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

import kitchenrush.model.Dish;
import kitchenrush.model.Ingredient;
import kitchenrush.model.Order;
import kitchenrush.model.StationType;

/**
 * Puts the whole kitchen together: one order queue, one pantry, one station of each
 * type, and the cook threads. The GUI only talks to this class, so it never has to
 * know how the threads are wired.
 */
public class Kitchen {

    private static final int COOK_COUNT = 3;

    private final OrderQueue queue = new OrderQueue();
    private final Pantry pantry;
    private final Map<Ingredient, Integer> startingStock;
    private final Map<StationType, Station> stations = new EnumMap<>(StationType.class);
    private final List<CookWorker> cooks = new ArrayList<>();
    private final List<Thread> cookThreads = new ArrayList<>();

    // Listeners are added on the Swing thread but read from cook threads.
    // CopyOnWriteArrayList is safe to loop over while another thread adds to it.
    private final List<KitchenListener> listeners = new CopyOnWriteArrayList<>();

    private boolean started = false;

    public Kitchen(Map<Ingredient, Integer> startingStock) {
        this.startingStock = new EnumMap<>(startingStock); // our own copy
        pantry = new Pantry(startingStock);
        for (StationType type : StationType.values()) {
            stations.put(type, new Station(type));
        }
        // Create the cooks now so the GUI can show them; their threads start in start().
        for (int i = 1; i <= COOK_COUNT; i++) {
            cooks.add(new CookWorker("Cook " + i, queue, pantry, stations, this::fireOrderUpdated));
        }
    }

    /** Starts the cook threads. Calling it twice does nothing. */
    public synchronized void start() {
        if (started) {
            return;
        }
        started = true;
        for (CookWorker cook : cooks) {
            Thread thread = new Thread(cook, cook.getName());
            thread.setDaemon(true); // don't keep the program alive after the window closes
            cookThreads.add(thread);
            thread.start();
        }
    }

    /** Creates an order and puts it in the queue. Safe to call from any thread. */
    public Order placeOrder(Dish dish) {
        return placeOrder(new Order(dish));
    }

    /**
     * Puts an order that was already created into the queue. The waiter server uses
     * this so it can start tracking the order before a cook can possibly pick it up.
     */
    public Order placeOrder(Order order) {
        fireOrderUpdated(order); // announce it as WAITING before a cook can pick it up
        queue.addOrder(order);
        return order;
    }

    /** Stops taking orders and wakes up every cook so the threads can end. */
    public synchronized void shutdown() {
        queue.close();
        for (Thread thread : cookThreads) {
            thread.interrupt();
        }
    }

    /** Puts the pantry back to how it was when the kitchen opened. */
    public void resetPantry() {
        pantry.resetTo(startingStock);
    }

    public void addListener(KitchenListener listener) {
        listeners.add(listener);
    }

    private void fireOrderUpdated(Order order) {
        for (KitchenListener listener : listeners) {
            listener.orderUpdated(order);
        }
    }

    public Pantry getPantry() {
        return pantry;
    }

    public Map<StationType, Station> getStations() {
        return Collections.unmodifiableMap(stations);
    }

    /** The cooks, so the GUI can show what each one is doing. */
    public List<CookWorker> getCooks() {
        return Collections.unmodifiableList(cooks);
    }

    public int getCookCount() {
        return COOK_COUNT;
    }
}
