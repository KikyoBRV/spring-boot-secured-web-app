package ku.restaurant.service;

import jakarta.persistence.EntityExistsException;
import ku.restaurant.dto.SignupRequest;
import ku.restaurant.entity.User;
import ku.restaurant.repository.UserRepository;
import ku.restaurant.util.LogSanitizer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;

@Service
public class UserService {

    Logger logger = LoggerFactory.getLogger(UserService.class);

    private static final int MAX_NAME_LENGTH = 100;

    private UserRepository userRepository;
    private PasswordEncoder encoder;
    private final SecureRandom random = new SecureRandom();

    @Autowired
    public UserService(UserRepository userRepository,
                       PasswordEncoder encoder) {

        this.userRepository = userRepository;
        this.encoder = encoder;
    }

    public boolean userExists(String username) {
        return userRepository.existsByUsername(username);
    }

    // Throws EntityExistsException when the username is taken, so callers
    // (and GlobalExceptionHandler) do not need their own "if exists" check.
    public void createUser(SignupRequest request) {
        if (userExists(request.getUsername())) {
            logger.warn("Signup rejected: username '{}' is already taken",
                        LogSanitizer.clean(request.getUsername()));
            throw new EntityExistsException("Error: Username is already taken!");
        }

        User dao = new User();
        dao.setUsername(request.getUsername());
        // Never store the plain password - only the hash
        dao.setPassword(encoder.encode(request.getPassword()));
        dao.setName(request.getName());
        dao.setRole("ROLE_USER");
        dao.setProvider(User.PROVIDER_LOCAL);
        dao.setCreatedAt(Instant.now());

        userRepository.save(dao);

        // Account creation is a security-relevant event. Only the username and role
        // are logged, never the password.
        logger.info("New user registered: username '{}' with role {}",
                    LogSanitizer.clean(dao.getUsername()), dao.getRole());
    }

    /**
     * Lab 9: the user behind a verified Google login. The e-mail address is the username.
     * The first time, the account is created; after that the same account is returned.
     *
     * An existing account that is NOT a Google account is refused. Otherwise somebody could
     * sign up with the e-mail address of another person as a username (and a password they
     * know) and the real owner, logging in with Google later, would land in the attacker's account.
     * (Signup also forbids "@" in usernames, so this can only be an old account.)
     */
    public User findOrCreateGoogleUser(String email, String name) {
        User user = userRepository.findByUsername(email);

        if (user == null) {
            User dao = new User();
            dao.setUsername(email);
            dao.setName(shorten(name));
            // The column must not be empty, but a Google user never logs in with a password.
            // It gets a random 256-bit value that nobody knows. (A fixed text such as the lab's
            // "NO_PASSWORD" would let anyone log in as ANY Google user through the password login.)
            dao.setPassword(encoder.encode(randomPassword()));
            dao.setRole("ROLE_USER");
            dao.setProvider(User.PROVIDER_GOOGLE);
            dao.setCreatedAt(Instant.now());

            user = userRepository.save(dao);
            logger.info("New user registered: username '{}' with role {} via Google",
                        LogSanitizer.clean(user.getUsername()), user.getRole());
            return user;
        }

        if (!User.PROVIDER_GOOGLE.equals(user.getProvider())) {
            logger.warn("Google login refused: '{}' is an account with a password, not a Google account",
                        LogSanitizer.clean(email));
            throw new BadCredentialsException("Invalid Google login");
        }
        return user;
    }

    private String randomPassword() {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    // The name comes from Google, not from our signup form, so it is cut to the same maximum
    private String shorten(String name) {
        if (name == null)
            return null;
        return name.length() > MAX_NAME_LENGTH ? name.substring(0, MAX_NAME_LENGTH) : name;
    }
}
