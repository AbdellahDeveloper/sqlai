package com.sqlai.harness.persistence;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import com.sqlai.core.project.database.ProjectDatabaseConnectionFactory;
import com.sqlai.core.project.database.SqliteConnectionFactory;
import com.sqlai.core.project.exception.ProjectException;
import com.sqlai.core.project.resolver.DefaultProjectPathResolver;
import com.sqlai.core.project.security.AesGcmEncryptionService;
import com.sqlai.core.project.security.EncryptionService;
import com.sqlai.harness.model.ModelConfig;
import com.sqlai.harness.model.ReasoningEffort;
import com.sqlai.harness.model.ModelProviderType;

public class SqliteModelRepository implements ModelRepository {

    private final Path indexPath;
    private final ProjectDatabaseConnectionFactory connectionFactory;
    private final HarnessDatabaseInitializer initializer;
    private final EncryptionService encryptionService;

    public SqliteModelRepository() {
        this(
                new DefaultProjectPathResolver().resolveIndexPath(),
                new SqliteConnectionFactory(),
                new HarnessDatabaseInitializer(),
                new AesGcmEncryptionService()
        );
    }

    public SqliteModelRepository(Path indexPath, EncryptionService encryptionService) {
        this(
                indexPath,
                new SqliteConnectionFactory(),
                new HarnessDatabaseInitializer(),
                encryptionService
        );
    }

    public SqliteModelRepository(
            Path indexPath,
            ProjectDatabaseConnectionFactory connectionFactory,
            HarnessDatabaseInitializer initializer,
            EncryptionService encryptionService
    ) {
        this.indexPath = Objects.requireNonNull(indexPath, "Index path cannot be null");
        this.connectionFactory = Objects.requireNonNull(connectionFactory, "Connection factory cannot be null");
        this.initializer = Objects.requireNonNull(initializer, "Initializer cannot be null");
        this.encryptionService = Objects.requireNonNull(encryptionService, "Encryption service cannot be null");
    }

    @Override
    public ModelConfig save(ModelConfig model) {
        saveAll(List.of(model));
        return model;
    }

    @Override
    public List<ModelConfig> saveAll(List<ModelConfig> models) {
        if (models == null || models.isEmpty()) {
            return List.of();
        }
        try {
            initializer.initializeIndex(indexPath);
            String sql = """
                INSERT OR REPLACE INTO models (
                    id, name, provider, model_id, api_url, api_key, context_window, supports_tools, is_default, reasoning_effort
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """;
            try (Connection connection = connectionFactory.getConnection(indexPath)) {
                connection.setAutoCommit(false);
                try (PreparedStatement stmt = connection.prepareStatement(sql)) {
                    if (models.stream().filter(ModelConfig::isDefault).count() > 1) {
                        throw new IllegalArgumentException("Only one default model is allowed");
                    }
                    if (models.stream().anyMatch(ModelConfig::isDefault)) {
                        try (var clear = connection.createStatement()) {
                            clear.executeUpdate("UPDATE models SET is_default = 0");
                        }
                    }
                    for (ModelConfig model : models) {
                        String plainKey = model.getApiKey();
                        String encryptedKey = (plainKey != null && !plainKey.isEmpty())
                                ? encryptionService.encrypt(plainKey)
                                : "";
                        stmt.setString(1, model.getId());
                        stmt.setString(2, model.getName());
                        stmt.setString(3, model.getProvider().name());
                        stmt.setString(4, model.getModelId());
                        stmt.setString(5, model.getApiUrl());
                        stmt.setString(6, encryptedKey);
                        stmt.setInt(7, model.getContextWindow());
                        stmt.setInt(8, model.isSupportsTools() ? 1 : 0);
                        stmt.setInt(9, model.isDefault() ? 1 : 0);
                        stmt.setString(10, model.getReasoningEffort().name());
                        stmt.addBatch();
                    }
                    stmt.executeBatch();
                }
                connection.commit();
            }
            return models;
        } catch (SQLException e) {
            throw new ProjectException("Failed to save model configurations", e);
        }
    }

