package ku.restaurant.controller;

import io.jsonwebtoken.JwtException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import ku.restaurant.dto.LoginRequest;
import ku.restaurant.dto.SignupRequest;
import ku.restaurant.dto.UserInfoResponse;
import ku.restaurant.security.AuthCookies;
import ku.restaurant.security.JwtUtil;
import ku.restaurant.service.UserService;
import ku.restaurant.util.AuthorityLog;
import ku.restaurant.util.LogSanitizer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;
import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class AuthenticationController {

    Logger logger = LoggerFactory.getLogger(AuthenticationController.class);

    private UserService userService;
    private AuthenticationManager authenticationManager;
    private JwtUtil jwtUtils;

    @Autowired
    public AuthenticationController(UserService userService,
                                    AuthenticationManager authenticationManager,
                                    JwtUtil jwtUtils) {
        this.userService = userService;
        this.authenticationManager = authenticationManager;
        this.jwtUtils = jwtUtils;
    }

    // A wrong username or password makes authenticate() throw
    // BadCredentialsException, which GlobalExceptionHandler turns into a 401.
    // On success the token is NOT returned in the body: it is placed in an HttpOnly cookie
    // (see AuthCookies), so JavaScript in the browser can never read it.
    @PostMapping("/login")
    public ResponseEntity<?> authenticateUser(@Valid @RequestBody LoginRequest request) {

        Authentication authentication =
                authenticationManager.authenticate(
                        new UsernamePasswordAuthenticationToken(
                                request.getUsername(),
                                request.getPassword()
                        )
                );
        UserDetails userDetails =
                        (UserDetails) authentication.getPrincipal();

        String token = jwtUtils.generateToken(userDetails.getUsername());

        // The cookie lives exactly as long as the token
        String cookie = AuthCookies.create(token, Duration.ofMillis(jwtUtils.getExpirationMs()));

        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, cookie)
                .body(Map.of("message", "Successfully logged in"));
    }

    // A taken username makes createUser() throw EntityExistsException,
    // which GlobalExceptionHandler turns into a 400.
    @PostMapping("/signup")
    public ResponseEntity<String> registerUser(@Valid @RequestBody SignupRequest request) {

        userService.createUser(request);
        return ResponseEntity.ok("User registered successfully!");
    }

    // The browser cannot read the HttpOnly cookie, so the frontend asks the server who is logged in.
    // JwtCookieAuthFilter has already checked the cookie; without a valid one the request never
    // gets here (401).
    @GetMapping("/me")
    public UserInfoResponse me(Authentication authentication) {
        String role = AuthorityLog.roles(authentication).stream().findFirst().orElse(null);
        return new UserInfoResponse(authentication.getName(), role);
    }

    // Logout: stop accepting the token, then tell the browser to delete the cookie.
    // It always succeeds, even when the cookie is missing, expired or invalid
    // ("already logged out"), so a stale cookie can always be cleared.
    @PostMapping("/logout")
    public ResponseEntity<String> logout(HttpServletRequest request) {
        String token = AuthCookies.readToken(request);

        if (token != null) {
            try {
                String username = jwtUtils.invalidateToken(token);
                logger.info("{} logged out", LogSanitizer.clean(username));
            } catch (JwtException e) {
                // nothing to invalidate: the token was already expired or not valid
                logger.info("Logout with a token that was no longer valid");
            }
        }

        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, AuthCookies.clear())
                .body("Logged out");
    }
}
