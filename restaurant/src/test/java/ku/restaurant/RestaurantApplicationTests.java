package ku.restaurant;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

// Uses the "test" profile (in-memory H2) and a throwaway JWT secret, so the
// tests need neither Docker/PostgreSQL nor a local .env file.
@SpringBootTest(properties = "jwt.secret=test-only-secret-that-is-at-least-32-characters-long")
@ActiveProfiles("test")
class RestaurantApplicationTests {

	@Test
	void contextLoads() {
	}

}
