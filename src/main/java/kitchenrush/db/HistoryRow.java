package kitchenrush.db;

import java.time.LocalDateTime;

import kitchenrush.model.Dish;
import kitchenrush.model.OrderStatus;

/** One saved order, as read back from the database. */
public record HistoryRow(
        long id,
        int orderNumber,
        Dish dish,
        String cook,
        OrderStatus status,
        String rejectReason,
        LocalDateTime placedAt,
        LocalDateTime finishedAt) {
}
