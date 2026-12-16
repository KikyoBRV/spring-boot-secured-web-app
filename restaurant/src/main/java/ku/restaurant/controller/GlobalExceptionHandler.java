package ku.restaurant.controller;

import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.MalformedJwtException;
import io.jsonwebtoken.UnsupportedJwtException;
import io.jsonwebtoken.security.SignatureException;
import jakarta.persistence.EntityExistsException;
import jakarta.persistence.EntityNotFoundException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.FieldError;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.SortedSet;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * One place that decides what every error looks like.
 *
 * Clients only ever see short, generic messages (OWASP ASVS 16.5.1: no stack
 * traces, queries or other internals). The details go to the log instead.
 *
 * Exceptions thrown inside controllers reach this class automatically.
 * Exceptions thrown by security components that run BEFORE Spring MVC
 * (JwtAuthFilter, UnauthorizedEntryPointJwt, AccessDeniedHandlerJwt) are passed
 * in through Spring's HandlerExceptionResolver, so they end up here as well.
 */
@ControllerAdvice
public class GlobalExceptionHandler {

    Logger logger = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    // ---------- Input validation (400) ----------

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, String>> handleValidationExceptions(
            MethodArgumentNotValidException ex) {

        // A field can break several rules at once; keep every message,
        // sorted so the response is always the same for the same input.
        Map<String, SortedSet<String>> grouped = new TreeMap<>();
        for (FieldError error : ex.getBindingResult().getFieldErrors())
            grouped.computeIfAbsent(error.getField(), k -> new TreeSet<>())
                   .add(String.valueOf(error.getDefaultMessage()));

        Map<String, String> errors = new LinkedHashMap<>();
        grouped.forEach((field, messages) ->
                errors.put(field, String.join("; ", messages)));

        logger.warn("Input validation failed: {}", errors);

        return new ResponseEntity<>(errors, HttpStatus.BAD_REQUEST);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<String> handleUnreadableBody(
            HttpMessageNotReadableException ex) {
        // The exception text can echo client input, so it is not logged or returned
        logger.warn("Unreadable request body");
        return new ResponseEntity<>("Malformed JSON request", HttpStatus.BAD_REQUEST);
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<String> handleTypeMismatch(
            MethodArgumentTypeMismatchException ex) {
        logger.warn("Invalid value for parameter '{}'", ex.getName());
        return new ResponseEntity<>("Invalid value for parameter '" + ex.getName() + "'",
                                    HttpStatus.BAD_REQUEST);
    }

    // ---------- Entities (404 / 400 / 409) ----------

    @ExceptionHandler(EntityNotFoundException.class)
    public ResponseEntity<String> handleEntityNotFoundExceptions(
            EntityNotFoundException ex) {
        return new ResponseEntity<>(ex.getMessage(), HttpStatus.NOT_FOUND);
    }

    @ExceptionHandler(EntityExistsException.class)
    public ResponseEntity<String> handleEntityExistsExceptions(
            EntityExistsException ex) {
        return new ResponseEntity<>(ex.getMessage(), HttpStatus.BAD_REQUEST);
    }

    // Safety net for races, e.g. two requests creating the same unique value at once.
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<String> handleDataIntegrityViolation(
            DataIntegrityViolationException ex) {
        logger.warn("Data integrity violation: {}", ex.getClass().getSimpleName());
        return new ResponseEntity<>("The request conflicts with existing data",
                                    HttpStatus.CONFLICT);
    }

    // ---------- Authentication (401) and authorization (403) ----------

    // Wrong username or wrong password: the same generic message for both
    @ExceptionHandler(BadCredentialsException.class)
    public ResponseEntity<String> handleBadCredentialsExceptions(
            BadCredentialsException ex) {
        return new ResponseEntity<>(ex.getMessage(), HttpStatus.UNAUTHORIZED);
    }

    // Everything else that means "you are not authenticated":
    // no token, unknown user inside a token, disabled account, ...
    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<String> handleAuthenticationExceptions(
            AuthenticationException ex) {
        return new ResponseEntity<>("Unauthorized", HttpStatus.UNAUTHORIZED);
    }

    // Logged in, but the role is not allowed to do this
    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<String> handleAccessDeniedExceptions(
            AccessDeniedException ex) {
        return new ResponseEntity<>("Access denied", HttpStatus.FORBIDDEN);
    }

    // Thrown by JwtUtil / JwtAuthFilter. The client gets a short fixed message;
    // jjwt's own (more detailed) message is only written to the log.
    @ExceptionHandler(JwtException.class)
    public ResponseEntity<String> handleJwtExceptions(JwtException ex) {
        String message = switch (ex) {
            case ExpiredJwtException _ -> "JWT token is expired";
            case SignatureException _ -> "Invalid JWT signature";
            case MalformedJwtException _ -> "Invalid JWT token";
            case UnsupportedJwtException _ -> "JWT token is unsupported";
            default -> "Invalid JWT token";
        };
        logger.warn("{} ({})", message, clean(ex.getMessage()));
        return new ResponseEntity<>(message, HttpStatus.UNAUTHORIZED);
    }

    // ---------- Last resort (OWASP ASVS 16.5.4) ----------

    // Catches everything not handled above so that no stack trace or internal
    // detail ever reaches the client, and so that the error is still logged in full.
    @ExceptionHandler(Exception.class)
    public ResponseEntity<String> handleAllExceptions(Exception ex) {

        // Spring MVC's own exceptions (405 wrong method, 404 no such path,
        // 415 wrong content type, ...) already know their status: keep it.
        if (ex instanceof ErrorResponse errorResponse) {
            HttpStatusCode status = errorResponse.getStatusCode();
            HttpStatus known = HttpStatus.resolve(status.value());
            logger.warn("Request failed with status {} ({})",
                        status.value(), ex.getClass().getSimpleName());
            return ResponseEntity.status(status)
                                 .headers(errorResponse.getHeaders())
                                 .body(known != null ? known.getReasonPhrase() : "Error");
        }

        logger.error("Unexpected error", ex);
        return new ResponseEntity<>("Internal server error",
                                    HttpStatus.INTERNAL_SERVER_ERROR);
    }

    // Text that came from a client must not be able to forge log lines
    private static String clean(String text) {
        if (text == null)
            return "";
        String oneLine = text.replaceAll("[\\r\\n\\t]", " ");
        return oneLine.length() > 200 ? oneLine.substring(0, 200) + "..." : oneLine;
    }
}
