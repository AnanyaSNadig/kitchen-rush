package kitchenrush.net;

import java.io.IOException;
import java.io.Reader;
import java.util.regex.Pattern;

/**
 * The rules both sides agree on. Every message is one line of plain text.
 *
 * Waiter -> kitchen:
 *   HELLO <name>              introduce yourself (must be first)
 *   CLAIM <table>             take a table so nobody else can order for it
 *   RELEASE <table>           give the table back
 *   ORDER <table> <DISH>      send an order for one of your tables
 *   QUIT                      say goodbye
 *
 * Kitchen -> waiter:
 *   WELCOME <name>
 *   CLAIMED <table>                     the table is yours
 *   TAKEN <table> <other waiter>        someone else has it
 *   RELEASED <table>
 *   ACCEPTED <order id> <table> <DISH>  the order is in the kitchen queue
 *   STATUS <order id> <STATUS> [reason] pushed whenever a cook changes the order
 *   ERROR <message>
 *   BYE
 */
public final class Protocol {

    public static final int DEFAULT_PORT = 5050;
    public static final int TABLE_COUNT = 12;

    /** Longest line we accept. Anything longer is treated as an attack or a bug. */
    public static final int MAX_LINE = 200;

    /** Letters, digits and spaces, 1 to 20 characters. */
    private static final Pattern WAITER_NAME = Pattern.compile("[A-Za-z0-9 ]{1,20}");

    private Protocol() {
    }

    public static boolean isValidName(String name) {
        return name != null && !name.isBlank() && WAITER_NAME.matcher(name).matches();
    }

    /** @return the table number, or -1 if the text isn't a table between 1 and TABLE_COUNT */
    public static int parseTable(String text) {
        try {
            int table = Integer.parseInt(text);
            return table >= 1 && table <= TABLE_COUNT ? table : -1;
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    /**
     * Reads one line, but never more than MAX_LINE characters.
     *
     * BufferedReader.readLine() would happily keep reading a line that never ends,
     * so a bad client could make us use up all our memory. This version stops early.
     *
     * @return the line without the line break, or null when the other side closed
     * @throws LineTooLongException if the line is longer than MAX_LINE
     */
    public static String readLine(Reader in) throws IOException {
        StringBuilder line = new StringBuilder();
        int c;
        while ((c = in.read()) != -1) {
            if (c == '\n') {
                return line.toString();
            }
            if (c != '\r') {
                if (line.length() >= MAX_LINE) {
                    throw new LineTooLongException();
                }
                line.append((char) c);
            }
        }
        return line.length() == 0 ? null : line.toString();
    }

    public static class LineTooLongException extends IOException {
        public LineTooLongException() {
            super("Line longer than " + MAX_LINE + " characters");
        }
    }
}
