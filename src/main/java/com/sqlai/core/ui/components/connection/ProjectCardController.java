package com.sqlai.core.ui.components.connection;

import java.io.IOException;

import com.sqlai.core.ui.constants.UiConstants;

import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.input.MouseEvent;
import javafx.stage.Stage;

public class ProjectCardController {

    @FXML
    private Label titleLabel;

    @FXML
    private Label userLabel;

    @FXML
    private Label hostLabel;

    @FXML
    private Label dbTypeLabel;

    public void setData(String title, String user, String host, String dbType) {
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

    public String getTitle() {
        return titleLabel != null ? titleLabel.getText() : "";
    }

    public String getUser() {
        return userLabel != null ? userLabel.getText() : "";
    }

    public String getHost() {
        return hostLabel != null ? hostLabel.getText() : "";
    }

    public String getDbType() {
        return dbTypeLabel != null ? dbTypeLabel.getText() : "";
    }

    @FXML
    private void handleCardClick(MouseEvent event) throws IOException {
        FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/workspace-view.fxml"));
        Parent root = loader.load();

        Stage workspaceStage = new Stage();
        workspaceStage.setTitle(UiConstants.APP_TITLE + " Workspace");
        workspaceStage.setScene(new Scene(root, UiConstants.DEFAULT_SCENE_WIDTH, UiConstants.DEFAULT_SCENE_HEIGHT));
        workspaceStage.setMaximized(true);
        workspaceStage.show();

        Stage currentStage = (Stage) ((Node) event.getSource()).getScene().getWindow();
        currentStage.close();
    }
}
