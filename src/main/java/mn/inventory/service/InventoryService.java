package mn.inventory.service;

import mn.inventory.StockCalculator;
import mn.inventory.exception.NotFoundException;
import mn.inventory.exception.ValidationException;
import mn.inventory.model.Product;
import mn.inventory.repository.ProductRepository;

public final class InventoryService {
    private final ProductRepository repository;
    private final ProductService productService;

    public InventoryService(ProductRepository repository) {
        this.repository = repository;
        this.productService = new ProductService(repository);
    }

    public Product addProduct(String name, String barcode, String priceInput, String category)
            throws ValidationException {
        double price;
        try {
            price = Double.parseDouble(priceInput == null ? "" : priceInput.strip());
        } catch (NumberFormatException e) {
            throw new ValidationException("Барааны үнийг тоогоор оруулна уу.", e);
        }

        if (!Double.isFinite(price)) {
            throw new ValidationException("Барааны үнэ төгсгөлөг тоо байх ёстой.");
        }
        if (barcode == null) {
            throw new ValidationException("Барааны баркодыг оруулна уу.");
        }
        try {
            return productService.addProduct(name, barcode, price, category);
        } catch (IllegalArgumentException e) {
            throw new ValidationException(e.getMessage(), e);
        }
    }

    public Product findProduct(String idInput) throws ValidationException, NotFoundException {
        long id;
        try {
            id = Long.parseLong(idInput == null ? "" : idInput.strip());
        } catch (NumberFormatException e) {
            throw new ValidationException("Барааны ID-г бүхэл тоогоор оруулна уу.", e);
        }
        if (id <= 0) {
            throw new ValidationException("Барааны ID 0-ээс их байх ёстой.");
        }
        return repository.findAll().stream()
                .filter(product -> product.getId() == id)
                .findFirst()
                .orElseThrow(NotFoundException::new);
    }

    public int calculateStock(String idInput, String quantityInput)
            throws ValidationException, NotFoundException {
        int quantity;
        try {
            quantity = Integer.parseInt(quantityInput == null ? "" : quantityInput.strip());
        } catch (NumberFormatException e) {
            throw new ValidationException("Барааны тоо ширхэгийг бүхэл тоогоор оруулна уу.", e);
        }
        Product product = findProduct(idInput);
        try {
            int total = StockCalculator.sum(product.getQuantity(), quantity);
            if (total < 0) {
                throw new ValidationException("Нийт тоо ширхэг зөвшөөрөгдөх дээд хэмжээнээс хэтэрсэн.");
            }
            return total;
        } catch (IllegalArgumentException e) {
            throw new ValidationException("Барааны тоо ширхэг сөрөг байж болохгүй.", e);
        }
    }
}
