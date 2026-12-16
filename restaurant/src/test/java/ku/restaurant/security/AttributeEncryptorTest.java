package ku.restaurant.security;

import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// Plain unit tests (no Spring context): the encryption code is security-critical, so its
// properties are checked directly. The keys below are test-only values.
class AttributeEncryptorTest {

    private static final String KEY_A = "00112233445566778899aabbccddeeff00112233445566778899aabbccddeeff";
    private static final String KEY_B = "ffeeddccbbaa99887766554433221100ffeeddccbbaa99887766554433221100";

    private AttributeEncryptor encryptorWith(String secret) {
        AttributeEncryptor encryptor = new AttributeEncryptor();
        ReflectionTestUtils.setField(encryptor, "secret", secret);
        encryptor.init();
        return encryptor;
    }

    @Test
    void encryptsAndDecryptsBackToTheSameText() {
        AttributeEncryptor encryptor = encryptorWith(KEY_A);

        String stored = encryptor.convertToDatabaseColumn("Jenny Smith");

        assertThat(stored).startsWith("v1:").doesNotContain("Jenny");
        assertThat(encryptor.convertToEntityAttribute(stored)).isEqualTo("Jenny Smith");
    }

    @Test
    void sameTextGivesDifferentCiphertextEveryTime() {
        // ECB would give identical output here, revealing that two people share a name
        AttributeEncryptor encryptor = encryptorWith(KEY_A);

        String first = encryptor.convertToDatabaseColumn("Jenny");
        String second = encryptor.convertToDatabaseColumn("Jenny");

        assertThat(first).isNotEqualTo(second);
        assertThat(encryptor.convertToEntityAttribute(first)).isEqualTo("Jenny");
        assertThat(encryptor.convertToEntityAttribute(second)).isEqualTo("Jenny");
    }

    @Test
    void handlesEmptyTextAndUnicode() {
        AttributeEncryptor encryptor = encryptorWith(KEY_A);

        assertThat(encryptor.convertToEntityAttribute(encryptor.convertToDatabaseColumn(""))).isEmpty();
        String thai = "สมชาย ใจดี";
        assertThat(encryptor.convertToEntityAttribute(encryptor.convertToDatabaseColumn(thai))).isEqualTo(thai);
    }

    @Test
    void nullStaysNull() {
        AttributeEncryptor encryptor = encryptorWith(KEY_A);

        assertThat(encryptor.convertToDatabaseColumn(null)).isNull();
        assertThat(encryptor.convertToEntityAttribute(null)).isNull();
    }

    @Test
    void aModifiedValueIsRejectedNotDecryptedToGarbage() {
        AttributeEncryptor encryptor = encryptorWith(KEY_A);
        String stored = encryptor.convertToDatabaseColumn("Jenny");

        byte[] bytes = Base64.getDecoder().decode(stored.substring(3));
        bytes[bytes.length - 1] ^= 1;                       // flip one bit of the tag
        String tampered = "v1:" + Base64.getEncoder().encodeToString(bytes);

        assertThatThrownBy(() -> encryptor.convertToEntityAttribute(tampered))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageNotContaining("Jenny");
    }

    @Test
    void aValueEncryptedWithAnotherKeyIsRejected() {
        String stored = encryptorWith(KEY_A).convertToDatabaseColumn("Jenny");

        assertThatThrownBy(() -> encryptorWith(KEY_B).convertToEntityAttribute(stored))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void garbageAfterThePrefixIsRejected() {
        AttributeEncryptor encryptor = encryptorWith(KEY_A);

        assertThatThrownBy(() -> encryptor.convertToEntityAttribute("v1:not-base64!!"))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> encryptor.convertToEntityAttribute("v1:AAAA"))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void anOldUnencryptedValueStillReadsSoExistingUsersAreNotLockedOut() {
        AttributeEncryptor encryptor = encryptorWith(KEY_A);

        assertThat(encryptor.convertToEntityAttribute("Jenny Smith")).isEqualTo("Jenny Smith");
    }

    @Test
    void refusesAMissingOrMalformedKey() {
        for (String bad : new String[]{"", "   ", "tooshort", "zz".repeat(32),
                                       "00".repeat(16), "00".repeat(33)}) {
            assertThatThrownBy(() -> encryptorWith(bad))
                    .as("key [%s]", bad.length() + " chars")
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("64 hexadecimal characters");
        }
    }
}
