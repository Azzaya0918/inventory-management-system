package mn.inventory.console;

import java.io.BufferedReader;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import mn.inventory.exception.AppException;
import mn.inventory.model.Product;
import mn.inventory.repository.InMemoryProductRepository;
import mn.inventory.service.InventoryService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class InventoryConsole {
    private static final Logger LOGGER = LoggerFactory.getLogger(InventoryConsole.class);
    private static final String SYSTEM_ERROR = "Системд алдаа гарлаа. Дахин оролдоно уу.";
    private final InventoryService inventory;

    public InventoryConsole(InventoryService inventory) {
        this.inventory = inventory;
    }

    public static void main(String[] args) {
        InventoryConsole console = new InventoryConsole(new InventoryService(new InMemoryProductRepository()));
        PrintStream output = new PrintStream(System.out, true, StandardCharsets.UTF_8);
        try (BufferedReader input = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8))) {
            console.run(input, output);
        } catch (IOException e) {
            LOGGER.error("Оролтын урсгалыг хаахад алдаа гарлаа ({})", e.getClass().getSimpleName());
            output.println(SYSTEM_ERROR);
        }
    }

    public void run(BufferedReader input, PrintStream output) {
        LOGGER.info("Бараа бүртгэлийн консол эхэллээ");
        try {
            while (true) {
                String command = prompt(input, output,
                        "1. Бараа бүртгэх   2. Бараа хайх   3. Нийт тооцох   0. Гарах").strip();
                switch (command) {
                    case "0":
                        return;
                    case "1", "2", "3":
                        execute(command, input, output);
                        break;
                    default:
                        LOGGER.warn("Цэсийн сонголт буруу");
                        output.println("Цэснээс 0–3 хүртэлх дугаар сонгоно уу.");
                }
            }
        } catch (EOFException e) {
            LOGGER.info("Оролтын урсгал дууслаа");
        } catch (IOException e) {
            LOGGER.error("Консолын оролтыг уншихад алдаа гарлаа ({})", e.getClass().getSimpleName());
            output.println(SYSTEM_ERROR);
        }
    }

    private void execute(String command, BufferedReader input, PrintStream output) throws IOException {
        try {
            switch (command) {
                case "1" -> {
                    String name = prompt(input, output, "Барааны нэр");
                    String barcode = prompt(input, output, "Баркод");
                    String price = prompt(input, output, "Үнэ");
                    String category = prompt(input, output, "Ангилал");
                    Product product = inventory.addProduct(name, barcode, price, category);
                    output.println("Бараа бүртгэгдлээ. ID " + product.getId());
                    LOGGER.info("Бараа бүртгэв, ID {}", product.getId());
                }
                case "2" -> {
                    Product product = inventory.findProduct(prompt(input, output, "Барааны ID"));
                    output.printf("ID %d | %s | Үнэ %s | Үлдэгдэл %d%n",
                            product.getId(), product.getName(), product.getPrice(), product.getQuantity());
                    LOGGER.info("Бараа олдлоо, ID {}", product.getId());
                }
                case "3" -> {
                    String id = prompt(input, output, "Барааны ID");
                    String quantity = prompt(input, output, "Нэмэх тоо ширхэг");
                    output.println("Тооцоолсон нийт үлдэгдэл " + inventory.calculateStock(id, quantity));
                    LOGGER.info("Нийт үлдэгдлийг тооцов");
                }
                default -> throw new IllegalStateException("Unexpected menu command");
            }
        } catch (AppException e) {
            LOGGER.warn("Үйлдэл {} амжилтгүй ({})", command, e.getClass().getSimpleName());
            output.println(e.getMessage());
        } catch (RuntimeException e) {
            LOGGER.error("Үйлдэл {} дээр системийн алдаа гарлаа ({})", command, e.getClass().getSimpleName());
            output.println(SYSTEM_ERROR);
        }
    }

    private static String prompt(BufferedReader input, PrintStream output, String label) throws IOException {
        output.println(label);
        String line = input.readLine();
        if (line == null) {
            throw new EOFException();
        }
        return line;
    }
}
