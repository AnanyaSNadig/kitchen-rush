package kitchenrush.kitchen;

import kitchenrush.model.Order;

/**
 * Gets told whenever an order changes status.
 *
 * Right now the console demo prints these events. Later the GUI will refresh its
 * table from them and the database will save DONE / REJECTED orders.
 *
 * Note: this is called from a cook thread, not the Swing thread.
 */
public interface KitchenListener {
    void orderUpdated(Order order);
}
