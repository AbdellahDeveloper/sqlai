package com.sqlai.core.project.resolver;

import java.io.File;
import java.net.URISyntaxException;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Objects;

public class DefaultProjectPathResolver implements ProjectPathResolver {

    private static final String DEFAULT_PROJECTS_DIR = "projects";
    private static final String DATABASE_FILE_NAME = "project.db";
    private static final String INDEX_FILE_NAME = "index.db";

    private final Path projectsRoot;

    public DefaultProjectPathResolver() {
        this(detectDefaultProjectsRoot());
    }

    public DefaultProjectPathResolver(Path customProjectsRoot) {
        this.projectsRoot = Objects.requireNonNull(customProjectsRoot, "Projects root cannot be null").toAbsolutePath().normalize();
    }

    private static Path detectDefaultProjectsRoot() {
        try {
            File codeSourceLocation = new File(DefaultProjectPathResolver.class.getProtectionDomain()
                    .getCodeSource()
                    .getLocation()
                    .toURI());
            Path appLocation = codeSourceLocation.toPath();
            if (codeSourceLocation.isFile()) {
                Path parent = appLocation.getParent();
                if (parent != null) {
                    return parent.resolve(DEFAULT_PROJECTS_DIR);
                }
            }
        } catch (URISyntaxException | SecurityException ignored) {
        }
        return Paths.get(System.getProperty("user.dir", ".")).resolve(DEFAULT_PROJECTS_DIR);
    }

    @Override
    public Path getProjectsRoot() {
        return projectsRoot;
    }

    @Override
    public Path resolveProjectDirectory(String projectName) {
        return projectsRoot.resolve(projectName);
    }

    @Override
    public Path resolveDatabasePath(String projectName) {
        return resolveProjectDirectory(projectName).resolve(DATABASE_FILE_NAME);
    }

    @Override
    public Path resolveIndexPath() {
        return projectsRoot.resolve(INDEX_FILE_NAME);
    }
}
