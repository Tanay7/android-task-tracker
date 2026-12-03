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
        byte[] sealed = Crypto.encrypt(PLAIN, "correct horse");
        assertTrue(Crypto.isEncrypted(sealed));
        assertFalse("the content isn't readable", new String(sealed, StandardCharsets.ISO_8859_1).contains("every task"));
        assertArrayEquals(PLAIN, Crypto.decrypt(sealed, "correct horse"));
        // header (magic, rounds, salt, IV) + text + 16-byte tag
        assertEquals(7 + 4 + 16 + 12 + PLAIN.length + 16, sealed.length);
    }

    @Test
    public void unicodePasswords_work() throws Exception {
        byte[] sealed = Crypto.encrypt(PLAIN, "पासवर्ड🔒", 10_000);
        assertArrayEquals(PLAIN, Crypto.decrypt(sealed, "पासवर्ड🔒"));
    }

    @Test
    public void eachFileHasItsOwnSaltAndIv() throws Exception {
        byte[] a = Crypto.encrypt(PLAIN, "same password", 10_000), b = Crypto.encrypt(PLAIN, "same password", 10_000);
        assertFalse(Arrays.equals(a, b));
    }

    @Test
    public void wrongPassword_isRefused() throws Exception {
        byte[] sealed = Crypto.encrypt(PLAIN, "right one", 10_000);
        try {
            Crypto.decrypt(sealed, "wrong one");
            fail("a wrong password must not give garbage");
        } catch (GeneralSecurityException expected) {
            // AEADBadTagException
        }
    }

    @Test
    public void anyChangedByte_isDetected() throws Exception {
        byte[] sealed = Crypto.encrypt(PLAIN, "secret pw", 10_000);
        // the rounds, the salt, the IV, the text and the tag are all covered
        for (int at : new int[]{8, 12, 30, 40, sealed.length - 20, sealed.length - 1}) {
            byte[] damaged = sealed.clone();
            damaged[at] ^= 1;
            try {
                Crypto.decrypt(damaged, "secret pw");
                fail("a change at byte " + at + " went unnoticed");
            } catch (GeneralSecurityException expected) {
                // detected
            }
        }
    }

    @Test
    public void cutShort_orNotEncrypted_isRefused() throws Exception {
        byte[] sealed = Crypto.encrypt(PLAIN, "secret pw", 10_000);
        try {
            Crypto.decrypt(Arrays.copyOf(sealed, 40), "secret pw");
            fail();
        } catch (GeneralSecurityException expected) {
            // too short
        }
        assertFalse(Crypto.isEncrypted(PLAIN));
        assertFalse(Crypto.isEncrypted(new byte[3]));
        assertFalse(Crypto.isEncrypted(null));
    }

    @Test
    public void absurdRounds_areRefused_withoutWorkingThemOut() throws Exception {
        byte[] sealed = Crypto.encrypt(PLAIN, "secret pw", 10_000);
        sealed[7] = 0x7F; // ~2 billion rounds
        long start = System.nanoTime();
        try {
            Crypto.decrypt(sealed, "secret pw");
            fail();
        } catch (GeneralSecurityException expected) {
            assertTrue("refused at once", System.nanoTime() - start < 2_000_000_000L);
        }
    }

    @Test
    public void emptyPassword_isRefused() {
        try {
            Crypto.encrypt(PLAIN, "");
            fail();
        } catch (GeneralSecurityException expected) {
            // a password is needed
        }
    }
}
