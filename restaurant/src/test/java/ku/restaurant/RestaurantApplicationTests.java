package ku.restaurant;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

// Uses the "test" profile (in-memory H2) and throwaway secrets, so the
// tests need neither Docker/PostgreSQL nor a local .env file.
// (jwt.secret and db.secret below are test-only values, not real secrets.)
@SpringBootTest(properties = {
		"jwt.secret=test-only-secret-that-is-at-least-32-characters-long",
		"db.secret=00112233445566778899aabbccddeeff00112233445566778899aabbccddeeff"
})
@ActiveProfiles("test")
class RestaurantApplicationTests {

	@Test
	void contextLoads() {
	}

}