    @Override
    public Optional<ModelConfig> findById(String id) {
        if (id == null || id.isBlank()) {
            return Optional.empty();
        }
        try {
            initializer.initializeIndex(indexPath);
            String sql = "SELECT id, name, provider, model_id, api_url, api_key, context_window, supports_tools, is_default, reasoning_effort FROM models WHERE id = ?";
            try (Connection connection = connectionFactory.getConnection(indexPath);
                 PreparedStatement stmt = connection.prepareStatement(sql)) {
                stmt.setString(1, id);
                try (ResultSet rs = stmt.executeQuery()) {
                    if (rs.next()) {
                        return Optional.of(mapRow(rs));
                    }
                }
            }
            return Optional.empty();
        } catch (SQLException e) {
            throw new ProjectException("Failed to load model configuration", e);
        }
    }

    @Override
    public List<ModelConfig> findAll() {
        try {
            initializer.initializeIndex(indexPath);
            List<ModelConfig> result = new ArrayList<>();
            String sql = "SELECT id, name, provider, model_id, api_url, api_key, context_window, supports_tools, is_default, reasoning_effort FROM models ORDER BY is_default DESC, name ASC";
            try (Connection connection = connectionFactory.getConnection(indexPath);
                 PreparedStatement stmt = connection.prepareStatement(sql);
                 ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    result.add(mapRow(rs));
                }
            }
            return result;
        } catch (SQLException e) {
            throw new ProjectException("Failed to list model configurations", e);
        }
    }

    @Override
    public Optional<ModelConfig> findDefault() {
        try {
            initializer.initializeIndex(indexPath);
            String sql = "SELECT id, name, provider, model_id, api_url, api_key, context_window, supports_tools, is_default, reasoning_effort FROM models WHERE is_default = 1 LIMIT 1";
            try (Connection connection = connectionFactory.getConnection(indexPath);
                 PreparedStatement stmt = connection.prepareStatement(sql);
                 ResultSet rs = stmt.executeQuery()) {
                if (rs.next()) {
                    return Optional.of(mapRow(rs));
                }
            }
            return Optional.empty();
        } catch (SQLException e) {
            throw new ProjectException("Failed to load default model configuration", e);
        }
    }

    @Override
    public void deleteByIds(List<String> ids) {
        if (ids.isEmpty()) {
            return;
        }
        try {
            initializer.initializeIndex(indexPath);
            try (Connection connection = connectionFactory.getConnection(indexPath);
                 PreparedStatement stmt = connection.prepareStatement("DELETE FROM models WHERE id = ?")) {
                connection.setAutoCommit(false);
                try {
                    for (String id : ids) {
                        stmt.setString(1, id);
                        stmt.addBatch();
                    }
                    stmt.executeBatch();
                    connection.commit();
                } catch (SQLException error) {
                    connection.rollback();
                    throw error;
                }
            }
        } catch (SQLException e) {
            throw new ProjectException("Failed to delete model configuration", e);
        }
    }

    private ModelConfig mapRow(ResultSet rs) throws SQLException {
        String encryptedKey = rs.getString("api_key");
        String decryptedKey = (encryptedKey != null && !encryptedKey.isEmpty())
                ? encryptionService.decrypt(encryptedKey)
                : "";

        return ModelConfig.builder()
                .id(rs.getString("id"))
                .name(rs.getString("name"))
                .provider(ModelProviderType.valueOf(rs.getString("provider")))
                .modelId(rs.getString("model_id"))
                .apiUrl(rs.getString("api_url"))
                .apiKey(decryptedKey)
                .contextWindow(rs.getInt("context_window"))
                .supportsTools(rs.getInt("supports_tools") == 1)
                .reasoningEffort(ReasoningEffort.valueOf(rs.getString("reasoning_effort")))
                .isDefault(rs.getInt("is_default") == 1)
                .build();
    }
}
