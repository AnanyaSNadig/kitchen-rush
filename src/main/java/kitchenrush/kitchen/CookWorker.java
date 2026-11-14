package kitchenrush.kitchen;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import kitchenrush.model.Ingredient;
import kitchenrush.model.Order;
import kitchenrush.model.StationType;

/**
 * One cook. Each CookWorker runs on its own thread.
 *
 * For every order:
 *  1. take the next order from the queue (waits if there is none)
 *  2. wait for the station the dish needs
 *  3. try to reserve all ingredients; if any are missing, reject the order
 *  4. cook (sleep for the dish's cook time)
 *  5. release the station and mark the order done
 */
public class CookWorker implements Runnable {

    /** What a cook is doing right now (shown on the Stations page). */
    public enum State { IDLE, WAITING_FOR_STATION, COOKING }

    /**
     * The state and the order together in one immutable object. We swap the whole
     * object at once through one volatile field, so the GUI can never read a new
     * state paired with an old order.
     */
    public record Status(State state, Order order) {
        static final Status IDLE = new Status(State.IDLE, null);
    }

    private final String name;
    private final OrderQueue queue;
    private final Pantry pantry;
    private final Map<StationType, Station> stations;
    private final KitchenListener listener;
    private volatile Status status = Status.IDLE;

    public CookWorker(String name, OrderQueue queue, Pantry pantry,
                      Map<StationType, Station> stations, KitchenListener listener) {
        this.name = name;
        this.queue = queue;
        this.pantry = pantry;
        this.stations = stations;
        this.listener = listener;
    }

    @Override
    public void run() {
        try {
            while (true) {
                status = Status.IDLE;
                Order order = queue.getNextOrder();
                if (order == null) {
                    break; // queue closed and empty: the shift is over
                }
                process(order);
            }
        } catch (InterruptedException e) {
            // Someone asked this cook to stop. Restore the flag and leave the loop.
            Thread.currentThread().interrupt();
        }
    }

    private void process(Order order) throws InterruptedException {
        order.assignCook(name);
        Station station = stations.get(order.getDish().getStation());

        status = new Status(State.WAITING_FOR_STATION, order);
        listener.orderUpdated(order); // the table can now show which cook has it
        station.acquire(order);
        try {
            List<Ingredient> missing = pantry.reserveIngredients(order.getDish());
            if (!missing.isEmpty()) {
                order.reject("Not enough " + names(missing));
                listener.orderUpdated(order);
                return; // the finally block still releases the station
            }

            order.startCooking();
            status = new Status(State.COOKING, order);
            listener.orderUpdated(order);
            Thread.sleep(order.getDish().getCookTimeMillis()); // pretend to cook
        } finally {
            // Runs whether we cooked, rejected, or were interrupted,
            // so a station can never stay locked by mistake.
            station.release();
        }

        order.markDone();
        listener.orderUpdated(order);
    }

    private static String names(List<Ingredient> ingredients) {
        return ingredients.stream()
                .map(Ingredient::getDisplayName)
                .collect(Collectors.joining(", "));
    }

    public String getName() {
        return name;
    }

    public Status getStatus() {
        return status;
    }
}
