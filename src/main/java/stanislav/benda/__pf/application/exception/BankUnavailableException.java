package stanislav.benda.__pf.application.exception;

public class BankUnavailableException extends RuntimeException {
    public BankUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
