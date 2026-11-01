package com.sqlai.core.project.service;

import java.util.List;
import java.util.Optional;

import com.sqlai.core.db.dto.ConnectionConfig;
import com.sqlai.core.project.model.Project;
import com.sqlai.core.project.resolver.ProjectPathResolver;

public interface ProjectService {
    Project createProject(String name);
    Project createProject(String name, String dbType, ConnectionConfig connectionConfig);
    Optional<Project> getProject(String name);
    List<Project> getAllProjects();
    boolean projectExists(String name);
    void deleteProject(String name);
    ProjectPathResolver getPathResolver();
}
