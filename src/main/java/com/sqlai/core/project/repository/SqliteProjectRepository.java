package com.sqlai.core.project.repository;

import java.io.IOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import com.sqlai.core.project.database.ProjectDatabaseConnectionFactory;
import com.sqlai.core.project.database.ProjectDatabaseInitializer;
import com.sqlai.core.project.database.SqliteConnectionFactory;
import com.sqlai.core.project.database.SqliteProjectDatabaseInitializer;
import com.sqlai.core.project.exception.ProjectException;
import com.sqlai.core.project.model.Project;
import com.sqlai.core.project.resolver.DefaultProjectPathResolver;
import com.sqlai.core.project.resolver.ProjectPathResolver;
import com.sqlai.core.project.security.AesGcmEncryptionService;
import com.sqlai.core.project.security.EncryptionService;

public class SqliteProjectRepository implements ProjectRepository {

    private final ProjectPathResolver pathResolver;
    private final ProjectDatabaseConnectionFactory connectionFactory;
    private final ProjectDatabaseInitializer databaseInitializer;
    private final EncryptionService encryptionService;

    public SqliteProjectRepository() {
        this(new DefaultProjectPathResolver(), new SqliteConnectionFactory(), new SqliteProjectDatabaseInitializer(), new AesGcmEncryptionService());
    }

    public SqliteProjectRepository(ProjectPathResolver pathResolver) {
        this(pathResolver, new SqliteConnectionFactory(), new SqliteProjectDatabaseInitializer(), new AesGcmEncryptionService());
    }

    public SqliteProjectRepository(ProjectPathResolver pathResolver, EncryptionService encryptionService) {
        this(pathResolver, new SqliteConnectionFactory(), new SqliteProjectDatabaseInitializer(), encryptionService);
    }

    public SqliteProjectRepository(ProjectPathResolver pathResolver,
                                   ProjectDatabaseConnectionFactory connectionFactory,
                                   ProjectDatabaseInitializer databaseInitializer,
                                   EncryptionService encryptionService) {
        this.pathResolver = Objects.requireNonNull(pathResolver, "Path resolver cannot be null");
        this.connectionFactory = Objects.requireNonNull(connectionFactory, "Connection factory cannot be null");
        this.databaseInitializer = Objects.requireNonNull(databaseInitializer, "Database initializer cannot be null");
        this.encryptionService = Objects.requireNonNull(encryptionService, "Encryption service cannot be null");
    }

    @Override
    public Project save(Project project) {
        Objects.requireNonNull(project, "Project cannot be null");
        Path projectsRoot = pathResolver.getProjectsRoot();
        Path projectDir = pathResolver.resolveProjectDirectory(project.getName());
        Path dbPath = pathResolver.resolveDatabasePath(project.getName());
        Path indexPath = pathResolver.resolveIndexPath();

        try {
            Files.createDirectories(projectsRoot);
            Files.createDirectories(projectDir);

            databaseInitializer.initialize(dbPath);

            String plainPassword = project.getPassword();
            String encryptedPassword = (plainPassword != null && !plainPassword.isEmpty())
                    ? encryptionService.encrypt(plainPassword)
                    : "";

            String projectSql = """
                INSERT OR REPLACE INTO project_info (
                    id, name, db_type, host, port, database_name, username, password, connection_string, created_at, updated_at
                ) VALUES (1, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """;

            try (Connection connection = connectionFactory.getConnection(dbPath);
                 PreparedStatement stmt = connection.prepareStatement(projectSql)) {
                stmt.setString(1, project.getName());
                stmt.setString(2, project.getDbType());
                stmt.setString(3, project.getHost());
                stmt.setInt(4, project.getPort());
                stmt.setString(5, project.getDatabaseName());
                stmt.setString(6, project.getUsername());
                stmt.setString(7, encryptedPassword);
                stmt.setString(8, project.getConnectionString());
                stmt.setString(9, project.getCreatedAt().toString());
                stmt.setString(10, project.getUpdatedAt().toString());
                stmt.executeUpdate();
            }

            databaseInitializer.initializeIndex(indexPath);

            String indexSql = """
                INSERT OR REPLACE INTO projects (
                    name, username, host, port, db_type
                ) VALUES (?, ?, ?, ?, ?)
            """;

            try (Connection connection = connectionFactory.getConnection(indexPath);
                 PreparedStatement stmt = connection.prepareStatement(indexSql)) {
                stmt.setString(1, project.getName());
                stmt.setString(2, project.getUsername());
                stmt.setString(3, project.getHost());
                stmt.setInt(4, project.getPort());
                stmt.setString(5, project.getDbType());
                stmt.executeUpdate();
            }

            return Project.builder()
                    .name(project.getName())
                    .directoryPath(projectDir)
                    .databasePath(dbPath)
                    .dbType(project.getDbType())
                    .host(project.getHost())
                    .port(project.getPort())
                    .databaseName(project.getDatabaseName())
                    .username(project.getUsername())
                    .password(project.getPassword())
                    .connectionString(project.getConnectionString())
                    .createdAt(project.getCreatedAt())
                    .updatedAt(project.getUpdatedAt())
                    .build();

        } catch (IOException | SQLException e) {
            throw new ProjectException("Failed to save project: " + project.getName(), e);
        }
    }

