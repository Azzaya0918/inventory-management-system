package mn.inventory.console;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;
import mn.inventory.exception.DatabaseException;
import mn.inventory.exception.ValidationException;
import mn.inventory.repository.AuthRepository;
import mn.inventory.repository.DatabaseManager;
import mn.inventory.repository.InMemoryProductRepository;
import mn.inventory.service.AuthService;
import mn.inventory.service.InventoryService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class AuthIntegrationTest {
    private static final String PASSWORD = "test password only";
    @TempDir Path directory;
    private Path file;
    private AuthService auth;

    @BeforeEach
    void initializeDatabase() throws DatabaseException {
        file = directory.resolve("db/auth.db");
        auth = openService();
    }

    @Test
    void createsDatabaseAndBothTables() throws SQLException {
        assertTrue(Files.isRegularFile(file));
        try (Connection connection = connect();
             Statement statement = connection.createStatement();
             ResultSet tables = statement.executeQuery("""
                     SELECT COUNT(*) FROM sqlite_master
                     WHERE type = 'table' AND name IN ('users', 'login_history')
                     """)) {
            assertTrue(tables.next());
            assertEquals(2, tables.getInt(1));
        }
    }

    @Test
    void registersUserAndStoresSaltedHashes() throws Exception {
        register("alice");
        register("bob");
        try (Connection connection = connect();
             Statement statement = connection.createStatement();
             ResultSet users = statement.executeQuery("SELECT username, password_hash FROM users ORDER BY id")) {
            assertTrue(users.next());
            assertEquals("alice", users.getString(1));
            String firstHash = users.getString(2);
            assertNotEquals(PASSWORD, firstHash);
            assertTrue(firstHash.startsWith("pbkdf2-sha256$600000$"));
            assertTrue(users.next());
            assertEquals("bob", users.getString(1));
            assertNotEquals(firstHash, users.getString(2));
            assertFalse(users.next());
        }
    }

    @Test
    void rejectsDuplicateUsernameAndKeepsOriginalCredentials() throws Exception {
        register("alice");
        ValidationException error = assertThrows(ValidationException.class,
                () -> auth.register("  alice  ", "other password".toCharArray()));
        assertEquals("Энэ хэрэглэгчийн нэр бүртгэлтэй байна.", error.getMessage());
        assertTrue(auth.login("alice", PASSWORD.toCharArray()));
    }

    @Test
    void rejectsMissingRegistrationInputs() {
        assertThrows(ValidationException.class, () -> auth.register(null, PASSWORD.toCharArray()));
        assertThrows(ValidationException.class, () -> auth.register(" ", PASSWORD.toCharArray()));
        assertThrows(ValidationException.class, () -> auth.register("alice", null));
        assertThrows(ValidationException.class, () -> auth.register("alice", " ".toCharArray()));
    }

    @Test
    void recordsSuccessfulAndFailedAttemptsForRegisteredUser() throws Exception {
        register("alice");
        assertFalse(auth.login("alice", "wrong".toCharArray()));
        assertFalse(auth.isLoggedIn());
        assertTrue(auth.login("alice", PASSWORD.toCharArray()));
        assertTrue(auth.isLoggedIn());
        List<AuthRepository.LoginAttempt> history = auth.history();
        assertEquals(List.of(true, false), history.stream().map(AuthRepository.LoginAttempt::successful).toList());
        assertTrue(history.stream().allMatch(attempt -> "alice".equals(attempt.username())
                && !attempt.timeUtc().isBlank()));
    }

    @Test
    void recordsUnknownAndEmptyLoginAttemptsWithoutUserIds() throws Exception {
        assertFalse(auth.login("unknown", PASSWORD.toCharArray()));
        assertFalse(auth.login(null, null));
        assertFalse(auth.isLoggedIn());
        try (Connection connection = connect();
             Statement statement = connection.createStatement();
             ResultSet history = statement.executeQuery("""
                     SELECT user_id, attempted_username, status FROM login_history ORDER BY id
                     """)) {
            assertTrue(history.next());
            assertNull(history.getObject(1));
            assertEquals("unknown", history.getString(2));
            assertEquals("FAILURE", history.getString(3));
            assertTrue(history.next());
            assertNull(history.getObject(1));
            assertEquals("", history.getString(2));
            assertEquals("FAILURE", history.getString(3));
            assertFalse(history.next());
        }
    }

    @Test
    void logoutRevokesAccessAndHistoryIsScopedToTheCurrentUser() throws Exception {
        assertThrows(ValidationException.class, auth::requireLogin);
        assertThrows(ValidationException.class, auth::history);
        register("alice");
        register("bob");

        assertTrue(auth.login("alice", PASSWORD.toCharArray()));
        auth.requireLogin();
        auth.logout();
        assertFalse(auth.isLoggedIn());
        assertThrows(ValidationException.class, auth::requireLogin);
        assertThrows(ValidationException.class, auth::history);

        assertTrue(auth.login("bob", PASSWORD.toCharArray()));
        assertEquals(List.of("bob"), auth.history().stream().map(AuthRepository.LoginAttempt::username).toList());
    }

    @Test
    void credentialsAndHistorySurviveReopeningTheDatabase() throws Exception {
        register("alice");
        assertTrue(auth.login("alice", PASSWORD.toCharArray()));
        AuthService reopened = openService();
        assertFalse(reopened.isLoggedIn());
        assertTrue(reopened.login("alice", PASSWORD.toCharArray()));
        assertEquals(2, reopened.history().size());
    }

    @Test
    void enablesForeignKeyChecksOnRepositoryConnections() {
        AuthRepository repository = new AuthRepository(new DatabaseManager(file));
        assertThrows(DatabaseException.class, () -> repository.recordAttempt(999L, "missing", false));
    }

    @Test
    void databaseFailureLeavesSessionSignedOut() throws Exception {
        register("alice");
        try (Connection connection = connect(); Statement statement = connection.createStatement()) {
            statement.executeUpdate("DROP TABLE login_history");
        }
        assertThrows(DatabaseException.class, () -> auth.login("alice", PASSWORD.toCharArray()));
        assertFalse(auth.isLoggedIn());
    }

    @Test
    void handlesSqlMetacharactersAsData() throws Exception {
        String username = "name' OR '1'='1";
        register("alice");
        register(username);
        assertFalse(auth.login(username, "wrong".toCharArray()));
        assertTrue(auth.login(username, PASSWORD.toCharArray()));
        assertEquals(List.of(username, username),
                auth.history().stream().map(AuthRepository.LoginAttempt::username).toList());
    }

    @Test
    void opensExistingInventoryOnlyAfterLoginAndReturnsToLoginOnLogout() throws Exception {
        register("alice");
        AuthConsole console = new AuthConsole(auth,
                new InventoryConsole(new InventoryService(new InMemoryProductRepository())));
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        try (BufferedReader input = new BufferedReader(new StringReader("""
                2
                alice
                wrong
                2
                alice
                test password only
                2
                1
                1
                Талх
                001
                100
                Хүнс
                2
                1
                0
                3
                0
                """));
             PrintStream display = new PrintStream(output, false, StandardCharsets.UTF_8)) {
            console.run(input, display, null);
        }
        String messages = output.toString(StandardCharsets.UTF_8);
        int signedIn = messages.indexOf("Амжилттай нэвтэрлээ.");
        int inventory = messages.indexOf("Бараа бүртгэгдлээ. ID 1");
        int signedOut = messages.indexOf("Бүртгэлээс гарлаа.");
        assertTrue(signedIn >= 0 && inventory > signedIn && signedOut > inventory);
        assertTrue(messages.indexOf("1. Бараа бүртгэх") > signedIn);
        assertTrue(messages.indexOf("1. Бүртгүүлэх", signedOut) > signedOut);
        assertTrue(messages.contains("Хэрэглэгчийн нэр эсвэл нууц үг буруу байна."));
        assertTrue(messages.contains("| alice | Амжилттай"));
        assertTrue(messages.contains("| alice | Амжилтгүй"));
        assertTrue(messages.contains("ID 1 | Талх"));
        assertFalse(auth.isLoggedIn());
        assertFalse(messages.contains(PASSWORD));
    }

    private AuthService openService() throws DatabaseException {
        DatabaseManager database = new DatabaseManager(file);
        database.initialize();
        return new AuthService(new AuthRepository(database));
    }

    private Connection connect() throws SQLException {
        return DriverManager.getConnection("jdbc:sqlite:" + file);
    }

    private void register(String username) throws Exception {
        auth.register(username, PASSWORD.toCharArray());
    }
}
