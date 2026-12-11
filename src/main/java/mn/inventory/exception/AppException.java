package mn.inventory.exception;

public abstract class AppException extends Exception {
    protected AppException(String message) {
        super(message);
    }

    protected AppException(String message, Throwable cause) {
        super(message, cause);
    }
}
