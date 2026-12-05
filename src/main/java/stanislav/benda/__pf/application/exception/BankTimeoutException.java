package stanislav.benda.__pf.application.exception;

public class BankTimeoutException extends RuntimeException {
    public BankTimeoutException(String message, Throwable cause) {
        super(message, cause);
    }
}
