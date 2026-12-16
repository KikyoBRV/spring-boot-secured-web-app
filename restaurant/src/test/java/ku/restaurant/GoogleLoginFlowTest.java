package ku.restaurant;

import jakarta.servlet.http.Cookie;
import ku.restaurant.entity.User;
import ku.restaurant.repository.UserRepository;
import ku.restaurant.service.GoogleLoginService;
import ku.restaurant.service.GoogleLoginService.GoogleIdentity;
import ku.restaurant.service.GoogleLoginUnavailableException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.time.Instant;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Lab 9: POST /api/auth/google, with Google's verification replaced by a stand-in (a real Google
// sign-in needs a Google account and a client id). Everything after the verification is real:
// the user is created in the database, the normal JWT goes into the normal cookie.
@IntegrationTest
class GoogleLoginFlowTest {

    private static final String COOKIE = "__Host-token";
    private static final AtomicInteger counter = new AtomicInteger();

    @Autowired
    MockMvc mvc;

    @Autowired
    UserRepository userRepository;

    @MockitoBean
    GoogleLoginService googleLoginService;

    // ---------- helpers ----------

    private String newEmail() {
        return "google.user" + counter.incrementAndGet() + System.nanoTime() % 100000 + "@example.com";
    }

    private MockHttpServletResponse googleLogin(String credential) throws Exception {
        return mvc.perform(post("/api/auth/google").secure(true)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"credential\":\"" + credential + "\"}"))
                  .andReturn().getResponse();
    }

    private String tokenFrom(MockHttpServletResponse response) {
        String header = response.getHeader("Set-Cookie");
        assertThat(header).startsWith(COOKIE + "=");
        return header.substring((COOKIE + "=").length(), header.indexOf(';'));
    }

    private MockHttpServletRequestBuilder withCookie(MockHttpServletRequestBuilder request, String token) {
        return request.secure(true).cookie(new Cookie(COOKIE, token));
    }

    // ---------- the happy path ----------

    @Test
    void aFirstGoogleLoginCreatesTheAccountAndSetsTheUsualCookie() throws Exception {
        String email = newEmail();
        when(googleLoginService.verify("valid")).thenReturn(new GoogleIdentity(email, "Google Person"));

        MockHttpServletResponse response = googleLogin("valid");

        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(response.getContentAsString()).contains("Successfully logged in using Google").doesNotContain("eyJ");
        // exactly the same cookie as the password login
        assertThat(response.getHeader("Set-Cookie")).startsWith("__Host-token=eyJ")
                .contains("HttpOnly").contains("Secure").contains("SameSite=Strict")
                .contains("Path=/").contains("Max-Age=3600").doesNotContain("Domain");

        User user = userRepository.findByUsername(email);
        assertThat(user).isNotNull();
        assertThat(user.getProvider()).isEqualTo("GOOGLE");
        assertThat(user.getRole()).isEqualTo("ROLE_USER");
        assertThat(user.getName()).isEqualTo("Google Person");
        assertThat(user.getPassword()).startsWith("$argon2id$");

        // and the cookie works for the rest of the API, as that user
        mvc.perform(withCookie(get("/api/auth/me"), tokenFrom(response)))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.username").value(email))
           .andExpect(jsonPath("$.role").value("ROLE_USER"));
        mvc.perform(withCookie(get("/api/restaurants"), tokenFrom(response)))
           .andExpect(status().isOk());
    }

    @Test
    void theSecondGoogleLoginUsesTheSameAccount() throws Exception {
        String email = newEmail();
        when(googleLoginService.verify("valid")).thenReturn(new GoogleIdentity(email, "Google Person"));

        googleLogin("valid");
        var firstId = userRepository.findByUsername(email).getId();
        googleLogin("valid");

        assertThat(userRepository.findByUsername(email).getId()).isEqualTo(firstId);
    }

    @Test
    void googleLoginCanBeUsedByAnAdminToo() throws Exception {
        String email = newEmail();
        when(googleLoginService.verify("valid")).thenReturn(new GoogleIdentity(email, "Boss"));
        googleLogin("valid");
        User user = userRepository.findByUsername(email);
        user.setRole("ROLE_ADMIN");                              // promoted in the database, as in Lab 3
        userRepository.save(user);

        MockHttpServletResponse response = googleLogin("valid");

        mvc.perform(withCookie(get("/api/auth/me"), tokenFrom(response)))
           .andExpect(jsonPath("$.role").value("ROLE_ADMIN"));
    }

    @Test
    void theGoogleEndpointIsPublicAndAnOldBrokenCookieDoesNotGetInTheWay() throws Exception {
        when(googleLoginService.verify("valid")).thenReturn(new GoogleIdentity(newEmail(), "X"));

        mvc.perform(post("/api/auth/google").secure(true).cookie(new Cookie(COOKIE, "garbage"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"credential\":\"valid\"}"))
           .andExpect(status().isOk());
    }

    // ---------- the security fixes ----------

    @Test
    void aGoogleAccountCanNotBeEnteredWithAPassword() throws Exception {
        String email = newEmail();
        when(googleLoginService.verify("valid")).thenReturn(new GoogleIdentity(email, "Google Person"));
        googleLogin("valid");

        // the lab gave every Google user the password "NO_PASSWORD"; nobody knows this one
        for (String guess : new String[]{"NO_PASSWORD", "password", "", email}) {
            mvc.perform(post("/api/auth/login").secure(true).contentType(MediaType.APPLICATION_JSON)
                            .content("{\"username\":\"" + email + "\",\"password\":\"" + guess + "\"}"))
               .andExpect(status().is4xxClientError());
        }
        mvc.perform(post("/api/auth/login").secure(true).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + email + "\",\"password\":\"NO_PASSWORD\"}"))
           .andExpect(status().isUnauthorized());
    }

    @Test
    void everyGoogleAccountGetsADifferentRandomPassword() throws Exception {
        String first = newEmail();
        String second = newEmail();
        when(googleLoginService.verify("one")).thenReturn(new GoogleIdentity(first, "A"));
        when(googleLoginService.verify("two")).thenReturn(new GoogleIdentity(second, "B"));
        googleLogin("one");
        googleLogin("two");

        assertThat(userRepository.findByUsername(first).getPassword())
                .isNotEqualTo(userRepository.findByUsername(second).getPassword());
    }

    @Test
    void anExistingPasswordAccountWithTheSameNameIsNotTakenOver() throws Exception {
        String email = newEmail();
        User old = new User();                                  // an old account: no provider = LOCAL
        old.setUsername(email);
        old.setPassword("$argon2id$v=19$m=19456,t=2,p=1$aaaaaaaaaaaaaaaaaaaaaa$bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb");
        old.setName("Old Account");
        old.setRole("ROLE_USER");
        old.setCreatedAt(Instant.now());
        userRepository.save(old);
        when(googleLoginService.verify("valid")).thenReturn(new GoogleIdentity(email, "Google Person"));

        MockHttpServletResponse response = googleLogin("valid");

        assertThat(response.getStatus()).isEqualTo(401);
        assertThat(response.getContentAsString()).isEqualTo("Invalid Google login");
        assertThat(response.getHeader("Set-Cookie")).isNull();
        assertThat(userRepository.findByUsername(email).getName()).isEqualTo("Old Account");   // unchanged
    }

    @Test
    void signupCanNotClaimAnEmailAddressAsAUsername() throws Exception {
        mvc.perform(post("/api/auth/signup").secure(true).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Evil\",\"username\":\"victim@example.com\",\"password\":\"pr3ttypr3tty\"}"))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.username").value("Username can only contain letters, digits, dots, underscores and hyphens"));
    }

    // ---------- failures ----------

    @Test
    void anInvalidTokenIs401WithoutACookie() throws Exception {
        when(googleLoginService.verify("bad")).thenThrow(new BadCredentialsException("Invalid Google login"));

        MockHttpServletResponse response = googleLogin("bad");

        assertThat(response.getStatus()).isEqualTo(401);
        assertThat(response.getContentAsString()).isEqualTo("Invalid Google login");
        assertThat(response.getHeader("Set-Cookie")).isNull();
    }

    @Test
    void googleLoginIs503WhenItIsNotConfiguredOrGoogleIsUnreachable() throws Exception {
        when(googleLoginService.verify(anyString()))
                .thenThrow(new GoogleLoginUnavailableException("Google login is not configured"));

        mvc.perform(post("/api/auth/google").secure(true).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"credential\":\"x\"}"))
           .andExpect(status().isServiceUnavailable())
           .andExpect(content().string("Google login is not configured"));
    }

    @Test
    void aMissingOrOversizedCredentialIs400() throws Exception {
        mvc.perform(post("/api/auth/google").secure(true).contentType(MediaType.APPLICATION_JSON).content("{}"))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.credential").value("Credential is mandatory"));

        mvc.perform(post("/api/auth/google").secure(true).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"credential\":\"" + "a".repeat(5000) + "\"}"))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.credential").value("Credential is too long"));

        mvc.perform(post("/api/auth/google").secure(true).contentType(MediaType.APPLICATION_JSON).content("not json"))
           .andExpect(status().isBadRequest());
    }

    @Test
    void getIsNotAllowedOnTheGoogleEndpoint() throws Exception {
        mvc.perform(get("/api/auth/google").secure(true)).andExpect(status().isUnauthorized());
    }
}
