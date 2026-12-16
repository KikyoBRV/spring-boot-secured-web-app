package ku.restaurant.entity;

import jakarta.persistence.*;
import ku.restaurant.security.AttributeEncryptor;

import java.time.Instant;
import java.util.UUID;

// H2 already has a system table named USERS, so we choose our own table name
@Entity
@Table(name = "user_info")
public class User {

    @Id
    @GeneratedValue
    private UUID id;

    @Column(unique = true)
    private String username;
    private String password;

    // Column-level encryption (Lab 7): the name is stored encrypted, so even someone who
    // can read the database directly (psql, a backup, a stolen disk) cannot read it.
    // Not encrypted: the password, which is already a one-way Argon2id hash, and the
    // username, which is used in WHERE clauses and the unique constraint (randomized
    // encryption would make "find by username" impossible).
    // length 512: the encrypted form is about 1.4x longer than the name plus 40 characters.
    @Convert(converter = AttributeEncryptor.class)
    @Column(length = 512)
    private String name;
    private String role;

    // Where the account comes from (Lab 9): LOCAL = signed up with a password,
    // GOOGLE = created by "Login with Google". Rows from before Lab 9 have no value,
    // which means LOCAL.
    public static final String PROVIDER_LOCAL = "LOCAL";
    public static final String PROVIDER_GOOGLE = "GOOGLE";
    private String provider;

    private Instant createdAt;

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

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

    public String getRole() {
        return role;
    }

    public void setRole(String role) {
        this.role = role;
    }

    public String getProvider() {
        return provider;
    }

    public void setProvider(String provider) {
        this.provider = provider;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }
}
