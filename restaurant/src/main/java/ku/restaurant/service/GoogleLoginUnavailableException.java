package ku.restaurant.service;

// Google login cannot be done right now: it is not configured, or Google could not be reached.
// GlobalExceptionHandler turns it into a 503. The message is safe to show to the client.
public class GoogleLoginUnavailableException extends RuntimeException {

    public GoogleLoginUnavailableException(String message) {
        super(message);
    }

    public GoogleLoginUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
