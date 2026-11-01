package com.sqlai.core.project.repository;

import java.util.List;
import java.util.Optional;
import com.sqlai.core.project.model.Project;

public interface ProjectRepository {
    Project save(Project project);
    Optional<Project> findByName(String name);
    List<Project> findAll();
    boolean existsByName(String name);
    void deleteByName(String name);
}
