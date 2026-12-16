package ku.restaurant.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public class LoginRequest {

    @NotBlank(message = "Username is mandatory")
    private String username;

    // No minimum here on purpose (a login form must not reveal the password
    // rules), but a maximum keeps huge inputs away from the password hasher.
    @NotBlank(message = "Password is mandatory")
    @Size(max = 128, message = "Password is too long")
    private String password;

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
}
