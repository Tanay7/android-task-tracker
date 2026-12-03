package io.github.tanay7.tasks.data;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Arrays;

import javax.crypto.Cipher;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Password protection for backup files. The key comes from the password with
 * PBKDF2-HMAC-SHA256 (600,000 rounds, a random salt per file) and the file is sealed with
 * AES-256-GCM, so a wrong password or a changed file is detected instead of giving garbage.
 * <p>
 * Layout: "TTENC1\n", the rounds (4 bytes), salt (16 bytes), IV (12 bytes), then the ciphertext
 * with its 16-byte tag. Everything before the ciphertext is authenticated too.
 */
public final class Crypto {

    private static final byte[] MAGIC = "TTENC1\n".getBytes(StandardCharsets.US_ASCII);
    static final int ITERATIONS = 600_000;
    /** A file asking for more rounds than this is refused (it would only make the phone busy). */
    private static final int MAX_ITERATIONS = 10_000_000, MIN_ITERATIONS = 10_000;
    private static final int SALT = 16, IV = 12, TAG_BITS = 128;
    private static final int HEAD = MAGIC.length + 4 + SALT + IV;

    /** Shortest password accepted for backups. */
    public static final int MIN_PASSWORD = 6;

    private Crypto() {}

    public static boolean isEncrypted(byte[] data) {
        if (data == null || data.length < MAGIC.length) return false;
        for (int i = 0; i < MAGIC.length; i++) if (data[i] != MAGIC[i]) return false;
        return true;
    }

    public static byte[] encrypt(byte[] plain, String password) throws GeneralSecurityException {
        return encrypt(plain, password, ITERATIONS);
    }

    static byte[] encrypt(byte[] plain, String password, int iterations) throws GeneralSecurityException {
        SecureRandom random = new SecureRandom();
        byte[] salt = new byte[SALT], iv = new byte[IV];
        random.nextBytes(salt);
        random.nextBytes(iv);
        byte[] head = ByteBuffer.allocate(HEAD).put(MAGIC).putInt(iterations).put(salt).put(iv).array();
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key(password, salt, iterations), "AES"), new GCMParameterSpec(TAG_BITS, iv));
        c.updateAAD(head);
        byte[] body = c.doFinal(plain);
        byte[] out = Arrays.copyOf(head, HEAD + body.length);
        System.arraycopy(body, 0, out, HEAD, body.length);
        return out;
    }

    /** Throws (an AEADBadTagException) when the password is wrong or the file was changed. */
    public static byte[] decrypt(byte[] data, String password) throws GeneralSecurityException {
        if (!isEncrypted(data) || data.length < HEAD + TAG_BITS / 8) {
            throw new GeneralSecurityException("Not a password-protected backup");
        }
        ByteBuffer b = ByteBuffer.wrap(data, MAGIC.length, 4);
        int iterations = b.getInt();
        if (iterations < MIN_ITERATIONS || iterations > MAX_ITERATIONS) throw new GeneralSecurityException("Damaged file");
        byte[] salt = Arrays.copyOfRange(data, MAGIC.length + 4, MAGIC.length + 4 + SALT);
        byte[] iv = Arrays.copyOfRange(data, MAGIC.length + 4 + SALT, HEAD);
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.DECRYPT_MODE, new SecretKeySpec(key(password, salt, iterations), "AES"), new GCMParameterSpec(TAG_BITS, iv));
        c.updateAAD(data, 0, HEAD);
        return c.doFinal(data, HEAD, data.length - HEAD);
    }

    private static byte[] key(String password, byte[] salt, int iterations) throws GeneralSecurityException {
        if (password == null || password.isEmpty()) throw new GeneralSecurityException("Empty password");
        PBEKeySpec spec = new PBEKeySpec(password.toCharArray(), salt, iterations, 256);
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
        } finally {
            spec.clearPassword();
        }
    }
}
