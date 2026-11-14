package kitchenrush.db;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Base64;
import java.util.Optional;

/** Saves and loads the manager's salted password hash. There is only ever one row. */
public class ManagerStore {

    private final Database db;

    public ManagerStore(Database db) throws SQLException {
        this.db = db;
        try (Connection conn = db.connect(); Statement st = conn.createStatement()) {
            // CHECK (id = 1) makes it impossible to have more than one manager row.
            st.execute("""
                    CREATE TABLE IF NOT EXISTS manager_password (
                        id         INTEGER PRIMARY KEY CHECK (id = 1),
                        salt       TEXT    NOT NULL,
                        hash       TEXT    NOT NULL,
                        iterations INTEGER NOT NULL CHECK (iterations > 0)
                    )""");
        }
    }

    /** The saved password, or empty if no manager password has been set yet. */
    public Optional<StoredPassword> load() throws SQLException {
        String sql = "SELECT salt, hash, iterations FROM manager_password WHERE id = 1";
        try (Connection conn = db.connect();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            if (!rs.next()) {
                return Optional.empty();
            }
            Base64.Decoder base64 = Base64.getDecoder();
            return Optional.of(new StoredPassword(
                    base64.decode(rs.getString("salt")),
                    base64.decode(rs.getString("hash")),
                    rs.getInt("iterations")));
        }
    }

    /** Saves the password, replacing the old one if there was one. */
    public void save(StoredPassword password) throws SQLException {
        String sql = """
                INSERT INTO manager_password (id, salt, hash, iterations) VALUES (1, ?, ?, ?)
                ON CONFLICT (id) DO UPDATE SET salt = excluded.salt, hash = excluded.hash,
                                               iterations = excluded.iterations""";
        Base64.Encoder base64 = Base64.getEncoder();
        try (Connection conn = db.connect(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, base64.encodeToString(password.salt()));
            ps.setString(2, base64.encodeToString(password.hash()));
            ps.setInt(3, password.iterations());
            ps.executeUpdate();
        }
    }
}
