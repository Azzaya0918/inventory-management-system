package mn.inventory.exception;

public final class DatabaseException extends AppException {
    public DatabaseException(Throwable cause) {
        super("Мэдээллийн сантай ажиллахад алдаа гарлаа. Дахин оролдоно уу.", cause);
    }
}
