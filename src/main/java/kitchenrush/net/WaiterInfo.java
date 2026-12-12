package kitchenrush.net;

import java.time.Instant;
import java.util.List;

/**
 * A snapshot of one connected waiter, for the kitchen's "waiters online" popup.
 * It's a copy: it doesn't change when the waiter does something afterwards.
 *
 * @param name           the name the waiter gave in HELLO
 * @param tables         the tables they hold right now, lowest first
 * @param ordersInKitchen their orders that are still waiting or cooking
 * @param ordersSent     every order they've sent since connecting
 * @param connectedAt    when they connected
 * @param from           "this computer", or the other computer's IP address
 */
public record WaiterInfo(String name, List<Integer> tables, int ordersInKitchen, int ordersSent,
                         Instant connectedAt, String from) {
}
