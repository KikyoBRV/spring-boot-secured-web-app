package ku.restaurant.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.MalformedJwtException;
import io.jsonwebtoken.security.Keys;
import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class JwtUtil {

    @Value("${jwt.secret}")
    private String jwtSecret;

    @Value("${jwt.expiration}")
    private int jwtExpirationMs;

    private SecretKey key;

    // The tokens that are currently allowed to be used (Lab 8, logout).
    // Key: the token's unique id ("jti" claim), value: when the token expires.
    // Logging out removes the entry, so a copy of the old token is rejected from then on.
    // A token the server has no record of (after a restart) is rejected too: fail closed.
    // In-memory is enough for one server; with several servers use a shared store such as Redis.
    private final Map<String, Instant> activeTokens = new ConcurrentHashMap<>();

    // Initializes the key after the class is instantiated and
    // the jwtSecret is injected, preventing the repeated creation
    // of the key and enhancing performance.
    // Keys.hmacShaKeyFor rejects secrets shorter than 256 bits.
    @PostConstruct
    public void init() {
        this.key = Keys.hmacShaKeyFor(jwtSecret.getBytes(StandardCharsets.UTF_8));
    }

    // How long a token (and therefore the login cookie) lives
    public long getExpirationMs() {
        return jwtExpirationMs;
    }

    // Generate JWT token
    public String generateToken(String username) {
        removeExpiredTokens();   // keeps the map from growing forever

        String id = UUID.randomUUID().toString();
        Date expiration = new Date(System.currentTimeMillis() + jwtExpirationMs);

        String token = Jwts.builder()
                .id(id)
                .subject(username)
                .issuedAt(new Date())
                .expiration(expiration)
                .signWith(key, Jwts.SIG.HS256)
                .compact();

        activeTokens.put(id, expiration.toInstant());
        return token;
    }

    // Get username from JWT token
    public String getUsernameFromToken(String token) {
        return parse(token).getSubject();
    }

    /**
     * Validate JWT token.
     *
     * Returns true when the token is valid. Otherwise it throws a JwtException
     * (ExpiredJwtException, SignatureException, MalformedJwtException,
     * UnsupportedJwtException, RevokedJwtException ...). There are deliberately no
     * catch clauses here: JwtCookieAuthFilter hands the exception to GlobalExceptionHandler,
     * which logs the details and chooses the HTTP response in one single place.
     */
    public boolean validateJwtToken(String token) {
        if (token == null || token.isBlank())
            throw new MalformedJwtException("JWT string is empty");

        Claims claims = parse(token);      // checks the signature and the expiry time

        if (claims.getId() == null || !activeTokens.containsKey(claims.getId()))
            throw new RevokedJwtException("JWT token is not active (logged out, or the server was restarted)");
        return true;
    }

    /**
     * Logout: stop accepting this token. Returns the username it belonged to.
     * Throws a JwtException when the token is not valid at all (nothing to invalidate);
     * the logout endpoint treats that as "already logged out".
     */
    public String invalidateToken(String token) {
        Claims claims = parse(token);
        if (claims.getId() != null)
            activeTokens.remove(claims.getId());
        return claims.getSubject();
    }

    private Claims parse(String token) {
        return Jwts.parser()
                .verifyWith(key).build()
                .parseSignedClaims(token)
                .getPayload();
    }

    private void removeExpiredTokens() {
        Instant now = Instant.now();
        activeTokens.values().removeIf(expiry -> expiry.isBefore(now));
    }
}
