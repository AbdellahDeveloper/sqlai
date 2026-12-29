package com.sqlai.core.ui.controllers;

import com.sqlai.core.db.ConnectionScope;
import static com.sqlai.core.logging.LogCategory.PROJECT;
import static com.sqlai.core.logging.LogCategory.SQL;
import static com.sqlai.core.logging.LogCategory.SCHEMA;
import static com.sqlai.core.logging.LogCategory.FILE;

import java.io.File;
import javafx.stage.FileChooser;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.DatabaseMetaData;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.Optional;
import java.util.WeakHashMap;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import org.kordamp.ikonli.fontawesome5.FontAwesomeSolid;
import org.kordamp.ikonli.javafx.FontIcon;

import com.sqlai.core.db.DatabaseRegistry;
import com.sqlai.core.db.MetadataRepository;
import com.sqlai.core.db.dto.ConnectionConfig;
import com.sqlai.core.db.model.Table;
import com.sqlai.core.db.TransactionManager;
import com.sqlai.core.project.model.Project;
import com.sqlai.core.project.service.DefaultProjectService;
import com.sqlai.core.ui.components.editor.SqlCompletionProvider;
import com.sqlai.core.ui.components.editor.SqlRunGutter;
import com.sqlai.core.ui.components.sidebar.SidebarController;
import com.sqlai.core.ui.components.tableview.model.QueryResult;
import com.sqlai.core.ui.components.tableview.service.TableDataService;
import com.sqlai.core.ui.components.tableview.view.TableViewComponent;
import com.sqlai.core.ui.components.terminal.TerminalManagerPane;
import com.sqlai.core.ui.services.AlertNotificationService;
import com.sqlai.core.ui.services.NotificationType;
import com.sqlai.harness.tools.EditorBridge;
import com.sqlai.harness.tools.ScriptReview;
import com.sqlai.harness.ui.AgentViewController;

import eu.mihosoft.monacofx.MonacoFX;
import javafx.application.Platform;
import javafx.collections.ListChangeListener;
import javafx.event.Event;
import javafx.event.EventHandler;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Orientation;
import javafx.stage.Stage;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.CheckMenuItem;
import javafx.scene.control.Alert;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.SplitPane;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.Tooltip;
import javafx.scene.control.Dialog;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Spinner;
import javafx.scene.control.TextInputDialog;

import javafx.scene.input.ClipboardContent;
import javafx.scene.input.Dragboard;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCodeCombination;
import javafx.scene.input.KeyCombination;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.TransferMode;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.AnchorPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.geometry.Insets;

public class WorkspaceController implements AutoCloseable {
	private final ConnectionScope connections = new ConnectionScope();
	private volatile boolean closed;

	@Override
	public void close() {
		if (closed) return;
		closed = true;
		if (agentViewController != null) agentViewController.shutdown();
		if (sidebarViewController != null) sidebarViewController.shutdown();
		tableTabPane.getTabs().clear();
		if (terminalManagerPane != null) terminalManagerPane.closeAll();
		session.shutdownNow();
		transactionManager.shutdown();
		workers.shutdownNow();
		connections.close();
		autoSaveExecutor.close();
	}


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
	private CheckMenuItem autoCommitMenuItem;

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
	private AnchorPane terminalPane;

	@FXML
	private Tab logTab;

	@FXML
	private Node sidebarView;

	@FXML
	private SidebarController sidebarViewController;

	@FXML
	private Node agentView;

	@FXML
	private AgentViewController agentViewController;

	@FXML
	private HBox editorActions;

	private final ExecutorService session = Executors.newSingleThreadExecutor(Thread.ofVirtual().factory());
	private final TransactionManager transactionManager = new TransactionManager();

	private final ExecutorService workers = Executors.newThreadPerTaskExecutor(Thread.ofVirtual().factory());
	private TerminalManagerPane terminalManagerPane;

	private static final String RESULT_TAB_KEY = "__query_result__";

	private final SplitPane sqlEditorSplitPane = new SplitPane();
	private final TabPane scriptTabPane = new TabPane();
	private final TabPane resultTabPane = new TabPane();
	private final TabPane tableTabPane = new TabPane();
	private final List<SqlCompletionProvider> completionProviders = new ArrayList<>();
	private Map<String, List<String>> cachedSchema;
	private Map<String, List<String>> cachedDatabases;
	private final ScheduledExecutorService autoSaveExecutor = Executors.newSingleThreadScheduledExecutor(r -> {
		Thread t = new Thread(r, "sql-auto-saver");
		t.setDaemon(true);
		return t;
	});
	private final Map<Path, ScheduledFuture<?>> pendingSaves = new ConcurrentHashMap<>();
	private final Set<Scene> registeredShortcutScenes = Collections.newSetFromMap(new WeakHashMap<>());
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
		Button runButton = new Button();
		runButton.setStyle("-fx-background-color: transparent;");
		runButton.setOnMouseEntered(
				e -> runButton.setStyle("-fx-background-color: rgba(0,0,0,0.1); -fx-background-radius: 4;"));
		runButton.setOnMouseExited(e -> runButton.setStyle("-fx-background-color: transparent;"));
		runButton.setGraphic(new FontIcon(FontAwesomeSolid.PLAY));
		runButton.setTooltip(new Tooltip("Run"));

