package za.co.oip.security;

import org.junit.jupiter.api.Test;
import za.co.oip.common.error.Exceptions.BusinessRuleException;

import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class FieldEncryptorTest {

    static final String KEY = Base64.getEncoder().encodeToString(new byte[32]);

    @Test
    void roundTripsWithAFreshIvEachTime() {
        FieldEncryptor e = new FieldEncryptor(KEY);
        String a = e.encrypt("8001015009087");
        String b = e.encrypt("8001015009087");
        assertThat(a).startsWith("v1:").isNotEqualTo(b);
        assertThat(e.decrypt(a)).isEqualTo("8001015009087");
    }

    @Test
    void detectsTamperingAndWrongKeys() {
        FieldEncryptor e = new FieldEncryptor(KEY);
        String c = e.encrypt("8001015009087");
        // Flip a bit in the decoded bytes: editing a base64 character can land on padding bits and change nothing.
        byte[] raw = Base64.getDecoder().decode(c.substring(3));
        raw[raw.length - 1] ^= 1;
        String tampered = "v1:" + Base64.getEncoder().encodeToString(raw);
        assertThatThrownBy(() -> e.decrypt(tampered)).isInstanceOf(IllegalStateException.class);

        byte[] other = new byte[32];
        other[0] = 1;
        assertThatThrownBy(() -> new FieldEncryptor(Base64.getEncoder().encodeToString(other)).decrypt(c))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void withoutAKeyItRefusesClearlyAndBadKeysFailAtStartup() {
        assertThatThrownBy(() -> new FieldEncryptor("").encrypt("x")).isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("OIP_DATA_ENCRYPTION_KEY");
        assertThatThrownBy(() -> new FieldEncryptor(Base64.getEncoder().encodeToString(new byte[16])))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void rotationReadsOldValuesAndReEncryptsThemWithTheNewKey() {
        byte[] raw = new byte[32];
        raw[0] = 7;
        String newKey = Base64.getEncoder().encodeToString(raw);
        String underOldKey = new FieldEncryptor(KEY).encrypt("8001015009087");

        FieldEncryptor rotating = new FieldEncryptor(newKey, KEY);
        assertThat(rotating.hasPreviousKeys()).isTrue();
        assertThat(rotating.decrypt(underOldKey)).isEqualTo("8001015009087");

        String rotated = rotating.reEncryptIfNeeded(underOldKey);
        assertThat(rotated).isNotNull().startsWith("v1:");
        assertThat(rotating.reEncryptIfNeeded(rotated)).as("already under the current key").isNull();
        assertThat(new FieldEncryptor(newKey).decrypt(rotated)).as("readable without the old key").isEqualTo("8001015009087");
        assertThatThrownBy(() -> new FieldEncryptor(newKey).decrypt(underOldKey)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void previousKeysNeedACurrentKeyAndAreValidated() {
        assertThatThrownBy(() -> new FieldEncryptor("", KEY)).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("OIP_DATA_ENCRYPTION_KEY is not");
        assertThatThrownBy(() -> new FieldEncryptor(KEY, "not-base64!"))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("PREVIOUS_KEYS");
        assertThat(new FieldEncryptor(KEY, " , ").hasPreviousKeys()).isFalse();
    }
}
