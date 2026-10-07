package com.sqlai.core.ui.controllers;

import java.io.IOException;

import com.sqlai.core.ui.constants.UiConstants;

import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Stage;

public class ConnectionController {

	@FXML
	private void handleConnect(ActionEvent event) throws IOException {
		FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/workspace-view.fxml"));
		Parent root = loader.load();

		Stage workspaceStage = new Stage();
		workspaceStage.setTitle(UiConstants.APP_TITLE+" Workspace");
		workspaceStage.setScene(new Scene(root, UiConstants.DEFAULT_SCENE_WIDTH, UiConstants.DEFAULT_SCENE_HEIGHT));
		workspaceStage.setMaximized(true);
		workspaceStage.show();

		Stage currentStage = (Stage) ((Node) event.getSource()).getScene().getWindow();
		currentStage.close();
	}
}
