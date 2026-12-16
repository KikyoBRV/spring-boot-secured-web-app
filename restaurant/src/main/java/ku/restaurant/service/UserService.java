package ku.restaurant.service;

import jakarta.persistence.EntityExistsException;
import ku.restaurant.dto.SignupRequest;
import ku.restaurant.entity.User;
import ku.restaurant.repository.UserRepository;
import ku.restaurant.util.LogSanitizer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.Instant;

@Service
public class UserService {

    Logger logger = LoggerFactory.getLogger(UserService.class);

    private UserRepository userRepository;
    private PasswordEncoder encoder;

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
        dao.setCreatedAt(Instant.now());

        userRepository.save(dao);

        // Account creation is a security-relevant event. Only the username and role
        // are logged, never the password.
        logger.info("New user registered: username '{}' with role {}",
                    LogSanitizer.clean(dao.getUsername()), dao.getRole());
    }
}
