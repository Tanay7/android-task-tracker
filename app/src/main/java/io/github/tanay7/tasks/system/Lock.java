package io.github.tanay7.tasks.system;

import android.os.SystemClock;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

import io.github.tanay7.tasks.data.Prefs;

/**
 * App lock: the PIN (kept only as a slow, salted hash) and whether the app is unlocked. The app
 * asks again when it comes back after being away for longer than the chosen delay.
 */
public final class Lock {

    /** PBKDF2 rounds: a guessed PIN costs time even with the settings file in hand. */
    static final int ROUNDS = 120_000;
    /** Away this long after opening another app on purpose (a photo, a file) doesn't lock. */
    static final long PURPOSE_GRACE_MS = 5 * 60 * 1000L;

    private static boolean unlocked;
    private static long leftAt;
    private static boolean leftOnPurpose;

    private Lock() {}

    /** The app went to the background ({@code onPurpose}: to another app it opened, such as the camera). */
    public static void onLeave(boolean onPurpose) {
        leftAt = SystemClock.elapsedRealtime();
        leftOnPurpose = onPurpose;
    }

    /** The app came back: locks if it was away too long. */
    public static void onReturn(Prefs prefs) {
        if (leftAt == 0) return;
        long away = SystemClock.elapsedRealtime() - leftAt;
        long allowed = prefs.lockDelay() * 1000L;
        if (leftOnPurpose) allowed = Math.max(allowed, PURPOSE_GRACE_MS);
        if (away >= allowed) unlocked = false;
        leftAt = 0;
    }

    public static boolean needsUnlock(Prefs prefs) {
        return prefs.lockEnabled() && !unlocked;
    }

    public static void unlock() {
        unlocked = true;
        leftAt = 0;
    }

    /** For tests: as after a fresh start. */
    public static void reset() {
        unlocked = false;
        leftAt = 0;
        leftOnPurpose = false;
    }

    static String newSalt() {
        byte[] b = new byte[16];
        new SecureRandom().nextBytes(b);
        return hex(b);
    }

    static String hash(String salt, String pin, int rounds) {
        try {
            PBEKeySpec spec = new PBEKeySpec(pin.toCharArray(), salt.getBytes(StandardCharsets.UTF_8), rounds, 256);
            byte[] key = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
            spec.clearPassword();
            return "p1:" + rounds + ":" + hex(key);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static String hex(byte[] b) {
        StringBuilder sb = new StringBuilder();
        for (byte x : b) sb.append(String.format("%02x", x));
        return sb.toString();
    }

    public static boolean check(Prefs prefs, String pin) {
        String expected = prefs.pinHash();
        if (expected == null) return false;
        String[] parts = expected.split(":");
        int rounds;
        try {
            rounds = parts.length == 3 ? Integer.parseInt(parts[1]) : -1;
        } catch (NumberFormatException e) {
            rounds = -1;
        }
        if (rounds < 10_000 || rounds > 10_000_000) return false;
        return MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8),
                hash(prefs.pinSalt(), pin, rounds).getBytes(StandardCharsets.UTF_8));
    }

    public static void setPin(Prefs prefs, String pin) {
        String salt = newSalt();
        prefs.setPin(salt, hash(salt, pin, ROUNDS));
        unlock();
    }
}
