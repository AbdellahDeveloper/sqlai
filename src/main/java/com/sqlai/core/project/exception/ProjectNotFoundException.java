package com.sqlai.core.project.exception;

public class ProjectNotFoundException extends ProjectException {

    private final String projectName;

    public ProjectNotFoundException(String projectName) {
        super("Project not found: " + projectName);
        this.projectName = projectName;
    }

    public String getProjectName() {
        return projectName;
    }
}
