package io.github.tanay7.tasks.data;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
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
 * It is sealed in pieces, each checked before its content is used, so that a file of any size takes
 * little memory. Layout: "TTENC2\n", the rounds (4 bytes), salt (16 bytes), a random start of the IVs
 * (7 bytes); then for each {@link #PIECE} bytes the ciphertext and its 16-byte tag. The IV of a piece is
 * that start, the number of the piece (4 bytes) and 1 for the last one, else 0: pieces can't be left
 * out, moved or cut off. Everything before the first piece is authenticated with each of them.
 * <p>
 * Up to version 2.2 a file was one piece ("TTENC1\n", the rounds, salt, a 12-byte IV, the ciphertext with
 * its tag). Those are still read, in one go as they were made.
 */
public final class Crypto {

    private static final byte[] MAGIC = "TTENC2\n".getBytes(StandardCharsets.US_ASCII), OLD = "TTENC1\n".getBytes(StandardCharsets.US_ASCII);
    static final int ITERATIONS = 600_000;
    /** A file asking for more rounds than this is refused (it would only make the phone busy). */
    private static final int MAX_ITERATIONS = 10_000_000, MIN_ITERATIONS = 10_000;
    private static final int SALT = 16, IV = 12, START = 7, TAG = 16;
    private static final int HEAD = MAGIC.length + 4 + SALT + START;
    /** So much of the content is in one piece; less in the last. */
    static final int PIECE = 64 * 1024;

    /** Shortest password accepted for backups. */
    public static final int MIN_PASSWORD = 6;

    private Crypto() {}

    /** Whether a file that starts like this is password-protected. */
    public static boolean isEncrypted(byte[] head) {
        return starts(head, MAGIC) || starts(head, OLD);
    }

    private static boolean starts(byte[] data, byte[] with) {
        return data != null && data.length >= with.length && Arrays.equals(Arrays.copyOf(data, with.length), with);
    }

    /** What is written into the result goes to {@code out} protected. Call {@link Sealer#finish} at the end. */
    public static Sealer seal(OutputStream out, String password) throws GeneralSecurityException, IOException {
        return new Sealer(out, password, ITERATIONS);
    }

    /**
     * The content of a password-protected file. Throws a GeneralSecurityException when the password is
     * wrong; reading throws {@link Backup.Damaged} when the file was changed or is cut short further on.
     */
    public static InputStream open(InputStream in, String password) throws GeneralSecurityException, IOException {
        byte[] magic = new byte[MAGIC.length];
        if (fill(in, magic, 0) < magic.length || !isEncrypted(magic)) throw new Backup.NotABackup("not password-protected");
        return starts(magic, OLD) ? old(in, password) : new Opener(in, password);
    }

    /** One piece of a file: its number and whether it is the last are part of the IV. */
    private static int piece(Cipher c, int mode, SecretKeySpec key, byte[] head, int number, boolean last,
                             byte[] from, int size, byte[] to) throws GeneralSecurityException {
        byte[] iv = ByteBuffer.allocate(IV).put(head, HEAD - START, START).putInt(number).put((byte) (last ? 1 : 0)).array();
        c.init(mode, key, new GCMParameterSpec(TAG * 8, iv));
        c.updateAAD(head);
        return c.doFinal(from, 0, size, to, 0);
    }

    public static final class Sealer extends OutputStream {
        private final OutputStream out;
        private final byte[] head, plain = new byte[PIECE], sealed = new byte[PIECE + TAG];
        private final SecretKeySpec key;
        private final Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        private int size, number;

        Sealer(OutputStream out, String password, int iterations) throws GeneralSecurityException, IOException {
            SecureRandom random = new SecureRandom();
            byte[] salt = new byte[SALT], start = new byte[START];
            random.nextBytes(salt);
            random.nextBytes(start);
            this.out = out;
            key = key(password, salt, iterations);
            head = ByteBuffer.allocate(HEAD).put(MAGIC).putInt(iterations).put(salt).put(start).array();
            out.write(head);
        }

        @Override
        public void write(int b) throws IOException {
            write(new byte[]{(byte) b}, 0, 1);
        }

        @Override
        public void write(byte[] b, int off, int len) throws IOException {
            while (len > 0) {
                // a full piece waits for what comes after it: it may be the last
                if (size == PIECE) next(false);
                int n = Math.min(len, PIECE - size);
                System.arraycopy(b, off, plain, size, n);
                size += n;
                off += n;
                len -= n;
            }
        }

        private void next(boolean last) throws IOException {
            try {
                out.write(sealed, 0, piece(cipher, Cipher.ENCRYPT_MODE, key, head, number++, last, plain, size, sealed));
            } catch (GeneralSecurityException e) {
                throw new IOException("Could not encrypt the backup", e);
            }
            size = 0;
        }

        /** Writes the last piece. A file without it is refused, so one that was given up half-way never passes for a backup. */
        public void finish() throws IOException {
            next(true);
            out.flush();
        }
    }

    private static final class Opener extends InputStream {
        private final InputStream in;
        /** One byte more than a piece: when it can't be filled, the piece is the last. */
        private final byte[] head = new byte[HEAD], sealed = new byte[PIECE + TAG + 1], plain = new byte[PIECE + TAG];
        private final SecretKeySpec key;
        private final Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        private int had, at, size, number;
        private boolean ended;

        Opener(InputStream in, String password) throws GeneralSecurityException, IOException {
            this.in = in;
            System.arraycopy(MAGIC, 0, head, 0, MAGIC.length);
            if (fill(in, head, MAGIC.length) < HEAD) throw new Backup.Damaged();
            key = key(password, Arrays.copyOfRange(head, HEAD - START - SALT, HEAD - START), rounds(head));
            next();
        }

        private void next() throws GeneralSecurityException, IOException {
            had = fill(in, sealed, had);
            ended = had < sealed.length;
            int n = ended ? had : PIECE + TAG;
            if (n < TAG) throw new Backup.Damaged();
            size = piece(cipher, Cipher.DECRYPT_MODE, key, head, number++, ended, sealed, n, plain);
            at = 0;
            sealed[0] = sealed[PIECE + TAG];
            had = 1;
        }

        @Override
        public int read() throws IOException {
            byte[] b = new byte[1];
            return read(b, 0, 1) < 0 ? -1 : b[0] & 0xFF;
        }

        @Override
        public int read(byte[] b, int off, int len) throws IOException {
            if (len == 0) return 0;
            while (at == size) {
                if (ended) return -1;
                try {
                    next();
                } catch (GeneralSecurityException e) {
                    // the password was right for the first piece
                    throw new Backup.Damaged();
                }
            }
            int n = Math.min(len, size - at);
            System.arraycopy(plain, at, b, off, n);
            at += n;
            return n;
        }
    }

    /** A file from version 2.2 or before: one piece, so all of it has to be in memory. */
    private static InputStream old(InputStream in, String password) throws GeneralSecurityException, IOException {
        byte[] head = Arrays.copyOf(OLD, OLD.length + 4 + SALT + IV);
        if (fill(in, head, OLD.length) < head.length) throw new Backup.Damaged();
        SecretKeySpec key = key(password, Arrays.copyOfRange(head, OLD.length + 4, OLD.length + 4 + SALT), rounds(head));
        try {
            ByteArrayOutputStream sealed = new ByteArrayOutputStream(Math.max(1024, in.available()));
            byte[] buf = new byte[PIECE];
            int n;
            while ((n = in.read(buf)) > 0) sealed.write(buf, 0, n);
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(TAG * 8, head, head.length - IV, IV));
            c.updateAAD(head);
            return new ByteArrayInputStream(c.doFinal(sealed.toByteArray()));
        } catch (OutOfMemoryError e) {
            throw new IOException("this old backup needs more memory than the phone gives an app", e);
        }
    }

    /** Fills {@code b} from {@code from} on, unless the file ends before; returns how much of it is filled then. */
    private static int fill(InputStream in, byte[] b, int from) throws IOException {
        int n;
        while (from < b.length && (n = in.read(b, from, b.length - from)) > 0) from += n;
        return from;
    }

    private static int rounds(byte[] head) throws Backup.Damaged {
        int rounds = ByteBuffer.wrap(head, MAGIC.length, 4).getInt();
        if (rounds < MIN_ITERATIONS || rounds > MAX_ITERATIONS) throw new Backup.Damaged();
        return rounds;
    }

    private static SecretKeySpec key(String password, byte[] salt, int iterations) throws GeneralSecurityException {
        if (password == null || password.isEmpty()) throw new GeneralSecurityException("Empty password");
        PBEKeySpec spec = new PBEKeySpec(password.toCharArray(), salt, iterations, 256);
        try {
            return new SecretKeySpec(SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded(), "AES");
        } finally {
            spec.clearPassword();
        }
    }
}
