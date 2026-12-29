package com.sqlai.core.ui.controllers;

import com.sqlai.core.db.ConnectionScope;
import com.sqlai.core.db.DatabaseProvider;
import java.util.function.BooleanSupplier;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuBar;
import javafx.scene.control.MenuItem;
import javafx.scene.control.ChoiceDialog;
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
import java.sql.SQLException;
import java.sql.DatabaseMetaData;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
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
import com.sqlai.core.project.model.Project;
import com.sqlai.core.project.service.DefaultProjectService;
import com.sqlai.core.ui.components.editor.SqlCompletionProvider;
import com.sqlai.core.ui.components.editor.SqlRunGutter;
import com.sqlai.core.ui.components.sidebar.SidebarController;
import com.sqlai.core.ui.components.tableview.model.QueryResult;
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
import javafx.scene.control.TextInputDialog;

import javafx.scene.input.ClipboardContent;
import javafx.scene.input.Dragboard;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCodeCombination;
import javafx.scene.input.KeyCombination;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.TransferMode;
import javafx.scene.layout.AnchorPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;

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
		terminalWorkers.shutdownNow();
		session.close();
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

	private final ExecutorService workers = Executors.newThreadPerTaskExecutor(Thread.ofVirtual().factory());
	private final ExecutorService terminalWorkers = Executors.newCachedThreadPool(
			Thread.ofPlatform().daemon().name("terminal-worker-", 1).factory());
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
		editorActions.getChildren().add(runButton);
		runButton.visibleProperty().bind(sqlEditorTab.selectedProperty());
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

		defaults.putAll(tabPlacements);
		installCommands(runButton);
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

	    Path newPath = sqlPath(selectedFile);
	    if (scriptTabPane.getTabs().stream().anyMatch(t -> t != selectedTab && newPath.equals(t.getUserData()))
	            || review != null && review.find(newPath) != null) {
	        warn("This file is already open or awaiting review.");
	        return;
	    }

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
	        editors.remember(newPath);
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

	private WorkspaceZoom zoom;
	@FXML private javafx.scene.layout.BorderPane workspaceRoot;
	private final WorkspaceCommands commands = new WorkspaceCommands();
	private final EditorActions editors = new EditorActions(scriptTabPane);
	private final WorkspaceSession session = new WorkspaceSession(this::updateCommands);
	private final Map<Tab, TabPlacement> defaults = new HashMap<>();
	private final Menu recent = new Menu("Recent Files");
	private final CheckMenuItem autoCommitMenuItem = new CheckMenuItem("Auto-Commit");
	private volatile String database = "";
	private long metadataVersion;
	private boolean switching;
	private String lastError;
	private String lastPlan;

	@FXML private MenuBar menuBar;
	@FXML private Menu fileMenu;
	@FXML private Menu editMenu;
	@FXML private Menu viewMenu;
	@FXML private Menu queryMenu;
	@FXML private Menu databaseMenu;
	@FXML private Menu aiMenu;
	@FXML private Label sessionStatus;
	@FXML private SplitPane topSplitPane;
	@FXML private SplitPane rootSplitPane;

	private void installCommands(Button run) {
		BooleanSupplier always = () -> true;
		BooleanSupplier connected = () -> provider() != null;
		BooleanSupplier idle = () -> connected.getAsBoolean() && session.idle();
		BooleanSupplier manual = () -> idle.getAsBoolean() && session.pending();
		BooleanSupplier script = () -> sqlEditorTab.isSelected() && editors.ready();
		BooleanSupplier canRun = () -> script.getAsBoolean() && idle.getAsBoolean();
		BooleanSupplier canDraft = () -> project != null && !agentViewController.isBusy();
		BooleanSupplier sqlDraft = () -> canDraft.getAsBoolean() && script.getAsBoolean();
		BooleanSupplier switchable = () -> idle.getAsBoolean() && session.automatic() && !agentViewController.isBusy();

		commands.add(fileMenu, "New SQL Script", "Shortcut+N", always, this::newScript);
		commands.add(fileMenu, "Open SQL Script", "Shortcut+O", always, this::handleOpenSqlScript);
		fileMenu.getItems().add(recent);
		fileMenu.setOnShowing(e -> populateRecent());
		commands.add(fileMenu, "Save SQL Script", "Shortcut+S", script, () -> saveTab(scriptTabPane.getSelectionModel().getSelectedItem()));
		commands.add(fileMenu, "Save As", "Shortcut+Shift+S", script, this::handleSaveAsSqlScript);
		commands.add(fileMenu, "Save All", "Shortcut+Alt+S", this::hasScripts, () -> scriptTabPane.getTabs().forEach(this::saveTab));
		commands.add(fileMenu, "Close All", "Shortcut+Shift+W", () -> !scriptTabPane.getTabs().isEmpty(),
				() -> List.copyOf(scriptTabPane.getTabs()).forEach(this::closeScript));
		commands.add(fileMenu, "Exit", null, always, () -> {
			if (allowLeave()) stage().close();
		});
		editors.install(commands, editMenu, this::provider);
		commands.add(viewMenu, "Home", "Shortcut+Alt+Home", always, this::handleHome);
		commands.add(viewMenu, "Reset Layout", "Shortcut+Alt+L", always, this::resetLayout);
		commands.add(viewMenu, "Full Screen", "F11", always, () -> stage().setFullScreen(!stage().isFullScreen()));
		zoom = new WorkspaceZoom(workspaceRoot, percent -> {
			editors.setZoom(percent);
			updateCommands();
		});
		zoom.install(commands, viewMenu);

		var execute = commands.add(queryMenu, "Execute Script", "F5", canRun,
				() -> runScript(editors.document()));
		run.disableProperty().bind(execute.disableProperty());
		run.setOnAction(event -> execute.fire());
		commands.add(queryMenu, "Execute Selection", "Shortcut+Enter", () -> canRun.getAsBoolean() && editors.hasSelection(),
				() -> runScript(editors.selection()));
		commands.add(queryMenu, "Stop Query", "Shift+F5", session::canStop, session::stop);
		commands.add(queryMenu, "Explain Query", "Shortcut+Shift+E", canRun, () -> executeSql(editors.sql(), database, true));
		commands.add(queryMenu, "Query History", "Shortcut+Alt+H", () -> session.history.available() && script.getAsBoolean(),
				() -> session.history.show(text -> editors.replace(text, false)));
		commands.add(queryMenu, "Limit Rows", null, idle, this::handleLimitRows);
		commands.add(queryMenu, "Reconnect to the server", null, switchable, () -> connect(database));
		queryMenu.getItems().add(autoCommitMenuItem);
		commands.bind(autoCommitMenuItem, null, idle, () -> session.autoCommit(autoCommitMenuItem.isSelected()));
		commands.add(queryMenu, "Commit Transaction", "Shortcut+Alt+Enter", manual, () -> session.finish(true, this::refreshSchema));
		commands.add(queryMenu, "Rollback Transaction", null, manual, () -> session.finish(false, this::refreshSchema));
		commands.add(queryMenu, "Export Result as CSV", null, () -> !resultTabPane.getTabs().isEmpty(), this::handleExportCsv);

		commands.add(databaseMenu, "Connect to DB", null, () -> session.idle() && !agentViewController.isBusy(), this::chooseProject);
		commands.add(databaseMenu, "Server Status", null, connected, this::handleServerStatus);
		commands.add(databaseMenu, "Refresh Schema", "Shortcut+F5", connected, this::refreshSchema);
		commands.add(databaseMenu, "Switch Database", null, switchable, this::chooseDatabase);
		commands.add(databaseMenu, "Connection Properties", null, connected, this::connectionProperties);

		commands.add(aiMenu, "Explain Selected SQL", "Shortcut+Alt+E", () -> sqlDraft.getAsBoolean() && editors.hasSelection(),
				() -> draft("Explain the following SQL step by step.", editors.selection()));
		commands.add(aiMenu, "Optimize Query", null, sqlDraft, () -> draft("Optimize this query and explain the tradeoffs.", editors.sql()));
		commands.add(aiMenu, "Fix SQL Errors", null, sqlDraft, () -> draft("Diagnose and fix this SQL."
				+ (lastError == null ? "" : "\nLast editor error: " + lastError), editors.sql()));
		commands.add(aiMenu, "Generate SQL", "Shortcut+Alt+G", canDraft, () -> draft("Generate SQL for the following task: ", ""));
		commands.add(aiMenu, "Explain Execution Plan", null, () -> canDraft.getAsBoolean() && lastPlan != null,
				() -> draft("Explain this execution plan and identify bottlenecks.", lastPlan));
		commands.add(aiMenu, "Open AI Settings", null, () -> !agentViewController.isBusy(), agentViewController::handleOpenSettings);

		menuBar.getMenus().forEach(menu -> menu.addEventHandler(Menu.ON_SHOWING, e -> updateCommands()));
		for (TabPane pane : List.of(scriptTabPane, resultTabPane, tableTabPane, editorPane)) {
			pane.getSelectionModel().selectedItemProperty().addListener((obs, old, value) -> updateCommands());
		}
		sqlEditorTab.selectedProperty().addListener((obs, old, value) -> updateCommands());
		updateCommands();
	}

	private void updateCommands() {
		if (closed) return;
		autoCommitMenuItem.setSelected(session.automatic());
		sessionStatus.setText("  " + (project == null ? "No project" : project.getName() + " - " + currentDatabase())
				+ " - " + session.status() + " - " + zoom.percent() + "% zoom");
		commands.refresh();
	}

	private String currentDatabase() {
		return database.isBlank() ? "Server default" : database;
	}

	private void draft(String instruction, String content) {
		activateTab(aiAssistantTab, aiAssistantTabMenuItem);
		agentViewController.draft(instruction + (content.isBlank() ? "" : "\n\n" + content));
	}

	private void populateRecent() {
		recent.getItems().clear();
		for (Path path : editors.recent()) {
			var item = new MenuItem(path.toString());
			item.setMnemonicParsing(false);
			item.setOnAction(e -> openScriptFile(path.toFile()));
			recent.getItems().add(item);
		}
		recent.setDisable(recent.getItems().isEmpty());
	}

	private void newScript() {
		var chooser = new FileChooser();
		chooser.setTitle("New SQL Script");
		chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("SQL Files", "*.sql"));
		if (project != null && project.getDirectoryPath() != null) {
			var directory = com.sqlai.core.project.resolver.ProjectPathResolver.scriptsDirectory(project.getDirectoryPath());
			if (Files.isDirectory(directory)) chooser.setInitialDirectory(directory.toFile());
		}
		chooser.setInitialFileName("query.sql");
		var file = chooser.showSaveDialog(stage());
		if (file == null) return;
		Path path = sqlPath(file);
		try {
			Files.createFile(path);
			openScriptFile(path.toFile());
			sidebarViewController.refreshScripts(path.getParent().toFile());
		} catch (IOException ex) {
			AlertNotificationService.getInstance().show(FILE, NotificationType.ERROR, "Cannot create " + path.getFileName(), ex);
		}
	}

	private Path sqlPath(File file) {
		String name = file.getAbsolutePath();
		return Path.of(name.toLowerCase().endsWith(".sql") ? name : name + ".sql").normalize();
	}

	private boolean hasScripts() {
		return scriptTabPane.getTabs().stream().anyMatch(tab -> tab.getContent() instanceof MonacoFX);
	}

	private void saveTab(Tab tab) {
		if (tab != null && tab.getContent() instanceof MonacoFX editor && tab.getUserData() instanceof Path path) {
			saveImmediately(path, editor.getEditor().getDocument().getText());
		}
	}

	private void resetLayout() {
		for (var pane : getDockPanes()) pane.getTabs().clear();
		tabPlacements.putAll(defaults);
		for (CheckMenuItem item : List.of(navigatorTabMenuItem, tableViewTabMenuItem, sqlEditorTabMenuItem,
				aiAssistantTabMenuItem, terminalTabMenuItem, logTabMenuItem)) item.setSelected(true);
		for (Tab tab : List.of(navigatorTab, tableViewTab, sqlEditorTab, aiAssistantTab, terminalTab, logTab)) {
			setTabVisible(tab, true);
		}
		rootSplitPane.setDividerPositions(0.76);
		topSplitPane.setDividerPositions(0.18, 0.64);
		sqlEditorSplitPane.setDividerPositions(0.6);
		editorPane.getSelectionModel().select(sqlEditorTab);
		bottomPane.getSelectionModel().select(terminalTab);
	}

	private Stage stage() {
		return (Stage) menuBar.getScene().getWindow();
	}

	public void attach(Stage stage) {
		stage.setOnCloseRequest(event -> {
			if (!allowLeave()) event.consume();
		});
		stage.setOnHidden(event -> close());
	}

	private boolean allowLeave() {
		if (switching) return false;
		if (agentViewController.isBusy()) {
			warn("Wait for the assistant or cancel its current task first.");
			return false;
		}
		return session.allowLeave();
	}

	private void warn(String message) {
		AlertNotificationService.getInstance().show(NotificationType.WARNING, message);
	}

	private void handleHome() {
		if (!allowLeave()) return;
		try {
			Parent home = FXMLLoader.load(getClass().getResource("/fxml/connection-view.fxml"));
			Stage stage = stage();
			close();
			stage.setOnHidden(null);
			stage.setOnCloseRequest(null);
			stage.setScene(new Scene(home, stage.getWidth(), stage.getHeight()));
			stage.setTitle("SQL AI");
		} catch (IOException ex) {
			AlertNotificationService.getInstance().show(NotificationType.ERROR, "Could not open Home", ex);
		}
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

	private DatabaseProvider provider() {
		return provider(project);
	}

	private DatabaseProvider provider(Project project) {
		if (project == null) return null;
		return DatabaseRegistry.getByDisplayName(project.getDbType())
				.or(() -> DatabaseRegistry.getById(project.getDbType())).orElse(null);
	}

	private void refreshSchema() {
		sidebarViewController.refreshDatabase();
		refreshCompletionMetadata();
	}

	private void handleLimitRows() {
		var dialog = new TextInputDialog("200");
		dialog.setTitle("Limit Rows");
		boolean table = tableViewTab.isSelected() && !tableTabPane.getTabs().isEmpty();
		dialog.setHeaderText(table ? "Table page size" : "Maximum rows per SQL result (0 for unlimited)");
		dialog.showAndWait().ifPresent(text -> {
			try {
				int value = Integer.parseInt(text.strip());
				if (value < (table ? 1 : 0)) throw new NumberFormatException();
				if (table) {
					var tab = tableTabPane.getSelectionModel().getSelectedItem();
					((TableViewComponent) tab.getContent()).setRowLimit(value);
				} else session.limit(value);
			} catch (NumberFormatException ex) {
				warn("Enter a valid row limit.");
			}
		});
	}

	private void chooseProject() {
		List<Project> projects = DefaultProjectService.getInstance().getAllProjects();
		if (projects.isEmpty()) {
			warn("Create a database project from Home first.");
			return;
		}
		var names = projects.stream().map(Project::getName).toList();
		var chooser = new ChoiceDialog<>(project == null ? names.getFirst() : project.getName(), names);
		chooser.setTitle("Connect to DB");
		chooser.setHeaderText("Open a saved project in this window");
		chooser.showAndWait().flatMap(name -> projects.stream().filter(p -> name.equals(p.getName())).findFirst())
				.ifPresent(this::switchProject);
	}

	private void switchProject(Project next) {
		if (!allowLeave()) return;
		var nextProvider = provider(next);
		if (nextProvider == null) {
			warn("Database provider unavailable.");
			return;
		}
		var loader = new FXMLLoader(getClass().getResource("/fxml/workspace-view.fxml"));
		try {
			Parent root = loader.load();
			WorkspaceController replacement = loader.getController();
			var window = stage();
			var previous = window.getScene().getRoot();
			switching = true;
			previous.setDisable(true);
			replacement.session.openProject(nextProvider, next.connectionConfig(), next.getDatabaseName(), () -> {
				switching = false;
				if (closed) {
					replacement.close();
					return;
				}
				replacement.initProject(next);
				close();
				replacement.attach(window);
				window.setScene(new Scene(root, window.getWidth(), window.getHeight()));
				window.setTitle("SQLAI Workspace - " + next.getName());
			}, () -> {
				switching = false;
				previous.setDisable(false);
				replacement.close();
			});
		} catch (IOException ex) {
			AlertNotificationService.getInstance().show(NotificationType.ERROR, "Could not open the project", ex);
		}
	}

	private void chooseDatabase() {
		var db = provider();
		workers.execute(() -> {
			try (var lease = connections.track(createConnection())) {
				var names = db.createMetadataRepository(lease.connection()).listDatabases(true);
				Platform.runLater(() -> {
					if (closed || !session.idle() || !session.automatic() || agentViewController.isBusy()) return;
					if (names.isEmpty()) {
						warn("No databases are visible to this connection.");
						return;
					}
					var chooser = new ChoiceDialog<>(names.contains(database) ? database : names.getFirst(), names);
					chooser.setTitle("Switch Database");
					chooser.setHeaderText("Use a database for this workspace session");
					chooser.showAndWait().ifPresent(this::connect);
				});
			} catch (SQLException ex) {
				if (!closed) AlertNotificationService.getInstance().show(NotificationType.ERROR, "Cannot list databases", ex);
			}
		});
	}

	private void connect(String name) {
		if (agentViewController.isBusy()) return;
		session.connect(provider(), project.connectionConfig(), name, () -> {
			database = name;
			lastPlan = lastError = null;
			cachedSchema = cachedDatabases = null;
			for (var completion : completionProviders) {
				completion.setSchema(Map.of());
				completion.setDatabases(Map.of());
			}
			tableTabPane.getTabs().clear();
			resultTabPane.getTabs().clear();
			agentViewController.selectDatabase(name);
			sidebarViewController.initProject(project, name);
			refreshCompletionMetadata();
		});
	}

	private void connectionProperties() {
		var info = new Alert(Alert.AlertType.INFORMATION);
		info.setTitle("Connection Properties");
		info.setHeaderText(project.getName() + " - " + provider().getDisplayName());
		info.setContentText("Host: " + project.getHostDisplay() + "\nDatabase: " + currentDatabase()
				+ "\nUser: " + project.getUsername() + "\nSQL editor: " + session.status());
		info.showAndWait();
	}

	private void handleServerStatus() {
	    workers.execute(() -> {
	        try (var lease = connections.track(createConnection())) {
                Connection connection = lease.connection();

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
		if (sidebarViewController != null) sidebarViewController.initProject(project);
		if (agentViewController != null) {
			agentViewController.setProjectContext(project, project.connectionConfig(), createEditorBridge());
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
		tab.setContent(editors.comparison(change));
	}

	private void registerTabVisibility(TabPane pane, Tab tab, CheckMenuItem menuItem) {
		tabPlacements.put(tab, new TabPlacement(pane, pane.getTabs().indexOf(tab)));
		menuItem.selectedProperty().addListener((obs, oldValue, selected) -> setTabVisible(tab, selected));
		setTabVisible(tab, menuItem.isSelected());
	}

	public void setProject(Project project) {
	    database = project == null ? "" : project.getDatabaseName();
		this.project = project;
		updateCommands();
		if (project != null) {
			PROJECT.info("Workspace opened", project.getName() + " - " + project.getDbType());
		}
		refreshCompletionMetadata();
	}

	private void runScript(String sql) {
		executeSql(sql, database, false);
	}

	private void runStatement(String sql, String precedingUseDb) {
		executeSql(sql, precedingUseDb == null || precedingUseDb.isBlank() ? database : precedingUseDb, false);
	}

	private void executeSql(String sql, String target, boolean explain) {
		if (closed || switching || provider() == null || !session.idle()) return;
		lastError = null;
		session.execute(provider(), project.connectionConfig(), target, sql, explain, result -> {
			if (closed) return;
			if (result != null) {
				openResultTab(result);
				if (explain) {
					var plan = new StringBuilder(sql).append("\n\n");
					result.columns().forEach(column -> plan.append(column.getName()).append('\t'));
					result.rows().stream().limit(200).forEach(row -> plan.append('\n').append(row.getValues()));
					lastPlan = plan.substring(0, Math.min(plan.length(), 24000));
				}
			}
			if (session.automatic() && !explain) refreshCompletionMetadata();
		}, error -> lastError = error);
	}

	public void refreshCompletionMetadata() {
		if (closed) return;
		if (project == null) {
			return;
		}
		var provider = provider();
		if (provider == null) {
			return;
		}
		ConnectionConfig config = project.connectionConfig();
		String target = database;
		long version = ++metadataVersion;

		workers.execute(() -> {
			try (var lease = connections.track(provider.openDatabase(config, target, false))) {
				MetadataRepository repo = provider.getMetadataRepository(lease.connection());
				Map<String, List<String>> schema = repo.getCompletionSchema();
				Map<String, List<String>> databases = repo.getCompletionDatabases();

				SCHEMA.success("Completion metadata refreshed", schema.size() + " objects - " + databases.size() + " namespaces");
				Platform.runLater(() -> {
					if (closed || version != metadataVersion) return;
					cachedSchema = schema;
					cachedDatabases = databases;
					for (SqlCompletionProvider cp : completionProviders) {
						cp.setSchema(schema);
						cp.setDatabases(databases);
					}
				});
			} catch (SQLException ex) {
				if (closed || !database.equals(target)) return;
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
		if (findContainingPane(tab) == null) {
			if (menuItem.isSelected()) setTabVisible(tab, true);
			else menuItem.setSelected(true);
		}
		var pane = findContainingPane(tab);
		if (pane != null) pane.getSelectionModel().select(tab);
	}

	public Connection createConnection() throws SQLException {
		if (project == null) {
			throw new SQLException("No active project");
		}
		var provider = provider();
		if (provider == null) {
			throw new SQLException("Database provider not found for: " + project.getDbType());
		}
		ConnectionConfig config = project.connectionConfig();
		return provider.openDatabase(config, database, false);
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
				activateTab(sqlEditorTab, sqlEditorTabMenuItem);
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

		activateTab(sqlEditorTab, sqlEditorTabMenuItem);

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
			if (closed || !scriptTabPane.getTabs().contains(tab) || tab.getContent() != placeholder) {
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
			editors.remember(path);
			editors.register(monacoFX, this::updateCommands);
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
				FILE.success("Script saved", path.getFileName().toString());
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
			if (closed || switching || zoom.handle(event)) return;
			if (editors.contains(scene.getFocusOwner()) && (event.isShortcutDown() || event.getCode().isFunctionKey())
					&& commands.dispatch(event)) return;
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
		closeScript(selected);
	}

	private void closeScript(Tab tab) {
		if (tab.getOnCloseRequest() != null) tab.getOnCloseRequest().handle(new Event(Tab.TAB_CLOSE_REQUEST_EVENT));
		WorkspaceEditorBridge.closeTab(scriptTabPane, tab);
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
		terminalManagerPane = new TerminalManagerPane(terminalWorkers);

		AnchorPane.setTopAnchor(terminalManagerPane, 0.0);
		AnchorPane.setBottomAnchor(terminalManagerPane, 0.0);
		AnchorPane.setLeftAnchor(terminalManagerPane, 0.0);
		AnchorPane.setRightAnchor(terminalManagerPane, 0.0);
		terminalPane.getChildren().setAll(terminalManagerPane);

		terminalTab.setOnClosed(e -> terminalManagerPane.closeAll());
	}
}

