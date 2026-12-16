package ku.restaurant.service;

import com.google.api.client.googleapis.auth.oauth2.GoogleIdToken;
import com.google.api.client.googleapis.auth.oauth2.GoogleIdTokenVerifier;
import com.google.api.client.http.javanet.NetHttpTransport;
import com.google.api.client.json.JsonFactory;
import com.google.api.client.json.gson.GsonFactory;
import ku.restaurant.util.LogSanitizer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.security.GeneralSecurityException;
import java.util.List;
import java.util.Locale;

/**
 * Lab 9: checks the Google ID token ("credential") that the frontend received from Google.
 *
 * The Google library verifies the signature (against Google's public keys), the issuer
 * (accounts.google.com), the audience (OUR client id, so a token meant for another app is
 * refused) and the expiry time. On top of that this class requires a VERIFIED e-mail address
 * and, if configured, a given Google Workspace domain (for example ku.th).
 *
 * Every failure to log in is a BadCredentialsException ("Invalid Google login", a 401), whatever the
 * reason, so a client learns nothing about why. The real reason goes to the log. The token itself is
 * never logged.
 */
@Service
public class GoogleLoginService {

    // What a verified Google login tells us
    public record GoogleIdentity(String email, String name) {
    }

    static final String INVALID = "Invalid Google login";
    private static final JsonFactory JSON = GsonFactory.getDefaultInstance();
    private static final int MAX_EMAIL_LENGTH = 254;   // the longest valid address, and fits the username column

    Logger logger = LoggerFactory.getLogger(GoogleLoginService.class);

    // null when Google login is not configured
    private final GoogleIdTokenVerifier verifier;

    // "" = any Google account; otherwise only accounts of this domain, for example ku.th
    private final String allowedDomain;

    @Autowired
    public GoogleLoginService(@Value("${google.clientId:}") String clientId,
                              @Value("${google.allowed-domain:}") String allowedDomain) {
        this(buildVerifier(clientId), allowedDomain);
        if (verifier == null)
            logger.info("Google login is switched off: GOOGLE_CLIENT_ID is not set");
        else if (!this.allowedDomain.isEmpty())
            logger.info("Google login is on, for the domain {} only", this.allowedDomain);
        else
            logger.info("Google login is on, for any Google account");
    }

    // also used by the unit tests, with a stand-in verifier
    GoogleLoginService(GoogleIdTokenVerifier verifier, String allowedDomain) {
        this.verifier = verifier;
        this.allowedDomain = allowedDomain == null ? "" : allowedDomain.trim().toLowerCase(Locale.ROOT);
    }

    // Built ONCE: the verifier downloads Google's public keys and keeps them (it follows
    // their cache lifetime). Building a new one for every login would fetch them every time.
    private static GoogleIdTokenVerifier buildVerifier(String clientId) {
        if (clientId == null || clientId.isBlank())
            return null;
        return new GoogleIdTokenVerifier.Builder(new NetHttpTransport(), JSON)
                .setAudience(List.of(clientId.trim()))
                .build();
    }

    public boolean isConfigured() {
        return verifier != null;
    }

    /**
     * @throws BadCredentialsException            the credential is not a valid Google login for this app
     * @throws GoogleLoginUnavailableException    not configured, or Google could not be reached
     */
    public GoogleIdentity verify(String credential) {
        if (verifier == null)
            throw new GoogleLoginUnavailableException("Google login is not configured");

        GoogleIdToken idToken;
        try {
            idToken = GoogleIdToken.parse(JSON, credential);
        } catch (IOException | IllegalArgumentException e) {
            throw refuse("the credential is not a well-formed ID token");
        }

        try {
            if (!verifier.verify(idToken))
                throw refuse("the token failed verification (signature, issuer, audience or expiry)");
        } catch (GeneralSecurityException e) {
            throw refuse("the token could not be verified (" + e.getClass().getSimpleName() + ")");
        } catch (IOException e) {
            // Google's public keys could not be downloaded: not the user's fault
            throw new GoogleLoginUnavailableException("Google login is currently unavailable", e);
        }

        GoogleIdToken.Payload payload = idToken.getPayload();

        String email = payload.getEmail();
        if (email == null || email.isBlank() || email.length() > MAX_EMAIL_LENGTH || !email.contains("@"))
            throw refuse("the token has no usable e-mail address");

        // An address that Google has not verified is only a claim. Never use it as an identity.
        if (!Boolean.TRUE.equals(payload.getEmailVerified()))
            throw refuse("the e-mail address is not verified by Google");

        email = email.trim().toLowerCase(Locale.ROOT);

        if (!allowedDomain.isEmpty()
                && !(allowedDomain.equalsIgnoreCase(payload.getHostedDomain())
                     && email.endsWith("@" + allowedDomain)))
            throw refuse("the account is not in the allowed domain " + allowedDomain);

        Object name = payload.get("name");
        return new GoogleIdentity(email, name instanceof String s ? s : null);
    }

    // Log the real reason (never the token), answer with the same generic error every time
    private BadCredentialsException refuse(String reason) {
        logger.warn("Failed login attempt [Google]: {}", LogSanitizer.clean(reason));
        return new BadCredentialsException(INVALID);
    }
}
