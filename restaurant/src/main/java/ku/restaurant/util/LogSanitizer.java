package ku.restaurant.util;

/**
 * Makes text that came from a client safe to put in a log line.
 *
 * A client could put line breaks in a username, URL or token so that one request
 * writes several log lines and one of them looks like a genuine event (log forging,
 * OWASP ASVS 16.4.1). Control characters are therefore replaced and long text is cut.
 */
public final class LogSanitizer {

    private static final int MAX_LENGTH = 200;

    private LogSanitizer() {
    }

    public static String clean(Object value) {
        if (value == null)
            return "";
        String text = value.toString().replaceAll("[\\p{Cntrl}]", " ");
        return text.length() > MAX_LENGTH ? text.substring(0, MAX_LENGTH) + "..." : text;
    }
}
