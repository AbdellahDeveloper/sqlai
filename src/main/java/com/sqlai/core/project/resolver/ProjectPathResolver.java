package com.sqlai.core.project.resolver;

import java.nio.file.Path;

public interface ProjectPathResolver {
    Path getProjectsRoot();
    Path resolveProjectDirectory(String projectName);
    Path resolveDatabasePath(String projectName);
    Path resolveIndexPath();
}
