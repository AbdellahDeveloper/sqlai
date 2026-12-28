package com.sqlai.core.project.service;

import static com.sqlai.core.logging.LogCategory.PROJECT;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Pattern;

import com.sqlai.core.db.dto.ConnectionConfig;
import com.sqlai.core.project.exception.InvalidProjectNameException;
import com.sqlai.core.project.exception.ProjectAlreadyExistsException;
import com.sqlai.core.project.model.Project;
import com.sqlai.core.project.repository.ProjectRepository;
import com.sqlai.core.project.repository.SqliteProjectRepository;
import com.sqlai.core.project.resolver.DefaultProjectPathResolver;
import com.sqlai.core.project.resolver.ProjectPathResolver;

public class DefaultProjectService implements ProjectService {

    private static final Pattern INVALID_NAME_CHARS = Pattern.compile("[\\\\/:*?\"<>|]");

    private final ProjectRepository repository;
    private final ProjectPathResolver pathResolver;

    private static class InstanceHolder {
        private static final DefaultProjectService INSTANCE = new DefaultProjectService();
    }

    public static DefaultProjectService getInstance() {
        return InstanceHolder.INSTANCE;
    }

    public DefaultProjectService() {
        this(new DefaultProjectPathResolver());
    }

    public DefaultProjectService(ProjectPathResolver pathResolver) {
        this(new SqliteProjectRepository(pathResolver), pathResolver);
    }

    public DefaultProjectService(ProjectRepository repository, ProjectPathResolver pathResolver) {
        this.repository = Objects.requireNonNull(repository, "Project repository cannot be null");
        this.pathResolver = Objects.requireNonNull(pathResolver, "Path resolver cannot be null");
    }

    @Override
    public Project createProject(String name) {
        return createProject(name, "", null);
    }

    @Override
    public Project createProject(String name, String dbType, ConnectionConfig connectionConfig) {
        validateProjectName(name);

        String trimmedName = name.trim();
        if (repository.existsByName(trimmedName)) {
            throw new ProjectAlreadyExistsException(trimmedName);
        }

        Project.Builder builder = Project.builder()
                .name(trimmedName)
                .directoryPath(pathResolver.resolveProjectDirectory(trimmedName))
                .databasePath(pathResolver.resolveDatabasePath(trimmedName))
                .dbType(dbType != null ? dbType : "")
                .createdAt(Instant.now())
                .updatedAt(Instant.now());

        if (connectionConfig != null) {
            builder.host(connectionConfig.getHost())
                    .port(connectionConfig.getPort())
                    .databaseName(connectionConfig.getDatabase())
                    .username(connectionConfig.getUsername())
                    .password(connectionConfig.getPassword())
                    .connectionString(connectionConfig.getConnectionString());
        }

        var project = repository.save(builder.build());
        PROJECT.success("Project created", project.getName());
        return project;
    }

    @Override
    public Optional<Project> getProject(String name) {
        if (name == null || name.isBlank()) {
            return Optional.empty();
        }
        return repository.findByName(name.trim());
    }

    @Override
    public List<Project> getAllProjects() {
        return repository.findAll();
    }

    @Override
    public boolean projectExists(String name) {
        if (name == null || name.isBlank()) {
            return false;
        }
        return repository.existsByName(name.trim());
    }

    @Override
    public void deleteProject(String name) {
        if (name == null || name.isBlank()) {
            return;
        }
        repository.deleteByName(name.trim());
        PROJECT.info("Project removed", name.trim());
    }

    @Override
    public ProjectPathResolver getPathResolver() {
        return pathResolver;
    }

    private void validateProjectName(String name) {
        if (name == null || name.trim().isEmpty()) {
            throw new InvalidProjectNameException("Project name cannot be empty");
        }
        String trimmed = name.trim();
        if (INVALID_NAME_CHARS.matcher(trimmed).find()) {
            throw new InvalidProjectNameException("Project name contains invalid characters: " + trimmed);
        }
        if (".".equals(trimmed) || "..".equals(trimmed)) {
            throw new InvalidProjectNameException("Project name cannot be '.' or '..'");
        }
    }
}
