package ku.restaurant.security;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseCookie;
import org.springframework.web.util.WebUtils;

import java.time.Duration;

/**
 * The login cookie, built in ONE place so the filter, login and logout cannot disagree.
 *
 * Attributes (OWASP ASVS 3.3):
 *  - "__Host-" name prefix: the browser only accepts the cookie if it is Secure, has Path=/
 *    and has NO Domain attribute, so it can never be set by, or shared with, another host (3.3.3).
 *  - HttpOnly: JavaScript cannot read the token, so an XSS bug cannot steal it (3.3.4).
 *  - Secure: only ever sent over HTTPS (3.3.1).
 *  - SameSite=Strict: not sent on requests started from another site (3.3.2, helps against CSRF).
 *  - Max-Age equal to the token lifetime.
 */
public final class AuthCookies {

    private AuthCookies() {
    }

    // The token inside the login cookie, or null when the request has none
    public static String readToken(HttpServletRequest request) {
        Cookie cookie = WebUtils.getCookie(request, SecurityConfig.AUTH_COOKIE_NAME);
        return cookie == null ? null : cookie.getValue();
    }

    // Set-Cookie value that stores the token in the browser
    public static String create(String token, Duration lifetime) {
        return base(token).maxAge(lifetime).build().toString();
    }

    // Set-Cookie value that makes the browser delete the cookie (it expires immediately).
    // It must repeat the same name, path and attributes, otherwise the browser keeps the old one.
    public static String clear() {
        return base("").maxAge(0).build().toString();
    }

    private static ResponseCookie.ResponseCookieBuilder base(String value) {
        return ResponseCookie.from(SecurityConfig.AUTH_COOKIE_NAME, value)
                .httpOnly(true)
                .secure(true)
                .path("/")
                .sameSite("Strict");
    }
}
