package kitchenrush.kitchen;

import kitchenrush.model.Order;
import kitchenrush.model.StationType;

/**
 * One cooking station (Grill, Fryer or Oven). Only one order can use it at a time.
 *
 * acquire() makes a cook wait() while the station is busy.
 * release() frees it and wakes up any cook waiting for it with notifyAll().
 */
public class Station {

    private final StationType type;
    private Order currentOrder; // null means the station is free

    public Station(StationType type) {
        this.type = type;
    }

    public synchronized void acquire(Order order) throws InterruptedException {
        while (currentOrder != null) {
            wait();
        }
        currentOrder = order;
    }

    public synchronized void release() {
        currentOrder = null;
        notifyAll();
    }

    public synchronized boolean isBusy() {
        return currentOrder != null;
    }

    /** The order on the station right now, or null if it is free. */
    public synchronized Order getCurrentOrder() {
        return currentOrder;
    }

    public StationType getType() {
        return type;
    }
}
