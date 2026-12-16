package ku.restaurant.security;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.MalformedJwtException;
import io.jsonwebtoken.security.Keys;
import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;

@Component
public class JwtUtil {

    @Value("${jwt.secret}")
    private String jwtSecret;

    @Value("${jwt.expiration}")
    private int jwtExpirationMs;

    private SecretKey key;

    // Initializes the key after the class is instantiated and
    // the jwtSecret is injected, preventing the repeated creation
    // of the key and enhancing performance.
    // Keys.hmacShaKeyFor rejects secrets shorter than 256 bits.
    @PostConstruct
    public void init() {
        this.key = Keys.hmacShaKeyFor(jwtSecret.getBytes(StandardCharsets.UTF_8));
    }

    // Generate JWT token
    public String generateToken(String username) {
        return Jwts.builder()
                .subject(username)
                .issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + jwtExpirationMs))
                .signWith(key, Jwts.SIG.HS256)
                .compact();
    }

    // Get username from JWT token
    public String getUsernameFromToken(String token) {
        return Jwts.parser()
                .verifyWith(key).build()
                .parseSignedClaims(token)
                .getPayload().getSubject();
    }

    /**
     * Validate JWT token.
     *
     * Returns true when the token is valid. Otherwise it throws a JwtException
     * (ExpiredJwtException, SignatureException, MalformedJwtException,
     * UnsupportedJwtException, ...). There are deliberately no catch clauses
     * here: JwtAuthFilter hands the exception to GlobalExceptionHandler, which
     * logs the details and chooses the HTTP response in one single place.
     */
    public boolean validateJwtToken(String token) {
        if (token == null || token.isBlank())
            throw new MalformedJwtException("JWT string is empty");

        Jwts.parser()
                .verifyWith(key).build()
                .parseSignedClaims(token);
        return true;
    }
}
