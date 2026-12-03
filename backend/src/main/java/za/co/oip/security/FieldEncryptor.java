package za.co.oip.security;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import za.co.oip.common.error.Exceptions.BusinessRuleException;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;

/**
 * Encrypts individual sensitive values (e.g. directors' identity numbers) with AES-256-GCM before they are stored.
 * The key comes from {@code OIP_DATA_ENCRYPTION_KEY} (base64 of 32 random bytes: {@code openssl rand -base64 32}).
 * Output format: {@code v1:<base64(iv || ciphertext+tag)>}; GCM authenticates the value, so tampering is detected.
 * <p>
 * Key rotation: put the new key in {@code OIP_DATA_ENCRYPTION_KEY} and the old one(s) in
 * {@code OIP_DATA_ENCRYPTION_PREVIOUS_KEYS} (comma-separated). Values still under an old key are read with it, and
 * {@link za.co.oip.companies.DataKeyRotation} re-encrypts them with the new key at start-up. Once it logs that
 * nothing is left under an old key, remove the previous keys. Values are encrypted only with the current key.
 */
@Component
public class FieldEncryptor {

    private static final String PREFIX = "v1:";
    private static final int IV_BYTES = 12;
    private static final int TAG_BITS = 128;

    private final SecretKeySpec key;
    private final List<SecretKeySpec> previousKeys;
    private final SecureRandom random = new SecureRandom();

    public FieldEncryptor(String base64Key) {
        this(base64Key, "");
    }

    @Autowired
    public FieldEncryptor(@Value("${oip.security.data-encryption-key:}") String base64Key,
                          @Value("${oip.security.previous-data-encryption-keys:}") String previousBase64Keys) {
        this.key = base64Key == null || base64Key.isBlank() ? null : parse(base64Key, "OIP_DATA_ENCRYPTION_KEY");
        List<SecretKeySpec> previous = new ArrayList<>();
        if (previousBase64Keys != null) {
            for (String k : previousBase64Keys.split(",")) {
                if (!k.isBlank()) previous.add(parse(k, "OIP_DATA_ENCRYPTION_PREVIOUS_KEYS"));
            }
        }
        if (key == null && !previous.isEmpty()) {
            throw new IllegalStateException("OIP_DATA_ENCRYPTION_PREVIOUS_KEYS is set but OIP_DATA_ENCRYPTION_KEY is not");
        }
        this.previousKeys = List.copyOf(previous);
    }

    private static SecretKeySpec parse(String base64Key, String name) {
        byte[] raw;
        try {
            raw = Base64.getDecoder().decode(base64Key.trim());
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException(name + " must be base64 (openssl rand -base64 32)");
        }
        if (raw.length != 32) {
            throw new IllegalStateException(name + " must decode to 32 bytes (openssl rand -base64 32)");
        }
        return new SecretKeySpec(raw, "AES");
    }

    public boolean isConfigured() {
        return key != null;
    }

    /** Whether old keys are configured, i.e. a rotation is in progress. */
    public boolean hasPreviousKeys() {
        return !previousKeys.isEmpty();
    }

    public String encrypt(String plaintext) {
        requireKey();
        try {
            byte[] iv = new byte[IV_BYTES];
            random.nextBytes(iv);
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, iv));
            byte[] ct = c.doFinal(plaintext.getBytes(StandardCharsets.UTF_8));
            return PREFIX + Base64.getEncoder().encodeToString(ByteBuffer.allocate(iv.length + ct.length).put(iv).put(ct).array());
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Encryption failed", e);
        }
    }

    /** Decrypts with the current key, or with a previous key during a rotation. */
    public String decrypt(String stored) {
        requireKey();
        byte[] all = unpack(stored);
        String plain = tryDecrypt(key, all);
        for (int i = 0; plain == null && i < previousKeys.size(); i++) {
            plain = tryDecrypt(previousKeys.get(i), all);
        }
        if (plain == null) {
            throw new IllegalStateException("Encrypted value could not be decrypted (wrong key or tampered data)");
        }
        return plain;
    }

    /**
     * The value encrypted with the current key if it is still under a previous key, otherwise null (nothing to do).
     * Throws if no configured key can read it.
     */
    public String reEncryptIfNeeded(String stored) {
        requireKey();
        if (tryDecrypt(key, unpack(stored)) != null) return null;
        return encrypt(decrypt(stored));
    }

    private static byte[] unpack(String stored) {
        if (stored == null || !stored.startsWith(PREFIX)) {
            throw new IllegalStateException("Unrecognised encrypted value");
        }
        byte[] all;
        try {
            all = Base64.getDecoder().decode(stored.substring(PREFIX.length()));
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException("Unrecognised encrypted value", e);
        }
        if (all.length <= IV_BYTES) throw new IllegalStateException("Unrecognised encrypted value");
        return all;
    }

    /** The plaintext, or null if this key does not authenticate the value. */
    private static String tryDecrypt(SecretKeySpec k, byte[] all) {
        try {
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.DECRYPT_MODE, k, new GCMParameterSpec(TAG_BITS, all, 0, IV_BYTES));
            return new String(c.doFinal(all, IV_BYTES, all.length - IV_BYTES), StandardCharsets.UTF_8);
        } catch (GeneralSecurityException e) {
            return null;
        }
    }

    private void requireKey() {
        if (key == null) {
            throw new BusinessRuleException("Identity numbers cannot be stored or used until the server has an encryption key "
                    + "(OIP_DATA_ENCRYPTION_KEY). Ask your platform administrator.");
        }
    }
}
