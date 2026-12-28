package com.sqlai.core.ui.components.connection.action;

import static com.sqlai.core.logging.LogCategory.PROJECT;

import com.sqlai.core.project.service.DefaultProjectService;
import com.sqlai.core.project.service.ProjectService;
import com.sqlai.core.ui.services.AlertNotificationService;
import com.sqlai.core.ui.services.DefaultDialogService;
import com.sqlai.core.ui.services.IDialogService;
import com.sqlai.core.ui.services.NotificationType;

public class DeleteProjectCardAction implements ProjectCardAction {

    private final ProjectService projectService;
    private final IDialogService dialogService;

    public DeleteProjectCardAction() {
        this(DefaultProjectService.getInstance(), DefaultDialogService.getInstance());
    }

    public DeleteProjectCardAction(ProjectService projectService, IDialogService dialogService) {
        this.projectService = projectService;
        this.dialogService = dialogService;
    }

    @Override
    public String getLabel() {
        return "Delete";
    }

    @Override
    public String getIconLiteral() {
        return "fas-trash-alt";
    }

    @Override
    public String getIconColor() {
        return null;
    }

    @Override
    public String getStyle() {
        return null;
    }

    @Override
    public void execute(ProjectCardActionContext context) {
        String projectName = context.controller().getTitle();
        boolean confirmed = dialogService.showConfirmation(
                context.window(),
                "Delete Project",
                "Delete " + projectName + "?",
                "Are you sure you want to delete project \"" + projectName + "\"? This action is irreversible.",
                "Delete",
                "Cancel"
        );
        if (confirmed) {
            try {
                projectService.deleteProject(projectName);
                if (context.onCompleted() != null) {
                    context.onCompleted().run();
                }
            } catch (Exception e) {
                AlertNotificationService.getInstance().show(PROJECT,
                        NotificationType.ERROR,
                        "Failed to delete project: " + e.getMessage(),
                        e
                );
            }
        }
    }
}
