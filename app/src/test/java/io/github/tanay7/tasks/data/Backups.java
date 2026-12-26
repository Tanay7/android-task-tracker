package io.github.tanay7.tasks.data;

import android.content.Context;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import javax.crypto.Cipher;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;

/** Small backups in memory, for tests. */
public final class Backups {

    private Backups() {}

    /** Only the database, with the settings in it (a backup of version 1.0). */
    public static byte[] db(Context c, Repo repo, Prefs prefs) throws Exception {
        File f = DbBackup.export(c, repo, prefs);
        try {
            return Files.readAllBytes(f.toPath());
        } finally {
            DbBackup.deleteWithSidecars(f);
        }
    }

    public static byte[] full(Context c, Repo repo, Prefs prefs) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        DbBackup.writeFull(c, repo, prefs, out);
        return out.toByteArray();
    }

    public static DbBackup.Info restore(Context c, Repo repo, Prefs prefs, byte[] backup) throws Exception {
        return restore(c, repo, prefs, new ByteArrayInputStream(backup), null);
    }

    public static DbBackup.Info restore(Context c, Repo repo, Prefs prefs, InputStream backup, String password) throws Exception {
        DbBackup.Unpacked u = DbBackup.unpack(c, backup, password);
        try {
            return DbBackup.restore(c, repo, prefs, u);
        } finally {
            u.delete();
        }
    }

    public static byte[] encrypt(byte[] plain, String password) throws Exception {
        return encrypt(plain, password, 10_000);
    }

    static byte[] encrypt(byte[] plain, String password, int rounds) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Crypto.Sealer s = new Crypto.Sealer(out, password, rounds);
        s.write(plain);
        s.finish();
        return out.toByteArray();
    }

    /** As the versions up to 2.2.0 did it: all in one piece. */
    public static byte[] encryptOld(byte[] plain, String password) throws Exception {
        byte[] salt = "sixteen bytes ok".getBytes(StandardCharsets.US_ASCII), iv = "twelve bytes".getBytes(StandardCharsets.US_ASCII);
        byte[] head = ByteBuffer.allocate(39).put("TTENC1\n".getBytes(StandardCharsets.US_ASCII)).putInt(20_000).put(salt).put(iv).array();
        byte[] key = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                .generateSecret(new PBEKeySpec(password.toCharArray(), salt, 20_000, 256)).getEncoded();
        Cipher aes = Cipher.getInstance("AES/GCM/NoPadding");
        aes.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key, "AES"), new GCMParameterSpec(128, iv));
        aes.updateAAD(head);
        byte[] sealed = aes.doFinal(plain);
        return ByteBuffer.allocate(head.length + sealed.length).put(head).put(sealed).array();
    }

    public static byte[] decrypt(byte[] file, String password) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        copy(Crypto.open(new ByteArrayInputStream(file), password), out);
        return out.toByteArray();
    }

    static void copy(InputStream in, OutputStream out) throws Exception {
        byte[] buf = new byte[10_000];
        int n;
        while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
    }
}
