package kitchenrush.net;

import java.io.IOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;

import kitchenrush.kitchen.Kitchen;
import kitchenrush.kitchen.KitchenListener;
import kitchenrush.model.Dish;
import kitchenrush.model.Order;
import kitchenrush.model.OrderStatus;

/**
 * The kitchen's side of the waiter connection: a multithreaded TCP server.
 *
 * Threads:
 *  - one "accept" thread waits for new waiters to connect
 *  - one thread per connected waiter reads and answers that waiter's commands
 *  - one small "outbox" thread per waiter does the actual sending (see ClientHandler)
 *
 * Orders from waiters go into the very same Kitchen queue as orders from the counter,
 * so the cooks don't know or care where an order came from.
 */
public class OrderServer implements KitchenListener {

    private static final int MAX_WAITERS = 8;

    private final Kitchen kitchen;
    private final int port;
    private final boolean allowNetwork;
    private final TableRegistry tables = new TableRegistry();

    private final Set<ClientHandler> clients = ConcurrentHashMap.newKeySet();
    private final Map<Integer, ClientHandler> orderOwners = new ConcurrentHashMap<>(); // order id -> waiter
    private final ExecutorService waiterThreads = Executors.newCachedThreadPool(daemonThreads("waiter"));

    private volatile ServerSocket serverSocket;
    private volatile Runnable onChange = () -> { };

    /**
     * @param allowNetwork false = only this computer can connect (localhost);
     *                     true = other computers on the network can connect too
     */
    public OrderServer(Kitchen kitchen, int port, boolean allowNetwork) {
        this.kitchen = kitchen;
        this.port = port;
        this.allowNetwork = allowNetwork;
    }

    /** Opens the port and starts accepting waiters in the background. */
    public void start() throws IOException {
        InetAddress address = allowNetwork ? null : InetAddress.getLoopbackAddress(); // null = every network card
        serverSocket = new ServerSocket(port, 50, address);
        Thread acceptThread = new Thread(this::acceptLoop, "waiter-server");
        acceptThread.setDaemon(true);
        acceptThread.start();
    }

    private void acceptLoop() {
        while (!serverSocket.isClosed()) {
            try {
                Socket socket = serverSocket.accept(); // waits here until a waiter connects
                if (clients.size() >= MAX_WAITERS) {
                    refuse(socket);
                    continue;
                }
                ClientHandler handler = new ClientHandler(socket, this);
                clients.add(handler);
                waiterThreads.execute(handler); // the waiter gets its own thread
            } catch (IOException e) {
                if (serverSocket.isClosed()) {
                    break; // stop() closed the socket: normal shutdown
                }
                System.err.println("Waiter server: " + e.getMessage());
            }
        }
    }

    private static void refuse(Socket socket) {
        try (socket) {
            socket.getOutputStream().write("ERROR The kitchen has too many waiters connected\n"
                    .getBytes(StandardCharsets.UTF_8));
        } catch (IOException ignored) {
            // they're gone anyway
        }
    }

    /** Closes the port and disconnects every waiter. */
    public void stop() {
        try {
            if (serverSocket != null) {
                serverSocket.close();
            }
        } catch (IOException ignored) {
            // closing anyway
        }
        for (ClientHandler client : clients) {
            client.close();
        }
        waiterThreads.shutdownNow();
    }

    /** Called by a waiter's thread. Sends ACCEPTED first, then puts the order in the kitchen queue. */
    void placeOrder(ClientHandler waiter, int table, Dish dish) {
        Order order = new Order(dish, "Table " + table + " | " + waiter.name());
        orderOwners.put(order.getId(), waiter);
        // Queued before the order reaches a cook, so ACCEPTED always arrives before any STATUS.
        waiter.send("ACCEPTED " + order.getId() + " " + table + " " + dish.name());
        waiter.countOrder();
        try {
            kitchen.placeOrder(order);
        } catch (IllegalStateException kitchenClosed) {
            orderOwners.remove(order.getId());
            waiter.send("STATUS " + order.getId() + " REJECTED The kitchen is closed");
        }
    }

    /** Called by a waiter's thread when that waiter disconnects. */
    void clientGone(ClientHandler waiter) {
        clients.remove(waiter);
        tables.releaseAll(waiter);
        orderOwners.values().removeIf(owner -> owner == waiter);
        changed();
    }

    /**
     * Kitchen events arrive on cook threads. If the order came from a waiter, pass the
     * news on. send() only drops the message into that waiter's outbox, so a slow or
     * broken network connection can never make a cook wait.
     */
    @Override
    public void orderUpdated(Order order) {
        OrderStatus status = order.getStatus();
        if (status == OrderStatus.WAITING) {
            return; // the waiter already knows it's waiting (ACCEPTED)
        }
        ClientHandler waiter = orderOwners.get(order.getId());
        if (waiter == null) {
            return; // a counter order, or the waiter has left
        }
        String line = "STATUS " + order.getId() + " " + status;
        if (status == OrderStatus.REJECTED) {
            line += " " + order.getRejectReason();
        }
        waiter.send(line);
        if (status == OrderStatus.DONE || status == OrderStatus.REJECTED) {
            orderOwners.remove(order.getId());
        }
    }

    TableRegistry tables() {
        return tables;
    }

    void changed() {
        onChange.run();
    }

    /** Called (on a network thread) whenever waiters or table claims change. */
    public void setOnChange(Runnable onChange) {
        this.onChange = onChange;
    }

    /** Waiters that have connected and said HELLO. */
    public int waiterCount() {
        int count = 0;
        for (ClientHandler client : clients) {
            if (client.name() != null) {
                count++;
            }
        }
        return count;
    }

    public Map<Integer, String> takenTables() {
        return tables.taken();
    }

    /**
     * A snapshot of every waiter who has said HELLO, earliest first. Safe to call from
     * the Swing thread: everything it reads is a concurrent collection, final, volatile or atomic.
     */
    public List<WaiterInfo> waiters() {
        List<WaiterInfo> result = new ArrayList<>();
        for (ClientHandler client : clients) {
            String name = client.name(); // read once: it could change from null to a name meanwhile
            if (name == null) {
                continue; // connected, but hasn't said HELLO yet
            }
            int inKitchen = 0;
            for (ClientHandler owner : orderOwners.values()) {
                if (owner == client) {
                    inKitchen++;
                }
            }
            result.add(new WaiterInfo(name, tables.tablesOf(client), inKitchen, client.ordersSent(),
                    client.connectedAt(), client.from()));
        }
        result.sort(Comparator.comparing(WaiterInfo::connectedAt));
        return result;
    }

    /** True if waiters on other computers may connect (started with -Dkitchenrush.lan=true). */
    public boolean allowsNetwork() {
        return allowNetwork;
    }

    public int getPort() {
        return port;
    }

    static ThreadFactory daemonThreads(String name) {
        return task -> {
            Thread thread = new Thread(task, name);
            thread.setDaemon(true);
            return thread;
        };
    }
}
