package com.sqlai.core.ui.controllers;

import static com.sqlai.core.logging.LogCategory.PROJECT;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import com.sqlai.core.project.model.Project;
import com.sqlai.core.project.service.DefaultProjectService;
import com.sqlai.core.ui.components.connection.ProjectCardController;
import com.sqlai.core.ui.constants.UiConstants;

import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.paint.Paint;
import javafx.stage.Modality;
import javafx.stage.Stage;
import org.kordamp.ikonli.javafx.FontIcon;

public class ConnectionController {

	@FXML
	private TextField searchField;

	@FXML
	private ComboBox<String> dbFilterComboBox;

	@FXML
	private Label noProjectsLabel;

	@FXML
	private ScrollPane projectsScrollPane;

	@FXML
	private GridPane cardsContainer;

	@FXML
	private HBox loadMoreContainer;

	@FXML
	private Label loadMoreLabel;

	@FXML
	private FontIcon loadMoreIcon;

	private final List<Node> cardNodes = new ArrayList<>();
	private final List<ProjectCardController> cardControllers = new ArrayList<>();
	private boolean isExpanded = false;

	@FXML
	public void initialize() {
		if (loadMoreContainer != null) {
			loadMoreContainer.setOnMouseEntered(e -> {
				if (loadMoreLabel != null) {
					loadMoreLabel.setStyle("-fx-text-fill: #0550ae; -fx-font-weight: bold; -fx-font-size: 13px; -fx-cursor: hand; -fx-underline: true;");
				}
				if (loadMoreIcon != null) {
					loadMoreIcon.setIconColor(Paint.valueOf("#0550ae"));
				}
			});
			loadMoreContainer.setOnMouseExited(e -> {
				if (loadMoreLabel != null) {
					loadMoreLabel.setStyle("-fx-text-fill: #0969da; -fx-font-weight: bold; -fx-font-size: 13px; -fx-cursor: hand; -fx-underline: false;");
				}
				if (loadMoreIcon != null) {
					loadMoreIcon.setIconColor(Paint.valueOf("#0969da"));
				}
			});
		}

		List<Project> existingProjects = DefaultProjectService.getInstance().getAllProjects();
		for (Project project : existingProjects) {
			addCard(project);
		}

		applyFilters();

		if (searchField != null) {
			searchField.textProperty().addListener((obs, oldVal, newVal) -> applyFilters());
		}

		if (dbFilterComboBox != null) {
			dbFilterComboBox.getItems().setAll("All", "MySQL", "PostgreSQL");
			dbFilterComboBox.setValue("All");
			dbFilterComboBox.valueProperty().addListener((obs, oldVal, newVal) -> applyFilters());
		}
	}

	public ProjectCardController addCard(Project project) {
		if (project == null) return null;
		String user = project.getUsername().isEmpty() ? "root" : project.getUsername();
		ProjectCardController controller = addCard(project.getName(), user, project.getHostDisplay(), project.getDbType());
		if (controller != null && project.getDirectoryPath() != null) {
			controller.setProjectPath(project.getDirectoryPath().toAbsolutePath().toString());
		}
		return controller;
	}

	public ProjectCardController addCard(String title, String user, String host, String dbType) {
		try {
			FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/connection_scene/project-card.fxml"));
			Node card = loader.load();
			ProjectCardController controller = loader.getController();
			controller.setData(title, user, host, dbType);
			String path = DefaultProjectService.getInstance()
					.getPathResolver()
					.resolveProjectDirectory(title)
					.toAbsolutePath()
					.toString();
			controller.setProjectPath(path);

			addCard(card, controller);
			return controller;
		} catch (IOException e) {
			PROJECT.error("Could not load the project card", e);
			return null;
		}
	}

	public void addCard(Node card, ProjectCardController controller) {
		if (controller != null) {
			controller.setCardListener(this::removeCard);
		}
		GridPane.setFillWidth(card, true);
		cardNodes.add(card);
		cardControllers.add(controller);
		if (cardsContainer != null) {
			cardsContainer.getChildren().add(card);
		}
		applyFilters();
	}

