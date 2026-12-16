package ku.restaurant.security;

import io.jsonwebtoken.JwtException;

// A JWT with a valid signature that is no longer accepted: the user logged out, or the
// server was restarted and forgot its active tokens. GlobalExceptionHandler turns it into a 401.
public class RevokedJwtException extends JwtException {

    public RevokedJwtException(String message) {
        super(message);
    }
}
