package com.sqlai.harness.risk;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Map;
import com.sqlai.harness.ProviderEnvironment;
import java.util.Optional;

import com.sqlai.core.project.security.AesGcmEncryptionService;
import com.sqlai.core.project.security.EncryptionService;

public final class CloudflareSettings {
    private static final String ACCOUNT = "CLOUDFLARE_ACCOUNT_ID";
    private static final String TOKEN = "CLOUDFLARE_API_TOKEN";
    private final Path override;
    private final ProviderEnvironment environment;
    private final EncryptionService encryption;

    public CloudflareSettings() {
        this(Path.of("."), System.getenv(), new AesGcmEncryptionService());
    }

    public CloudflareSettings(Path root, Map<String, String> environment, EncryptionService encryption) {
        this.environment = new ProviderEnvironment(root, environment);
        this.encryption = encryption;
        override = root.resolve(".security/cloudflare.enc");
    }

    public record Credentials(String account, String token) {
        public Credentials {
            if (!account.matches("[a-fA-F0-9]{32}") || token.isBlank() || token.chars().anyMatch(Character::isWhitespace)) {
                throw new IllegalArgumentException("Enter a valid account ID and token");
            }
        }

        @Override
        public String toString() {
            return "Cloudflare credentials";
        }
    }

    public Optional<Credentials> resolve() throws IOException {
        if (hasOverride()) {
            String[] pair = encryption.decrypt(Files.readString(override)).split("\n", 2);
            if (pair.length != 2) {
                throw new IOException("Invalid saved Cloudflare settings");
            }
            return Optional.of(new Credentials(pair[0], pair[1]));
        }
        var properties = environment.read(ACCOUNT, TOKEN);
        if (!properties.containsKey(ACCOUNT) && !properties.containsKey(TOKEN)) {
            return Optional.empty();
        }
        return Optional.of(new Credentials(properties.getProperty(ACCOUNT, "").trim(), properties.getProperty(TOKEN, "").trim()));
    }

    public boolean hasOverride() {
        return Files.exists(override);
    }

    public void save(Credentials credentials) throws IOException {
        Files.createDirectories(override.getParent());
        Path temporary = Files.createTempFile(override.getParent(), "cloudflare", ".tmp");
        try {
            Files.writeString(temporary, encryption.encrypt(credentials.account() + "\n" + credentials.token()));
            Files.move(temporary, override, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    public void reset() throws IOException {
        Files.deleteIfExists(override);
    }
}
