package ku.restaurant.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import ku.restaurant.service.CustomUserDetailsService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatchers;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerExceptionResolver;

import java.io.IOException;

import static org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher.pathPattern;

/**
 * Lab 8: the same JWT check as before, but the token is taken from the HttpOnly login
 * cookie instead of an "Authorization: Bearer" header (a browser's JavaScript can no longer
 * see the token, so the browser attaches it by itself).
 */
@Component
public class JwtCookieAuthFilter extends OncePerRequestFilter {

    // Requests that must work WITHOUT a valid login, so an old or broken cookie must not get
    // in the way: signing up, logging in, and logging out (which has to be able to clear a
    // stale cookie), and logging in with Google. Matched the same way Spring Security matches the rules in SecurityConfig.
    private static final RequestMatcher NO_TOKEN_REQUESTS = RequestMatchers.anyOf(
            pathPattern(HttpMethod.POST, "/api/auth/login"),
            pathPattern(HttpMethod.POST, "/api/auth/signup"),
            pathPattern(HttpMethod.POST, "/api/auth/google"),
            pathPattern(HttpMethod.POST, "/api/auth/logout"));

    @Autowired
    private JwtUtil jwtUtils;

    @Autowired
    private CustomUserDetailsService userDetailsService;

    // This filter runs before Spring MVC, so @ControllerAdvice is not reached
    // on its own. Spring's HandlerExceptionResolver is the bridge: it runs the
    // matching @ExceptionHandler method of GlobalExceptionHandler.
    @Autowired
    @Qualifier("handlerExceptionResolver")
    private HandlerExceptionResolver exceptionResolver;

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        // CORS preflight requests never carry cookies; they are answered by the CORS filter
        return HttpMethod.OPTIONS.matches(request.getMethod())
               || NO_TOKEN_REQUESTS.matches(request);
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {

        try {
            String token = AuthCookies.readToken(request);

            // validateJwtToken throws a JwtException when the token is not valid
            if (token != null && jwtUtils.validateJwtToken(token)) {

                String username = jwtUtils.getUsernameFromToken(token);
                UserDetails userDetails = userDetailsService.loadUserByUsername(username);
                UsernamePasswordAuthenticationToken auth =
                        new UsernamePasswordAuthenticationToken(
                                userDetails,
                                null,
                                userDetails.getAuthorities()
                        );

                auth.setDetails(new WebAuthenticationDetailsSource()
                                        .buildDetails(request));
                SecurityContextHolder.getContext()
                                     .setAuthentication(auth);
            }
        } catch (Exception e) {
            // Invalid / expired / revoked token, or a user that no longer exists:
            // GlobalExceptionHandler writes the 401 response. Do not continue the chain.
            SecurityContextHolder.clearContext();
            exceptionResolver.resolveException(request, response, null, e);
            return;
        }

        // No cookie at all, or a valid one: carry on. Requests that still have no
        // authentication are rejected with 401 further down the chain.
        filterChain.doFilter(request, response);
    }
}