	public void removeCard(ProjectCardController controller) {
		int index = cardControllers.indexOf(controller);
		if (index >= 0) {
			Node card = cardNodes.remove(index);
			cardControllers.remove(index);
			if (cardsContainer != null) {
				cardsContainer.getChildren().remove(card);
			}
			applyFilters();
		}
	}

	public ProjectCardController addProjectCard(String title, String user, String host, String dbType) {
		return addCard(title, user, host, dbType);
	}

	public void clearCards() {
		cardNodes.clear();
		cardControllers.clear();
		if (cardsContainer != null) {
			cardsContainer.getChildren().clear();
		}
		applyFilters();
	}

	public List<Node> getCardNodes() {
		return cardNodes;
	}

	public List<ProjectCardController> getCardControllers() {
		return cardControllers;
	}

	private String getSelectedDbFilter() {
		if (dbFilterComboBox != null && dbFilterComboBox.getValue() != null) {
			return dbFilterComboBox.getValue();
		}
		return "All";
	}

	private void applyFilters() {
		String query = (searchField != null && searchField.getText() != null)
				? searchField.getText().trim().toLowerCase()
				: "";
		String dbFilter = getSelectedDbFilter();

		boolean isFiltering = !query.isEmpty() || !"All".equals(dbFilter);

		int count = cardNodes.size();
		int visibleCount = 0;
		for (int i = 0; i < count; i++) {
			Node card = cardNodes.get(i);
			ProjectCardController ctrl = i < cardControllers.size() ? cardControllers.get(i) : null;
			if (card != null) {
				if (isFiltering) {
					boolean matchesSearch = true;
					if (!query.isEmpty() && ctrl != null) {
						matchesSearch = ctrl.getTitle().toLowerCase().contains(query)
							|| ctrl.getUser().toLowerCase().contains(query)
							|| ctrl.getHost().toLowerCase().contains(query)
							|| ctrl.getDbType().toLowerCase().contains(query);
					}

					boolean matchesDb = true;
					if (!"All".equals(dbFilter) && ctrl != null) {
						matchesDb = ctrl.getDbType().equalsIgnoreCase(dbFilter);
					}

					boolean matches = matchesSearch && matchesDb;
					card.setVisible(matches);
					card.setManaged(matches);
					if (matches) visibleCount++;
				} else {
					boolean show = isExpanded || i < 9;
					card.setVisible(show);
					card.setManaged(show);
					if (show) visibleCount++;
				}
			}
		}

		rearrangeGrid();

		if (noProjectsLabel != null) {
			boolean showNoResults = isFiltering && visibleCount == 0;
			noProjectsLabel.setVisible(showNoResults);
			noProjectsLabel.setManaged(showNoResults);
		}

		if (loadMoreContainer != null) {
			boolean showLoadMore = !isFiltering && !isExpanded && count > 9;
			loadMoreContainer.setVisible(showLoadMore);
			loadMoreContainer.setManaged(showLoadMore);
		}
	}

	@FXML
	private void handleLoadMore(MouseEvent event) {
		isExpanded = true;
		applyFilters();
	}

	private void rearrangeGrid() {
		if (cardNodes == null) return;
		int visibleIndex = 0;
		for (Node card : cardNodes) {
			if (card != null && card.isManaged()) {
				int col = visibleIndex % 3;
				int row = visibleIndex / 3;
				GridPane.setColumnIndex(card, col);
				GridPane.setRowIndex(card, row);
				visibleIndex++;
			}
		}
	}

	@FXML
	private void handleConnect(ActionEvent event) throws IOException {
		FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/connect-dialog.fxml"));
		Parent root = loader.load();

		Stage currentStage = (Stage) ((Node) event.getSource()).getScene().getWindow();

		ConnectDialogController dialogController = loader.getController();
		dialogController.setParentController(this, currentStage);

		Stage dialogStage = new Stage();
		dialogStage.setTitle("Connect New Database");
		dialogStage.initModality(Modality.WINDOW_MODAL);
		dialogStage.initOwner(currentStage);
		dialogStage.setResizable(false);
		dialogStage.setScene(new Scene(root));
		dialogStage.showAndWait();
	}
}
