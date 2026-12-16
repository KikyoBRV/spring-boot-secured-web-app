package ku.restaurant.security;

import jakarta.annotation.PostConstruct;
import jakarta.persistence.AttributeConverter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;
import java.util.HexFormat;

/**
 * Column-level encryption (Lab 7).
 *
 * Put @Convert(converter = AttributeEncryptor.class) on an entity attribute and JPA calls
 * convertToDatabaseColumn() when it writes the value (encrypt) and convertToEntityAttribute()
 * when it reads it (decrypt). The database, its backups and anyone using psql / the H2 console
 * only ever see the encrypted text; only this application holds the key.
 *
 * Differences from the plain AES example in the lab, and why:
 *  - AES-GCM instead of AES (which means AES/ECB): ECB turns equal texts into equal ciphertexts
 *    (so two users called "Jenny" are visibly the same) and does not notice if the data was changed.
 *    GCM is authenticated: a modified value is rejected instead of decrypting to garbage.
 *  - A fresh random 12-byte IV for every value, stored in front of the ciphertext.
 *  - A new Cipher for every call: a Cipher object is not thread-safe, and this class is a
 *    singleton used by many requests at the same time.
 *  - The key is 32 random bytes written as 64 hex characters (a full 256 bits). A 32-character
 *    hex string used directly as text would have only 128 bits of randomness.
 *  - null is allowed, text is converted with an explicit UTF-8 charset.
 *  - Stored values start with "v1:", so the format can change later (for example a new key).
 */
@Component
public class AttributeEncryptor implements AttributeConverter<String, String> {

    private static final String TRANSFORMATION = "AES/GCM/NoPadding";
    private static final String VERSION_PREFIX = "v1:";
    private static final int KEY_BYTES = 32;       // AES-256
    private static final int IV_BYTES = 12;        // the size recommended for GCM
    private static final int TAG_BITS = 128;       // GCM authentication tag

    Logger logger = LoggerFactory.getLogger(AttributeEncryptor.class);

    // Comes from the environment (.env -> DB_SECRET), never from the source code
    @Value("${db.secret}")
    private String secret;

    private final SecureRandom random = new SecureRandom();
    private SecretKey key;

    // Runs once, after the secret has been injected. The application refuses to start
    // with a missing or malformed key instead of failing later while saving data.
    @PostConstruct
    public void init() {
        byte[] keyBytes;
        try {
            keyBytes = HexFormat.of().parseHex(secret == null ? "" : secret.trim());
        } catch (IllegalArgumentException e) {
            // no cause is attached on purpose, so nothing about the secret is printed
            throw new IllegalStateException(invalidKeyMessage());
        }
        if (keyBytes.length != KEY_BYTES)
            throw new IllegalStateException(invalidKeyMessage());

        key = new SecretKeySpec(keyBytes, "AES");   // keeps its own copy of the bytes
        Arrays.fill(keyBytes, (byte) 0);
    }

    private static String invalidKeyMessage() {
        return "db.secret (DB_SECRET) must be exactly 64 hexadecimal characters (a 256-bit key). "
               + "Generate one with: openssl rand -hex 32";
    }

    // Called by JPA when WRITING to the database: plain text -> "v1:" + Base64(iv + ciphertext + tag)
    @Override
    public String convertToDatabaseColumn(String attribute) {
        if (attribute == null)
            return null;
        try {
            byte[] iv = new byte[IV_BYTES];
            random.nextBytes(iv);

            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, iv));
            byte[] encrypted = cipher.doFinal(attribute.getBytes(StandardCharsets.UTF_8));

            byte[] stored = ByteBuffer.allocate(iv.length + encrypted.length)
                                      .put(iv).put(encrypted).array();
            return VERSION_PREFIX + Base64.getEncoder().encodeToString(stored);

        } catch (GeneralSecurityException e) {
            // The message deliberately contains none of the data
            throw new IllegalStateException("Could not encrypt a database column value", e);
        }
    }

    // Called by JPA when READING from the database: "v1:..." -> plain text
    @Override
    public String convertToEntityAttribute(String dbData) {
        if (dbData == null)
            return null;

        if (!dbData.startsWith(VERSION_PREFIX)) {
            // A row written before encryption was switched on. It stays readable, so
            // existing users are not locked out, and it is encrypted the next time it is saved.
            logger.warn("An unencrypted value was found in an encrypted column");
            return dbData;
        }

        try {
            byte[] stored = Base64.getDecoder().decode(dbData.substring(VERSION_PREFIX.length()));
            if (stored.length < IV_BYTES + TAG_BITS / 8)
                throw new IllegalArgumentException("too short");

            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, stored, 0, IV_BYTES));
            byte[] plain = cipher.doFinal(stored, IV_BYTES, stored.length - IV_BYTES);
            return new String(plain, StandardCharsets.UTF_8);

        } catch (GeneralSecurityException | IllegalArgumentException e) {
            // Wrong key, or the stored value was changed. Fail closed: never return garbage.
            throw new IllegalStateException(
                    "Could not decrypt a database column value (wrong key, or the data was modified)", e);
        }
    }
}
