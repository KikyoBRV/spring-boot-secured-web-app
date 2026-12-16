package ku.restaurant.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public class SignupRequest {

    @NotBlank(message = "Username is mandatory")
    @Size(min = 4, max = 50, message = "Username must be between 4 and 50 characters in length")
    // No "@": a Google login uses the e-mail address as the username (Lab 9). If anybody could
    // sign up with someone else's e-mail address as a username, they could take that name before
    // the real owner logs in with Google. This also keeps line breaks and other odd characters out.
    @Pattern(regexp = "^[A-Za-z0-9._-]+$",
             message = "Username can only contain letters, digits, dots, underscores and hyphens")
    private String username;

    // OWASP ASVS 6.2.1: at least 8 characters. The upper limit stops
    // absurdly long passwords from being used to burn CPU in the hashing step.
    @NotBlank(message = "Password is mandatory")
    @Size(min = 8, max = 128, message = "Password must be between 8 and 128 characters in length")
    private String password;

    @NotBlank(message = "Name is mandatory")
    @Size(max = 100, message = "Name cannot be longer than 100 characters")
    @Pattern(regexp = "^[a-zA-Z]+$",
             message = "Name can only contain letters")
    private String name;

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }
}
