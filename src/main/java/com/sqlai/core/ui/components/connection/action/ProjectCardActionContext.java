package com.sqlai.core.ui.components.connection.action;

import com.sqlai.core.ui.components.connection.ProjectCardController;
import javafx.stage.Window;

public record ProjectCardActionContext(
    ProjectCardController controller,
    Window window,
    Runnable onCompleted
) {
}
