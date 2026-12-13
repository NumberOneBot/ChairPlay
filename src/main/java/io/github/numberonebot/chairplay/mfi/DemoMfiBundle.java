package io.github.numberonebot.chairplay.mfi;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Arrays;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/** Release packaging and the desktop reader share this reversible mask. The key ships with the app. */
public record DemoMfiBundle(byte[] identity, byte[] certificate) {
    public static final String FILE_NAME = "ifm.bin";
    private static final int LIMIT = 16384;
    private static final int IV_SIZE = 12;
    private static final int TAG_SIZE = 16;
    private static final int MAX_SIZE = IV_SIZE + TAG_SIZE + Integer.BYTES + 2 * LIMIT;

    public DemoMfiBundle {
        checkSize(identity.length);
        checkSize(certificate.length);
    }

    private static void checkSize(int size) {
        if (size < 1 || size > LIMIT) throw new IllegalArgumentException("Invalid demo MFi file size");
    }

    private static Cipher cipher(int mode, byte[] iv) throws GeneralSecurityException, IOException {
        byte[] digest;
        try (var icon = DemoMfiBundle.class.getResourceAsStream("/icons/chairplay-32.png")) {
            if (icon == null) throw new IOException("Missing ChairPlay window icon");
            digest = MessageDigest.getInstance("SHA-256").digest(icon.readAllBytes());
        }
        var key = new SecretKeySpec(digest, 0, 16, "AES");
        var cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(mode, key, new GCMParameterSpec(TAG_SIZE * 8, iv));
        return cipher;
    }

    public void write(Path path) throws IOException, GeneralSecurityException {
        byte[] iv = new byte[IV_SIZE];
        new SecureRandom().nextBytes(iv);
        var payload = ByteBuffer.allocate(Integer.BYTES + identity.length + certificate.length)
            .putInt(identity.length).put(identity).put(certificate).array();
        try {
            var encrypted = cipher(Cipher.ENCRYPT_MODE, iv).doFinal(payload);
            Files.write(path, ByteBuffer.allocate(iv.length + encrypted.length).put(iv).put(encrypted).array());
        } finally {
            Arrays.fill(payload, (byte) 0);
        }
    }

    public static DemoMfiBundle read(Path path) throws IOException, GeneralSecurityException {
        byte[] bytes;
        try (var input = Files.newInputStream(path)) {
            bytes = input.readNBytes(MAX_SIZE + 1);
        }
        if (bytes.length <= IV_SIZE + TAG_SIZE + Integer.BYTES || bytes.length > MAX_SIZE)
            throw new IOException("Invalid demo MFi bundle size");
        var iv = Arrays.copyOf(bytes, IV_SIZE);
        var payload = cipher(Cipher.DECRYPT_MODE, iv).doFinal(bytes, IV_SIZE, bytes.length - IV_SIZE);
        try {
            int split = ByteBuffer.wrap(payload).getInt();
            checkSize(split);
            checkSize(payload.length - Integer.BYTES - split);
            int end = Integer.BYTES + split;
            return new DemoMfiBundle(Arrays.copyOfRange(payload, Integer.BYTES, end),
                Arrays.copyOfRange(payload, end, payload.length));
        } finally {
            Arrays.fill(payload, (byte) 0);
        }
    }
}
