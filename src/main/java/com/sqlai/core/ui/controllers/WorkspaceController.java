package com.sqlai.core.ui.controllers;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

import org.kordamp.ikonli.fontawesome5.FontAwesomeSolid;
import org.kordamp.ikonli.javafx.FontIcon;

import com.sqlai.core.db.DatabaseProvider;
import com.sqlai.core.db.DatabaseRegistry;
import com.sqlai.core.db.MetadataRepository;
import com.sqlai.core.db.dto.ConnectionConfig;
import com.sqlai.core.project.model.Project;
import com.sqlai.core.project.service.DefaultProjectService;
import com.sqlai.core.ui.components.editor.SqlCompletionProvider;
import com.sqlai.core.ui.components.editor.SqlRunGutter;
import com.sqlai.core.ui.components.sidebar.SidebarController;
import com.sqlai.core.ui.services.AlertNotificationService;
import com.sqlai.core.ui.services.NotificationType;

import eu.mihosoft.monacofx.MonacoFX;
import javafx.application.Platform;
import javafx.collections.ListChangeListener;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckMenuItem;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.Tooltip;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.Dragboard;
import javafx.scene.input.TransferMode;
import javafx.scene.layout.HBox;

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

	@FXML 
	private HBox editorActions;

	private SqlCompletionProvider sqlCompletion;
	private Project project;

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
		MonacoFX monacoFX = new MonacoFX();
		monacoFX.getEditor().setCurrentLanguage("sql");
		sqlCompletion = new SqlCompletionProvider(monacoFX.getWebEngine());
		sqlCompletion.install();
		SqlRunGutter runGutter = new SqlRunGutter(monacoFX.getWebEngine(), this::runScript);
		runGutter.install();

		Button runButton = new Button();
		runButton.setStyle("-fx-background-color: transparent;");
		runButton.setOnMouseEntered(e -> runButton.setStyle("-fx-background-color: rgba(0,0,0,0.1); -fx-background-radius: 4;"));
		runButton.setOnMouseExited(e -> runButton.setStyle("-fx-background-color: transparent;"));
		runButton.setGraphic(new FontIcon(FontAwesomeSolid.PLAY));
		runButton.setTooltip(new Tooltip("Run"));
		runButton.visibleProperty().bind(sqlEditorTab.selectedProperty());
		editorActions.getChildren().add(runButton);
		sqlEditorTab.setContent(monacoFX);
		runButton.setOnAction(e -> runScript(monacoFX.getEditor().getDocument().textProperty().get()));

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
		setProject(project);
		if (sidebarViewController != null) {
			sidebarViewController.initProject(project);
		}
	}

	private void registerTabVisibility(TabPane pane, Tab tab, CheckMenuItem menuItem) {
		tabPlacements.put(tab, new TabPlacement(pane, pane.getTabs().indexOf(tab)));
		menuItem.selectedProperty().addListener((obs, oldValue, selected) -> setTabVisible(tab, selected));
		setTabVisible(tab, menuItem.isSelected());
	}

	public void setProject(Project project) {
		this.project = project;
		refreshCompletionMetadata();
	}

	private void runScript(String script) {
		if (project == null || script == null || script.isBlank()) {
			return;
		}

		var provider = DatabaseRegistry.getByDisplayName(project.getDbType()).orElse(null);
		if (provider == null) {
			return;
		}

		ConnectionConfig config = buildConfig();

		Thread thread = new Thread(() -> {
			try (Connection connection = provider.createConnection(config);
					Statement jdbcStatement = connection.createStatement()) {
				jdbcStatement.execute(script);
				Platform.runLater(this::refreshCompletionMetadata);
			} catch (SQLException ex) {
				AlertNotificationService.getInstance().show(NotificationType.ERROR, ex.getMessage(), ex);
			}
		}, "sql-run-thread");
		thread.setDaemon(true);
		thread.start();
	}

	private ConnectionConfig buildConfig() {
		return !project.getConnectionString().isBlank()
				? new ConnectionConfig(project.getConnectionString())
				: new ConnectionConfig(project.getHost(), project.getPort(), project.getDatabaseName(),
						project.getUsername(), !project.getPassword().isEmpty(), project.getPassword());
	}

	private static final Set<String> SYSTEM_DATABASES = Set.of(
		"information_schema", "mysql", "performance_schema", "sys",
		"pg_catalog", "pg_toast");

	/** Charge tables, colonnes et bases en arrière-plan, puis les envoie à l'autocomplétion. */
	public void refreshCompletionMetadata() {
		if (project == null) {
			return;
		}
		var provider = DatabaseRegistry.getByDisplayName(project.getDbType()).orElse(null);
		if (provider == null) {
			return;
		}
		ConnectionConfig config = buildConfig();

		Thread thread = new Thread(() -> {
			try (Connection connection = provider.createConnection(config)) {
				DatabaseMetaData meta = connection.getMetaData();
				boolean postgres = meta.getDatabaseProductName().toLowerCase().contains("postgres");

				// Tables -> colonnes de la base courante
				Map<String, List<String>> schema = new LinkedHashMap<>();
				String catalog = postgres ? null : connection.getCatalog();
				String currentSchema = postgres ? "public" : null;
				try (ResultSet rs = meta.getColumns(catalog, currentSchema, "%", "%")) {
					while (rs.next()) {
						schema.computeIfAbsent(rs.getString("TABLE_NAME"), k -> new ArrayList<>())
								.add(rs.getString("COLUMN_NAME"));
					}
				}

				// Bases (MySQL) ou schémas (PostgreSQL) -> tables
				Map<String, List<String>> databases = new LinkedHashMap<>();
				if (postgres) {
					try (ResultSet schemas = meta.getSchemas()) {
						while (schemas.next()) {
							String s = schemas.getString("TABLE_SCHEM");
							if (SYSTEM_DATABASES.contains(s.toLowerCase())) continue;
							databases.put(s, listTables(meta, null, s));
						}
					}
				} else {
					try (ResultSet cats = meta.getCatalogs()) {
						while (cats.next()) {
							String db = cats.getString(1);
							if (SYSTEM_DATABASES.contains(db.toLowerCase())) continue;
							databases.put(db, listTables(meta, db, null));
						}
					}
				}

				Platform.runLater(() -> {
					sqlCompletion.setSchema(schema);
					sqlCompletion.setDatabases(databases);
				});
			} catch (SQLException ex) {
				AlertNotificationService.getInstance().show(NotificationType.ERROR, ex.getMessage(), ex);
			}
		}, "sql-metadata-thread");
		thread.setDaemon(true);
		thread.start();
	}

	private List<String> listTables(DatabaseMetaData meta, String catalog, String schema) throws SQLException {
		List<String> tables = new ArrayList<>();
		try (ResultSet rs = meta.getTables(catalog, schema, "%", new String[] { "TABLE", "VIEW" })) {
			while (rs.next()) {
				tables.add(rs.getString("TABLE_NAME"));
			}
		}
		return tables;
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
		if (tab == sqlEditorTab) {
    		return;
		}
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
