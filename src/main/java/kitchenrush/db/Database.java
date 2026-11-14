package kitchenrush.db;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;

/** Opens connections to the app's SQLite file. Shared by every class that uses the database. */
public class Database {

    private final String url;

    public Database(String file) {
        this.url = "jdbc:sqlite:" + file;
    }

    /** A new connection with our settings. Callers close it (try-with-resources). */
    public Connection connect() throws SQLException {
        Connection conn = DriverManager.getConnection(url);
        try (Statement st = conn.createStatement()) {
            st.execute("PRAGMA foreign_keys = ON");   // SQLite has them off by default
            st.execute("PRAGMA busy_timeout = 3000"); // wait instead of failing if the file is busy
        } catch (SQLException e) {
            conn.close();
            throw e;
        }
        return conn;
    }
}
