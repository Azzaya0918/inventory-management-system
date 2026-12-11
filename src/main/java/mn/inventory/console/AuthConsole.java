package mn.inventory.console;

import java.io.BufferedReader;
import java.io.Console;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import mn.inventory.exception.AppException;
import mn.inventory.exception.DatabaseException;
import mn.inventory.repository.AuthRepository;
import mn.inventory.repository.AuthRepository.LoginAttempt;
import mn.inventory.repository.DatabaseManager;
import mn.inventory.repository.InMemoryProductRepository;
import mn.inventory.service.AuthService;
import mn.inventory.service.InventoryService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class AuthConsole {
    private static final Logger LOGGER = LoggerFactory.getLogger(
            InventoryConsole.class.getName() + ".AuthConsole");
    private static final String SYSTEM_ERROR = "Системд алдаа гарлаа. Дахин оролдоно уу.";

    private final AuthService auth;
    private final InventoryConsole inventory;

    AuthConsole(AuthService auth, InventoryConsole inventory) {
        this.auth = auth;
        this.inventory = inventory;
    }

    public static void main(String[] args) {
        PrintStream output = new PrintStream(System.out, true, StandardCharsets.UTF_8);
        Console terminal = System.console();
        try {
            Path databaseFile = Path.of(System.getProperty("inventory.auth.database", "data/auth.db"));
            DatabaseManager database = new DatabaseManager(databaseFile);
            database.initialize();
            AuthService auth = new AuthService(new AuthRepository(database));
            InventoryConsole inventory = new InventoryConsole(new InventoryService(new InMemoryProductRepository()));
            AuthConsole application = new AuthConsole(auth, inventory);
            if (terminal == null) {
                try (BufferedReader input = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8))) {
                    application.run(input, output, null);
                }
            } else {
                application.run(new BufferedReader(terminal.reader()), output, terminal);
            }
            return;
        } catch (DatabaseException e) {
            LOGGER.error("Нэвтрэх өгөгдлийн санг эхлүүлэхэд алдаа гарлаа ({})", e.getCause().getClass().getSimpleName());
            output.println(e.getMessage());
        } catch (IOException | RuntimeException e) {
            LOGGER.error("Нэвтрэх консол эхлүүлэхэд алдаа гарлаа ({})", e.getClass().getSimpleName());
            output.println(SYSTEM_ERROR);
        }
        System.exit(1);
    }

    void run(BufferedReader input, PrintStream output, Console terminal) {
        LOGGER.info("Нэвтрэх консол эхэллээ");
        try {
            while (true) {
                output.println("INVENTORY MANAGEMENT SYSTEM");
                if (auth.isLoggedIn()) {
                    output.println("1. Бараа бүртгэлийн цэс   2. Нэвтрэх түүх   3. Бүртгэлээс гарах   0. Программ хаах");
                    String choice = readLine(input).strip();
                    if ("0".equals(choice)) {
                        return;
                    }
                    handleSignedIn(choice, input, output);
                } else {
                    output.println("1. Бүртгүүлэх   2. Нэвтрэх   0. Программ хаах");
                    String choice = readLine(input).strip();
                    if ("0".equals(choice)) {
                        return;
                    }
                    handleSignedOut(choice, input, output, terminal);
                }
            }
        } catch (EOFException e) {
            LOGGER.info("Нэвтрэх консолын оролт дууслаа");
        } catch (IOException e) {
            LOGGER.error("Нэвтрэх консолын оролтын алдаа ({})", e.getClass().getSimpleName());
            output.println(SYSTEM_ERROR);
        } finally {
            auth.logout();
        }
    }

    private void handleSignedOut(String choice, BufferedReader input, PrintStream output, Console terminal)
            throws IOException {
        if (!"1".equals(choice) && !"2".equals(choice)) {
            output.println("Цэснээс зөв дугаар сонгоно уу.");
            return;
        }

        output.println("Хэрэглэгчийн нэр");
        String username = readLine(input);
        output.println("Нууц үг");
        char[] password = terminal == null ? readLine(input).toCharArray() : terminal.readPassword();
        if (password == null) {
            throw new EOFException();
        }
        try {
            if ("1".equals(choice)) {
                auth.register(username, password);
                LOGGER.info("Хэрэглэгч бүртгэгдлээ");
                output.println("Амжилттай бүртгэгдлээ.");
            } else if (auth.login(username, password)) {
                LOGGER.info("Нэвтрэлт амжилттай");
                output.println("Амжилттай нэвтэрлээ.");
            } else {
                LOGGER.warn("Нэвтрэлт амжилтгүй");
                output.println("Хэрэглэгчийн нэр эсвэл нууц үг буруу байна.");
            }
        } catch (AppException e) {
            reportError(e, output);
        } catch (RuntimeException e) {
            reportUnexpectedError(e, output);
        } finally {
            Arrays.fill(password, '\0');
        }
    }

    private void handleSignedIn(String choice, BufferedReader input, PrintStream output) {
        try {
            switch (choice) {
                case "1" -> {
                    auth.requireLogin();
                    inventory.run(input, output);
                }
                case "2" -> showHistory(auth.history(), output);
                case "3" -> {
                    auth.logout();
                    LOGGER.info("Хэрэглэгч бүртгэлээс гарлаа");
                    output.println("Бүртгэлээс гарлаа.");
                }
                default -> output.println("Цэснээс зөв дугаар сонгоно уу.");
            }
        } catch (AppException e) {
            reportError(e, output);
        } catch (RuntimeException e) {
            reportUnexpectedError(e, output);
        }
    }

    private static void showHistory(List<LoginAttempt> attempts, PrintStream output) {
        for (LoginAttempt attempt : attempts) {
            output.printf("%s UTC | %s | %s%n", attempt.timeUtc(), attempt.username(),
                    attempt.successful() ? "Амжилттай" : "Амжилтгүй");
        }
    }

    private static String readLine(BufferedReader input) throws IOException {
        String line = input.readLine();
        if (line == null) {
            throw new EOFException();
        }
        return line;
    }

    private static void reportError(AppException e, PrintStream output) {
        if (e instanceof DatabaseException) {
            LOGGER.error("Нэвтрэх өгөгдлийн сангийн үйлдэл амжилтгүй ({})", e.getCause().getClass().getSimpleName());
        } else {
            LOGGER.warn("Нэвтрэх цэсний үйлдэл амжилтгүй ({})", e.getClass().getSimpleName());
        }
        output.println(e.getMessage());
    }

    private static void reportUnexpectedError(RuntimeException e, PrintStream output) {
        LOGGER.error("Нэвтрэх цэсний системийн алдаа ({})", e.getClass().getSimpleName());
        output.println(SYSTEM_ERROR);
    }
}
