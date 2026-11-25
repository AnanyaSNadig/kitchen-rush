package kitchenrush.waiter;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;

import kitchenrush.net.Protocol;

/**
 * The waiter's side of the TCP connection.
 *
 * One background thread keeps reading lines from the kitchen (answers and pushed
 * STATUS updates) and hands each one to the Listener. Sending goes through a
 * one-thread executor, so the GUI never waits on the network.
 */
public class WaiterConnection {

    private static final int CONNECT_TIMEOUT_MS = 3000;

    /** Both methods are called on the background reading thread, not the Swing thread. */
    public interface Listener {
        void lineReceived(String line);

        void connectionClosed(String reason);
    }

    private final Socket socket;
    private final PrintWriter out;
    private final ExecutorService sender = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "waiter-sender");
        thread.setDaemon(true);
        return thread;
    });
    private volatile boolean closing = false;
    private volatile boolean closed = false;

    /** Connects (waits up to 3 seconds) and says HELLO. Call this off the Swing thread. */
    public static WaiterConnection open(String host, int port, String name, Listener listener) throws IOException {
        Socket socket = new Socket();
        try {
            socket.connect(new InetSocketAddress(host, port), CONNECT_TIMEOUT_MS);
            return new WaiterConnection(socket, name, listener);
        } catch (IOException e) {
            socket.close();
            throw e;
        }
    }

    private WaiterConnection(Socket socket, String name, Listener listener) throws IOException {
        this.socket = socket;
        BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
        this.out = new PrintWriter(new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8), true);

        Thread reader = new Thread(() -> readLoop(in, listener), "waiter-reader");
        reader.setDaemon(true);
        reader.start();
        send("HELLO " + name);
    }

    private void readLoop(BufferedReader in, Listener listener) {
        String reason = "The kitchen closed the connection";
        try {
            String line;
            while ((line = Protocol.readLine(in)) != null) {
                listener.lineReceived(line);
            }
        } catch (IOException e) {
            reason = "Lost the connection to the kitchen";
        } finally {
            closed = true;
            sender.shutdown();
            listener.connectionClosed(closing ? "Disconnected" : reason);
        }
    }

    /** True once the connection has ended (for example the kitchen refused us right away). */
    public boolean isClosed() {
        return closed;
    }

    /** Queues one line to send. Never blocks. */
    public void send(String line) {
        try {
            sender.execute(() -> out.println(line));
        } catch (RejectedExecutionException e) {
            // already disconnected
        }
    }

    /** Says QUIT, then closes the socket once everything queued has gone out. */
    public void close() {
        closing = true;
        send("QUIT");
        try {
            sender.execute(this::closeSocket);
        } catch (RejectedExecutionException e) {
            closeSocket();
        }
    }

    private void closeSocket() {
        try {
            socket.close();
        } catch (IOException ignored) {
            // already closed
        }
    }
}
