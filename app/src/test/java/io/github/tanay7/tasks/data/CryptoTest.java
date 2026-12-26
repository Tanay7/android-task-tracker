package io.github.tanay7.tasks.data;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.Arrays;

import org.junit.Test;

/** Password-protected backups: AES-256-GCM with a PBKDF2 key; wrong passwords and damage are detected. */
public class CryptoTest {

    private static final byte[] PLAIN = "SQLite format 3\u0000 and every task".getBytes(StandardCharsets.UTF_8);

    @Test
    public void roundTrip_withTheDefaultRounds() throws Exception {
        byte[] sealed = Backups.encrypt(PLAIN, "correct horse", Crypto.ITERATIONS);
        assertTrue(Crypto.isEncrypted(sealed));
        assertFalse("the content isn't readable", new String(sealed, StandardCharsets.ISO_8859_1).contains("every task"));
        assertArrayEquals(PLAIN, Backups.decrypt(sealed, "correct horse"));
        // header (magic, rounds, salt, start of the IVs) + text + 16-byte tag
        assertEquals(7 + 4 + 16 + 7 + PLAIN.length + 16, sealed.length);
    }

    @Test
    public void unicodePasswords_work() throws Exception {
        byte[] sealed = Backups.encrypt(PLAIN, "पासवर्ड🔒", 10_000);
        assertArrayEquals(PLAIN, Backups.decrypt(sealed, "पासवर्ड🔒"));
    }

    @Test
    public void eachFileHasItsOwnSaltAndIv() throws Exception {
        byte[] a = Backups.encrypt(PLAIN, "same password", 10_000), b = Backups.encrypt(PLAIN, "same password", 10_000);
        assertFalse(Arrays.equals(a, b));
    }

    @Test
    public void wrongPassword_isRefused() throws Exception {
        byte[] sealed = Backups.encrypt(PLAIN, "right one", 10_000);
        try {
            Backups.decrypt(sealed, "wrong one");
            fail("a wrong password must not give garbage");
        } catch (GeneralSecurityException expected) {
            // AEADBadTagException
        }
    }

    @Test
    public void anyChangedByte_isDetected() throws Exception {
        byte[] sealed = Backups.encrypt(PLAIN, "secret pw", 10_000);
        // the rounds, the salt, the IV, the text and the tag are all covered
        for (int at : new int[]{8, 12, 30, 40, sealed.length - 20, sealed.length - 1}) {
            byte[] damaged = sealed.clone();
            damaged[at] ^= 1;
            try {
                Backups.decrypt(damaged, "secret pw");
                fail("a change at byte " + at + " went unnoticed");
            } catch (GeneralSecurityException expected) {
                // detected
            }
        }
    }

    @Test
    public void cutShort_orNotEncrypted_isRefused() throws Exception {
        byte[] sealed = Backups.encrypt(PLAIN, "secret pw", 10_000);
        try {
            Backups.decrypt(Arrays.copyOf(sealed, 40), "secret pw");
            fail();
        } catch (Backup.Damaged expected) {
            // too short
        }
        assertFalse(Crypto.isEncrypted(PLAIN));
        assertFalse(Crypto.isEncrypted(new byte[3]));
        assertFalse(Crypto.isEncrypted(null));
    }

    @Test
    public void absurdRounds_areRefused_withoutWorkingThemOut() throws Exception {
        byte[] sealed = Backups.encrypt(PLAIN, "secret pw", 10_000);
        sealed[7] = 0x7F; // ~2 billion rounds
        long start = System.nanoTime();
        try {
            Backups.decrypt(sealed, "secret pw");
            fail();
        } catch (Backup.Damaged expected) {
            assertTrue("refused at once", System.nanoTime() - start < 2_000_000_000L);
        }
    }

    @Test
    public void emptyPassword_isRefused() throws Exception {
        try {
            Backups.encrypt(PLAIN, "");
            fail();
        } catch (GeneralSecurityException expected) {
            // a password is needed
        }
    }

    private static byte[] random(int size) {
        byte[] b = new byte[size];
        new java.util.Random(size).nextBytes(b);
        return b;
    }

    private static final int HEAD = 34, SEALED = Crypto.PIECE + 16;

    @Test
    public void contentOfAnySize_comesBack() throws Exception {
        for (int size : new int[]{0, 1, Crypto.PIECE - 1, Crypto.PIECE, Crypto.PIECE + 1, 2 * Crypto.PIECE, 3 * Crypto.PIECE + 5}) {
            byte[] plain = random(size), sealed = Backups.encrypt(plain, "secret pw");
            int pieces = Math.max(1, (size + Crypto.PIECE - 1) / Crypto.PIECE);
            assertEquals(HEAD + size + 16 * pieces, sealed.length);
            assertArrayEquals(String.valueOf(size), plain, Backups.decrypt(sealed, "secret pw"));
        }
    }

    private static void refused(String what, byte[] file) throws Exception {
        try {
            Backups.decrypt(file, "secret pw");
        } catch (GeneralSecurityException | Backup.Damaged expected) {
            return;
        }
        fail(what + " went unnoticed");
    }

    private static byte[] join(byte[] file, int... pieces) {
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        out.write(file, 0, HEAD);
        for (int p : pieces) {
            int at = HEAD + p * SEALED;
            out.write(file, at, Math.min(SEALED, file.length - at));
        }
        return out.toByteArray();
    }

    @Test
    public void piecesLeftOut_moved_orAdded_areDetected() throws Exception {
        byte[] file = Backups.encrypt(random(3 * Crypto.PIECE), "secret pw");
        assertArrayEquals("three pieces", file, join(file, 0, 1, 2));
        refused("a missing last piece", join(file, 0, 1));
        refused("only the first piece", join(file, 0));
        refused("a missing piece in the middle", join(file, 0, 2));
        refused("pieces in another order", join(file, 1, 0, 2));
        refused("a piece twice", join(file, 0, 1, 1, 2));
        refused("something after the end", Arrays.copyOf(file, file.length + 1));
        refused("no piece at all", join(file));
        for (int cut : new int[]{1, 15, 16, 17, SEALED - 1, SEALED + 1}) {
            refused("a file " + cut + " bytes shorter", Arrays.copyOf(file, file.length - cut));
        }
    }

    @Test
    public void filesFromBefore_stillOpen() throws Exception {
        byte[] plain = random(200_000), old = Backups.encryptOld(plain, "secret pw");
        assertTrue(Crypto.isEncrypted(old));
        assertArrayEquals(plain, Backups.decrypt(old, "secret pw"));
        old[100_000] ^= 1;
        refused("a change in an old file", old);
        refused("an old file cut short", Arrays.copyOf(old, 30));
    }
}
