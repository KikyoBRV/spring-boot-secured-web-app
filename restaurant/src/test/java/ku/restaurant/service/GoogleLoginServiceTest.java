package ku.restaurant.service;

import com.google.api.client.googleapis.auth.oauth2.GoogleIdToken;
import com.google.api.client.googleapis.auth.oauth2.GoogleIdTokenVerifier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.BadCredentialsException;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

// Unit tests for what GoogleLoginService adds around Google's own library. The library does the
// signature / issuer / audience / expiry check; here it is replaced by a stand-in whose answer the
// test decides, so these tests need no network and no Google account.
class GoogleLoginServiceTest {

    private GoogleIdTokenVerifier verifier;

    @BeforeEach
    void setUp() throws Exception {
        verifier = mock(GoogleIdTokenVerifier.class);
        when(verifier.verify(any(GoogleIdToken.class))).thenReturn(true);
    }

    // ---------- helpers ----------

    // A well-formed (but unsigned) JWT with the given claims
    private static String token(Map<String, Object> claims) {
        Base64.Encoder base64 = Base64.getUrlEncoder().withoutPadding();
        String json = claims.entrySet().stream()
                .map(e -> "\"" + e.getKey() + "\":"
                          + (e.getValue() instanceof String ? "\"" + e.getValue() + "\"" : e.getValue()))
                .collect(Collectors.joining(",", "{", "}"));
        return base64.encodeToString("{\"alg\":\"RS256\",\"kid\":\"k\"}".getBytes(StandardCharsets.UTF_8))
               + "." + base64.encodeToString(json.getBytes(StandardCharsets.UTF_8))
               + "." + base64.encodeToString("not-a-real-signature".getBytes(StandardCharsets.UTF_8));
    }

    private static Map<String, Object> claims(String email, Object emailVerified, String hostedDomain, String name) {
        Map<String, Object> claims = new LinkedHashMap<>();
        claims.put("iss", "https://accounts.google.com");
        claims.put("aud", "test-client.apps.googleusercontent.com");
        claims.put("sub", "1234567890");
        if (email != null) claims.put("email", email);
        if (emailVerified != null) claims.put("email_verified", emailVerified);
        if (hostedDomain != null) claims.put("hd", hostedDomain);
        if (name != null) claims.put("name", name);
        return claims;
    }

    private GoogleLoginService service(String allowedDomain) {
        return new GoogleLoginService(verifier, allowedDomain);
    }

    private void assertRefused(GoogleLoginService service, String credential) {
        assertThatThrownBy(() -> service.verify(credential))
                .isInstanceOf(BadCredentialsException.class)
                .hasMessage("Invalid Google login");     // the same generic text, whatever the reason
    }

    // ---------- a valid login ----------

    @Test
    void aVerifiedTokenGivesTheEmailAndName() {
        GoogleLoginService.GoogleIdentity identity =
                service("").verify(token(claims("Jenny.Smith@Example.COM", true, null, "Jenny Smith")));

        assertThat(identity.email()).isEqualTo("jenny.smith@example.com");   // lower case: one account per address
        assertThat(identity.name()).isEqualTo("Jenny Smith");
    }

    @Test
    void aMissingNameIsAllowed() {
        assertThat(service("").verify(token(claims("a@example.com", true, null, null))).name()).isNull();
    }

    // ---------- refusals ----------

    @Test
    void anUnverifiedEmailAddressIsRefused() {
        assertRefused(service(""), token(claims("a@example.com", false, null, "A")));
        assertRefused(service(""), token(claims("a@example.com", "false", null, "A")));
        assertRefused(service(""), token(claims("a@example.com", null, null, "A")));       // claim missing
    }

    @Test
    void aTokenWithoutAUsableEmailIsRefused() {
        assertRefused(service(""), token(claims(null, true, null, "A")));
        assertRefused(service(""), token(claims("   ", true, null, "A")));
        assertRefused(service(""), token(claims("no-at-sign", true, null, "A")));
        assertRefused(service(""), token(claims("a".repeat(250) + "@example.com", true, null, "A")));
    }

    @Test
    void aTokenTheLibraryRejectsIsRefused() throws Exception {
        when(verifier.verify(any(GoogleIdToken.class))).thenReturn(false);   // bad signature, audience, issuer or expired

        assertRefused(service(""), token(claims("a@example.com", true, null, "A")));
    }

    @Test
    void aVerificationErrorIsRefusedNotAccepted() throws Exception {
        when(verifier.verify(any(GoogleIdToken.class))).thenThrow(new GeneralSecurityException("boom"));

        assertRefused(service(""), token(claims("a@example.com", true, null, "A")));
    }

    @Test
    void garbageIsRefusedWithoutAskingGoogle() {
        for (String garbage : new String[]{"garbage", "a.b.c", "....", "eyJ.eyJ.eyJ", "{}", "\u0000"})
            assertRefused(service(""), garbage);

        verifyNoInteractions(verifier);
    }

    // ---------- Google cannot be reached / not configured ----------

    @Test
    void googleBeingUnreachableIsA503NotAWrongLogin() throws Exception {
        when(verifier.verify(any(GoogleIdToken.class))).thenThrow(new IOException("no route to host"));

        assertThatThrownBy(() -> service("").verify(token(claims("a@example.com", true, null, "A"))))
                .isInstanceOf(GoogleLoginUnavailableException.class)
                .hasMessage("Google login is currently unavailable")
                .hasCauseInstanceOf(IOException.class);
    }

    @Test
    void withoutAClientIdGoogleLoginIsSwitchedOff() {
        GoogleLoginService off = new GoogleLoginService("", "");

        assertThat(off.isConfigured()).isFalse();
        assertThatThrownBy(() -> off.verify("anything"))
                .isInstanceOf(GoogleLoginUnavailableException.class)
                .hasMessage("Google login is not configured");

        assertThat(new GoogleLoginService("   ", "").isConfigured()).isFalse();
        assertThat(new GoogleLoginService("x.apps.googleusercontent.com", "").isConfigured()).isTrue();
    }

    // ---------- optional domain restriction ----------

    @Test
    void onlyTheAllowedDomainIsAcceptedWhenOneIsConfigured() {
        GoogleLoginService service = service("KU.th");       // configuration is case-insensitive

        assertThat(service.verify(token(claims("usa@ku.th", true, "ku.th", "Usa"))).email()).isEqualTo("usa@ku.th");

        assertRefused(service, token(claims("someone@gmail.com", true, null, "X")));            // not a Workspace account
        assertRefused(service, token(claims("someone@other.edu", true, "other.edu", "X")));     // another domain
        assertRefused(service, token(claims("someone@gmail.com", true, "ku.th", "X")));         // domain claim does not match the address
        assertRefused(service, token(claims("usa@ku.th", true, null, "X")));                    // no hosted-domain claim
    }

    @Test
    void anyGoogleAccountIsAcceptedWhenNoDomainIsConfigured() {
        assertThat(service("").verify(token(claims("someone@gmail.com", true, null, "X"))).email())
                .isEqualTo("someone@gmail.com");
    }
}
