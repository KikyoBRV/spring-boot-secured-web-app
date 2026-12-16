package ku.restaurant.security;

import org.springframework.beans.factory.annotation.Autowired;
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
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.WebSecurityCustomizer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

import java.util.function.Supplier;

@Configuration
public class SecurityConfig {

    private UnauthorizedEntryPointJwt unauthorizedHandler;
    private AccessDeniedHandlerJwt accessDeniedHandler;

    @Autowired
    public SecurityConfig(UnauthorizedEntryPointJwt unauthorizedHandler,
                          AccessDeniedHandlerJwt accessDeniedHandler) {
        this.unauthorizedHandler = unauthorizedHandler;
        this.accessDeniedHandler = accessDeniedHandler;
    }

    @Bean
    public JwtAuthFilter authenticationJwtTokenFilter() {
        return new JwtAuthFilter();
    }

    @Bean
    public AuthenticationManager authenticationManager(
            AuthenticationConfiguration authenticationConfiguration
    ) throws Exception {
        return authenticationConfiguration.getAuthenticationManager();
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
            // Disable CSRF (not needed for stateless JWT)
            .csrf(csrf -> csrf.disable())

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
                    // Our public endpoints
                    .requestMatchers("/api/auth/**").permitAll()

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

        // Add the JWT Token filter
        http.addFilterBefore(authenticationJwtTokenFilter(),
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
