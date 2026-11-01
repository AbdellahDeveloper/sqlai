package com.sqlai.core.project.exception;

public class ProjectAlreadyExistsException extends ProjectException {

    private final String projectName;

    public ProjectAlreadyExistsException(String projectName) {
        super("Project already exists: " + projectName);
        this.projectName = projectName;
    }

    public String getProjectName() {
        return projectName;
    }
}
