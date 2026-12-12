package kitchenrush.net;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.net.InetAddress;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.atomic.AtomicInteger;

import kitchenrush.model.Dish;

/**
 * Talks to one connected waiter. Runs on its own thread (one per waiter).
 *
 * Everything the waiter sends is treated as untrusted: lines are length-limited, and
 * names, table numbers and dish names are checked before anything happens.
 *
 * Sending goes through a one-thread "outbox". Two kinds of threads want to send to
 * this waiter: this handler (answers) and cook threads (STATUS updates). With one
 * outbox thread doing all the writing, lines never get mixed together, they go out in
 * the order they were queued, and a cook never waits on a slow network.
 */
class ClientHandler implements Runnable {

    private static final int IDLE_TIMEOUT_MS = 15 * 60 * 1000; // drop waiters silent for 15 minutes

    private final Socket socket;
    private final OrderServer server;
    private final BufferedReader in;
    private final PrintWriter out;
    private final ExecutorService outbox = Executors.newSingleThreadExecutor(OrderServer.daemonThreads("waiter-outbox"));

    private volatile String name; // null until the waiter says HELLO

    // For the kitchen's "waiters online" popup. Read on the Swing thread, so these are
    // either final (never change) or atomic (safe to change on one thread and read on another).
    private final Instant connectedAt = Instant.now();
    private final String from;
    private final AtomicInteger ordersSent = new AtomicInteger();

    ClientHandler(Socket socket, OrderServer server) throws IOException {
        this.socket = socket;
        this.server = server;
        InetAddress address = socket.getInetAddress();
        this.from = address.isLoopbackAddress() ? "this computer" : address.getHostAddress();
        this.in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
        this.out = new PrintWriter(new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8), true);
    }

    @Override
    public void run() {
        try {
            socket.setSoTimeout(IDLE_TIMEOUT_MS);
            String line;
            while ((line = Protocol.readLine(in)) != null) {
                if (!handle(line.trim())) {
                    break; // QUIT
                }
            }
        } catch (Protocol.LineTooLongException e) {
            send("ERROR Line too long, closing the connection");
        } catch (SocketTimeoutException e) {
            send("ERROR No messages for 15 minutes, closing the connection");
        } catch (IOException e) {
            // The waiter closed the app or the network dropped. Nothing to answer.
        } finally {
            server.clientGone(this); // frees this waiter's tables
            outbox.execute(this::close); // close only after everything queued has been sent
            outbox.shutdown();
        }
    }

    /** @return false when the conversation should end */
    private boolean handle(String line) {
        if (line.isEmpty()) {
            return true;
        }
        String[] words = line.split(" +");
        String command = words[0].toUpperCase(Locale.ROOT);

        if (name == null && !command.equals("HELLO") && !command.equals("QUIT")) {
            send("ERROR Say HELLO <your name> first");
            return true;
        }
        switch (command) {
            case "HELLO" -> hello(line.substring(words[0].length()).trim());
            case "CLAIM" -> claim(words);
            case "RELEASE" -> release(words);
            case "ORDER" -> order(words);
            case "QUIT" -> {
                send("BYE");
                return false;
            }
            default -> send("ERROR Unknown command. Use HELLO, CLAIM, RELEASE, ORDER or QUIT");
        }
        return true;
    }

    private void hello(String requestedName) {
        if (name != null) {
            send("ERROR You already said hello");
        } else if (!Protocol.isValidName(requestedName)) {
            send("ERROR Name must be 1 to 20 letters, digits or spaces");
        } else {
            name = requestedName;
            send("WELCOME " + name);
            server.changed();
        }
    }

    private void claim(String[] words) {
        int table = words.length == 2 ? Protocol.parseTable(words[1]) : -1;
        if (table == -1) {
            send("ERROR Use CLAIM <table 1-" + Protocol.TABLE_COUNT + ">");
            return;
        }
        String otherWaiter = server.tables().claim(table, this, name);
        send(otherWaiter == null ? "CLAIMED " + table : "TAKEN " + table + " " + otherWaiter);
        server.changed();
    }

    private void release(String[] words) {
        int table = words.length == 2 ? Protocol.parseTable(words[1]) : -1;
        if (table == -1) {
            send("ERROR Use RELEASE <table 1-" + Protocol.TABLE_COUNT + ">");
        } else if (server.tables().release(table, this)) {
            send("RELEASED " + table);
            server.changed();
        } else {
            send("ERROR Table " + table + " isn't yours");
        }
    }

    private void order(String[] words) {
        int table = words.length == 3 ? Protocol.parseTable(words[1]) : -1;
        if (table == -1) {
            send("ERROR Use ORDER <table> <BURGER|FRIES|PIZZA>");
            return;
        }
        Dish dish;
        try {
            dish = Dish.valueOf(words[2].toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            send("ERROR Unknown dish. The menu is BURGER, FRIES, PIZZA");
            return;
        }
        if (!server.tables().holds(table, this)) {
            send("ERROR Claim table " + table + " before ordering for it");
            return;
        }
        server.tables().claim(table, this, name); // ordering keeps the table yours for longer
        server.placeOrder(this, table, dish);
    }

    /** Queues a line to send. Safe to call from any thread, and never blocks. */
    void send(String line) {
        try {
            outbox.execute(() -> out.println(line));
        } catch (RejectedExecutionException e) {
            // This waiter has already disconnected: nobody to tell.
        }
    }

    String name() {
        return name;
    }

    Instant connectedAt() {
        return connectedAt;
    }

    String from() {
        return from;
    }

    int ordersSent() {
        return ordersSent.get();
    }

    /** Called by the server each time one of this waiter's orders is accepted. */
    void countOrder() {
        ordersSent.incrementAndGet();
    }

    void close() {
        try {
            socket.close(); // also wakes up the reading thread if it is waiting
        } catch (IOException ignored) {
            // already closed
        }
    }
}
