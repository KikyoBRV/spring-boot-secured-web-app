package ku.restaurant.controller;

import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.MalformedJwtException;
import io.jsonwebtoken.UnsupportedJwtException;
import io.jsonwebtoken.security.SignatureException;
import jakarta.persistence.EntityExistsException;
import jakarta.persistence.EntityNotFoundException;
import jakarta.servlet.http.HttpServletRequest;
import ku.restaurant.security.RevokedJwtException;
import ku.restaurant.service.GoogleLoginUnavailableException;
import ku.restaurant.util.LogSanitizer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.MessageSourceResolvable;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationServiceException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.InsufficientAuthenticationException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.FieldError;
import org.springframework.validation.method.ParameterValidationResult;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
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
 * traces, queries or other internals). The details go to the log instead, together
 * with where the request came from (method, path, client address), so an
 * investigator can follow what happened (ASVS 16.2.1).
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
            MethodArgumentNotValidException ex, HttpServletRequest request) {

        // A field can break several rules at once; keep every message,
        // sorted so the response is always the same for the same input.
        Map<String, SortedSet<String>> grouped = new TreeMap<>();
        for (FieldError error : ex.getBindingResult().getFieldErrors())
            grouped.computeIfAbsent(error.getField(), k -> new TreeSet<>())
                   .add(String.valueOf(error.getDefaultMessage()));

        Map<String, String> errors = new LinkedHashMap<>();
        grouped.forEach((field, messages) ->
                errors.put(field, String.join("; ", messages)));

        logger.error("JSON Input Error: {} ({})", errors, where(request));

        return new ResponseEntity<>(errors, HttpStatus.BAD_REQUEST);
    }

    // Same idea for request parameters / path variables that carry a constraint
    // (@Min, @Max, @Pattern ... on a controller method parameter), e.g. the pagination
    // parameters: the response says which parameter is wrong and why.
    @ExceptionHandler(HandlerMethodValidationException.class)
    public ResponseEntity<Map<String, String>> handleParameterValidationExceptions(
            HandlerMethodValidationException ex, HttpServletRequest request) {

        Map<String, SortedSet<String>> grouped = new TreeMap<>();
        for (ParameterValidationResult result : ex.getParameterValidationResults()) {
            String parameter = result.getMethodParameter().getParameterName();
            for (MessageSourceResolvable error : result.getResolvableErrors())
                grouped.computeIfAbsent(parameter == null ? "parameter" : parameter,
                                        k -> new TreeSet<>())
                       .add(String.valueOf(error.getDefaultMessage()));
        }

        Map<String, String> errors = new LinkedHashMap<>();
        grouped.forEach((parameter, messages) ->
                errors.put(parameter, String.join("; ", messages)));

        logger.error("Request Parameter Error: {} ({})", errors, where(request));

        return new ResponseEntity<>(errors, HttpStatus.BAD_REQUEST);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<String> handleUnreadableBody(
            HttpMessageNotReadableException ex, HttpServletRequest request) {
        // The exception text can echo client input, so it is not logged or returned
        logger.warn("Unreadable request body ({})", where(request));
        return new ResponseEntity<>("Malformed JSON request", HttpStatus.BAD_REQUEST);
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<String> handleTypeMismatch(
            MethodArgumentTypeMismatchException ex, HttpServletRequest request) {
        logger.warn("Invalid value for parameter '{}' ({})",
                    LogSanitizer.clean(ex.getName()), where(request));
        return new ResponseEntity<>("Invalid value for parameter '" + ex.getName() + "'",
                                    HttpStatus.BAD_REQUEST);
    }

    // ---------- Entities (404 / 400 / 409) ----------

    @ExceptionHandler(EntityNotFoundException.class)
    public ResponseEntity<String> handleEntityNotFoundExceptions(
            EntityNotFoundException ex, HttpServletRequest request) {
        logger.info("Not found: {} ({})", LogSanitizer.clean(ex.getMessage()), where(request));
        return new ResponseEntity<>(ex.getMessage(), HttpStatus.NOT_FOUND);
    }

    @ExceptionHandler(EntityExistsException.class)
    public ResponseEntity<String> handleEntityExistsExceptions(
            EntityExistsException ex, HttpServletRequest request) {
        logger.warn("Rejected, already exists: {} ({})",
                    LogSanitizer.clean(ex.getMessage()), where(request));
        return new ResponseEntity<>(ex.getMessage(), HttpStatus.BAD_REQUEST);
    }

    // Safety net for races, e.g. two requests creating the same unique value at once.
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<String> handleDataIntegrityViolation(
            DataIntegrityViolationException ex, HttpServletRequest request) {
        logger.warn("Data integrity violation: {} ({})",
                    ex.getClass().getSimpleName(), where(request));
        return new ResponseEntity<>("The request conflicts with existing data",
                                    HttpStatus.CONFLICT);
    }

    // ---------- Authentication (401) and authorization (403) ----------

    // Wrong username or wrong password: the same generic message for both.
    // Not logged here: AuthenticationEventListener already logs the failed login
    // and says whether it was the username or the password.
    @ExceptionHandler(BadCredentialsException.class)
    public ResponseEntity<String> handleBadCredentialsExceptions(
            BadCredentialsException ex) {
        return new ResponseEntity<>(ex.getMessage(), HttpStatus.UNAUTHORIZED);
    }

    // A failure INSIDE the authentication machinery, for example the user's record could not be
    // loaded or decrypted. Spring wraps those in an AuthenticationServiceException, which is
    // still an AuthenticationException, so without this handler it would be reported as a
    // plain 401 and the real cause would never be logged. It is a server problem, not a wrong
    // password: the login is refused (fail closed), but as a 500 with the cause in the log.
    @ExceptionHandler(AuthenticationServiceException.class)
    public ResponseEntity<String> handleAuthenticationServiceExceptions(
            AuthenticationServiceException ex, HttpServletRequest request) {
        logger.error("Authentication could not be completed ({})", where(request), ex);
        return new ResponseEntity<>("Internal server error",
                                    HttpStatus.INTERNAL_SERVER_ERROR);
    }

    // Everything else that means "you are not authenticated":
    // no token, unknown user inside a token, disabled account, ...
    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<String> handleAuthenticationExceptions(
            AuthenticationException ex, HttpServletRequest request) {
        // "No login at all" is already in the access control log
        // (AuthorizationEventListener), so only the other cases are logged here.
        if (!(ex instanceof InsufficientAuthenticationException))
            logger.warn("Authentication failed: {} ({})",
                        ex.getClass().getSimpleName(), where(request));
        return new ResponseEntity<>("Unauthorized", HttpStatus.UNAUTHORIZED);
    }

    // Logged in, but the role is not allowed to do this.
    // Not logged here: AuthorizationEventListener already logs the denial together
    // with the user's roles.
    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<String> handleAccessDeniedExceptions(
            AccessDeniedException ex) {
        return new ResponseEntity<>("Access denied", HttpStatus.FORBIDDEN);
    }

    // Thrown by JwtUtil / JwtCookieAuthFilter. The client gets a short fixed message;
    // jjwt's own (more detailed) message is only written to the log.
    // (The token itself is never logged: ASVS 16.2.5.)
    @ExceptionHandler(JwtException.class)
    public ResponseEntity<String> handleJwtExceptions(JwtException ex,
                                                      HttpServletRequest request) {
        String message = switch (ex) {
            case ExpiredJwtException _ -> "JWT token is expired";
            case RevokedJwtException _ -> "JWT token is no longer valid";
            case SignatureException _ -> "Invalid JWT signature";
            case MalformedJwtException _ -> "Invalid JWT token";
            case UnsupportedJwtException _ -> "JWT token is unsupported";
            default -> "Invalid JWT token";
        };
        logger.warn("{} ({}) ({})", message, LogSanitizer.clean(ex.getMessage()), where(request));
        return new ResponseEntity<>(message, HttpStatus.UNAUTHORIZED);
    }

    // Google login is switched off, or Google's servers could not be reached (ASVS 16.5.2:
    // an external service failing must not break the rest of the application). Password login
    // keeps working. The message is one of our own fixed texts.
    @ExceptionHandler(GoogleLoginUnavailableException.class)
    public ResponseEntity<String> handleGoogleLoginUnavailable(
            GoogleLoginUnavailableException ex, HttpServletRequest request) {
        if (ex.getCause() == null)
            logger.warn("{} ({})", ex.getMessage(), where(request));
        else
            logger.error("{} ({})", ex.getMessage(), where(request), ex);
        return new ResponseEntity<>(ex.getMessage(), HttpStatus.SERVICE_UNAVAILABLE);
    }

    // ---------- Last resort (OWASP ASVS 16.5.4) ----------

    // Catches everything not handled above so that no stack trace or internal
    // detail ever reaches the client, and so that the error is still logged in full.
    @ExceptionHandler(Exception.class)
    public ResponseEntity<String> handleAllExceptions(Exception ex,
                                                      HttpServletRequest request) {

        // Spring MVC's own exceptions (405 wrong method, 404 no such path,
        // 415 wrong content type, ...) already know their status: keep it.
        if (ex instanceof ErrorResponse errorResponse) {
            HttpStatusCode status = errorResponse.getStatusCode();
            HttpStatus known = HttpStatus.resolve(status.value());
            logger.warn("Request failed with status {} [{}] ({})",
                        status.value(), ex.getClass().getSimpleName(), where(request));
            return ResponseEntity.status(status)
                                 .headers(errorResponse.getHeaders())
                                 .body(known != null ? known.getReasonPhrase() : "Error");
        }

        // The full stack trace goes to the log (and only there)
        logger.error("Unexpected error ({})", where(request), ex);
        return new ResponseEntity<>("Internal server error",
                                    HttpStatus.INTERNAL_SERVER_ERROR);
    }

    // "Where" part of a log line: what was requested and from which address.
    // Client-controlled text is cleaned so it cannot forge extra log lines.
    private static String where(HttpServletRequest request) {
        return LogSanitizer.clean(request.getMethod() + " " + request.getRequestURI())
               + " from " + LogSanitizer.clean(request.getRemoteAddr());
    }
}
