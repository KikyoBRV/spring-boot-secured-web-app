package ku.restaurant.security;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authorization.AuthorizationEventPublisher;
import org.springframework.security.authorization.AuthorizationResult;
import org.springframework.security.authorization.event.AuthorizationDeniedEvent;
import org.springframework.security.authorization.event.AuthorizationGrantedEvent;
import org.springframework.security.core.Authentication;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.WebSecurityCustomizer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter;

import java.util.function.Supplier;

@Configuration
public class SecurityConfig {

    // Name of the login cookie. It lives here so every class that needs it (the filter,
    // login, logout) uses the same constant. "__Host-" makes the browser enforce
    // Secure + Path=/ + no Domain on it (see AuthCookies).
    public static final String AUTH_COOKIE_NAME = "__Host-token";

    private UnauthorizedEntryPointJwt unauthorizedHandler;
    private AccessDeniedHandlerJwt accessDeniedHandler;

    @Autowired
    public SecurityConfig(UnauthorizedEntryPointJwt unauthorizedHandler,
                          AccessDeniedHandlerJwt accessDeniedHandler) {
        this.unauthorizedHandler = unauthorizedHandler;
        this.accessDeniedHandler = accessDeniedHandler;
    }

    // Spring Boot would also add every Filter bean to the web server's own filter chain,
    // so JwtCookieAuthFilter would run twice and on paths Spring Security does not protect.
    // It must only run inside the security filter chain (added in securityFilterChain below).
    @Bean
    public FilterRegistrationBean<JwtCookieAuthFilter> jwtCookieAuthFilterRegistration(
            JwtCookieAuthFilter jwtCookieAuthFilter) {
        FilterRegistrationBean<JwtCookieAuthFilter> registration =
                new FilterRegistrationBean<>(jwtCookieAuthFilter);
        registration.setEnabled(false);
        return registration;
    }

    @Bean
    public AuthenticationManager authenticationManager(
            AuthenticationConfiguration authenticationConfiguration
    ) throws Exception {
        return authenticationConfiguration.getAuthenticationManager();
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http,
                                                   JwtCookieAuthFilter jwtCookieAuthFilter) throws Exception {
        http
            // CORS: only the frontend origin listed in CorsConfig may read responses.
            // (Spring Security picks up the CorsConfigurationSource bean.)
            .cors(Customizer.withDefaults())

            // CSRF protection is switched off because there is no server session. The JWT is
            // now in a cookie, which a browser attaches by itself, so this is only safe because:
            //  - the cookie is SameSite=Strict (the browser does not send it on requests started
            //    from another site),
            //  - the API only accepts JSON bodies (a plain HTML form cannot send those), and
            //  - CORS only lets the known frontend origin send credentialed requests.
            .csrf(csrf -> csrf.disable())

            // Response headers. Spring Security already adds Cache-Control (no-store),
            // X-Content-Type-Options, X-Frame-Options: DENY, X-XSS-Protection: 0 and, on HTTPS,
            // Strict-Transport-Security. Added here: a Content-Security-Policy that allows nothing
            // (this API only sends JSON), and no Referer header to other sites.
            .headers(headers -> headers
                .contentSecurityPolicy(csp ->
                    csp.policyDirectives("default-src 'none'; frame-ancestors 'none'"))
                .referrerPolicy(referrer ->
                    referrer.policy(ReferrerPolicyHeaderWriter.ReferrerPolicy.NO_REFERRER))
            )

            // Set session management to stateless
            .sessionManagement(sessionMnt ->
                sessionMnt.sessionCreationPolicy(SessionCreationPolicy.STATELESS)
            )

            // Not logged in -> 401, logged in but not allowed -> 403
            // (both answered through GlobalExceptionHandler)
            .exceptionHandling(exceptionHandling ->
                exceptionHandling
                    .authenticationEntryPoint(unauthorizedHandler)
                    .accessDeniedHandler(accessDeniedHandler)
            )

            // Set permissions on endpoints
            .authorizeHttpRequests(authorizeRequests ->
                authorizeRequests
                    // Our public endpoints. Listed one by one (and POST only) instead of
                    // "/api/auth/**", so /api/auth/me needs a login and anything added under
                    // /api/auth later is protected until someone decides otherwise.
                    // Logout is public so a stale or expired cookie can still be cleared.
                    .requestMatchers(HttpMethod.POST, "/api/auth/signup", "/api/auth/login",
                                     "/api/auth/google", "/api/auth/logout").permitAll()
                    .requestMatchers(HttpMethod.GET, "/api/auth/me").authenticated()

                    // Role-based endpoints (RBAC):
                    // users and admins may read, only admins may change data.
                    // Every pattern ends with "/**" so it also covers sub-paths such as
                    // DELETE /api/restaurants/{id}. (A pattern of exactly "/api/restaurants"
                    // would not match that URL and would let any logged-in user delete.)
                    .requestMatchers(HttpMethod.GET, "/api/restaurants/**").hasAnyAuthority("ROLE_USER", "ROLE_ADMIN")
                    .requestMatchers(HttpMethod.POST, "/api/restaurants/**").hasAuthority("ROLE_ADMIN")
                    .requestMatchers(HttpMethod.PUT, "/api/restaurants/**").hasAuthority("ROLE_ADMIN")
                    .requestMatchers(HttpMethod.DELETE, "/api/restaurants/**").hasAuthority("ROLE_ADMIN")
                    // any other method on these URLs (PATCH, ...) is admin-only too,
                    // so a method added later is never open to normal users by accident
                    .requestMatchers("/api/restaurants/**").hasAuthority("ROLE_ADMIN")
                    .requestMatchers("/admin/**").hasAuthority("ROLE_ADMIN")

                    // All other endpoints require authentication
                    .anyRequest().authenticated()
            );

        // Add the JWT cookie filter (Lab 8: replaces the Bearer-header filter)
        http.addFilterBefore(jwtCookieAuthFilter,
                             UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }

    // Makes Spring Security publish an event for EVERY access decision, which
    // listener/AuthorizationEventListener turns into the access control log (Lab 5).
    // Spring's own publisher only reports DENIED decisions, so this one reports both:
    // a granted decision becomes an AuthorizationGrantedEvent, a denied one an AuthorizationDeniedEvent.
    @Bean
    public AuthorizationEventPublisher authorizationEventPublisher(
            ApplicationEventPublisher applicationEventPublisher) {
        return new AuthorizationEventPublisher() {
            @Override
            public <T> void publishAuthorizationEvent(Supplier<Authentication> authentication,
                                                      T object,
                                                      AuthorizationResult result) {
                if (result == null)
                    return;
                if (result.isGranted())
                    applicationEventPublisher.publishEvent(
                            new AuthorizationGrantedEvent<>(authentication, object, result));
                else
                    applicationEventPublisher.publishEvent(
                            new AuthorizationDeniedEvent<>(authentication, object, result));
            }
        };
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        // Argon2id with the OWASP recommended minimum:
        // 19 MiB memory, 2 iterations, 1 parallelism.
        // (defaultsForSpringSecurity_v5_8() only uses 16 MiB, below that minimum.)
        // Arguments: saltLength, hashLength, parallelism, memory (KiB), iterations
        return new Argon2PasswordEncoder(16, 32, 1, 19 * 1024, 2);
    }

    // For testing with H2 only, so it exists only in the "test" profile
    // (the lab says to remove it when using MySQL or PostgreSQL).
    @Bean
    @Profile("test")
    public WebSecurityCustomizer webSecurityCustomizer() {
        return (web) -> web.ignoring()
                           .requestMatchers("/h2-console/**");
    }
}
