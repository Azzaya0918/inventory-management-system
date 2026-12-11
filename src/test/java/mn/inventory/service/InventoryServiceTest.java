package mn.inventory.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import mn.inventory.exception.NotFoundException;
import mn.inventory.exception.ValidationException;
import mn.inventory.model.Product;
import mn.inventory.repository.InMemoryProductRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class InventoryServiceTest {
    private final InMemoryProductRepository repository = new InMemoryProductRepository();
    private final InventoryService inventory = new InventoryService(repository);

    @Test
    void registersAndFindsAProductUsingTheExistingRepository() throws Exception {
        Product product = inventory.addProduct("Талх", "001", "1200.50", "Хүнс");

        assertSame(product, inventory.findProduct(Long.toString(product.getId())));
        assertEquals(1200.50, product.getPrice());
        assertEquals(0, product.getQuantity());
        assertEquals(3, inventory.calculateStock(Long.toString(product.getId()), "3"));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"  "})
    void rejectsMissingName(String name) {
        ValidationException error = assertThrows(ValidationException.class,
                () -> inventory.addProduct(name, "001", "100", "Хүнс"));

        assertEquals("Барааны нэр хоосон байж болохгүй!", error.getMessage());
        assertEquals(0, repository.findAll().size());
    }

    @ParameterizedTest
    @ValueSource(strings = {"-1", "0", "NaN", "Infinity"})
    void rejectsInvalidPrice(String price) {
        assertThrows(ValidationException.class, () -> inventory.addProduct("Талх", "001", price, "Хүнс"));

        assertEquals(0, repository.findAll().size());
    }

    @Test
    void preservesBarcodeUniqueness() throws ValidationException {
        inventory.addProduct("Талх", "001", "100", "Хүнс");

        ValidationException error = assertThrows(ValidationException.class,
                () -> inventory.addProduct("Талх", "001", "100", "Хүнс"));

        assertEquals("Ийм баркодтой бараа бүртгэлтэй байна!", error.getMessage());
        assertEquals(1, repository.findAll().size());
    }

    @Test
    void rejectsNegativeQuantity() throws ValidationException {
        Product product = inventory.addProduct("Талх", "001", "100", "Хүнс");

        ValidationException error = assertThrows(ValidationException.class,
                () -> inventory.calculateStock(Long.toString(product.getId()), "-1"));

        assertEquals("Барааны тоо ширхэг сөрөг байж болохгүй.", error.getMessage());
    }

    @Test
    void distinguishesMissingProductFromInvalidId() {
        assertThrows(ValidationException.class, () -> inventory.findProduct("0"));
        NotFoundException error = assertThrows(NotFoundException.class, () -> inventory.findProduct("99"));

        assertEquals("Хайсан бараа олдсонгүй.", error.getMessage());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"үгүй"})
    void rejectsInvalidNumericInput(String input) {
        ValidationException error = assertThrows(ValidationException.class,
                () -> inventory.addProduct("Талх", "001", input, "Хүнс"));

        assertEquals("Барааны үнийг тоогоор оруулна уу.", error.getMessage());
        assertThrows(ValidationException.class, () -> inventory.findProduct(input));
        assertThrows(ValidationException.class, () -> inventory.calculateStock("1", input));
    }
}