		scriptTabPane.setTabClosingPolicy(TabPane.TabClosingPolicy.ALL_TABS);
		resultTabPane.setTabClosingPolicy(TabPane.TabClosingPolicy.ALL_TABS);
		resultTabPane.getTabs().addListener((ListChangeListener<Tab>) change -> {
			if (resultTabPane.getTabs().isEmpty()) {
				sqlEditorSplitPane.getItems().remove(resultTabPane);
			}
		});
		sqlEditorSplitPane.setOrientation(Orientation.VERTICAL);
		sqlEditorSplitPane.getItems().add(scriptTabPane);
		sqlEditorTab.setContent(sqlEditorSplitPane);
		tableTabPane.getTabs().addListener((ListChangeListener<Tab>) change -> {
			while (change.next()) {
				for (Tab tab : change.getRemoved()) {
					if (tab.getContent() instanceof TableViewComponent viewer) viewer.close();
				}
			}
		});
		tableTabPane.setTabClosingPolicy(TabPane.TabClosingPolicy.ALL_TABS);
		tableViewTab.setContent(tableTabPane);
		runButton.setOnAction(e -> {
			Tab selected = scriptTabPane.getSelectionModel().getSelectedItem();
			if (selected != null && selected.getContent() instanceof MonacoFX fx) {
				runScript(fx.getEditor().getDocument().getText());
			}
		});

		if (sidebarViewController != null) {
			sidebarViewController.setOnFileOpen(this::openScriptFile);
			sidebarViewController.setOnTableSelected(this::openTableTab);
		}

		editorPane.sceneProperty().addListener((obs, oldScene, newScene) -> {
			if (newScene != null) {
				setupKeyShortcuts(newScene);
			}
		});
		if (editorPane.getScene() != null) {
			setupKeyShortcuts(editorPane.getScene());
		}

		registerTabVisibility(navigatorPane, navigatorTab, navigatorTabMenuItem);
		registerTabVisibility(editorPane, tableViewTab, tableViewTabMenuItem);
		registerTabVisibility(editorPane, sqlEditorTab, sqlEditorTabMenuItem);
		registerTabVisibility(aiAssistantPane, aiAssistantTab, aiAssistantTabMenuItem);
		registerTabVisibility(bottomPane, terminalTab, terminalTabMenuItem);
		registerTabVisibility(bottomPane, logTab, logTabMenuItem);

		for (TabPane pane : getDockPanes()) {
			pane.getTabs().addListener((ListChangeListener<Tab>) change -> Platform.runLater(this::syncWorkspaceState));
			pane.skinProperty().addListener((obs, oldSkin, newSkin) -> Platform.runLater(this::refreshDragBindings));
			pane.setOnDragOver(this::handleDragOver);
			pane.setOnDragDropped(this::handleDragDropped);
		}

		syncWorkspaceState();
		Platform.runLater(this::refreshDragBindings);