    @Override
    public Optional<Project> findByName(String name) {
        if (name == null || name.isBlank()) {
            return Optional.empty();
        }
        Path projectDir = pathResolver.resolveProjectDirectory(name);
        Path dbPath = pathResolver.resolveDatabasePath(name);

        if (!Files.exists(dbPath)) {
            removeStaleIndexEntry(name);
            return Optional.empty();
        }

        String sql = """
            SELECT name, db_type, host, port, database_name, username, password, connection_string, created_at, updated_at
            FROM project_info
            WHERE id = 1
        """;

        try (Connection connection = connectionFactory.getConnection(dbPath);
             PreparedStatement stmt = connection.prepareStatement(sql);
             ResultSet rs = stmt.executeQuery()) {

            if (!rs.next()) {
                return Optional.empty();
            }

            Instant createdAt = rs.getString("created_at") != null
                    ? Instant.parse(rs.getString("created_at"))
                    : Instant.now();
            Instant updatedAt = rs.getString("updated_at") != null
                    ? Instant.parse(rs.getString("updated_at"))
                    : createdAt;

            String storedEncryptedPassword = rs.getString("password");
            String decryptedPassword = (storedEncryptedPassword != null && !storedEncryptedPassword.isEmpty())
                    ? encryptionService.decrypt(storedEncryptedPassword)
                    : "";

            Project project = Project.builder()
                    .name(rs.getString("name"))
                    .directoryPath(projectDir)
                    .databasePath(dbPath)
                    .dbType(rs.getString("db_type"))
                    .host(rs.getString("host"))
                    .port(rs.getInt("port"))
                    .databaseName(rs.getString("database_name"))
                    .username(rs.getString("username"))
                    .password(decryptedPassword)
                    .connectionString(rs.getString("connection_string"))
                    .createdAt(createdAt)
                    .updatedAt(updatedAt)
                    .build();

            return Optional.of(project);

        } catch (SQLException e) {
            throw new ProjectException("Failed to read project info: " + name, e);
        }
    }

    @Override
    public List<Project> findAll() {
        Path indexPath = pathResolver.resolveIndexPath();
        if (!Files.exists(indexPath)) {
            return Collections.emptyList();
        }

        try {
            databaseInitializer.initializeIndex(indexPath);
        } catch (SQLException e) {
            throw new ProjectException("Failed to initialize index database", e);
        }

        List<Project> projects = new ArrayList<>();
        List<String> staleProjects = new ArrayList<>();

        String sql = "SELECT name, username, host, port, db_type FROM projects ORDER BY name COLLATE NOCASE ASC";

        try (Connection connection = connectionFactory.getConnection(indexPath);
             PreparedStatement stmt = connection.prepareStatement(sql);
             ResultSet rs = stmt.executeQuery()) {

            while (rs.next()) {
                String name = rs.getString("name");
                Path dbPath = pathResolver.resolveDatabasePath(name);

                if (!Files.exists(dbPath)) {
                    staleProjects.add(name);
                    continue;
                }

                Project project = Project.builder()
                        .name(name)
                        .username(rs.getString("username"))
                        .host(rs.getString("host"))
                        .port(rs.getInt("port"))
                        .dbType(rs.getString("db_type"))
                        .directoryPath(pathResolver.resolveProjectDirectory(name))
                        .databasePath(dbPath)
                        .build();

                projects.add(project);
            }

            if (!staleProjects.isEmpty()) {
                try (PreparedStatement delStmt = connection.prepareStatement("DELETE FROM projects WHERE name = ?")) {
                    for (String stale : staleProjects) {
                        delStmt.setString(1, stale);
                        delStmt.addBatch();
                    }
                    delStmt.executeBatch();
                }
            }

            return projects;

        } catch (SQLException e) {
            throw new ProjectException("Failed to read projects from index: " + indexPath, e);
        }
    }

    @Override
    public boolean existsByName(String name) {
        if (name == null || name.isBlank()) {
            return false;
        }
        Path dbPath = pathResolver.resolveDatabasePath(name);
        return Files.exists(dbPath);
    }

    @Override
    public void deleteByName(String name) {
        removeStaleIndexEntry(name);

        Path projectDir = pathResolver.resolveProjectDirectory(name);
        try {
            if (Files.exists(projectDir)) {
                Files.walkFileTree(projectDir, new SimpleFileVisitor<>() {
                    @Override
                    public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {
                        Files.deleteIfExists(file);
                        return FileVisitResult.CONTINUE;
                    }

                    @Override
                    public FileVisitResult postVisitDirectory(Path dir, IOException exc) throws IOException {
                        Files.deleteIfExists(dir);
                        return FileVisitResult.CONTINUE;
                    }
                });
            }
        } catch (IOException e) {
            throw new ProjectException("Failed to delete project directory: " + name, e);
        }
    }

    private void removeStaleIndexEntry(String name) {
        Path indexPath = pathResolver.resolveIndexPath();
        if (!Files.exists(indexPath)) {
            return;
        }

        try (Connection connection = connectionFactory.getConnection(indexPath);
             PreparedStatement stmt = connection.prepareStatement("DELETE FROM projects WHERE name = ?")) {
            stmt.setString(1, name);
            stmt.executeUpdate();
        } catch (SQLException ignored) {
        }
    }
}
