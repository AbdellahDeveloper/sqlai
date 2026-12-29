package com.sqlai.harness;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Properties;

public final class ProviderEnvironment {
    private final Path file;
    private final Map<String, String> variables;

    public ProviderEnvironment(Path root, Map<String, String> variables) {
        file = root.resolve(".env");
        this.variables = variables;
    }

    public Properties read(String... keys) throws IOException {
        var values = new Properties();
        for (String key : keys) {
            if (variables.containsKey(key)) values.setProperty(key, variables.get(key));
        }
        if (!values.isEmpty()) return values;
        if (Files.exists(file)) {
            try (var reader = Files.newBufferedReader(file)) {
                values.load(reader);
            }
        }
        for (String key : keys) {
            if (values.containsKey(key)) return values;
        }
        try (var resource = ProviderEnvironment.class.getResourceAsStream("/sqlai-demo.properties")) {
            if (resource != null) values.load(resource);
        }
        values.values().removeIf(value -> value.toString().matches("@[A-Z_]+@"));
        return values;
    }
}
