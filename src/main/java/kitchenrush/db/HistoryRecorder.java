package kitchenrush.db;

import java.sql.SQLException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

import kitchenrush.kitchen.KitchenListener;
import kitchenrush.model.Order;
import kitchenrush.model.OrderStatus;

/**
 * Listens to the kitchen and saves every DONE or REJECTED order.
 *
 * The save doesn't run on the cook's thread. It's handed to one background "writer"
 * thread, so:
 *  - a cook never waits for the disk before taking the next order, and
 *  - only one thread ever writes to SQLite, so writes can't collide.
 */
public class HistoryRecorder implements KitchenListener {

    private final OrderHistoryDao history;
    private final Runnable onSaved;
    private final Consumer<Exception> onError;

    private final ExecutorService writer = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "history-writer");
        thread.setDaemon(true);
        return thread;
    });

    /**
     * @param onSaved called (on the writer thread) after each successful save
     * @param onError called (on the writer thread) if a save fails
     */
    public HistoryRecorder(OrderHistoryDao history, Runnable onSaved, Consumer<Exception> onError) {
        this.history = history;
        this.onSaved = onSaved;
        this.onError = onError;
    }

    @Override
    public void orderUpdated(Order order) {
        OrderStatus status = order.getStatus();
        if (status == OrderStatus.DONE || status == OrderStatus.REJECTED) {
            writer.submit(() -> save(order));
        }
    }

    private void save(Order order) {
        try {
            history.save(order);
            onSaved.run();
        } catch (SQLException | RuntimeException e) {
            System.err.println("Could not save order " + order + ": " + e.getMessage());
            onError.accept(e);
        }
    }

    /** Finishes the saves already queued (waits up to 3 seconds), then stops the writer. */
    public void close() {
        writer.shutdown();
        try {
            writer.awaitTermination(3, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
