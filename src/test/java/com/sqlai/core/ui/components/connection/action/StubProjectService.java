package com.sqlai.core.ui.components.connection.action;

import java.util.Collections;
import java.util.List;
import java.util.Optional;

import com.sqlai.core.db.dto.ConnectionConfig;
import com.sqlai.core.project.model.Project;
import com.sqlai.core.project.resolver.ProjectPathResolver;
import com.sqlai.core.project.service.ProjectService;

public class StubProjectService implements ProjectService {

    @Override
    public Project createProject(String name) {
        return null;
    }

    @Override
    public Project createProject(String name, String dbType, ConnectionConfig connectionConfig) {
        return null;
    }

    @Override
    public Optional<Project> getProject(String name) {
        return Optional.empty();
    }

    @Override
    public List<Project> getAllProjects() {
        return Collections.emptyList();
    }

    @Override
    public boolean projectExists(String name) {
        return false;
    }

    @Override
    public void deleteProject(String name) {
    }

    @Override
    public ProjectPathResolver getPathResolver() {
        return null;
    }
}
