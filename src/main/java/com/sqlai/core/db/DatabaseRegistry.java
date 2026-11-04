package com.sqlai.core.db;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.sqlai.core.db.provider.MySqlProvider;
import com.sqlai.core.db.provider.PostgreSqlProvider;

public final class DatabaseRegistry {

    private static final Map<String, DatabaseProvider> REGISTRY = new LinkedHashMap<>();

    static {
        register(new MySqlProvider());
        register(new PostgreSqlProvider());
    }

    private DatabaseRegistry() {
    }

    public static void register(DatabaseProvider provider) {
        if (provider != null)
            REGISTRY.put(provider.getId().toLowerCase(), provider);

    }

    public static List<DatabaseProvider> getAvailableProviders() {
        return new ArrayList<>(REGISTRY.values());
    }

    public static Optional<DatabaseProvider> getById(String id) {
        if (id == null)
            return Optional.empty();
        return Optional.ofNullable(REGISTRY.get(id.toLowerCase()));
    }

    public static Optional<DatabaseProvider> getByDisplayName(String displayName) {
        if (displayName == null)
            return Optional.empty();
        return REGISTRY.values().stream().filter(p -> p.getDisplayName().equalsIgnoreCase(displayName)).findFirst();
    }
}
