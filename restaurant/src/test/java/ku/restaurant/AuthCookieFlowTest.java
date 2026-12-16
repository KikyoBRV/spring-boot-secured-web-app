package ku.restaurant;

import jakarta.servlet.http.Cookie;
import ku.restaurant.entity.User;
import ku.restaurant.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Lab 8: the login cookie, /me, logout, CORS and the security headers.
// Requests are marked secure(true) because the real server only speaks HTTPS.
@IntegrationTest
class AuthCookieFlowTest {

    private static final String COOKIE = "__Host-token";
    private static final String FRONTEND = "https://localhost:3001";
    private static final String PASSWORD = "pr3ttypr3tty";
    private static final AtomicInteger counter = new AtomicInteger();

    @Autowired
    MockMvc mvc;

    @Autowired
    UserRepository userRepository;

    // ---------- helpers ----------

    private String newUser() throws Exception {
        String username = "tester" + counter.incrementAndGet() + System.nanoTime() % 100000;
        mvc.perform(post("/api/auth/signup").secure(true)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Tester\",\"username\":\"" + username
                                 + "\",\"password\":\"" + PASSWORD + "\"}"))
           .andExpect(status().isOk());
        return username;
    }

    private MockHttpServletResponse login(String username) throws Exception {
        return mvc.perform(post("/api/auth/login").secure(true)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + username + "\",\"password\":\"" + PASSWORD + "\"}"))
                  .andReturn().getResponse();
    }

    // value of the __Host-token cookie from a Set-Cookie header
    private String tokenFrom(MockHttpServletResponse response) {
        String header = response.getHeader("Set-Cookie");
        assertThat(header).startsWith(COOKIE + "=");
        return header.substring((COOKIE + "=").length(), header.indexOf(';'));
    }

    private String loggedInToken() throws Exception {
        return tokenFrom(login(newUser()));
    }

    private MockHttpServletRequestBuilder withCookie(MockHttpServletRequestBuilder request, String token) {
        return request.secure(true).cookie(new Cookie(COOKIE, token));
    }

    private void makeAdmin(String username) {
        User user = userRepository.findByUsername(username);
        user.setRole("ROLE_ADMIN");
        userRepository.save(user);
    }

    // ---------- login cookie ----------

    @Test
    void loginPutsTheTokenInAnHttpOnlyHostCookieNotInTheBody() throws Exception {
        MockHttpServletResponse response = login(newUser());

        assertThat(response.getStatus()).isEqualTo(200);
        String setCookie = response.getHeader("Set-Cookie");
        assertThat(setCookie).startsWith("__Host-token=eyJ")
                .contains("HttpOnly")
                .contains("Secure")
                .contains("SameSite=Strict")
                .contains("Path=/")
                .contains("Max-Age=3600")
                .doesNotContain("Domain");          // a __Host- cookie must not have a Domain

        String body = response.getContentAsString();
        assertThat(body).contains("Successfully logged in")
                .doesNotContain(tokenFrom(response))
                .doesNotContain("eyJ");              // the JWT is never in the response body
    }

    @Test
    void loginStillWorksWithABrokenCookieAndAWrongPasswordIsStill401() throws Exception {
        String username = newUser();

        mvc.perform(post("/api/auth/login").secure(true).cookie(new Cookie(COOKIE, "garbage"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + username + "\",\"password\":\"" + PASSWORD + "\"}"))
           .andExpect(status().isOk());

        mvc.perform(post("/api/auth/login").secure(true)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + username + "\",\"password\":\"wrongwrong1\"}"))
           .andExpect(status().isUnauthorized());
    }

    // ---------- /me ----------

    @Test
    void meReturnsTheUsernameAndRoleOfTheCookieOwner() throws Exception {
        String username = newUser();
        String token = tokenFrom(login(username));

        mvc.perform(withCookie(get("/api/auth/me"), token))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.username").value(username))
           .andExpect(jsonPath("$.role").value("ROLE_USER"))
           .andExpect(jsonPath("$.password").doesNotExist());
    }

    @Test
    void theRoleIsReadFromTheDatabaseOnEveryRequest() throws Exception {
        String username = newUser();
        String token = tokenFrom(login(username));
        makeAdmin(username);                           // promoted AFTER the token was issued

        mvc.perform(withCookie(get("/api/auth/me"), token))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.role").value("ROLE_ADMIN"));
    }

    @Test
    void meNeedsAValidCookie() throws Exception {
        mvc.perform(get("/api/auth/me").secure(true))
           .andExpect(status().isUnauthorized());

        mvc.perform(withCookie(get("/api/auth/me"), "garbage"))
           .andExpect(status().isUnauthorized())
           .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
                   .content().string("Invalid JWT token"));

        String token = loggedInToken();
        String tampered = token.substring(0, token.length() - 12) + "AAAAAAAAAAAA";
        mvc.perform(withCookie(get("/api/auth/me"), tampered))
           .andExpect(status().isUnauthorized())
           .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
                   .content().string("Invalid JWT signature"));
    }

    @Test
    void anAuthorizationBearerHeaderIsNoLongerAccepted() throws Exception {
        String token = loggedInToken();

        mvc.perform(get("/api/auth/me").secure(true).header("Authorization", "Bearer " + token))
           .andExpect(status().isUnauthorized());
    }

    // ---------- logout ----------

    @Test
    void logoutClearsTheCookieAndTheOldTokenStopsWorking() throws Exception {
        String token = loggedInToken();
        mvc.perform(withCookie(get("/api/auth/me"), token)).andExpect(status().isOk());

        MockHttpServletResponse logout = mvc.perform(withCookie(post("/api/auth/logout"), token))
                .andExpect(status().isOk()).andReturn().getResponse();

        // the browser is told to delete the cookie: same name/path/attributes, expires at once
        assertThat(logout.getHeader("Set-Cookie")).startsWith("__Host-token=;")
                .contains("Max-Age=0").contains("Path=/").contains("Secure")
                .contains("HttpOnly").contains("SameSite=Strict").doesNotContain("Domain");

        // ...and even a copy of the old token that was saved elsewhere is rejected now
        mvc.perform(withCookie(get("/api/auth/me"), token))
           .andExpect(status().isUnauthorized())
           .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
                   .content().string("JWT token is no longer valid"));
        mvc.perform(withCookie(get("/api/restaurants"), token))
           .andExpect(status().isUnauthorized());
    }

    @Test
    void logoutAlwaysSucceedsSoAStaleCookieCanBeCleared() throws Exception {
        for (MockHttpServletRequestBuilder request : new MockHttpServletRequestBuilder[]{
                post("/api/auth/logout").secure(true),                                   // no cookie
                withCookie(post("/api/auth/logout"), "garbage"),                         // not a JWT
                withCookie(post("/api/auth/logout"), "eyJhbGciOiJIUzI1NiJ9.e30.AAAA")}) { // bad signature
            MockHttpServletResponse response = mvc.perform(request)
                    .andExpect(status().isOk()).andReturn().getResponse();
            assertThat(response.getHeader("Set-Cookie")).contains("Max-Age=0");
        }
    }

    // ---------- authorization still works with cookies ----------

    @Test
    void restaurantsNeedTheCookieAndTheRolesStillApply() throws Exception {
        String token = loggedInToken();

        mvc.perform(get("/api/restaurants").secure(true)).andExpect(status().isUnauthorized());

        mvc.perform(withCookie(get("/api/restaurants"), token))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.page.number").value(0));

        mvc.perform(withCookie(post("/api/restaurants"), token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"X\",\"rating\":3,\"location\":\"Y\"}"))
           .andExpect(status().isForbidden());
    }

    // ---------- CORS ----------

    @Test
    void theKnownFrontendMayCallTheApiWithCookies() throws Exception {
        mvc.perform(options("/api/restaurants").secure(true)
                        .header("Origin", FRONTEND)
                        .header("Access-Control-Request-Method", "GET"))
           .andExpect(status().isOk())
           .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
                   .header().string("Access-Control-Allow-Origin", FRONTEND))
           .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
                   .header().string("Access-Control-Allow-Credentials", "true"));

        mvc.perform(withCookie(get("/api/auth/me"), loggedInToken()).header("Origin", FRONTEND))
           .andExpect(status().isOk())
           .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
                   .header().string("Access-Control-Allow-Origin", FRONTEND));
    }

    @Test
    void anyOtherOriginIsRefused() throws Exception {
        String evil = "https://localhost:3002";                       // the lab's "play around" case

        mvc.perform(options("/api/restaurants").secure(true)
                        .header("Origin", evil)
                        .header("Access-Control-Request-Method", "GET"))
           .andExpect(status().isForbidden());

        mvc.perform(withCookie(get("/api/auth/me"), loggedInToken()).header("Origin", evil))
           .andExpect(status().isForbidden());

        mvc.perform(post("/api/auth/login").secure(true).header("Origin", "https://evil.example")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"a\",\"password\":\"b\"}"))
           .andExpect(status().isForbidden());
    }

    // ---------- security headers ----------

    @Test
    void responsesCarryTheSecurityHeaders() throws Exception {
        MockHttpServletResponse response = mvc.perform(withCookie(get("/api/auth/me"), loggedInToken()))
                .andReturn().getResponse();

        assertThat(response.getHeader("Strict-Transport-Security")).contains("max-age=31536000");
        assertThat(response.getHeader("X-Content-Type-Options")).isEqualTo("nosniff");
        assertThat(response.getHeader("X-Frame-Options")).isEqualTo("DENY");
        assertThat(response.getHeader("Content-Security-Policy")).contains("default-src 'none'");
        assertThat(response.getHeader("Referrer-Policy")).isEqualTo("no-referrer");
        assertThat(response.getHeader("Cache-Control")).contains("no-store");
    }
}
