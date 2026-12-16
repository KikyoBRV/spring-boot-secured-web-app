package ku.restaurant;

import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

// One annotation for every integration test: the "test" profile (in-memory H2), MockMvc, and
// throwaway secrets, so the tests need neither Docker/PostgreSQL, a local .env file nor a TLS
// certificate (MockMvc does not start a web server). jwt.secret and db.secret below are
// test-only values, not real secrets. Tests that use this annotation share one Spring context.
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@SpringBootTest(properties = {
        "jwt.secret=test-only-secret-that-is-at-least-32-characters-long",
        "db.secret=00112233445566778899aabbccddeeff00112233445566778899aabbccddeeff"
})
@ActiveProfiles("test")
@AutoConfigureMockMvc
public @interface IntegrationTest {
}
