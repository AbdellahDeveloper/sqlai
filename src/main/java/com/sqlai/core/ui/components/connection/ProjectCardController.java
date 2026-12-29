package com.sqlai.core.ui.components.connection;

import java.io.IOException;
import java.util.List;

import com.sqlai.core.project.service.DefaultProjectService;
import com.sqlai.core.ui.components.connection.action.DefaultProjectCardActionProvider;
import com.sqlai.core.ui.components.connection.action.ProjectCardAction;
import com.sqlai.core.ui.components.connection.action.ProjectCardActionContext;
import com.sqlai.core.ui.components.connection.action.ProjectCardActionProvider;
import com.sqlai.core.ui.constants.UiConstants;
import com.sqlai.core.ui.controllers.WorkspaceController;

import javafx.event.Event;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Side;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.input.MouseEvent;
import javafx.scene.paint.Paint;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.kordamp.ikonli.javafx.FontIcon;

public class ProjectCardController {

    @FXML
    private Label titleLabel;

    @FXML
    private Label userLabel;

    @FXML
    private Label hostLabel;

    @FXML
    private Label dbTypeLabel;

    @FXML
    private Button menuButton;

    private String title;
    private String user;
    private String host;
    private String dbType;
    private String projectPath;
    private ProjectCardListener cardListener;
    private ProjectCardActionProvider actionProvider = DefaultProjectCardActionProvider.getInstance();
    private ContextMenu contextMenu;

    @FXML
    public void initialize() {
        if (menuButton != null) {
            menuButton.addEventFilter(MouseEvent.MOUSE_PRESSED, Event::consume);
            menuButton.addEventFilter(MouseEvent.MOUSE_RELEASED, Event::consume);
            menuButton.setOnMouseClicked(event -> {
                event.consume();
                showContextMenu();
            });
            menuButton.setOnMouseEntered(e -> menuButton.setStyle("-fx-background-color: #eaeef2; -fx-cursor: hand; -fx-padding: 2 6 2 6; -fx-background-radius: 3;"));
            menuButton.setOnMouseExited(e -> menuButton.setStyle("-fx-background-color: transparent; -fx-cursor: hand; -fx-padding: 2 6 2 6; -fx-background-radius: 3;"));
        }
    }

    public void setCardListener(ProjectCardListener cardListener) {
        this.cardListener = cardListener;
    }

    public void setActionProvider(ProjectCardActionProvider actionProvider) {
        this.actionProvider = actionProvider;
    }

    public void setData(String title, String user, String host, String dbType) {
        this.title = title;
        this.user = user;
        this.host = host;
        this.dbType = dbType;
        if (titleLabel != null) {
            titleLabel.setText(title);
        }
        if (userLabel != null) {
            userLabel.setText(user);
        }
        if (hostLabel != null) {
            hostLabel.setText(host);
        }
        if (dbTypeLabel != null) {
            dbTypeLabel.setText(dbType);
        }
    }

    public void setProjectPath(String projectPath) {
        this.projectPath = projectPath;
    }

    public String getProjectPath() {
        return projectPath;
    }

    public String getTitle() {
        if (title != null) {
            return title;
        }
        return titleLabel != null ? titleLabel.getText() : "";
    }

    public String getUser() {
        if (user != null) {
            return user;
        }
        return userLabel != null ? userLabel.getText() : "";
    }

    public String getHost() {
        if (host != null) {
            return host;
        }
        return hostLabel != null ? hostLabel.getText() : "";
    }

    public String getDbType() {
        if (dbType != null) {
            return dbType;
        }
        return dbTypeLabel != null ? dbTypeLabel.getText() : "";
    }

    private void showContextMenu() {
        if (contextMenu != null && contextMenu.isShowing()) {
            contextMenu.hide();
            return;
        }
        contextMenu = createContextMenu();
        contextMenu.show(menuButton, Side.BOTTOM, 0, 0);
    }

    private ContextMenu createContextMenu() {
        ContextMenu menu = new ContextMenu();
        List<ProjectCardAction> actions = actionProvider.getActions(this);
        for (ProjectCardAction action : actions) {
            MenuItem item = new MenuItem(action.getLabel());
            if (action.getIconLiteral() != null && !action.getIconLiteral().isBlank()) {
                FontIcon icon = new FontIcon(action.getIconLiteral());
                icon.setIconSize(12);
                if (action.getIconColor() != null && !action.getIconColor().isBlank()) {
                    icon.setIconColor(Paint.valueOf(action.getIconColor()));
                }
                item.setGraphic(icon);
            }
            if (action.getStyle() != null && !action.getStyle().isBlank()) {
                item.setStyle(action.getStyle());
            }
            item.setOnAction(e -> {
                Window window = menuButton != null && menuButton.getScene() != null ? menuButton.getScene().getWindow() : null;
                ProjectCardActionContext context = new ProjectCardActionContext(this, window, () -> {
                    if (cardListener != null) {
                        cardListener.onProjectDeleted(this);
                    }
                });
                action.execute(context);
            });
            menu.getItems().add(item);
        }
        return menu;
    }

    @FXML
    private void handleCardClick(MouseEvent event) throws IOException {
        FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/workspace-view.fxml"));
        Parent root = loader.load();

        String name = getTitle();
        String path = projectPath;
        if (path == null || path.isBlank()) {
            path = DefaultProjectService.getInstance()
                    .getPathResolver()
                    .resolveProjectDirectory(name)
                    .toAbsolutePath()
                    .toString();
        }

        WorkspaceController workspaceController = loader.getController();
        if (workspaceController != null) {
            workspaceController.initProject(name);
        }

        Stage workspaceStage = new Stage();
        workspaceStage.setOnHidden(hidden -> workspaceController.close());
        workspaceStage.setTitle(UiConstants.APP_TITLE + " Workspace - " + toTitleCase(name) + " (" + path + ")");
        workspaceStage.setScene(new Scene(root, UiConstants.DEFAULT_SCENE_WIDTH, UiConstants.DEFAULT_SCENE_HEIGHT));
        workspaceStage.setMaximized(true);
        workspaceStage.show();

        Stage currentStage = (Stage) ((Node) event.getSource()).getScene().getWindow();
        currentStage.close();
    }

    private String toTitleCase(String text) {
        if (text == null || text.isBlank()) {
            return text;
        }
        String[] words = text.trim().split("\\s+");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < words.length; i++) {
            String word = words[i];
            if (!word.isEmpty()) {
                if (i > 0) {
                    sb.append(" ");
                }
                boolean isAllUpper = word.chars().allMatch(c -> !Character.isLetter(c) || Character.isUpperCase(c));
                if (isAllUpper && word.length() > 1) {
                    sb.append(Character.toUpperCase(word.charAt(0))).append(word.substring(1).toLowerCase());
                } else {
                    sb.append(Character.toUpperCase(word.charAt(0))).append(word.substring(1));
                }
            }
        }
        return sb.toString();
    }
}
