package com.sqlai.core.project.resolver;

import java.nio.file.Path;

public interface ProjectPathResolver {

    static Path scriptsDirectory(Path project) {
        return project.resolve("scripts");
    }
    Path getProjectsRoot();
    Path resolveProjectDirectory(String projectName);
    Path resolveDatabasePath(String projectName);
    Path resolveIndexPath();
}
