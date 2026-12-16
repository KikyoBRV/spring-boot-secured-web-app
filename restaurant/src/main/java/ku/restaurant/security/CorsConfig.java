package ku.restaurant.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.List;

/**
 * CORS (Lab 8): the frontend runs on another ORIGIN (https://localhost:3001) than the API
 * (https://localhost:8443). Browsers block a page from reading responses from another origin
 * unless the API says that origin is allowed. This class is that allow-list.
 *
 * CORS is not a firewall: it only controls what a browser lets a web page read. Requests from
 * curl or any other program are unaffected, so authentication and authorization still do the real work.
 */
@Configuration
public class CorsConfig {

    // From application.properties (app.cors.allowed-origins). Exact origins only.
    @Value("${app.cors.allowed-origins}")
    private List<String> allowedOrigins;

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        // With cookies ("credentials") a wildcard origin is forbidden by browsers, and would be
        // unsafe anyway. Refuse to start rather than silently allow every website.
        for (String origin : allowedOrigins)
            if (origin.isBlank() || origin.contains("*"))
                throw new IllegalStateException(
                        "app.cors.allowed-origins must list exact origins, such as https://localhost:3001");

        CorsConfiguration config = new CorsConfiguration();

        // Allow sending credentials like cookies
        config.setAllowCredentials(true);

        // Only the frontend we know about
        config.setAllowedOrigins(allowedOrigins);

        // Only what the frontend needs. The JWT is in a cookie now, so no Authorization header.
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE"));
        config.setAllowedHeaders(List.of("Content-Type", "Accept"));

        // Browsers never let JavaScript read Set-Cookie anyway (and the cookie is HttpOnly);
        // listed to match the lab.
        config.setExposedHeaders(List.of("Set-Cookie"));

        // Let the browser remember the answer to a preflight request for an hour
        config.setMaxAge(3600L);

        // Apply this configuration to the API paths
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", config);
        return source;
    }
}
