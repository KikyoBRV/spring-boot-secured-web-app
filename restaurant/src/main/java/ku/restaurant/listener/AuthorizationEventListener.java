package ku.restaurant.listener;

import jakarta.servlet.http.HttpServletRequest;
import ku.restaurant.util.AuthorityLog;
import ku.restaurant.util.LogSanitizer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.security.authorization.event.AuthorizationDeniedEvent;
import org.springframework.security.authorization.event.AuthorizationEvent;
import org.springframework.security.authorization.event.AuthorizationGrantedEvent;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.access.intercept.RequestAuthorizationContext;
import org.springframework.stereotype.Component;

/**
 * Access control log (Lab 5 homework, OWASP ASVS 16.3.2).
 *
 * Every time Spring Security decides whether a request may reach an endpoint it
 * publishes an event (see authorizationEventPublisher in SecurityConfig). We log who
 * asked (username and ROLES), for what, and the decision:
 *   - denied  -> WARN  (always visible; this is the security-relevant one)
 *   - granted -> DEBUG (very chatty, so hidden unless the level is turned up)
 */
@Component
public class AuthorizationEventListener {

    Logger logger =
            LoggerFactory.getLogger(AuthorizationEventListener.class);

    @EventListener
    public void onDenied(AuthorizationDeniedEvent<?> event) {
        logger.warn("Access DENIED: user={} roles={} request={}",
                    username(event), AuthorityLog.roles(authentication(event)), request(event));
    }

    @EventListener
    public void onGranted(AuthorizationGrantedEvent<?> event) {
        // isDebugEnabled() avoids building the message when it would be thrown away
        if (logger.isDebugEnabled())
            logger.debug("Access granted: user={} roles={} request={}",
                         username(event), AuthorityLog.roles(authentication(event)), request(event));
    }

    private String username(AuthorizationEvent event) {
        Authentication authentication = authentication(event);
        return authentication == null ? "unknown"
                                      : LogSanitizer.clean(authentication.getName());
    }

    // What was requested and from where. The text comes from the client, so it is cleaned.
    private String request(AuthorizationEvent event) {
        HttpServletRequest request = null;
        if (event.getObject() instanceof RequestAuthorizationContext context)
            request = context.getRequest();
        else if (event.getObject() instanceof HttpServletRequest httpRequest)
            request = httpRequest;

        if (request == null)
            return event.getObject() == null ? "unknown"
                                             : event.getObject().getClass().getSimpleName();

        return LogSanitizer.clean(request.getMethod() + " " + request.getRequestURI())
               + " from " + LogSanitizer.clean(request.getRemoteAddr());
    }

    private Authentication authentication(AuthorizationEvent event) {
        try {
            return event.getAuthentication().get();
        } catch (RuntimeException e) {
            // no authentication in the security context at all
            return null;
        }
    }
}
