package mn.inventory.console;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import mn.inventory.model.Product;
import mn.inventory.repository.InMemoryProductRepository;
import mn.inventory.service.InventoryService;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;

class InventoryConsoleTest {
    @Test
    void reportsErrorsAndContinuesWhileLoggingAtTheAppropriateLevels() throws IOException {
        InMemoryProductRepository repository = new InMemoryProductRepository() {
            private boolean failFirstLookup = true;

            @Override
            public List<Product> findAll() {
                if (failFirstLookup) {
                    failFirstLookup = false;
                    throw new IllegalStateException("internal-only");
                }
                return super.findAll();
            }
        };
        InventoryConsole console = new InventoryConsole(new InventoryService(repository));
        Logger logger = (Logger) LoggerFactory.getLogger(InventoryConsole.class);
        ListAppender<ILoggingEvent> events = new ListAppender<>();
        events.start();
        logger.addAppender(events);

        ByteArrayOutputStream output = new ByteArrayOutputStream();
        try (BufferedReader input = new BufferedReader(new StringReader("""
                2
                1
                2
                99
                1
                Талх
                001
                abc
                Хүнс
                1
                Талх
                001
                100
                Хүнс
                0
                """));
             PrintStream consoleOutput = new PrintStream(output, false, StandardCharsets.UTF_8)) {
            console.run(input, consoleOutput);
        } finally {
            logger.detachAppender(events);
            events.stop();
        }

        String messages = output.toString(StandardCharsets.UTF_8);
        assertTrue(messages.contains("Системд алдаа гарлаа. Дахин оролдоно уу."));
        assertTrue(messages.contains("Хайсан бараа олдсонгүй."));
        assertTrue(messages.contains("Барааны үнийг тоогоор оруулна уу."));
        assertTrue(messages.contains("Бараа бүртгэгдлээ. ID 1"));
        assertFalse(messages.contains("internal-only"));
        assertTrue(events.list.stream().anyMatch(event -> event.getLevel() == Level.INFO
                && event.getFormattedMessage().contains("Бараа бүртгэв")));
        assertTrue(events.list.stream().anyMatch(event -> event.getLevel() == Level.WARN
                && event.getFormattedMessage().contains("ValidationException")));
        assertTrue(events.list.stream().anyMatch(event -> event.getLevel() == Level.ERROR
                && event.getFormattedMessage().contains("IllegalStateException")));
        assertFalse(events.list.stream().anyMatch(event -> event.getFormattedMessage().contains("internal-only")));
    }
}
