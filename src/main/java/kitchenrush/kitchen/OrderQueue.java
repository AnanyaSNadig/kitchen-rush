package kitchenrush.kitchen;

import java.util.LinkedList;

import kitchenrush.model.Order;

/**
 * The shared queue between the GUI (producer) and the cooks (consumers).
 *
 * This is the producer/consumer pattern from Lecture 8:
 *  - addOrder() puts an order in and wakes up waiting cooks with notifyAll().
 *  - getNextOrder() makes a cook wait() while the queue is empty,
 *    instead of checking over and over in a loop (busy waiting).
 *
 * Every method is synchronized, so only one thread touches the list at a time.
 */
public class OrderQueue {

    private final LinkedList<Order> orders = new LinkedList<>();
    private boolean closed = false;

    public synchronized void addOrder(Order order) {
        if (closed) {
            throw new IllegalStateException("The kitchen is closed");
        }
        orders.addLast(order);
        notifyAll(); // wake up any cook waiting for work
    }

    /**
     * Blocks until an order is available.
     * Returns null once the queue has been closed and is empty, which tells the cook to go home.
     */
    public synchronized Order getNextOrder() throws InterruptedException {
        // Always wait() inside a while loop, never an if:
        // when a cook wakes up, another cook may already have taken the order.
        while (orders.isEmpty() && !closed) {
            wait(); // releases the lock while sleeping, takes it back when woken
        }
        return orders.pollFirst(); // null if closed and empty
    }

    /** No new orders accepted; cooks finish what is left and then stop. */
    public synchronized void close() {
        closed = true;
        notifyAll(); // wake every waiting cook so they can see the queue is closed
    }

    public synchronized int size() {
        return orders.size();
    }
}
