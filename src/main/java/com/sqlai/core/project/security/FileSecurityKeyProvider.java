package com.sqlai.core.project.security;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Objects;

import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

public class FileSecurityKeyProvider implements SecurityKeyProvider {

    private static final String DEFAULT_SECURITY_DIR = ".security";
    private static final String DEFAULT_KEY_FILE = ".master.key";
    private static final String ALGORITHM = "AES";
    private static final int KEY_SIZE = 256;

    private final Path keyFilePath;
    private volatile SecretKey cachedKey;

    public FileSecurityKeyProvider() {
        this(detectDefaultKeyPath());
    }

    public FileSecurityKeyProvider(Path keyFilePath) {
        this.keyFilePath = Objects.requireNonNull(keyFilePath, "Key file path cannot be null");
    }

    private static Path detectDefaultKeyPath() {
        String baseDir = System.getProperty("user.dir", ".");
        return Paths.get(baseDir, DEFAULT_SECURITY_DIR, DEFAULT_KEY_FILE);
    }

    @Override
    public SecretKey getKey() {
        if (cachedKey != null) {
            return cachedKey;
        }

        synchronized (this) {
            if (cachedKey != null) {
                return cachedKey;
            }

            try {
                if (!Files.exists(keyFilePath)) {
                    cachedKey = generateAndSaveKey();
                } else {
                    byte[] keyBytes = Files.readAllBytes(keyFilePath);
                    cachedKey = new SecretKeySpec(keyBytes, ALGORITHM);
                }
                return cachedKey;
            } catch (IOException | NoSuchAlgorithmException e) {
                throw new EncryptionException("Failed to load or generate master key at: " + keyFilePath, e);
            }
        }
    }

    private SecretKey generateAndSaveKey() throws NoSuchAlgorithmException, IOException {
        Path parent = keyFilePath.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }

        KeyGenerator keyGenerator = KeyGenerator.getInstance(ALGORITHM);
        keyGenerator.init(KEY_SIZE, new SecureRandom());
        SecretKey secretKey = keyGenerator.generateKey();

        byte[] encodedKey = secretKey.getEncoded();
        Files.write(keyFilePath, encodedKey);

        restrictFilePermissions(keyFilePath.toFile());

        return secretKey;
    }

    private void restrictFilePermissions(File file) {
        try {
            file.setReadable(false, false);
            file.setReadable(true, true);
            file.setWritable(false, false);
            file.setWritable(true, true);
            file.setExecutable(false, false);
        } catch (SecurityException ignored) {
        }
    }
}
