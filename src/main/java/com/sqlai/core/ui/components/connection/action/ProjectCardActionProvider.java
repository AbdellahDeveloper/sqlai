package com.sqlai.core.ui.components.connection.action;

import java.util.List;
import com.sqlai.core.ui.components.connection.ProjectCardController;

public interface ProjectCardActionProvider {
    List<ProjectCardAction> getActions(ProjectCardController controller);
}
