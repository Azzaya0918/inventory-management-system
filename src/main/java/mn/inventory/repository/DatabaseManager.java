package mn.inventory.repository;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import mn.inventory.exception.DatabaseException;

public final class DatabaseManager {
    private final Path file;

    public DatabaseManager(Path file) {
        this.file = file.toAbsolutePath().normalize();
    }

    public void initialize() throws DatabaseException {
        try {
            Files.createDirectories(file.getParent());
            try (Connection connection = open(); Statement statement = connection.createStatement()) {
                statement.executeUpdate("""
                        CREATE TABLE IF NOT EXISTS users (
                            id INTEGER PRIMARY KEY,
                            username TEXT NOT NULL UNIQUE,
                            password_hash TEXT NOT NULL,
                            created_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP
                        )
                        """);
                statement.executeUpdate("""
                        CREATE TABLE IF NOT EXISTS login_history (
                            id INTEGER PRIMARY KEY,
                            user_id INTEGER REFERENCES users(id),
                            attempted_username TEXT NOT NULL,
                            login_time TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP,
                            status TEXT NOT NULL CHECK (status IN ('SUCCESS', 'FAILURE'))
                        )
                        """);
                statement.executeUpdate("""
                        CREATE INDEX IF NOT EXISTS login_history_user_idx ON login_history(user_id, id)
                        """);
            }
        } catch (IOException | SQLException e) {
            throw new DatabaseException(e);
        }
    }

    Connection open() throws SQLException {
        Connection connection = DriverManager.getConnection("jdbc:sqlite:" + file);
        try {
            try (Statement statement = connection.createStatement()) {
                statement.execute("PRAGMA busy_timeout = 5000");
                statement.execute("PRAGMA foreign_keys = ON");
            }
            return connection;
        } catch (SQLException e) {
            try {
                connection.close();
            } catch (SQLException closeError) {
                e.addSuppressed(closeError);
            }
            throw e;
        }
    }
}
