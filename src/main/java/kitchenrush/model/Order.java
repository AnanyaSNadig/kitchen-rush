package kitchenrush.model;

import java.time.LocalDateTime;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * One customer order.
 *
 * An order is created on one thread (the GUI) and then changed by a cook thread,
 * while the GUI keeps reading it. The fields that change are therefore volatile,
 * so every thread always sees the latest value.
 */
public class Order {

    // AtomicInteger hands out unique ids safely even if two threads create orders at once.
    private static final AtomicInteger NEXT_ID = new AtomicInteger(1);

    private final int id;
    private final Dish dish;
    private final LocalDateTime createdAt;
    private final String placedBy;          // "Counter", or e.g. "Table 4 | Ana" for a waiter

    private volatile OrderStatus status = OrderStatus.WAITING;
    private volatile String cookName;       // null until a cook picks it up
    private volatile String rejectReason;   // only set when REJECTED
    private volatile LocalDateTime startedAt;   // when cooking began (for the progress bar)
    private volatile LocalDateTime completedAt;

    public Order(Dish dish) {
        this(dish, "Counter");
    }

    public Order(Dish dish, String placedBy) {
        this.id = NEXT_ID.getAndIncrement();
        this.dish = dish;
        this.placedBy = placedBy;
        this.createdAt = LocalDateTime.now();
    }

    public void assignCook(String cookName) {
        this.cookName = cookName;
    }

    public void startCooking() {
        // Set the time BEFORE the status. A thread that sees COOKING (a volatile read)
        // is then guaranteed to also see startedAt, never null.
        this.startedAt = LocalDateTime.now();
        this.status = OrderStatus.COOKING;
    }

    public void markDone() {
        this.completedAt = LocalDateTime.now();
        this.status = OrderStatus.DONE;
    }

    public void reject(String reason) {
        this.rejectReason = reason;
        this.completedAt = LocalDateTime.now();
        this.status = OrderStatus.REJECTED;
    }

    public int getId() { return id; }
    public Dish getDish() { return dish; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public String getPlacedBy() { return placedBy; }
    public OrderStatus getStatus() { return status; }
    public String getCookName() { return cookName; }
    public String getRejectReason() { return rejectReason; }
    public LocalDateTime getStartedAt() { return startedAt; }
    public LocalDateTime getCompletedAt() { return completedAt; }

    @Override
    public String toString() {
        return "#" + id + " " + dish.getDisplayName();
    }
}
