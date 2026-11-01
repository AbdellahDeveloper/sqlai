package com.sqlai.core.ui.components.connection.action;

public interface ProjectCardAction {
    String getLabel();
    String getIconLiteral();
    String getIconColor();
    String getStyle();
    void execute(ProjectCardActionContext context);
}
