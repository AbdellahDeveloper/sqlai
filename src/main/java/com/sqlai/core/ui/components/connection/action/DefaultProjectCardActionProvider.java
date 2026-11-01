package com.sqlai.core.ui.components.connection.action;

import java.util.List;
import com.sqlai.core.ui.components.connection.ProjectCardController;

public class DefaultProjectCardActionProvider implements ProjectCardActionProvider {

    private static final DefaultProjectCardActionProvider INSTANCE = new DefaultProjectCardActionProvider();

    public static DefaultProjectCardActionProvider getInstance() {
        return INSTANCE;
    }

    @Override
    public List<ProjectCardAction> getActions(ProjectCardController controller) {
        return List.of(new DeleteProjectCardAction());
    }
}
