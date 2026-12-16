package ku.restaurant.listener;

import ku.restaurant.service.UserService;
import ku.restaurant.util.AuthorityLog;
import ku.restaurant.util.LogSanitizer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.event.EventListener;
import org.springframework.security.authentication.event.AuthenticationFailureBadCredentialsEvent;
import org.springframework.security.authentication.event.AuthenticationSuccessEvent;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Component;

import java.time.Instant;

/**
 * Logs every login attempt (OWASP ASVS 16.3.1).
 *
 * The client only ever sees the generic message "Bad credentials", but the log says
 * exactly what went wrong, so an investigator can tell a mistyped password from a
 * guessed username.
 */
@Component
public class AuthenticationEventListener {

    Logger logger =
            LoggerFactory.getLogger(AuthenticationEventListener.class);

    private UserService userService;

    @Autowired
    public AuthenticationEventListener(UserService userService) {
        this.userService = userService;
    }

    @EventListener
    public void onSuccess(AuthenticationSuccessEvent event) {
        UserDetails user = (UserDetails) event.getAuthentication().getPrincipal();

        // The roles of the person who has just signed in (Lab 5 homework),
        // and how they proved who they are (the authentication "factor")
        logger.info("{} has successfully logged in at {} with roles {} using {}",
                    LogSanitizer.clean(user.getUsername()), Instant.now(),
                    AuthorityLog.roles(event.getAuthentication()),
                    AuthorityLog.factors(event.getAuthentication()));
    }

    @EventListener
    public void onFailure(AuthenticationFailureBadCredentialsEvent event) {
        String username = String.valueOf(event.getAuthentication().getPrincipal());

        if (userService.userExists(username))
            // The username is a real account, so it is safe and useful to log it
            logger.warn("Failed login attempt [incorrect PASSWORD] for username '{}'",
                        LogSanitizer.clean(username));
        else
            // Not logged on purpose: when the username does not exist, people sometimes
            // type their password into that field, and passwords must never reach a
            // log (OWASP ASVS 16.2.5).
            logger.warn("Failed login attempt [incorrect USERNAME]");
    }
}
