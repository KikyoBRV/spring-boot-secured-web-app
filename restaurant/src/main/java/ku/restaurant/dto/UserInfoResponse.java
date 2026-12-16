package ku.restaurant.dto;

// What GET /api/auth/me tells the frontend about the logged-in user. The browser cannot read the
// HttpOnly login cookie, so it asks the server instead. Nothing secret goes in here: no password,
// no token. The role (Lab 8 homework) lets the frontend show different menus to users and admins;
// that is only a convenience for the screen, the server still checks the role on every request.
public class UserInfoResponse {
    private String username;
    private String role;

    public UserInfoResponse(String username, String role) {
        this.username = username;
        this.role = role;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getRole() {
        return role;
    }

    public void setRole(String role) {
        this.role = role;
    }
}
