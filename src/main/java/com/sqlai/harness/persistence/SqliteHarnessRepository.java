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
import com.sqlai.harness.model.HarnessConfig;
import com.sqlai.harness.model.HarnessType;

public class SqliteHarnessRepository implements HarnessRepository {

    private final Path indexPath;
    private final ProjectDatabaseConnectionFactory connectionFactory;
    private final HarnessDatabaseInitializer initializer;

    public SqliteHarnessRepository() {
        this(
                new DefaultProjectPathResolver().resolveIndexPath(),
                new SqliteConnectionFactory(),
                new HarnessDatabaseInitializer()
        );
    }

    public SqliteHarnessRepository(Path indexPath) {
        this(indexPath, new SqliteConnectionFactory(), new HarnessDatabaseInitializer());
    }

    public SqliteHarnessRepository(
            Path indexPath,
            ProjectDatabaseConnectionFactory connectionFactory,
            HarnessDatabaseInitializer initializer
    ) {
        this.indexPath = Objects.requireNonNull(indexPath, "Index path cannot be null");
        this.connectionFactory = Objects.requireNonNull(connectionFactory, "Connection factory cannot be null");
        this.initializer = Objects.requireNonNull(initializer, "Initializer cannot be null");
    }

    @Override
    public HarnessConfig save(HarnessConfig harness) {
        Objects.requireNonNull(harness, "Harness cannot be null");
        try {
            initializer.initializeIndex(indexPath);
            String sql = """
                INSERT OR REPLACE INTO harnesses (
                    id, name, type, command, default_args, working_directory, enabled
                ) VALUES (?, ?, ?, ?, ?, ?, ?)
            """;
            try (Connection connection = connectionFactory.getConnection(indexPath);
                 PreparedStatement stmt = connection.prepareStatement(sql)) {
                stmt.setString(1, harness.getId());
                stmt.setString(2, harness.getName());
                stmt.setString(3, harness.getType().name());
                stmt.setString(4, harness.getCommand());
                stmt.setString(5, harness.getDefaultArgs());
                stmt.setString(6, harness.getWorkingDirectory());
                stmt.setInt(7, harness.isEnabled() ? 1 : 0);
                stmt.executeUpdate();
            }
            return harness;
        } catch (SQLException e) {
            throw new ProjectException("Failed to save harness configuration", e);
        }
    }

    @Override
    public Optional<HarnessConfig> findById(String id) {
        if (id == null || id.isBlank()) {
            return Optional.empty();
        }
        try {
            initializer.initializeIndex(indexPath);
            String sql = "SELECT id, name, type, command, default_args, working_directory, enabled FROM harnesses WHERE id = ?";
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
            throw new ProjectException("Failed to load harness configuration", e);
        }
    }

    @Override
    public List<HarnessConfig> findAll() {
        try {
            initializer.initializeIndex(indexPath);
            List<HarnessConfig> result = new ArrayList<>();
            String sql = "SELECT id, name, type, command, default_args, working_directory, enabled FROM harnesses ORDER BY name ASC";
            try (Connection connection = connectionFactory.getConnection(indexPath);
                 PreparedStatement stmt = connection.prepareStatement(sql);
                 ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    result.add(mapRow(rs));
                }
            }
            return result;
        } catch (SQLException e) {
            throw new ProjectException("Failed to list harness configurations", e);
        }
    }

    @Override
    public void deleteById(String id) {
        if (id == null || id.isBlank()) {
            return;
        }
        try {
            initializer.initializeIndex(indexPath);
            try (Connection connection = connectionFactory.getConnection(indexPath);
                 PreparedStatement stmt = connection.prepareStatement("DELETE FROM harnesses WHERE id = ?")) {
                stmt.setString(1, id);
                stmt.executeUpdate();
            }
        } catch (SQLException e) {
            throw new ProjectException("Failed to delete harness configuration", e);
        }
    }

    private HarnessConfig mapRow(ResultSet rs) throws SQLException {
        return HarnessConfig.builder()
                .id(rs.getString("id"))
                .name(rs.getString("name"))
                .type(HarnessType.valueOf(rs.getString("type")))
                .command(rs.getString("command"))
                .defaultArgs(rs.getString("default_args"))
                .workingDirectory(rs.getString("working_directory"))
                .enabled(rs.getInt("enabled") == 1)
                .build();
    }
}