		setupTerminal();
	}

	@FXML
	private void handleOpenSqlScript() {

	    FileChooser fileChooser = new FileChooser();

	    fileChooser.setTitle("Open SQL Script");

	    fileChooser.getExtensionFilters().add(
	        new FileChooser.ExtensionFilter(
	            "SQL Files",
	            "*.sql"
	        )
	    );

	    File selectedFile = fileChooser.showOpenDialog(
	        editorPane.getScene().getWindow()
	    );

	    if (selectedFile != null) {
	        openScriptFile(selectedFile);
	    }
	}

	@FXML
	private void handleSaveSqlScript() {

	    Tab selectedTab = scriptTabPane.getSelectionModel()
	            .getSelectedItem();

	    if (selectedTab == null) {
	        AlertNotificationService.getInstance().show(
	                NotificationType.WARNING,
	                "No SQL script selected",
	                null
	        );
	        return;
	    }

	    if (!(selectedTab.getContent() instanceof MonacoFX monaco)) {
	        return;
	    }

	    Path path = (Path) selectedTab.getUserData();

	    if (path == null) {
	        handleSaveAsSqlScript();
	        return;
	    }

	    String content = monaco.getEditor()
	            .getDocument()
	            .getText();

	    saveImmediately(path, content);
	}

	@FXML
	private void handleSaveAsSqlScript() {

	    Tab selectedTab = scriptTabPane.getSelectionModel()
	            .getSelectedItem();

	    if (selectedTab == null) {
	        return;
	    }

	    if (!(selectedTab.getContent() instanceof MonacoFX monaco)) {
	        return;
	    }

	    FileChooser fileChooser = new FileChooser();

	    fileChooser.setTitle("Save SQL Script As");

	    fileChooser.getExtensionFilters().add(
	        new FileChooser.ExtensionFilter(
	            "SQL Files",
	            "*.sql"
	        )
	    );

	    fileChooser.setInitialFileName(selectedTab.getText());

	    File selectedFile = fileChooser.showSaveDialog(
	            editorPane.getScene().getWindow()
	    );

	    if (selectedFile == null) {
	        return;
	    }

	    if (!selectedFile.getName().toLowerCase().endsWith(".sql")) {
	        selectedFile = new File(selectedFile.getAbsolutePath() + ".sql");
	    }

	    Path newPath = selectedFile.toPath()
	            .toAbsolutePath()
	            .normalize();

	    String content = monaco.getEditor()
	            .getDocument()
	            .getText();

	    try {
	        Files.writeString(
	                newPath,
	                content,
	                StandardCharsets.UTF_8
	        );

	        selectedTab.setUserData(newPath);
	        selectedTab.setText(newPath.getFileName().toString());

	        AlertNotificationService.getInstance().show(
	                NotificationType.SUCCESS,
	                "SQL script saved successfully",
	                null
	        );

	    } catch (IOException ex) {

	        AlertNotificationService.getInstance().show(
	                NotificationType.ERROR,
	                "Unable to save SQL script",
	                ex
	        );
	    }
	}

	@FXML
	private void handleExit() {
	    close();
	    Platform.exit();
	}


	@FXML
	private void handleUndo() {
	    executeEditorCommand("undo");
	}


	@FXML
	private void handleRedo() {
	    executeEditorCommand("redo");
	}


	@FXML
	private void handleCut() {
	    executeEditorCommand("editor.action.clipboardCutAction");
	}


	@FXML
	private void handleCopy() {
	    executeEditorCommand("editor.action.clipboardCopyAction");
	}


	@FXML
	private void handlePaste() {
	    executeEditorCommand("editor.action.clipboardPasteAction");
	}


	private void executeEditorCommand(String command) {
	    Tab selectedTab = scriptTabPane.getSelectionModel().getSelectedItem();

	    if (selectedTab == null
	            || !(selectedTab.getContent() instanceof MonacoFX monacoFX)) {
	        return;
	    }

	    String script = "if (typeof editorView !== 'undefined' && editorView !== null) {"
	            + "editorView.trigger('keyboard', '" + command + "', null);"
	            + "}";

	    monacoFX.getWebEngine().executeScript(script);
	}

	@FXML
	private void handleDelete() {

	    Tab selectedTab = scriptTabPane.getSelectionModel()
	            .getSelectedItem();

	    if (selectedTab == null
	            || !(selectedTab.getContent() instanceof MonacoFX monacoFX)) {
	        return;
	    }

	    String script =
	            "if (typeof editorView !== 'undefined' && editorView !== null) {"
	            + "var selection = editorView.getSelection();"
	            + "if (selection && !selection.isEmpty()) {"
	            + "editorView.executeEdits('sqlai-delete', [{"
	            + "range: selection,"
	            + "text: ''"
	            + "}]);"
	            + "}"
	            + "}";

	    monacoFX.getWebEngine().executeScript(script);
	}


	@FXML
	private void handleFind() {

	    Tab selectedTab = scriptTabPane.getSelectionModel()
	            .getSelectedItem();

	    if (selectedTab == null
	            || !(selectedTab.getContent() instanceof MonacoFX monacoFX)) {
	        return;
	    }

	    String script =
	            "if (typeof editorView !== 'undefined' && editorView !== null) {"
	            + "var findAction = editorView.getAction('actions.find');"
	            + "if (findAction) {"
	            + "findAction.run();"
	            + "}"
	            + "}";

	    monacoFX.getWebEngine().executeScript(script);
	}

	@FXML
	private void handlePreferences() {

	    Dialog<ButtonType> dialog = new Dialog<>();

	    dialog.setTitle("Preferences");
	    dialog.setHeaderText("SQL AI Editor Preferences");

	    dialog.getDialogPane().getButtonTypes().addAll(
	            ButtonType.OK,
	            ButtonType.CANCEL
	    );


	    GridPane grid = new GridPane();

	    grid.setHgap(15);
	    grid.setVgap(15);
	    grid.setPadding(new Insets(20));


	    Label themeLabel = new Label("Editor Theme:");

	    ComboBox<String> themeComboBox = new ComboBox<>();

	    themeComboBox.getItems().addAll(
	            "Dark",
	            "Light"
	    );

	    themeComboBox.setValue("Dark");


	    Label fontLabel = new Label("Font Size:");

	    Spinner<Integer> fontSizeSpinner =
	            new Spinner<>(8, 30, 14);


	    grid.add(themeLabel, 0, 0);
	    grid.add(themeComboBox, 1, 0);

	    grid.add(fontLabel, 0, 1);
	    grid.add(fontSizeSpinner, 1, 1);

	    dialog.getDialogPane().setContent(grid);

	    dialog.showAndWait();
	}

	@FXML
	private void handleHome() throws IOException {

	    FXMLLoader loader = new FXMLLoader(
	        getClass().getResource("/fxml/connection-view.fxml")
	    );
	    Parent homeRoot = loader.load();

	    Stage stage = (Stage) editorPane.getScene().getWindow();

	    close();
	    stage.setOnHidden(null);
	    stage.setScene(new Scene(
	        homeRoot,
	        stage.getWidth(),
	        stage.getHeight()
	    ));

	    stage.setTitle("SQL AI");
	    stage.setMaximized(true);
	}

	@FXML
	private void handleExportCsv() {

	    Tab selectedTab = resultTabPane.getSelectionModel()
	            .getSelectedItem();

	    if (selectedTab == null
	            || !(selectedTab.getContent() instanceof TableViewComponent tableView)) {

	        AlertNotificationService.getInstance().show(
	                NotificationType.WARNING,
	                "No query result available to export",
	                null
	        );

	        return;
	    }

	    tableView.exportAsCsv();
	}

	@FXML
	private void handleLimitRows() {

	    TextInputDialog dialog = new TextInputDialog("200");

	    dialog.setTitle("Limit Rows");
	    dialog.setHeaderText("Configure the maximum number of rows");
	    dialog.setContentText("Number of rows:");

	    Optional<String> result = dialog.showAndWait();

	    if (result.isEmpty()) {
	        return;
	    }

	    try {

	        int limit = Integer.parseInt(result.get().trim());

	        if (limit <= 0) {
	            throw new NumberFormatException();
	        }

	        Tab selectedTab = tableTabPane.getSelectionModel()
	                .getSelectedItem();

	        if (selectedTab != null
	                && selectedTab.getContent() instanceof TableViewComponent tableView) {

	            tableView.setRowLimit(limit);

	        } else {

	            AlertNotificationService.getInstance().show(
	                    NotificationType.WARNING,
	                    "Open a database table first",
	                    null
	            );
	        }

	    } catch (NumberFormatException ex) {

	        AlertNotificationService.getInstance().show(
	                NotificationType.WARNING,
	                "Please enter a valid positive number",
	                null
	        );
	    }
	}

	@FunctionalInterface
	private interface SessionAction {
		void run() throws SQLException;
	}

	private void runSessionAction(SessionAction action, String success, String failure) {
		session.execute(() -> {
			try {
				action.run();
				if (!closed) AlertNotificationService.getInstance().show(SQL, NotificationType.SUCCESS, success);
			} catch (SQLException ex) {
				Platform.runLater(() -> {
					if (closed) return;
					autoCommitMenuItem.setSelected(transactionManager.isAutoCommit());
					AlertNotificationService.getInstance().show(SQL, NotificationType.ERROR, failure, ex);
				});
			}
		});
	}

	@FXML
	private void handleAutoCommit() {
		boolean enabled = autoCommitMenuItem.isSelected();
		runSessionAction(() -> transactionManager.setAutoCommit(enabled),
				enabled ? "Auto-Commit enabled" : "Auto-Commit disabled", "Unable to change Auto-Commit");
	}

	@FXML
	private void handleCommit() {
		runSessionAction(transactionManager::commit, "Transaction committed successfully", "Commit failed");
	}

	@FXML
	private void handleRollback() {
		runSessionAction(transactionManager::rollback, "Transaction rolled back successfully", "Rollback failed");
	}

	@FXML
	private void handleReconnect() {
		if (project == null) {
			AlertNotificationService.getInstance().show(NotificationType.WARNING, "Open a project first.");
			return;
		}
		var provider = DatabaseRegistry.getByDisplayName(project.getDbType()).orElse(null);
		if (provider == null) {
			AlertNotificationService.getInstance().show(NotificationType.ERROR, "Database provider not found.");
			return;
		}
		var config = buildConfig();
		runSessionAction(() -> {
			transactionManager.reconnect(provider, config);
			Platform.runLater(this::refreshCompletionMetadata);
		}, "SQL session reconnected", "Unable to reconnect");
	}

	@FXML
	private void handleServerStatus() {

	    if (project == null) {
	        AlertNotificationService.getInstance().show(
	                NotificationType.WARNING,
	                "No active project. Open a database project first."
	        );
	        return;
	    }

	    var provider = DatabaseRegistry
	            .getByDisplayName(project.getDbType())
	            .orElse(null);

	    if (provider == null) {
	        AlertNotificationService.getInstance().show(
	                NotificationType.ERROR,
	                "Database provider not found."
	        );
	        return;
	    }

	    ConnectionConfig config = buildConfig();

	    workers.execute(() -> {
	        try (Connection connection = provider.createConnection(config)) {

	            DatabaseMetaData metadata = connection.getMetaData();

	            String status = "Server: " + metadata.getDatabaseProductName()
	                    + "\nVersion: " + metadata.getDatabaseProductVersion()
	                    + "\nStatus: " + (connection.isValid(3)
	                            ? "Connected"
	                            : "Disconnected");

	            Platform.runLater(() ->
	                    AlertNotificationService.getInstance().show(
	                            NotificationType.SUCCESS,
	                            status
	                    )
	            );

	        } catch (SQLException ex) {

	            Platform.runLater(() ->
	                    AlertNotificationService.getInstance().show(
	                            NotificationType.ERROR,
	                            "Server is unavailable: " + ex.getMessage(),
	                            ex
	                    )
	            );
	        }
	    });
	}

	@FXML
	private void handleConnectToDB() {

	    if (project == null) {
	        AlertNotificationService.getInstance().show(
	                NotificationType.WARNING,
	                "No active project. Please open a project first."
	        );
	        return;
	    }

	    var provider = DatabaseRegistry
	            .getByDisplayName(project.getDbType())
	            .orElse(null);

	    if (provider == null) {
	        AlertNotificationService.getInstance().show(
	                NotificationType.ERROR,
	                "Database provider not found."
	        );
	        return;
	    }

	    ConnectionConfig config = buildConfig();

	    workers.execute(() -> {

	        try (Connection connection = provider.createConnection(config)) {

	            if (connection.isValid(3)) {

	                Platform.runLater(() -> {
	                    refreshCompletionMetadata();

	                    AlertNotificationService.getInstance().show(
	                            NotificationType.SUCCESS,
	                            "Successfully connected to "
	                                    + provider.getDisplayName()
	                    );
	                });

	            } else {

	                Platform.runLater(() ->
	                        AlertNotificationService.getInstance().show(
	                                NotificationType.ERROR,
	                                "Unable to establish database connection."
	                        )
	                );
	            }

	        } catch (SQLException ex) {

	            Platform.runLater(() ->
	                    AlertNotificationService.getInstance().show(
	                            NotificationType.ERROR,
	                            "Connection failed: " + ex.getMessage(),
	                            ex
	                    )
	            );
	        }
	    });
	}

	@FXML
	private void handleAbout() {

	    Alert aboutDialog = new Alert(Alert.AlertType.INFORMATION);

	    aboutDialog.setTitle("About SQL AI");
	    aboutDialog.setHeaderText("SQL AI - Database Management IDE");

	    aboutDialog.setContentText(
	            "SQL AI\n\n"
	            + "Version: 1.0.0\n\n"
	            + "SQL AI is an intelligent SQL development environment "
	            + "designed to simplify database management and SQL execution.\n\n"
	            + "Features:\n"
	            + "- SQL Script Editor\n"
	            + "- Database Connection Management\n"
	            + "- SQL Query Execution\n"
	            + "- AI SQL Assistant\n"
	            + "- Query Results Visualization\n"
	            + "- Database Navigation\n\n"
	            + "Developed with Java, JavaFX and Monaco Editor."
	    );

	    aboutDialog.showAndWait();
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
			sidebarViewController.setOnFileOpen(this::openScriptFile);
			sidebarViewController.setOnTableSelected(this::openTableTab);
			sidebarViewController.initProject(project);
		}
		if (agentViewController != null) {
			agentViewController.setProjectContext(project, buildConfig(), createEditorBridge());
		}
	}

	private ScriptReview review;

	private EditorBridge createEditorBridge() {
		if (project.getDirectoryPath() == null) {
			review = null;
			return null;
		}
		review = new ScriptReview(project.getDirectoryPath().toAbsolutePath().normalize(),
				() -> Platform.runLater(this::refreshProposals));
		return new WorkspaceEditorBridge(scriptTabPane, this::openResultTab, directory -> {
			if (sidebarViewController != null) {
				sidebarViewController.refreshScripts(directory.toFile());
			}
		}, review, path -> openScriptFile(path.toFile()), pendingSaves::containsKey);
	}

	private void refreshProposals() {
		agentViewController.refreshProposals();
		for (Tab tab : List.copyOf(scriptTabPane.getTabs())) {
			if (!(tab.getUserData() instanceof Path path)) {
				continue;
			}
			var change = review.find(path);
			if (tab.getContent() instanceof ScriptDiff diff) {
				if (change == null) {
					WorkspaceEditorBridge.closeTab(scriptTabPane, tab);
					if (Files.exists(path)) {
						openScriptFile(path.toFile());
					}
				} else if (diff.change() != change) {
					diff.show(change);
				}
			} else if (change != null) {
				showDiff(tab, change);
			}
		}
	}

	private void showDiff(Tab tab, ScriptReview.Change change) {
		if (tab.getContent() instanceof ScriptDiff) {
			return;
		}
		if (tab.getContent() instanceof MonacoFX fx) {
			if (pendingSaves.containsKey(change.path()) ||
					!WorkspaceEditorBridge.sameText(fx.getEditor().getDocument().getText(), change.original())) {
				AlertNotificationService.getInstance().show(NotificationType.ERROR, "Save your current edits before comparing " + change.name());
				return;
			}
			tab.setOnCloseRequest(null);
			if (tab.getOnClosed() != null) {
				tab.getOnClosed().handle(new Event(Tab.CLOSED_EVENT));
				tab.setOnClosed(null);
			}
		}
		tab.setContent(new ScriptDiff(change));
	}

	private void registerTabVisibility(TabPane pane, Tab tab, CheckMenuItem menuItem) {
		tabPlacements.put(tab, new TabPlacement(pane, pane.getTabs().indexOf(tab)));
		menuItem.selectedProperty().addListener((obs, oldValue, selected) -> setTabVisible(tab, selected));
		setTabVisible(tab, menuItem.isSelected());
	}

	public void setProject(Project project) {
	    transactionManager.close();
		this.project = project;
		if (project != null) {
			PROJECT.info("Workspace opened", project.getName() + " - " + project.getDbType());
		}
		refreshCompletionMetadata();
	}

	private void runScript(String script) {
		runScript(script, null, false);
	}

	private void runStatement(String statement, String precedingUseDb) {
		runScript(statement, precedingUseDb, true);
	}

	private void runScript(String script, String precedingUseDb, boolean useDefaultDb) {
		if (closed || project == null || script == null || script.isBlank()) {
			return;
		}

		var provider = DatabaseRegistry.getByDisplayName(project.getDbType()).orElse(null);
		if (provider == null) {
			return;
		}

		ConnectionConfig config = buildConfig();
		String dbToUse = (precedingUseDb != null && !precedingUseDb.isBlank())
				? precedingUseDb
				: project.getDatabaseName();

		session.execute(() -> {
			SQL.info("Executing SQL", provider.getDisplayName());
			try (Statement jdbcStatement = transactionManager.getConnection(provider, config).createStatement()) {
				if (useDefaultDb && dbToUse != null && !dbToUse.isBlank()) {
					provider.selectDatabase(jdbcStatement.getConnection(), dbToUse);
				}
				long startTime = System.currentTimeMillis();
				long queryStart = System.currentTimeMillis();
				boolean hasResultSet = jdbcStatement.execute(script);
				long queryTime = System.currentTimeMillis() - queryStart;
				long affected = 0;
				long returned = 0;
				QueryResult lastResult = null;
				while (hasResultSet || jdbcStatement.getUpdateCount() != -1) {
					if (hasResultSet) {
						try (ResultSet rs = jdbcStatement.getResultSet()) {
							lastResult = TableDataService.readResultSet(rs, Set.of(), queryTime, startTime);
							returned += lastResult.rows().size();
						}
					} else {
						affected += jdbcStatement.getUpdateCount();
					}
					hasResultSet = jdbcStatement.getMoreResults();
				}
				SQL.success("SQL execution completed", provider.getDisplayName() + " - " + returned + " rows returned - "
						+ affected + " rows affected - " + (System.currentTimeMillis() - startTime) + " ms");
				QueryResult resultToShow = lastResult;
				Platform.runLater(() -> {
					if (closed) return;
					refreshCompletionMetadata();
					if (resultToShow != null) {
						openResultTab(resultToShow);
					}
				});
			} catch (SQLException ex) {
				if (closed) return;
				AlertNotificationService.getInstance().showFailure(SQL, "SQL execution failed", ex.getMessage(), ex);
			}
		});
	}

	private ConnectionConfig buildConfig() {
		return !project.getConnectionString().isBlank()
				? new ConnectionConfig(project.getConnectionString())
				: new ConnectionConfig(project.getHost(), project.getPort(), project.getDatabaseName(),
						project.getUsername(), !project.getPassword().isEmpty(), project.getPassword());
	}

	public void refreshCompletionMetadata() {
		if (closed) return;
		if (project == null) {
			return;
		}
		var provider = DatabaseRegistry.getByDisplayName(project.getDbType()).orElse(null);
		if (provider == null) {
			return;
		}
		ConnectionConfig config = buildConfig();

		workers.execute(() -> {
			try (var lease = connections.track(provider.createConnection(config))) {
				MetadataRepository repo = provider.getMetadataRepository(lease.connection());
				Map<String, List<String>> schema = repo.getCompletionSchema();
				Map<String, List<String>> databases = repo.getCompletionDatabases();

				SCHEMA.success("Completion metadata refreshed", schema.size() + " objects - " + databases.size() + " namespaces");
				Platform.runLater(() -> {
					if (closed) return;
					cachedSchema = schema;
					cachedDatabases = databases;
					for (SqlCompletionProvider cp : completionProviders) {
						cp.setSchema(schema);
						cp.setDatabases(databases);
					}
				});
			} catch (SQLException ex) {
				if (closed) return;
				AlertNotificationService.getInstance().showFailure(SCHEMA, "Could not load completion metadata", ex.getMessage(), ex);
			}
		});
	}

	public void openTableTab(Table table) {
		if (closed) return;
		if (table == null || table.name() == null || table.name().isBlank()) {
			return;
		}
		if (!Platform.isFxApplicationThread()) {
			Platform.runLater(() -> openTableTab(table));
			return;
		}

		String schemaName = (table.schema() != null && !table.schema().isBlank())
				? table.schema()
				: (project != null ? project.getDatabaseName() : null);
		String tabKey = (schemaName != null && !schemaName.isBlank())
				? schemaName + "." + table.name()
				: table.name();

		for (Tab existingTab : tableTabPane.getTabs()) {
			if (tabKey.equals(existingTab.getUserData())) {
				tableTabPane.getSelectionModel().select(existingTab);
				activateTableViewTab();
				return;
			}
		}

		Tab tab = new Tab(table.name());
		tab.setUserData(tabKey);
		tab.setClosable(true);
		FontIcon icon = new FontIcon(table.isView() ? "fas-eye" : "fas-table");
		icon.setIconSize(12);
		tab.setGraphic(icon);

		TableViewComponent viewer = new TableViewComponent(
				table.name(),
				schemaName,
				project != null ? project.getDbType() : "generic",
				this::createConnection
		);

		tab.setContent(viewer);
		tableTabPane.getTabs().add(tab);
		tableTabPane.getSelectionModel().select(tab);
		activateTableViewTab();
	}

	public void openResultTab(QueryResult result) {
		if (result == null) {
			return;
		}
		if (!Platform.isFxApplicationThread()) {
			Platform.runLater(() -> openResultTab(result));
			return;
		}

		if (!sqlEditorSplitPane.getItems().contains(resultTabPane)) {
			sqlEditorSplitPane.getItems().add(resultTabPane);
			sqlEditorSplitPane.setDividerPositions(0.6);
		}

		for (Tab existingTab : resultTabPane.getTabs()) {
			if (RESULT_TAB_KEY.equals(existingTab.getUserData())
					&& existingTab.getContent() instanceof TableViewComponent viewer) {
				viewer.displayQueryResult(result);
				resultTabPane.getSelectionModel().select(existingTab);
				activateTab(sqlEditorTab, sqlEditorTabMenuItem);
				return;
			}
		}

		Tab tab = new Tab("Result");
		tab.setUserData(RESULT_TAB_KEY);
		tab.setClosable(true);
		FontIcon icon = new FontIcon("fas-table");
		icon.setIconSize(12);
		tab.setGraphic(icon);

		TableViewComponent viewer = new TableViewComponent("Result", result);
		tab.setContent(viewer);
		resultTabPane.getTabs().add(tab);
		resultTabPane.getSelectionModel().select(tab);
		activateTab(sqlEditorTab, sqlEditorTabMenuItem);
	}

	private void activateTableViewTab() {
		activateTab(tableViewTab, tableViewTabMenuItem);
	}

	private void activateTab(Tab tab, CheckMenuItem menuItem) {
		TabPane containingPane = findContainingPane(tab);
		if (containingPane != null) {
			if (!containingPane.getTabs().contains(tab)) {
				menuItem.setSelected(true);
			}
			containingPane.getSelectionModel().select(tab);
		}
	}

	public Connection createConnection() throws SQLException {
		if (project == null) {
			throw new SQLException("No active project");
		}
		var provider = DatabaseRegistry.getByDisplayName(project.getDbType()).orElse(null);
		if (provider == null) {
			throw new SQLException("Database provider not found for: " + project.getDbType());
		}
		ConnectionConfig config = buildConfig();
		return provider.createConnection(config);
	}

	public void openScriptFile(File file) {
		if (file == null) {
			return;
		}

		if (!Platform.isFxApplicationThread()) {
			Platform.runLater(() -> openScriptFile(file));
			return;
		}

		Path path = file.toPath().toAbsolutePath().normalize();
		var change = review == null ? null : review.find(path);
		if (change == null && !file.isFile()) {
			return;
		}
		for (Tab existingTab : scriptTabPane.getTabs()) {
			if (path.equals(existingTab.getUserData())) {
				if (change != null) {
					showDiff(existingTab, change);
				}
				scriptTabPane.getSelectionModel().select(existingTab);
				TabPane containingPane = findContainingPane(sqlEditorTab);
				if (containingPane != null) {
					if (!containingPane.getTabs().contains(sqlEditorTab)) {
						sqlEditorTabMenuItem.setSelected(true);
					}
					containingPane.getSelectionModel().select(sqlEditorTab);
				}
				return;
			}
		}

		Tab tab = new Tab(file.getName());
		tab.setUserData(path);
		tab.setClosable(true);
		FontIcon icon = new FontIcon(FontAwesomeSolid.FILE_CODE);
		icon.setIconSize(12);
		tab.setGraphic(icon);

		ProgressIndicator progressIndicator = new ProgressIndicator();
		progressIndicator.setMaxSize(32, 32);
		StackPane placeholder = new StackPane(progressIndicator);
		placeholder.setStyle("-fx-background-color: #ffffff;");
		tab.setContent(placeholder);

		scriptTabPane.getTabs().add(tab);
		scriptTabPane.getSelectionModel().select(tab);

		TabPane containingPane = findContainingPane(sqlEditorTab);
		if (containingPane != null) {
			if (!containingPane.getTabs().contains(sqlEditorTab)) {
				sqlEditorTabMenuItem.setSelected(true);
			}
			containingPane.getSelectionModel().select(sqlEditorTab);
		}

		if (change != null) {
			showDiff(tab, change);
			return;
		}
		CompletableFuture.supplyAsync(() -> {
			try {
				if (Files.exists(path)) {
					return Files.readString(path, StandardCharsets.UTF_8);
				}
			} catch (IOException error) {
				FILE.error("Could not read " + path.getFileName(), error);
				return null;
			}
			return "";
		}).thenAcceptAsync(content -> {
			if (!scriptTabPane.getTabs().contains(tab) || tab.getContent() != placeholder) {
				return;
			}

			if (content == null) {
				scriptTabPane.getTabs().remove(tab);
				return;
			}
			FILE.info("SQL script opened", path.getFileName().toString());
			MonacoFX monacoFX = new MonacoFX();
			monacoFX.getEditor().setCurrentLanguage("sql");

			SqlCompletionProvider cp = new SqlCompletionProvider(monacoFX.getWebEngine());
			cp.install();
			if (cachedSchema != null) {
				cp.setSchema(cachedSchema);
			}
			if (cachedDatabases != null) {
				cp.setDatabases(cachedDatabases);
			}
			completionProviders.add(cp);

			SqlRunGutter runGutter = new SqlRunGutter(monacoFX.getWebEngine(), this::runStatement);
			runGutter.install();

			monacoFX.getEditor().getDocument().setText(content);

			AtomicBoolean readyToSave = new AtomicBoolean(false);
			monacoFX.getEditor().getDocument().textProperty().addListener((obs, oldVal, newVal) -> {
				if (!readyToSave.get() || newVal == null) {
					return;
				}
				 Path currentPath = (Path) tab.getUserData();

			     if (currentPath != null) {
			            scheduleAutoSave(currentPath, newVal);
			        }
			});
			Platform.runLater(() -> readyToSave.set(true));

			tab.setOnCloseRequest(e -> {

			    Path currentPath = (Path) tab.getUserData();

			    if (currentPath != null) {
			        saveImmediately(
			            currentPath,
			            monacoFX.getEditor().getDocument().getText()
			        );
			    }
			});
			tab.setOnClosed(e -> completionProviders.remove(cp));

			tab.setContent(monacoFX);
		}, Platform::runLater);
	}

	private void cancelPendingSave(Path path) {
		ScheduledFuture<?> existing = pendingSaves.remove(path);
		if (existing != null) {
			existing.cancel(false);
		}
	}

	private void scheduleAutoSave(Path path, String text) {
		if (closed) return;
		cancelPendingSave(path);
		ScheduledFuture<?> task = autoSaveExecutor.schedule(() -> {
			try {
				saveScript(path, text, false);
			} finally {
				pendingSaves.remove(path);
			}
		}, 500, TimeUnit.MILLISECONDS);
		pendingSaves.put(path, task);
	}

	private void saveImmediately(Path path, String text) {
		if (closed) return;
		cancelPendingSave(path);
		autoSaveExecutor.execute(() -> saveScript(path, text, true));
	}

	private void saveScript(Path path, String text, boolean closing) {
		try {
			if (path.getParent() != null) {
				Files.createDirectories(path.getParent());
			}
			Files.writeString(path, text, StandardCharsets.UTF_8);
			if (closing) {
				FILE.success("Script saved on close", path.getFileName().toString());
			}
		} catch (IOException failure) {
			FILE.error("Could not save " + path.getFileName(), failure);
		}
	}

	private void setupKeyShortcuts(Scene scene) {
		if (scene == null || !registeredShortcutScenes.add(scene)) {
			return;
		}
		scene.addEventFilter(KeyEvent.KEY_PRESSED, event -> {
			if (new KeyCodeCombination(KeyCode.W, KeyCombination.SHORTCUT_DOWN).match(event)
					|| new KeyCodeCombination(KeyCode.W, KeyCombination.CONTROL_DOWN).match(event)) {
				if (tableViewTab.isSelected() && !tableTabPane.getTabs().isEmpty()) {
					Tab selectedTableTab = tableTabPane.getSelectionModel().getSelectedItem();
					if (selectedTableTab != null) {
						tableTabPane.getTabs().remove(selectedTableTab);
						event.consume();
						return;
					}
				}
				closeCurrentSelectedScript();
				event.consume();
			}
		});
	}

	public void closeCurrentSelectedScript() {
		Tab selected = scriptTabPane.getSelectionModel().getSelectedItem();
		if (selected == null) {
			return;
		}
		if (selected.getOnCloseRequest() != null) {
			selected.getOnCloseRequest().handle(new Event(Tab.TAB_CLOSE_REQUEST_EVENT));
		}
		EventHandler<Event> closedHandler = selected.getOnClosed();
		scriptTabPane.getTabs().remove(selected);
		if (closedHandler != null) {
			closedHandler.handle(new Event(Tab.CLOSED_EVENT));
		}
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
		Node ownHeaderArea = null;
		for (Node child : pane.getChildrenUnmodifiable()) {
			if (child.getStyleClass().contains("tab-header-area")) {
				ownHeaderArea = child;
				break;
			}
		}
		if (!(ownHeaderArea instanceof javafx.scene.Parent headerParent)) {
			return;
		}
		Node headersRegion = null;
		for (Node child : headerParent.getChildrenUnmodifiable()) {
			if (child.getStyleClass().contains("headers-region")) {
				headersRegion = child;
				break;
			}
		}
		if (!(headersRegion instanceof javafx.scene.Parent hrParent)) {
			return;
		}
		for (Node header : hrParent.getChildrenUnmodifiable()) {
			if (!header.getStyleClass().contains("tab")) {
				continue;
			}
			Label label = (Label) header.lookup(".tab-label");
			String labelText = label != null ? label.getText() : null;
			Tab matchingTab = null;
			for (Tab tab : pane.getTabs()) {
				if ((labelText != null && labelText.equals(tab.getText()))
						|| (header.getId() != null && header.getId().equals(tab.getId()))) {
					matchingTab = tab;
					break;
				}
			}
			if (matchingTab == null || !isDockableTab(matchingTab)) {
				continue;
			}
			Tab tab = matchingTab;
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
		if (!isDockableTab(tab)) {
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
		if (draggedTab != null && isDockableTab(draggedTab) && event.getGestureSource() != null) {
			event.acceptTransferModes(TransferMode.MOVE);
		}
		event.consume();
	}

	private void handleDragDropped(javafx.scene.input.DragEvent event) {
		boolean success = false;
		if (draggedTab != null && isDockableTab(draggedTab)) {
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

	private boolean isDockableTab(Tab tab) {
		return tab != null && (tab == navigatorTab || tab == tableViewTab || tab == sqlEditorTab
				|| tab == aiAssistantTab || tab == terminalTab || tab == logTab);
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

	private void setupTerminal() {
		terminalManagerPane = new TerminalManagerPane(workers);

		AnchorPane.setTopAnchor(terminalManagerPane, 0.0);
		AnchorPane.setBottomAnchor(terminalManagerPane, 0.0);
		AnchorPane.setLeftAnchor(terminalManagerPane, 0.0);
		AnchorPane.setRightAnchor(terminalManagerPane, 0.0);
		terminalPane.getChildren().setAll(terminalManagerPane);

		terminalTab.setOnClosed(e -> terminalManagerPane.closeAll());
	}
}

