package ku.restaurant.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

// What the frontend sends to POST /api/auth/google: the ID token ("credential") Google gave it.
public class GoogleAuthRequest {

    // A Google ID token is a JWT of roughly 1 - 2 KB; the limit just keeps absurd input out.
    @NotBlank(message = "Credential is mandatory")
    @Size(max = 4096, message = "Credential is too long")
    private String credential;

    public String getCredential() {
        return credential;
    }

    public void setCredential(String credential) {
        this.credential = credential;
    }
}
