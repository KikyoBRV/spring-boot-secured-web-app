package ku.restaurant.security;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.WebSecurityCustomizer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

@Configuration
public class SecurityConfig {

    private UnauthorizedEntryPointJwt unauthorizedHandler;

    @Autowired
    public SecurityConfig(UnauthorizedEntryPointJwt unauthorizedHandler) {
        this.unauthorizedHandler = unauthorizedHandler;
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

            // Set unauthorized requests exception handler
            .exceptionHandling(exceptionHandling ->
                exceptionHandling.authenticationEntryPoint(unauthorizedHandler)
            )

            // Set permissions on endpoints
            .authorizeHttpRequests(authorizeRequests ->
                authorizeRequests
                    // Our public endpoints
                    .requestMatchers("/api/auth/**").permitAll()

                    // All other endpoints require authentication
                    .anyRequest().authenticated()
            );

        // Add the JWT Token filter
        http.addFilterBefore(authenticationJwtTokenFilter(),
                             UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        // Argon2id with the OWASP recommended minimum:
        // 19 MiB memory, 2 iterations, 1 parallelism.
        // (defaultsForSpringSecurity_v5_8() only uses 16 MiB, below that minimum.)
        // Arguments: saltLength, hashLength, parallelism, memory (KiB), iterations
        return new Argon2PasswordEncoder(16, 32, 1, 19 * 1024, 2);
    }

    // For testing with H2 only. Remove this when using MySQL or PostgreSQL.
    @Bean
    public WebSecurityCustomizer webSecurityCustomizer() {
        return (web) -> web.ignoring()
                           .requestMatchers("/h2-console/**");
    }
}
