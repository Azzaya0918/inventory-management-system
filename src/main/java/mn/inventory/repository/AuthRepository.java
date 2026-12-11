package mn.inventory.repository;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import mn.inventory.exception.DatabaseException;

public final class AuthRepository {
    public record Credentials(long userId, String passwordHash) {}
    public record LoginAttempt(String username, String timeUtc, boolean successful) {}

    private final DatabaseManager database;

    public AuthRepository(DatabaseManager database) {
        this.database = database;
    }

    public boolean createUser(String username, String hash) throws DatabaseException {
        String sql = """
                INSERT INTO users (username, password_hash) VALUES (?, ?)
                ON CONFLICT(username) DO NOTHING
                """;
        try (Connection connection = database.open();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, username);
            statement.setString(2, hash);
            return statement.executeUpdate() == 1;
        } catch (SQLException e) {
            throw new DatabaseException(e);
        }
    }

    public Optional<Credentials> findCredentials(String username) throws DatabaseException {
        String sql = "SELECT id, password_hash FROM users WHERE username = ?";
        try (Connection connection = database.open();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, username);
            try (ResultSet rows = statement.executeQuery()) {
                if (rows.next()) {
                    return Optional.of(new Credentials(rows.getLong("id"), rows.getString("password_hash")));
                }
                return Optional.empty();
            }
        } catch (SQLException e) {
            throw new DatabaseException(e);
        }
    }

    public void recordAttempt(Long userId, String username, boolean successful) throws DatabaseException {
        String sql = "INSERT INTO login_history (user_id, attempted_username, status) VALUES (?, ?, ?)";
        try (Connection connection = database.open();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            if (userId == null) {
                statement.setNull(1, Types.INTEGER);
            } else {
                statement.setLong(1, userId);
            }
            statement.setString(2, username);
            statement.setString(3, successful ? "SUCCESS" : "FAILURE");
            statement.executeUpdate();
        } catch (SQLException e) {
            throw new DatabaseException(e);
        }
    }

    public List<LoginAttempt> findHistory(long userId) throws DatabaseException {
        String sql = """
                SELECT attempted_username, login_time, status FROM login_history
                WHERE user_id = ? ORDER BY id DESC
                """;
        try (Connection connection = database.open();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, userId);
            try (ResultSet rows = statement.executeQuery()) {
                List<LoginAttempt> history = new ArrayList<>();
                while (rows.next()) {
                    history.add(new LoginAttempt(rows.getString("attempted_username"),
                            rows.getString("login_time"), "SUCCESS".equals(rows.getString("status"))));
                }
                return List.copyOf(history);
            }
        } catch (SQLException e) {
            throw new DatabaseException(e);
        }
    }
}
