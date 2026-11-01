package com.sqlai.core.ui.controllers;

import java.nio.file.Path;
import java.sql.Connection;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

import com.sqlai.core.db.DatabaseProvider;
import com.sqlai.core.db.DatabaseRegistry;
import com.sqlai.core.db.MetadataRepository;
import com.sqlai.core.db.dto.ConnectionConfig;
import com.sqlai.core.project.model.Project;
import com.sqlai.core.project.service.DefaultProjectService;
import com.sqlai.core.ui.components.sidebar.SidebarController;

import javafx.application.Platform;
import javafx.collections.ListChangeListener;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.control.CheckMenuItem;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.Dragboard;
import javafx.scene.input.TransferMode;

public class WorkspaceController {

	@FXML
	private TabPane navigatorPane;

	@FXML
	private TabPane editorPane;

	@FXML
	private TabPane aiAssistantPane;

	@FXML
	private TabPane bottomPane;

	@FXML
	private CheckMenuItem navigatorTabMenuItem;

	@FXML
	private CheckMenuItem tableViewTabMenuItem;

	@FXML
	private CheckMenuItem sqlEditorTabMenuItem;

	@FXML
	private CheckMenuItem aiAssistantTabMenuItem;

	@FXML
	private CheckMenuItem terminalTabMenuItem;

	@FXML
	private CheckMenuItem logTabMenuItem;

	@FXML
	private Tab navigatorTab;

	@FXML
	private Tab tableViewTab;

	@FXML
	private Tab sqlEditorTab;

	@FXML
	private Tab aiAssistantTab;

	@FXML
	private Tab terminalTab;

	@FXML
	private Tab logTab;

	@FXML
	private Node sidebarView;

	@FXML
	private SidebarController sidebarViewController;

	private Tab draggedTab;
	private TabPane draggedFromPane;
	private final Map<Tab, TabPlacement> tabPlacements = new HashMap<>();

	private static final class TabPlacement {
		private final TabPane pane;
		private final int index;

		private TabPlacement(TabPane pane, int index) {
			this.pane = pane;
			this.index = index;
		}
	}

	@FXML
	private void initialize() {
		registerTabVisibility(navigatorPane, navigatorTab, navigatorTabMenuItem);
		registerTabVisibility(editorPane, tableViewTab, tableViewTabMenuItem);
		registerTabVisibility(editorPane, sqlEditorTab, sqlEditorTabMenuItem);
		registerTabVisibility(aiAssistantPane, aiAssistantTab, aiAssistantTabMenuItem);
		registerTabVisibility(bottomPane, terminalTab, terminalTabMenuItem);
		registerTabVisibility(bottomPane, logTab, logTabMenuItem);

		for (TabPane pane : getDockPanes()) {
			pane.getTabs().addListener((ListChangeListener<Tab>) change -> Platform.runLater(this::syncWorkspaceState));
			pane.setOnDragOver(this::handleDragOver);
			pane.setOnDragDropped(this::handleDragDropped);
		}

		syncWorkspaceState();
		Platform.runLater(this::refreshDragBindings);
	}

	public void initProject(String projectName) {
		if (projectName == null || projectName.isBlank()) {
			return;
		}
		DefaultProjectService.getInstance().getProject(projectName).ifPresent(this::initProject);
	}

	public void initProject(Project project) {
		if (project == null) {
			return;
		}
		if (sidebarViewController != null) {
			sidebarViewController.initProject(project);
		}
	}

	private void registerTabVisibility(TabPane pane, Tab tab, CheckMenuItem menuItem) {
		tabPlacements.put(tab, new TabPlacement(pane, pane.getTabs().indexOf(tab)));
		menuItem.selectedProperty().addListener((obs, oldValue, selected) -> setTabVisible(tab, selected));
		setTabVisible(tab, menuItem.isSelected());
	}

	private void setTabVisible(Tab tab, boolean visible) {
		TabPlacement placement = tabPlacements.get(tab);
		if (placement == null) {
			return;
		}

		TabPane targetPane = placement.pane;
		if (visible) {
			if (!targetPane.getTabs().contains(tab)) {
				int index = Math.min(placement.index, targetPane.getTabs().size());
				targetPane.getTabs().add(index, tab);
			}
			targetPane.getSelectionModel().select(tab);
		} else {
			TabPane currentPane = findContainingPane(tab);
			if (currentPane != null) {
				tabPlacements.put(tab, new TabPlacement(currentPane, currentPane.getTabs().indexOf(tab)));
				currentPane.getTabs().remove(tab);
			}
		}

		Platform.runLater(this::syncWorkspaceState);
	}

	private void syncWorkspaceState() {
		for (TabPane pane : getDockPanes()) {
			for (int i = 0; i < pane.getTabs().size(); i++) {
				tabPlacements.put(pane.getTabs().get(i), new TabPlacement(pane, i));
			}
		}
		Platform.runLater(this::refreshDragBindings);
	}

	private void refreshDragBindings() {
		for (TabPane pane : getDockPanes()) {
			bindDragHandles(pane);
		}
	}

	private void bindDragHandles(TabPane pane) {
		List<Node> tabHeaders = new ArrayList<>(pane.lookupAll(".tab"));
		tabHeaders.sort(Comparator.comparingDouble(node -> node.getBoundsInParent().getMinX()));

		List<Tab> tabs = pane.getTabs();
		int count = Math.min(tabHeaders.size(), tabs.size());
		for (int i = 0; i < count; i++) {
			Node header = tabHeaders.get(i);
			Tab tab = tabs.get(i);
			header.setUserData(tab);
			header.setOnDragDetected(event -> startDragForTab(pane, tab, header));
			header.setOnDragDone(event -> {
				draggedTab = null;
				draggedFromPane = null;
				Platform.runLater(this::refreshDragBindings);
			});
		}
	}

	private void startDragForTab(TabPane sourcePane, Tab tab, Node header) {
		draggedTab = tab;
		draggedFromPane = sourcePane;
		Dragboard dragboard = header.startDragAndDrop(TransferMode.MOVE);
		ClipboardContent content = new ClipboardContent();
		content.putString(tab.getId() == null ? tab.getText() : tab.getId());
		dragboard.setContent(content);
	}

	private void handleDragOver(javafx.scene.input.DragEvent event) {
		if (draggedTab != null && event.getGestureSource() != null) {
			event.acceptTransferModes(TransferMode.MOVE);
		}
		event.consume();
	}

	private void handleDragDropped(javafx.scene.input.DragEvent event) {
		boolean success = false;
		if (draggedTab != null) {
			TabPane targetPane = (TabPane) event.getSource();
			TabPane sourcePane = findContainingPane(draggedTab);
			if (sourcePane == null) {
				sourcePane = draggedFromPane;
			}
			if (sourcePane != null) {
				if (sourcePane != targetPane) {
					sourcePane.getTabs().remove(draggedTab);
					targetPane.getTabs().add(draggedTab);
				} else if (targetPane.getTabs().contains(draggedTab)) {
					targetPane.getTabs().remove(draggedTab);
					targetPane.getTabs().add(draggedTab);
				}
				targetPane.getSelectionModel().select(draggedTab);
				success = true;
			}
		}

		event.setDropCompleted(success);
		event.consume();
		Platform.runLater(this::syncWorkspaceState);
	}

	private TabPane findContainingPane(Tab tab) {
		for (TabPane pane : getDockPanes()) {
			if (pane.getTabs().contains(tab)) {
				return pane;
			}
		}
		return null;
	}

	private List<TabPane> getDockPanes() {
		return List.of(navigatorPane, editorPane, aiAssistantPane, bottomPane);
	}
}
