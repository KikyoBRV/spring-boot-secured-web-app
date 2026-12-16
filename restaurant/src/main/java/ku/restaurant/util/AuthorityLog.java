package ku.restaurant.util;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.FactorGrantedAuthority;

import java.util.List;

/**
 * Turns the authorities of an authentication into the two lists the logs show.
 *
 * Spring Security 7 mixes two kinds of "authority" in one collection:
 *   - roles, such as ROLE_USER (what the person is ALLOWED to do), and
 *   - factors, such as FACTOR_PASSWORD (HOW the person proved who they are).
 * A log that calls both of them "roles" would be misleading, so they are split here.
 */
public final class AuthorityLog {

    private AuthorityLog() {
    }

    // ROLE_USER, ROLE_ADMIN, ... (ROLE_ANONYMOUS when nobody is logged in)
    public static List<String> roles(Authentication authentication) {
        if (authentication == null)
            return List.of();
        return authentication.getAuthorities().stream()
                .filter(authority -> !(authority instanceof FactorGrantedAuthority))
                .map(GrantedAuthority::getAuthority)
                .sorted()
                .toList();
    }

    // PASSWORD, ... : the type of authentication that was used (OWASP ASVS 16.3.1)
    public static List<String> factors(Authentication authentication) {
        if (authentication == null)
            return List.of();
        return authentication.getAuthorities().stream()
                .filter(authority -> authority instanceof FactorGrantedAuthority)
                .map(GrantedAuthority::getAuthority)
                .map(name -> name.startsWith("FACTOR_") ? name.substring("FACTOR_".length()) : name)
                .sorted()
                .toList();
    }
}
