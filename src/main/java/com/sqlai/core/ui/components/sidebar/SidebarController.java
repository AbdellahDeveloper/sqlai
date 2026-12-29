package com.sqlai.core.ui.components.sidebar;

import com.sqlai.core.db.ConnectionScope;
import static com.sqlai.core.logging.LogCategory.FILE;
import static com.sqlai.core.logging.LogCategory.SCHEMA;
import static com.sqlai.core.logging.LogCategory.CONNECTION;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

import org.kordamp.ikonli.javafx.FontIcon;

import com.sqlai.core.db.DatabaseProvider;
import com.sqlai.core.db.DatabaseRegistry;
import com.sqlai.core.db.MetadataRepository;
import com.sqlai.core.db.connections.ConnectionLog;
import com.sqlai.core.db.dto.ConnectionConfig;
import com.sqlai.core.db.model.Column;
import com.sqlai.core.db.model.Constraint;
import com.sqlai.core.db.model.ForeignKey;
import com.sqlai.core.db.model.Index;
import com.sqlai.core.db.model.Table;
import com.sqlai.core.project.model.Project;

import javafx.application.Platform;
import javafx.collections.ObservableList;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.TextField;
import javafx.scene.control.TextInputDialog;
import javafx.scene.control.TreeCell;
import javafx.scene.control.TreeItem;
import javafx.scene.control.TreeView;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.Dragboard;
import javafx.scene.input.KeyCode;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.TransferMode;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Paint;

public class SidebarController {

    @FXML
    private VBox dbSection;

    @FXML
    private HBox dbHeader;

    @FXML
    private FontIcon dbChevronIcon;

    @FXML
    private Label dbTitleLabel;

    @FXML
    private Button refreshDbBtn;

    @FXML
    private VBox dbContentBox;

    @FXML
    private TreeView<DatabaseTreeNode> dbTreeView;

    @FXML
    private HBox dbSearchBox;

    @FXML
    private TextField dbSearchField;

    @FXML
    private Button clearDbSearchBtn;

    private final List<Table> cachedTables = new ArrayList<>();
    private final List<Table> cachedViews = new ArrayList<>();

    @FXML
    private VBox scriptsSection;

    @FXML
    private HBox scriptsHeader;

    @FXML
    private FontIcon scriptsChevronIcon;

    @FXML
    private Label scriptsTitleLabel;

    @FXML
    private Button newScriptBtn;

    @FXML
    private Button newFolderBtn;

    @FXML
    private Button refreshScriptsBtn;

    @FXML
    private VBox scriptsContentBox;

    @FXML
    private TreeView<File> scriptTreeView;

    @FXML
    private HBox scriptsSearchBox;

    @FXML
    private TextField scriptsSearchField;

    @FXML
    private Button clearScriptsSearchBtn;

    private boolean dbExpanded = true;
    private boolean scriptsExpanded = true;

    private final ConnectionScope connections = new ConnectionScope();
    private final ExecutorService backgroundExecutor = Executors.newFixedThreadPool(2, r -> {
        Thread t = new Thread(r, "sidebar-metadata-worker");
        t.setDaemon(true);
        return t;
    });

    private DatabaseProvider databaseProvider;
    private final List<File> clipboardFiles = new ArrayList<>();
    private boolean isCutOperation = false;
    private MetadataRepository metadataRepository;
    private String databaseName = "Database";
    private Path scriptsPath;
    private Consumer<Table> tableSelectHandler;
    private Consumer<File> fileOpenHandler;

    @FXML
    public void initialize() {
        if (dbTreeView != null) {
            dbTreeView.setShowRoot(false);
            dbTreeView.setCellFactory(tv -> new DatabaseTreeCell(this::navigateToTableColumn));
            dbTreeView.setOnMouseClicked(event -> {
                if (event.getButton() == MouseButton.PRIMARY) {
                    TreeItem<DatabaseTreeNode> selected = dbTreeView.getSelectionModel().getSelectedItem();
                    if (selected != null && selected.getValue() != null) {
                        DatabaseTreeNode node = selected.getValue();
                        if ((node.type() == DatabaseTreeNode.NodeType.TABLE
                                || node.type() == DatabaseTreeNode.NodeType.VIEW)
                                && node.payload() instanceof Table table) {
                            if (tableSelectHandler != null) {
                                Table selectedTable = table;
                                if (selectedTable.schema() == null || selectedTable.schema().isBlank()) {
                                    String ancestorSchema = findAncestorSchema(selected);
                                    if (ancestorSchema != null) {
                                        selectedTable = new Table(
                                                selectedTable.name(),
                                                selectedTable.type(),
                                                ancestorSchema,
                                                selectedTable.columns(),
                                                selectedTable.primaryKeys(),
                                                selectedTable.foreignKeys(),
                                                selectedTable.indexes()
                                        );
                                    }
                                }
                                tableSelectHandler.accept(selectedTable);
                            }
                        } else if ((node.type() == DatabaseTreeNode.NodeType.FOREIGN_KEY
                                || node.type() == DatabaseTreeNode.NodeType.COLUMN_FK
                                || node.type() == DatabaseTreeNode.NodeType.COLUMN_PK_FK)
                                && node.payload() instanceof ForeignKey fk) {
                            if (fk.referencedTable() != null && fk.referencedColumn() != null) {
                                navigateToTableColumn(fk.referencedTable(), fk.referencedColumn());
                            }
                        } else if (node.type() == DatabaseTreeNode.NodeType.INBOUND_FOREIGN_KEY
                                && node.payload() instanceof ForeignKey fk) {
                            if (fk.referencedTable() != null && fk.column() != null) {
                                navigateToTableColumn(fk.referencedTable(), fk.column());
                            }
                        }
                    }
                }
            });
        }

        if (dbSearchField != null) {
            dbSearchField.textProperty().addListener((obs, oldVal, newVal) -> {
                boolean hasText = newVal != null && !newVal.isBlank();
                if (clearDbSearchBtn != null) {
                    clearDbSearchBtn.setVisible(hasText);
                    clearDbSearchBtn.setManaged(hasText);
                }
                applyDatabaseFilter(newVal);
            });
        }

        if (scriptTreeView != null) {
            scriptTreeView.setShowRoot(false);
            scriptTreeView.setCellFactory(tv -> new ScriptFileTreeCell());
            scriptTreeView.setContextMenu(createEmptyAreaContextMenu());

            if (scriptsSearchField != null) {
                scriptsSearchField.textProperty().addListener((obs, oldVal, newVal) -> {
                    boolean hasText = newVal != null && !newVal.isBlank();
                    if (clearScriptsSearchBtn != null) {
                        clearScriptsSearchBtn.setVisible(hasText);
                        clearScriptsSearchBtn.setManaged(hasText);
                    }
                    refreshScripts();
                });
            }

            scriptTreeView.getSelectionModel().selectedItemProperty().addListener((obs, oldVal, newVal) -> {
                if (newVal != null && newVal.getValue() != null && newVal.getValue().isFile()) {
                    if (fileOpenHandler != null) {
                        fileOpenHandler.accept(newVal.getValue());
                    }
                }
            });

            scriptTreeView.setOnMouseClicked(event -> {
                if (event.getButton() == MouseButton.PRIMARY) {
                    TreeItem<File> selected = scriptTreeView.getSelectionModel().getSelectedItem();
                    if (selected != null && selected.getValue() != null && selected.getValue().isFile()) {
                        if (fileOpenHandler != null) {
                            fileOpenHandler.accept(selected.getValue());
                        }
                    }
                }
            });

            scriptTreeView.setOnKeyPressed(event -> {
                TreeItem<File> selected = scriptTreeView.getSelectionModel().getSelectedItem();
                File file = selected != null ? selected.getValue() : null;

                if (event.getCode() == KeyCode.ENTER) {
                    if (file != null && file.isFile() && fileOpenHandler != null) {
                        fileOpenHandler.accept(file);
                        event.consume();
                    }
                } else if (event.isControlDown() && event.getCode() == KeyCode.C) {
                    if (file != null) {
                        copyScriptFilesToClipboard(List.of(file), false);
                        event.consume();
                    }
                } else if (event.isControlDown() && event.getCode() == KeyCode.X) {
                    if (file != null) {
                        copyScriptFilesToClipboard(List.of(file), true);
                        event.consume();
                    }
                } else if (event.isControlDown() && event.getCode() == KeyCode.V) {
                    File targetDir = (file != null && file.isDirectory()) ? file
                            : (file != null ? file.getParentFile() : getRootScriptsDir());
                    pasteScripts(targetDir);
                    event.consume();
                } else if (event.isControlDown() && event.getCode() == KeyCode.D) {
                    if (file != null) {
                        duplicateScriptFile(file);
                        event.consume();
                    }
                } else if (event.getCode() == KeyCode.F2) {
                    if (file != null) {
                        renameScriptFile(file);
                        event.consume();
                    }
                } else if (event.getCode() == KeyCode.DELETE) {
                    if (file != null) {
                        deleteScriptFile(file);
                        event.consume();
                    }
                }
            });

            scriptTreeView.setOnDragOver(event -> {
                Dragboard db = event.getDragboard();
                if (db.hasFiles() && canDropFiles(db.getFiles(), getRootScriptsDir())) {
                    event.acceptTransferModes(TransferMode.COPY_OR_MOVE);
                }
                event.consume();
            });

            scriptTreeView.setOnDragDropped(event -> {
                Dragboard db = event.getDragboard();
                boolean success = false;
                if (db.hasFiles() && canDropFiles(db.getFiles(), getRootScriptsDir())) {
                    success = moveFiles(db.getFiles(), getRootScriptsDir());
                }
                event.setDropCompleted(success);
                event.consume();
            });
        }

        if (scriptsContentBox != null) {
            scriptsContentBox.setOnDragOver(event -> {
                Dragboard db = event.getDragboard();
                if (db.hasFiles() && canDropFiles(db.getFiles(), getRootScriptsDir())) {
                    event.acceptTransferModes(TransferMode.COPY_OR_MOVE);
                }
                event.consume();
            });

            scriptsContentBox.setOnDragDropped(event -> {
                Dragboard db = event.getDragboard();
                boolean success = false;
                if (db.hasFiles() && canDropFiles(db.getFiles(), getRootScriptsDir())) {
                    success = moveFiles(db.getFiles(), getRootScriptsDir());
                }
                event.setDropCompleted(success);
                event.consume();
            });
        }

        if (scriptsSection != null) {
            scriptsSection.setOnDragOver(event -> {
                Dragboard db = event.getDragboard();
                if (db.hasFiles() && canDropFiles(db.getFiles(), getRootScriptsDir())) {
                    event.acceptTransferModes(TransferMode.COPY_OR_MOVE);
                }
                event.consume();
            });

            scriptsSection.setOnDragDropped(event -> {
                Dragboard db = event.getDragboard();
                boolean success = false;
                if (db.hasFiles() && canDropFiles(db.getFiles(), getRootScriptsDir())) {
                    success = moveFiles(db.getFiles(), getRootScriptsDir());
                }
                event.setDropCompleted(success);
                event.consume();
            });
        }

        setupHeaderHover(dbHeader);
        setupHeaderHover(scriptsHeader);

        setupButtonHover(refreshDbBtn);
        setupButtonHover(newScriptBtn);
        setupButtonHover(newFolderBtn);
        setupButtonHover(refreshScriptsBtn);
        updateDatabaseTitle();
    }

    private void setupHeaderHover(HBox header) {
        if (header == null)
            return;
        header.setOnMouseEntered(e -> header.setStyle(
                "-fx-background-color: #e4e4e7; -fx-cursor: hand; -fx-border-color: #d4d4d8; -fx-border-width: 0 0 1 0; -fx-padding: 6 8 6 8;"));
        header.setOnMouseExited(e -> header.setStyle(
                "-fx-background-color: #f4f4f5; -fx-cursor: hand; -fx-border-color: #e4e4e7; -fx-border-width: 0 0 1 0; -fx-padding: 6 8 6 8;"));
    }

    private void setupButtonHover(Button btn) {
        if (btn == null)
            return;
        btn.setOnMouseEntered(e -> btn.setStyle(
                "-fx-background-color: #d4d4d8; -fx-padding: 2 4 2 4; -fx-cursor: hand; -fx-background-radius: 3;"));
        btn.setOnMouseExited(e -> btn.setStyle(
                "-fx-background-color: transparent; -fx-padding: 2 4 2 4; -fx-cursor: hand; -fx-background-radius: 3;"));
    }

    @FXML
    private void handleToggleDatabaseSection(MouseEvent event) {
        if (isActionBtn(event.getTarget()))
            return;
        dbExpanded = !dbExpanded;
        if (dbContentBox != null) {
            dbContentBox.setVisible(dbExpanded);
            dbContentBox.setManaged(dbExpanded);
        }
        if (dbChevronIcon != null) {
            dbChevronIcon.setIconLiteral(dbExpanded ? "fas-chevron-down" : "fas-chevron-right");
        }
        if (dbSection != null) {
            VBox.setVgrow(dbSection, dbExpanded ? Priority.ALWAYS : Priority.NEVER);
        }
    }

    @FXML
    private void handleClearDbSearch(ActionEvent event) {
        if (dbSearchField != null) {
            dbSearchField.clear();
        }
    }

    public void applyDatabaseFilter(String query) {
        if (dbTreeView == null || dbTreeView.getRoot() == null) {
            return;
        }

        boolean hasFilter = query != null && !query.isBlank();
        String q = hasFilter ? query.trim().toLowerCase() : "";

        if (supportsSchemas()) {
            for (TreeItem<DatabaseTreeNode> child : dbTreeView.getRoot().getChildren()) {
                if (child instanceof LazyDatabaseTreeItem lazySchema) {
                    lazySchema.refresh();
                    if (hasFilter) {
                        lazySchema.setExpanded(true);
                    }
                }
            }
            return;
        }

        List<Table> currentTables;
        List<Table> currentViews;
        synchronized (cachedTables) {
            currentTables = new ArrayList<>(cachedTables);
        }
        synchronized (cachedViews) {
            currentViews = new ArrayList<>(cachedViews);
        }

        List<Table> displayTables = hasFilter
                ? currentTables.stream().filter(t -> t.name().toLowerCase().contains(q)).toList()
                : currentTables;
        List<Table> displayViews = hasFilter
                ? currentViews.stream().filter(v -> v.name().toLowerCase().contains(q)).toList()
                : currentViews;

        LazyDatabaseTreeItem tablesFolder = new LazyDatabaseTreeItem(
                DatabaseTreeNode.of(DatabaseTreeNode.NodeType.TABLES_FOLDER, "Tables (" + displayTables.size() + ")"),
                backgroundExecutor,
                () -> displayTables.stream().map(this::buildTableNode).toList());
        tablesFolder.setExpanded(true);

        LazyDatabaseTreeItem viewsFolder = new LazyDatabaseTreeItem(
                DatabaseTreeNode.of(DatabaseTreeNode.NodeType.VIEWS_FOLDER, "Views (" + displayViews.size() + ")"),
                backgroundExecutor,
                () -> displayViews.stream().map(this::buildViewNode).toList());
        if (hasFilter && !displayViews.isEmpty()) {
            viewsFolder.setExpanded(true);
        }

        dbTreeView.getRoot().getChildren().setAll(tablesFolder, viewsFolder);
    }

    @FXML
    private void handleRefreshDatabase(ActionEvent event) {
        refreshDatabase();
    }

    @FXML
    private void handleToggleScriptsSection(MouseEvent event) {
        if (isActionBtn(event.getTarget()))
            return;
        scriptsExpanded = !scriptsExpanded;
        if (scriptsContentBox != null) {
            scriptsContentBox.setVisible(scriptsExpanded);
            scriptsContentBox.setManaged(scriptsExpanded);
        }
        if (scriptsChevronIcon != null) {
            scriptsChevronIcon.setIconLiteral(scriptsExpanded ? "fas-chevron-down" : "fas-chevron-right");
        }
        if (scriptsSection != null) {
            VBox.setVgrow(scriptsSection, scriptsExpanded ? Priority.ALWAYS : Priority.NEVER);
        }
    }

    @FXML
    private void handleNewScript(ActionEvent event) {
        createNewScript();
    }

    @FXML
    private void handleNewFolder(ActionEvent event) {
        createNewFolder();
    }

    @FXML
    private void handleClearScriptsSearch(ActionEvent event) {
        if (scriptsSearchField != null) {
            scriptsSearchField.clear();
        }
    }

    @FXML
    private void handleRefreshScripts(ActionEvent event) {
        refreshScripts();
    }

    private boolean isActionBtn(Object target) {
        if (target instanceof Node node) {
            Node current = node;
            while (current != null && current != dbHeader && current != scriptsHeader) {
                if (current instanceof Button)
                    return true;
                current = current.getParent();
            }
        }
        return false;
    }

    public void initProject(Project project) {
        if (project == null)
            return;
        if (project.getDatabaseName() != null && !project.getDatabaseName().isBlank()) {
            this.databaseName = project.getDatabaseName();
            updateDatabaseTitle();
        }

        Path projectDir = project.getDirectoryPath();
        if (projectDir != null) {
            setProjectScriptsPath(com.sqlai.core.project.resolver.ProjectPathResolver.scriptsDirectory(projectDir));
        }

        String dbType = project.getDbType();
        Optional<DatabaseProvider> providerOpt = DatabaseRegistry.getById(dbType)
                .or(() -> DatabaseRegistry.getByDisplayName(dbType));

        if (providerOpt.isPresent()) {
            DatabaseProvider provider = providerOpt.get();
            this.databaseProvider = provider;
            ConnectionConfig config;
            if (project.getConnectionString() != null && !project.getConnectionString().isBlank()) {
                config = new ConnectionConfig(project.getConnectionString());
            } else {
                config = new ConnectionConfig(
                        project.getHost(),
                        project.getPort(),
                        project.getDatabaseName(),
                        project.getUsername(),
                        project.getPassword() != null && !project.getPassword().isEmpty(),
                        project.getPassword());
            }

            CompletableFuture.supplyAsync(() -> {
                try {
                    Connection conn = connections.track(provider.createConnection(config)).connection();
                    var repository = MetadataRepository.forProvider(provider, conn);
                    CONNECTION.success("Connected to " + provider.getDisplayName(), project.getName() + " - "
                            + ConnectionLog.describe(provider, config) + " - " + ConnectionLog.serverVersion(conn));
                    return repository;
                } catch (Exception e) {
                    CONNECTION.error("Could not open the database explorer", e);
                    return null;
                }
            }, backgroundExecutor).thenAcceptAsync(repo -> {
                if (repo != null && !backgroundExecutor.isShutdown()) {
                    setMetadataRepository(provider, repo, project.getDatabaseName());
                }
            }, Platform::runLater);
        }
    }

    public void setProjectScriptsPath(Path scriptsPath) {
        this.scriptsPath = scriptsPath;
        refreshScripts();
    }

    public void setMetadataRepository(MetadataRepository repo, String dbName) {
        setMetadataRepository(null, repo, dbName);
    }

    public void setMetadataRepository(DatabaseProvider provider, MetadataRepository repo, String dbName) {
        this.databaseProvider = provider;
        this.metadataRepository = repo;
        this.databaseName = (dbName != null && !dbName.isBlank()) ? dbName : "Database";
        updateDatabaseTitle();
        refreshDatabase();
    }

    public void setDatabaseProvider(DatabaseProvider databaseProvider) {
        this.databaseProvider = databaseProvider;
    }

    private void updateDatabaseTitle() {
        if (dbTitleLabel == null)
            return;
        String name = (databaseName != null && !databaseName.isBlank() && !databaseName.equalsIgnoreCase("Database"))
                ? databaseName
                : null;
        if (name == null && metadataRepository != null) {
            try {
                Connection conn = metadataRepository.getConnection();
                if (conn != null && conn.getCatalog() != null && !conn.getCatalog().isBlank()) {
                    name = conn.getCatalog();
                    this.databaseName = name;
                }
            } catch (Exception ignored) {
            }
        }
        String text = name != null ? "DATABASE (" + name + ")" : "DATABASE";
        if (Platform.isFxApplicationThread()) {
            dbTitleLabel.setText(text);
        } else {
            Platform.runLater(() -> dbTitleLabel.setText(text));
        }
    }

    public DatabaseProvider getDatabaseProvider() {
        return this.databaseProvider;
    }

    public boolean supportsSchemas() {
        if (databaseProvider != null && databaseProvider.supportsSchemas()) {
            return true;
        }
        return metadataRepository != null && metadataRepository.supportsSchemas();
    }

    public void setOnTableSelected(Consumer<Table> handler) {
        this.tableSelectHandler = handler;
    }

    private String findAncestorSchema(TreeItem<DatabaseTreeNode> item) {
        TreeItem<DatabaseTreeNode> current = item != null ? item.getParent() : null;
        while (current != null) {
            DatabaseTreeNode value = current.getValue();
            if (value != null && value.type() == DatabaseTreeNode.NodeType.SCHEMA
                    && value.name() != null && !value.name().isBlank()) {
                return value.name();
            }
            current = current.getParent();
        }
        return null;
    }

    public void setOnFileOpen(Consumer<File> handler) {
        this.fileOpenHandler = handler;
    }

    public void refreshDatabase() {
        if (dbTreeView == null)
            return;

        if (metadataRepository == null) {
            TreeItem<DatabaseTreeNode> notConnected = new TreeItem<>(
                    DatabaseTreeNode.of(DatabaseTreeNode.NodeType.EMPTY, "Not connected to database"));
            dbTreeView.setRoot(notConnected);
            return;
        }

        LazyDatabaseTreeItem rootItem = new LazyDatabaseTreeItem(
                DatabaseTreeNode.of(DatabaseTreeNode.NodeType.DATABASE, databaseName),
                backgroundExecutor,
                this::loadDatabaseChildren);
        dbTreeView.setRoot(rootItem);
        rootItem.setExpanded(true);
    }

    public void navigateToTableColumn(String tableName, String columnName) {
        if (tableName == null || tableName.isBlank() || columnName == null || columnName.isBlank()
                || dbTreeView == null) {
            return;
        }

        if (dbSearchField != null && !dbSearchField.getText().isBlank()) {
            dbSearchField.clear();
        }

        TreeItem<DatabaseTreeNode> root = dbTreeView.getRoot();
        if (root == null) {
            return;
        }

        String targetSchema = null;
        String targetTable = tableName;
        if (tableName.contains(".")) {
            int dotIdx = tableName.indexOf('.');
            targetSchema = tableName.substring(0, dotIdx);
            targetTable = tableName.substring(dotIdx + 1);
        }

        if (supportsSchemas()) {
            navigateInSchemas(root, targetSchema, targetTable, columnName);
        } else {
            navigateInFolders(root, targetTable, columnName);
        }
    }

    private void navigateInSchemas(TreeItem<DatabaseTreeNode> root, String targetSchema, String targetTable,
            String targetColumn) {
        for (TreeItem<DatabaseTreeNode> schemaItem : root.getChildren()) {
            if (schemaItem.getValue() != null && schemaItem.getValue().type() == DatabaseTreeNode.NodeType.SCHEMA) {
                if (targetSchema == null || matchesIdentifier(schemaItem.getValue().name(), targetSchema)) {
                    schemaItem.setExpanded(true);
                    Runnable searchSchema = () -> navigateInFolders(schemaItem, targetTable, targetColumn);
                    if (schemaItem instanceof LazyDatabaseTreeItem lazySchema) {
                        lazySchema.ensureLoaded().thenRunAsync(searchSchema, Platform::runLater);
                    } else {
                        searchSchema.run();
                    }
                    if (targetSchema != null) {
                        break;
                    }
                }
            }
        }
    }

    private void navigateInFolders(TreeItem<DatabaseTreeNode> container, String tableName, String columnName) {
        TreeItem<DatabaseTreeNode> tablesFolder = null;
        TreeItem<DatabaseTreeNode> viewsFolder = null;
        for (TreeItem<DatabaseTreeNode> child : container.getChildren()) {
            if (child.getValue() != null) {
                if (child.getValue().type() == DatabaseTreeNode.NodeType.TABLES_FOLDER) {
                    tablesFolder = child;
                } else if (child.getValue().type() == DatabaseTreeNode.NodeType.VIEWS_FOLDER) {
                    viewsFolder = child;
                }
            }
        }

        final TreeItem<DatabaseTreeNode> finalViewsFolder = viewsFolder;
        final TreeItem<DatabaseTreeNode> targetFolder = tablesFolder != null ? tablesFolder : viewsFolder;
        if (targetFolder == null) {
            return;
        }

        targetFolder.setExpanded(true);

        Runnable searchTable = () -> {
            TreeItem<DatabaseTreeNode> targetTableItem = findChildByName(targetFolder, tableName);
            if (targetTableItem == null && finalViewsFolder != null && finalViewsFolder != targetFolder) {
                targetTableItem = findChildByName(finalViewsFolder, tableName);
            }

            if (targetTableItem == null) {
                return;
            }

            final TreeItem<DatabaseTreeNode> tableNode = targetTableItem;
            tableNode.setExpanded(true);

            Runnable searchColumn = () -> {
                TreeItem<DatabaseTreeNode> columnsFolder = null;
                for (TreeItem<DatabaseTreeNode> child : tableNode.getChildren()) {
                    if (child.getValue() != null
                            && child.getValue().type() == DatabaseTreeNode.NodeType.COLUMNS_FOLDER) {
                        columnsFolder = child;
                        break;
                    }
                }

                if (columnsFolder == null) {
                    return;
                }

                columnsFolder.setExpanded(true);
                TreeItem<DatabaseTreeNode> targetColItem = findChildByName(columnsFolder, columnName);

                if (targetColItem != null) {
                    dbTreeView.getSelectionModel().select(targetColItem);
                    int row = dbTreeView.getRow(targetColItem);
                    if (row >= 0) {
                        dbTreeView.scrollTo(row);
                    }
                    Platform.runLater(() -> {
                        int r = dbTreeView.getRow(targetColItem);
                        if (r >= 0) {
                            dbTreeView.scrollTo(r);
                        }
                    });
                    dbTreeView.requestFocus();
                }
            };

            if (tableNode instanceof LazyDatabaseTreeItem lazyTable) {
                lazyTable.ensureLoaded().thenRunAsync(searchColumn, Platform::runLater);
            } else {
                searchColumn.run();
            }
        };

        if (targetFolder instanceof LazyDatabaseTreeItem lazyFolder) {
            lazyFolder.ensureLoaded().thenRunAsync(searchTable, Platform::runLater);
        } else {
            searchTable.run();
        }
    }

    private TreeItem<DatabaseTreeNode> findChildByName(TreeItem<DatabaseTreeNode> parent, String name) {
        if (parent == null || name == null) {
            return null;
        }
        for (TreeItem<DatabaseTreeNode> child : parent.getChildren()) {
            if (child.getValue() != null && matchesIdentifier(child.getValue().name(), name)) {
                return child;
            }
        }
        return null;
    }

    private boolean matchesIdentifier(String name1, String name2) {
        if (name1 == null || name2 == null) {
            return false;
        }
        String clean1 = name1.replace("`", "").replace("\"", "").trim();
        String clean2 = name2.replace("`", "").replace("\"", "").trim();
        return clean1.equalsIgnoreCase(clean2);
    }

    public void refreshScripts() {
        refreshScripts(null);
    }

    public void refreshScripts(File targetToExpand) {
        if (scriptTreeView == null || scriptsPath == null) {
            if (scriptTreeView != null)
                scriptTreeView.setRoot(null);
            return;
        }

        String filterQuery = (scriptsSearchField != null) ? scriptsSearchField.getText() : null;
        boolean hasFilter = filterQuery != null && !filterQuery.isBlank();

        java.util.Set<String> expandedPaths = new java.util.HashSet<>();
        if (scriptTreeView.getRoot() != null) {
            collectExpandedPaths(scriptTreeView.getRoot(), expandedPaths);
        }
        if (targetToExpand != null) {
            expandedPaths.add(targetToExpand.getAbsolutePath());
        }

        try {
            if (!Files.exists(scriptsPath)) {
                Files.createDirectories(scriptsPath);
            }
            TreeItem<File> rootItem;
            if (hasFilter) {
                rootItem = createFilteredScriptNode(scriptsPath.toFile(), filterQuery.trim().toLowerCase());
                if (rootItem == null) {
                    rootItem = new TreeItem<>(scriptsPath.toFile());
                }
                rootItem.setExpanded(true);
            } else {
                rootItem = createScriptNode(scriptsPath.toFile());
                rootItem.setExpanded(true);
                restoreExpandedPaths(rootItem, expandedPaths);
            }
            scriptTreeView.setRoot(rootItem);
        } catch (IOException e) {
            FILE.error("Could not load SQL Scripts", e);
            scriptTreeView.setRoot(null);
        }
    }

    private void collectExpandedPaths(TreeItem<File> item, java.util.Set<String> expanded) {
        if (item == null)
            return;
        if (item.isExpanded() && item.getValue() != null) {
            expanded.add(item.getValue().getAbsolutePath());
        }
        for (TreeItem<File> child : item.getChildren()) {
            collectExpandedPaths(child, expanded);
        }
    }

    private void restoreExpandedPaths(TreeItem<File> item, java.util.Set<String> expanded) {
        if (item == null)
            return;
        if (item.getValue() != null && expanded.contains(item.getValue().getAbsolutePath())) {
            item.setExpanded(true);
            for (TreeItem<File> child : item.getChildren()) {
                restoreExpandedPaths(child, expanded);
            }
        }
    }

    public void createNewScript() {
        createNewScript(getTargetScriptDirectory());
    }

    public void createNewScript(File targetDir) {
        File dir = (targetDir != null && targetDir.isDirectory()) ? targetDir : getTargetScriptDirectory();
        TextInputDialog dialog = new TextInputDialog("script.sql");
        dialog.setTitle("New SQL Script");
        dialog.setHeaderText("Create a new SQL script in " + dir.getName());
        dialog.setContentText("File name:");

        Optional<String> result = dialog.showAndWait();
        result.ifPresent(name -> {
            String trimmed = name.trim();
            if (!trimmed.isEmpty()) {
                if (!trimmed.toLowerCase().endsWith(".sql")) {
                    trimmed += ".sql";
                }
                File newFile = new File(dir, trimmed);
                if (newFile.exists()) {
                    Alert alert = new Alert(Alert.AlertType.WARNING);
                    alert.setTitle("File Exists");
                    alert.setHeaderText("File already exists");
                    alert.setContentText("A file named '" + trimmed + "' already exists in this folder.");
                    alert.showAndWait();
                    return;
                }
                try {
                    if (!dir.exists()) {
                        Files.createDirectories(dir.toPath());
                    }
                    Files.createFile(newFile.toPath());
                    FILE.success("Script created", newFile.getName());
                    refreshScripts(dir);
                    if (fileOpenHandler != null) {
                        fileOpenHandler.accept(newFile);
                    }
                } catch (IOException e) {
                    FILE.error("Could not create the script", e);
                    Alert alert = new Alert(Alert.AlertType.ERROR);
                    alert.setTitle("Error");
                    alert.setHeaderText("Failed to create file");
                    alert.setContentText(e.getMessage());
                    alert.showAndWait();
                }
            }
        });
    }

    public void createNewFolder() {
        createNewFolder(getTargetScriptDirectory());
    }

    public void createNewFolder(File targetDir) {
        File dir = (targetDir != null && targetDir.isDirectory()) ? targetDir : getTargetScriptDirectory();
        TextInputDialog dialog = new TextInputDialog("new_folder");
        dialog.setTitle("New Folder");
        dialog.setHeaderText("Create a new folder in " + dir.getName());
        dialog.setContentText("Folder name:");

        Optional<String> result = dialog.showAndWait();
        result.ifPresent(name -> {
            String trimmed = name.trim();
            if (!trimmed.isEmpty()) {
                File newFolder = new File(dir, trimmed);
                if (newFolder.exists()) {
                    Alert alert = new Alert(Alert.AlertType.WARNING);
                    alert.setTitle("Folder Exists");
                    alert.setHeaderText("Folder already exists");
                    alert.setContentText("A folder named '" + trimmed + "' already exists in this directory.");
                    alert.showAndWait();
                    return;
                }
                try {
                    Files.createDirectories(newFolder.toPath());
                    FILE.success("Folder created", newFolder.getName());
                    refreshScripts(dir);
                } catch (IOException e) {
                    FILE.error("Could not create the folder", e);
                    Alert alert = new Alert(Alert.AlertType.ERROR);
                    alert.setTitle("Error");
                    alert.setHeaderText("Failed to create folder");
                    alert.setContentText(e.getMessage());
                    alert.showAndWait();
                }
            }
        });
    }

    public void renameScriptFile(File file) {
        if (file == null || !file.exists())
            return;

        TextInputDialog dialog = new TextInputDialog(file.getName());
        dialog.setTitle("Rename");
        dialog.setHeaderText("Rename '" + file.getName() + "'");
        dialog.setContentText("New name:");

        Optional<String> result = dialog.showAndWait();
        result.ifPresent(name -> {
            String trimmed = name.trim();
            if (!trimmed.isEmpty() && !trimmed.equals(file.getName())) {
                File target = new File(file.getParentFile(), trimmed);
                if (target.exists()) {
                    Alert alert = new Alert(Alert.AlertType.WARNING);
                    alert.setTitle("Name Conflict");
                    alert.setHeaderText("File or folder already exists");
                    alert.setContentText("A file or folder named '" + trimmed + "' already exists.");
                    alert.showAndWait();
                    return;
                }
                try {
                    Files.move(file.toPath(), target.toPath());
                    FILE.success("Renamed script or folder", file.getName() + " → " + target.getName());
                    refreshScripts(target.getParentFile());
                } catch (IOException e) {
                    FILE.error("Could not rename the item", e);
                    Alert alert = new Alert(Alert.AlertType.ERROR);
                    alert.setTitle("Error");
                    alert.setHeaderText("Rename failed");
                    alert.setContentText(e.getMessage());
                    alert.showAndWait();
                }
            }
        });
    }

    public void deleteScriptFile(File file) {
        if (file == null || !file.exists())
            return;

        Alert alert = new Alert(Alert.AlertType.CONFIRMATION);
        alert.setTitle("Delete " + (file.isDirectory() ? "Folder" : "File"));
        alert.setHeaderText("Delete '" + file.getName() + "'?");
        alert.setContentText(file.isDirectory()
                ? "Are you sure you want to delete this folder and all its contents? This action cannot be undone."
                : "Are you sure you want to delete this file? This action cannot be undone.");

        Optional<ButtonType> result = alert.showAndWait();
        if (result.isPresent() && result.get() == ButtonType.OK) {
            try {
                if (file.isDirectory()) {
                    deleteDirectoryRecursively(file.toPath());
                } else {
                    Files.deleteIfExists(file.toPath());
                }
                FILE.info("Removed script or folder", file.getName());
                refreshScripts(file.getParentFile());
            } catch (IOException e) {
                FILE.error("Could not remove " + file.getName(), e);
                Alert errorAlert = new Alert(Alert.AlertType.ERROR);
                errorAlert.setTitle("Error");
                errorAlert.setHeaderText("Delete failed");
                errorAlert.setContentText(e.getMessage());
                errorAlert.showAndWait();
            }
        }
    }

    private void deleteDirectoryRecursively(Path path) throws IOException {
        if (!Files.exists(path))
            return;
        try (var stream = Files.walk(path)) {
            for (Path child : stream.sorted(Comparator.reverseOrder()).toList()) {
                Files.delete(child);
            }
        }
    }

    public void revealInExplorer(File file) {
        if (file == null || !file.exists())
            return;
        try {
            String os = System.getProperty("os.name", "").toLowerCase();
            if (os.contains("win")) {
                if (file.isDirectory()) {
                    new ProcessBuilder("explorer.exe", file.getAbsolutePath()).start();
                } else {
                    new ProcessBuilder("explorer.exe", "/select," + file.getAbsolutePath()).start();
                }
            } else if (os.contains("mac")) {
                new ProcessBuilder("open", "-R", file.getAbsolutePath()).start();
            } else {
                File parent = file.isDirectory() ? file : file.getParentFile();
                if (parent != null) {
                    new ProcessBuilder("xdg-open", parent.getAbsolutePath()).start();
                }
            }
        } catch (Exception e) {
            try {
                File toOpen = file.isDirectory() ? file : file.getParentFile();
                if (java.awt.Desktop.isDesktopSupported() && toOpen != null) {
                    java.awt.Desktop.getDesktop().open(toOpen);
                }
            } catch (Exception ignored) {
            }
        }
    }

    private ContextMenu createEmptyAreaContextMenu() {
        ContextMenu menu = new ContextMenu();
        File rootDir = getRootScriptsDir();

        MenuItem newScriptItem = new MenuItem("New SQL Script");
        newScriptItem.setOnAction(e -> createNewScript(rootDir));

        MenuItem newFolderItem = new MenuItem("New Folder");
        newFolderItem.setOnAction(e -> createNewFolder(rootDir));

        MenuItem pasteItem = new MenuItem("Paste");
        pasteItem.setOnAction(e -> pasteScripts(rootDir));

        MenuItem revealItem = new MenuItem("Reveal in File Explorer");
        revealItem.setOnAction(e -> revealInExplorer(rootDir));

        MenuItem refreshItem = new MenuItem("Refresh");
        refreshItem.setOnAction(e -> refreshScripts(rootDir));

        menu.setOnShowing(e -> pasteItem.setDisable(!hasClipboardContent()));

        menu.getItems().addAll(
                newScriptItem,
                newFolderItem,
                new SeparatorMenuItem(),
                pasteItem,
                new SeparatorMenuItem(),
                revealItem,
                new SeparatorMenuItem(),
                refreshItem);
        return menu;
    }

    public File getRootScriptsDir() {
        if (scriptsPath != null) {
            File dir = scriptsPath.toFile();
            if (!dir.exists()) {
                dir.mkdirs();
            }
            return dir;
        }
        return new File(".");
    }

    public File resolveDropTarget(File item) {
        if (item != null && item.isDirectory()) {
            return item;
        } else if (item != null && item.getParentFile() != null) {
            return item.getParentFile();
        } else {
            return getRootScriptsDir();
        }
    }

    private File getTargetScriptDirectory() {
        if (scriptTreeView != null) {
            TreeItem<File> selected = scriptTreeView.getSelectionModel().getSelectedItem();
            if (selected != null && selected.getValue() != null) {
                File file = selected.getValue();
                if (file.isDirectory()) {
                    return file;
                } else if (file.getParentFile() != null) {
                    return file.getParentFile();
                }
            }
        }
        return getRootScriptsDir();
    }

    private TreeItem<File> createFilteredScriptNode(File file, String query) {
        if (file == null || !file.exists())
            return null;

        boolean matchesName = file.getName().toLowerCase().contains(query);

        if (!file.isDirectory()) {
            return matchesName ? new TreeItem<>(file) : null;
        }

        TreeItem<File> dirNode = new TreeItem<>(file);
        File[] files = file.listFiles();
        boolean hasMatchingChild = false;

        if (files != null) {
            Arrays.sort(files,
                    Comparator.comparing(File::isFile).thenComparing(File::getName, String.CASE_INSENSITIVE_ORDER));
            for (File f : files) {
                if (!f.isHidden() && !f.getName().startsWith(".")) {
                    TreeItem<File> childNode = createFilteredScriptNode(f, query);
                    if (childNode != null) {
                        dirNode.getChildren().add(childNode);
                        hasMatchingChild = true;
                    }
                }
            }
        }

        if (matchesName || hasMatchingChild || (scriptsPath != null && file.equals(scriptsPath.toFile()))) {
            dirNode.setExpanded(true);
            return dirNode;
        }
        return null;
    }

    private TreeItem<File> createScriptNode(File file) {
        return new TreeItem<>(file) {
            private boolean isFirst = true;

            @Override
            public ObservableList<TreeItem<File>> getChildren() {
                if (isFirst) {
                    isFirst = false;
                    File[] files = getValue().listFiles();
                    if (files != null) {
                        Arrays.sort(files, Comparator.comparing(File::isFile).thenComparing(File::getName,
                                String.CASE_INSENSITIVE_ORDER));
                        for (File f : files) {
                            if (!f.isHidden() && !f.getName().startsWith(".")) {
                                super.getChildren().add(createScriptNode(f));
                            }
                        }
                    }
                }
                return super.getChildren();
            }

            @Override
            public boolean isLeaf() {
                return !getValue().isDirectory();
            }
        };
    }

    private String resolveDatabaseName() {
        if (databaseName != null && !databaseName.isBlank() && !databaseName.equalsIgnoreCase("Database")) {
            return databaseName;
        }
        return null;
    }

    private List<TreeItem<DatabaseTreeNode>> loadDatabaseChildren() throws SQLException {
        if (metadataRepository == null) {
            return List.of();
        }

        if (supportsSchemas()) {
            List<String> schemas;
            try {
                if (databaseProvider != null) {
                    schemas = databaseProvider.listSchemas(metadataRepository, resolveDatabaseName());
                } else {
                    schemas = metadataRepository.listSchemas(resolveDatabaseName(), false);
                }
            } catch (SQLException e) {
                SCHEMA.warning("Could not list schemas", "Using public as the default");
                schemas = List.of();
            }
            if (schemas == null || schemas.isEmpty()) {
                schemas = List.of("public");
            }

            List<TreeItem<DatabaseTreeNode>> schemaItems = new ArrayList<>();
            for (String schema : schemas) {
                LazyDatabaseTreeItem schemaItem = new LazyDatabaseTreeItem(
                        DatabaseTreeNode.of(DatabaseTreeNode.NodeType.SCHEMA, schema),
                        backgroundExecutor,
                        () -> loadSchemaChildren(schema));
                schemaItems.add(schemaItem);
                if ("public".equalsIgnoreCase(schema) || schemas.size() == 1) {
                    Platform.runLater(() -> schemaItem.setExpanded(true));
                }
            }
            return schemaItems;
        }

        List<Table> tables;
        try {
            tables = metadataRepository.listTables();
            if (tables.isEmpty()) {
                tables = metadataRepository.listTables(null);
            }
        } catch (SQLException e) {
            try {
                tables = metadataRepository.listTables(null);
            } catch (SQLException ignored) {
                SCHEMA.error("Could not list tables", e);
                tables = List.of();
            }
        }

        final List<Table> finalTables = tables.stream()
                .filter(t -> !t.isView())
                .toList();

        List<Table> views = tables.stream()
                .filter(Table::isView)
                .toList();

        if (views.isEmpty()) {
            try {
                views = metadataRepository.listViews(null);
            } catch (SQLException ignored) {
            }
        }

        final List<Table> finalViews = views;

        synchronized (cachedTables) {
            cachedTables.clear();
            cachedTables.addAll(finalTables);
        }
        synchronized (cachedViews) {
            cachedViews.clear();
            cachedViews.addAll(finalViews);
        }

        String filterText = (dbSearchField != null) ? dbSearchField.getText() : null;
        boolean hasFilter = filterText != null && !filterText.isBlank();
        String q = hasFilter ? filterText.trim().toLowerCase() : "";

        List<Table> displayTables = hasFilter
                ? finalTables.stream().filter(t -> t.name().toLowerCase().contains(q)).toList()
                : finalTables;
        List<Table> displayViews = hasFilter
                ? finalViews.stream().filter(v -> v.name().toLowerCase().contains(q)).toList()
                : finalViews;

        List<TreeItem<DatabaseTreeNode>> children = new ArrayList<>();

        LazyDatabaseTreeItem tablesFolder = new LazyDatabaseTreeItem(
                DatabaseTreeNode.of(DatabaseTreeNode.NodeType.TABLES_FOLDER, "Tables (" + displayTables.size() + ")"),
                backgroundExecutor,
                () -> displayTables.stream().map(this::buildTableNode).toList());
        children.add(tablesFolder);
        Platform.runLater(() -> tablesFolder.setExpanded(true));

        LazyDatabaseTreeItem viewsFolder = new LazyDatabaseTreeItem(
                DatabaseTreeNode.of(DatabaseTreeNode.NodeType.VIEWS_FOLDER, "Views (" + displayViews.size() + ")"),
                backgroundExecutor,
                () -> displayViews.stream().map(this::buildViewNode).toList());
        children.add(viewsFolder);
        if (hasFilter && !displayViews.isEmpty()) {
            Platform.runLater(() -> viewsFolder.setExpanded(true));
        }

        return children;
    }

    private List<TreeItem<DatabaseTreeNode>> loadSchemaChildren(String schema) throws SQLException {
        if (metadataRepository == null) {
            return List.of();
        }

        List<Table> tables;
        try {
            tables = metadataRepository.listTables(resolveDatabaseName(), schema);
        } catch (SQLException e) {
            tables = List.of();
        }

        final List<Table> finalTables = tables.stream()
                .filter(t -> !t.isView())
                .toList();

        List<Table> views = tables.stream()
                .filter(Table::isView)
                .toList();

        if (views.isEmpty()) {
            try {
                views = metadataRepository.listViews(resolveDatabaseName(), schema);
            } catch (SQLException ignored) {
            }
        }

        final List<Table> finalViews = views;

        String filterText = (dbSearchField != null) ? dbSearchField.getText() : null;
        boolean hasFilter = filterText != null && !filterText.isBlank();
        String q = hasFilter ? filterText.trim().toLowerCase() : "";

        List<Table> displayTables = hasFilter
                ? finalTables.stream().filter(t -> t.name().toLowerCase().contains(q)).toList()
                : finalTables;
        List<Table> displayViews = hasFilter
                ? finalViews.stream().filter(v -> v.name().toLowerCase().contains(q)).toList()
                : finalViews;

        List<TreeItem<DatabaseTreeNode>> children = new ArrayList<>();

        LazyDatabaseTreeItem tablesFolder = new LazyDatabaseTreeItem(
                DatabaseTreeNode.of(DatabaseTreeNode.NodeType.TABLES_FOLDER, "Tables (" + displayTables.size() + ")"),
                backgroundExecutor,
                () -> displayTables.stream().map(t -> buildTableNode(schema, t)).toList());
        children.add(tablesFolder);
        Platform.runLater(() -> tablesFolder.setExpanded(true));

        LazyDatabaseTreeItem viewsFolder = new LazyDatabaseTreeItem(
                DatabaseTreeNode.of(DatabaseTreeNode.NodeType.VIEWS_FOLDER, "Views (" + displayViews.size() + ")"),
                backgroundExecutor,
                () -> displayViews.stream().map(v -> buildViewNode(schema, v)).toList());
        children.add(viewsFolder);
        if (hasFilter && !displayViews.isEmpty()) {
            Platform.runLater(() -> viewsFolder.setExpanded(true));
        }

        return children;
    }

    private TreeItem<DatabaseTreeNode> buildTableNode(Table table) {
        return buildTableNode(null, table);
    }

    private TreeItem<DatabaseTreeNode> buildTableNode(String schema, Table table) {
        return new LazyDatabaseTreeItem(
                DatabaseTreeNode.of(DatabaseTreeNode.NodeType.TABLE, table.name(), null, table),
                backgroundExecutor,
                () -> loadTableDetails(schema, table.name()));
    }

    private TreeItem<DatabaseTreeNode> buildViewNode(Table view) {
        return buildViewNode(null, view);
    }

    private TreeItem<DatabaseTreeNode> buildViewNode(String schema, Table view) {
        return new LazyDatabaseTreeItem(
                DatabaseTreeNode.of(DatabaseTreeNode.NodeType.VIEW, view.name(), null, view),
                backgroundExecutor,
                () -> loadViewDetails(schema, view.name()));
    }

    private List<TreeItem<DatabaseTreeNode>> loadTableDetails(String tableName) throws SQLException {
        return loadTableDetails(null, tableName);
    }

    private List<TreeItem<DatabaseTreeNode>> loadTableDetails(String schema, String tableName) throws SQLException {
        List<TreeItem<DatabaseTreeNode>> details = new ArrayList<>();

        List<ForeignKey> fks = List.of();
        try {
            fks = metadataRepository.listForeignKeys(resolveDatabaseName(), schema, tableName);
        } catch (Exception ignored) {
        }
        Map<String, ForeignKey> fkMap = new HashMap<>();
        for (ForeignKey fk : fks) {
            if (fk.column() != null) {
                fkMap.put(fk.column().toLowerCase(), fk);
            }
        }

        try {
            List<Column> columns = metadataRepository.listColumns(resolveDatabaseName(), schema, tableName);
            TreeItem<DatabaseTreeNode> columnsFolder = new TreeItem<>(
                    DatabaseTreeNode.of(DatabaseTreeNode.NodeType.COLUMNS_FOLDER, "Columns (" + columns.size() + ")"));
            for (Column col : columns) {
                boolean isPk = col.primaryKey();
                ForeignKey fk = fkMap.get(col.name().toLowerCase());
                boolean isFk = (fk != null);

                DatabaseTreeNode.NodeType nodeType;
                if (isPk && isFk) {
                    nodeType = DatabaseTreeNode.NodeType.COLUMN_PK_FK;
                } else if (isPk) {
                    nodeType = DatabaseTreeNode.NodeType.COLUMN_PK;
                } else if (isFk) {
                    nodeType = DatabaseTreeNode.NodeType.COLUMN_FK;
                } else {
                    nodeType = DatabaseTreeNode.NodeType.COLUMN;
                }

                String baseSubtitle = col.typeName() + (col.size() > 0 ? "(" + col.size() + ")" : "")
                        + (col.nullable() ? " NULL" : " NOT NULL");
                String subtitle = isFk
                        ? baseSubtitle + " [FK -> " + fk.referencedTable() + "." + fk.referencedColumn() + "]"
                        : baseSubtitle;

                Object payload = isFk ? fk : col;
                columnsFolder.getChildren().add(new TreeItem<>(
                        DatabaseTreeNode.of(nodeType, col.name(), subtitle, payload)));
            }
            details.add(columnsFolder);
        } catch (Exception e) {
            SCHEMA.error("Could not load columns", e);
            details.add(
                    new TreeItem<>(DatabaseTreeNode.of(DatabaseTreeNode.NodeType.ERROR, "Columns: " + e.getMessage())));
        }

        try {
            TreeItem<DatabaseTreeNode> fksFolder = new TreeItem<>(
                    DatabaseTreeNode.of(DatabaseTreeNode.NodeType.FKS_FOLDER, "Foreign Keys (" + fks.size() + ")"));
            for (ForeignKey fk : fks) {
                String subtitle = fk.column() + " -> " + fk.referencedTable() + "(" + fk.referencedColumn() + ")";
                fksFolder.getChildren().add(new TreeItem<>(
                        DatabaseTreeNode.of(DatabaseTreeNode.NodeType.FOREIGN_KEY, fk.name(), subtitle, fk)));
            }
            details.add(fksFolder);
        } catch (Exception e) {
            SCHEMA.error("Could not load foreign keys", e);
            details.add(new TreeItem<>(
                    DatabaseTreeNode.of(DatabaseTreeNode.NodeType.ERROR, "Foreign Keys: " + e.getMessage())));
        }

        try {
            List<ForeignKey> exportedKeys = metadataRepository.listExportedKeys(resolveDatabaseName(), schema,
                    tableName);
            TreeItem<DatabaseTreeNode> refsFolder = new TreeItem<>(
                    DatabaseTreeNode.of(DatabaseTreeNode.NodeType.REFERENCES_FOLDER,
                            "References (" + exportedKeys.size() + ")"));
            for (ForeignKey ref : exportedKeys) {
                String subtitle = ref.referencedTable() + "(" + ref.column() + ") -> " + ref.referencedColumn();
                refsFolder.getChildren().add(new TreeItem<>(
                        DatabaseTreeNode.of(DatabaseTreeNode.NodeType.INBOUND_FOREIGN_KEY, ref.name(), subtitle, ref)));
            }
            details.add(refsFolder);
        } catch (Exception e) {
            SCHEMA.error("Could not load references", e);
            details.add(new TreeItem<>(
                    DatabaseTreeNode.of(DatabaseTreeNode.NodeType.ERROR, "References: " + e.getMessage())));
        }

        try {
            List<Index> indexes = metadataRepository.listIndexes(resolveDatabaseName(), schema, tableName);
            TreeItem<DatabaseTreeNode> indexesFolder = new TreeItem<>(
                    DatabaseTreeNode.of(DatabaseTreeNode.NodeType.INDEXES_FOLDER, "Indexes (" + indexes.size() + ")"));
            for (Index idx : indexes) {
                String subtitle = (idx.columnName() != null ? idx.columnName() : "")
                        + (idx.unique() ? " [UNIQUE]" : "");
                indexesFolder.getChildren().add(new TreeItem<>(
                        DatabaseTreeNode.of(DatabaseTreeNode.NodeType.INDEX, idx.name(), subtitle, idx)));
            }
            details.add(indexesFolder);
        } catch (Exception e) {
            SCHEMA.error("Could not load indexes", e);
            details.add(
                    new TreeItem<>(DatabaseTreeNode.of(DatabaseTreeNode.NodeType.ERROR, "Indexes: " + e.getMessage())));
        }

        try {
            List<Constraint> constraints = metadataRepository.listConstraints(resolveDatabaseName(), schema, tableName);
            TreeItem<DatabaseTreeNode> constraintsFolder = new TreeItem<>(
                    DatabaseTreeNode.of(DatabaseTreeNode.NodeType.CONSTRAINTS_FOLDER,
                            "Constraints (" + constraints.size() + ")"));
            for (Constraint c : constraints) {
                String subtitle = c.type() + (c.definition() != null ? ": " + c.definition() : "");
                constraintsFolder.getChildren().add(new TreeItem<>(
                        DatabaseTreeNode.of(DatabaseTreeNode.NodeType.CONSTRAINT, c.name(), subtitle, c)));
            }
            details.add(constraintsFolder);
        } catch (Exception e) {
            SCHEMA.error("Could not load constraints", e);
            details.add(new TreeItem<>(
                    DatabaseTreeNode.of(DatabaseTreeNode.NodeType.ERROR, "Constraints: " + e.getMessage())));
        }

        return details;
    }

    private List<TreeItem<DatabaseTreeNode>> loadViewDetails(String viewName) throws SQLException {
        return loadViewDetails(null, viewName);
    }

    private List<TreeItem<DatabaseTreeNode>> loadViewDetails(String schema, String viewName) throws SQLException {
        List<TreeItem<DatabaseTreeNode>> details = new ArrayList<>();
        try {
            List<Column> columns = metadataRepository.listColumns(resolveDatabaseName(), schema, viewName);
            TreeItem<DatabaseTreeNode> columnsFolder = new TreeItem<>(
                    DatabaseTreeNode.of(DatabaseTreeNode.NodeType.COLUMNS_FOLDER, "Columns (" + columns.size() + ")"));
            for (Column col : columns) {
                String subtitle = col.typeName() + (col.size() > 0 ? "(" + col.size() + ")" : "");
                columnsFolder.getChildren().add(new TreeItem<>(
                        DatabaseTreeNode.of(DatabaseTreeNode.NodeType.COLUMN, col.name(), subtitle, col)));
            }
            details.add(columnsFolder);
        } catch (Exception e) {
            SCHEMA.error("Could not load columns", e);
            details.add(
                    new TreeItem<>(DatabaseTreeNode.of(DatabaseTreeNode.NodeType.ERROR, "Columns: " + e.getMessage())));
        }
        return details;
    }

    public void shutdown() {
        backgroundExecutor.shutdownNow();
        connections.close();
    }

    public void copySelectedScripts() {
        TreeItem<File> selected = scriptTreeView != null ? scriptTreeView.getSelectionModel().getSelectedItem() : null;
        if (selected != null && selected.getValue() != null) {
            copyScriptFilesToClipboard(List.of(selected.getValue()), false);
        }
    }

    public void cutSelectedScripts() {
        TreeItem<File> selected = scriptTreeView != null ? scriptTreeView.getSelectionModel().getSelectedItem() : null;
        if (selected != null && selected.getValue() != null) {
            copyScriptFilesToClipboard(List.of(selected.getValue()), true);
        }
    }

    private void copyScriptFilesToClipboard(List<File> files, boolean isCut) {
        if (files == null || files.isEmpty()) {
            return;
        }
        clipboardFiles.clear();
        clipboardFiles.addAll(files);
        isCutOperation = isCut;

        ClipboardContent content = new ClipboardContent();
        content.putFiles(files);
        Clipboard.getSystemClipboard().setContent(content);
    }

    public void pasteScripts() {
        File targetDir = getTargetScriptDirectory();
        pasteScripts(targetDir);
    }

    public void pasteScripts(File targetDir) {
        if (targetDir == null || !targetDir.isDirectory()) {
            targetDir = getRootScriptsDir();
        }
        List<File> toPaste = null;
        if (Clipboard.getSystemClipboard().hasFiles()) {
            toPaste = Clipboard.getSystemClipboard().getFiles();
        } else if (!clipboardFiles.isEmpty()) {
            toPaste = new ArrayList<>(clipboardFiles);
        }

        if (toPaste == null || toPaste.isEmpty()) {
            return;
        }

        if (isCutOperation) {
            moveFiles(toPaste, targetDir);
            isCutOperation = false;
            clipboardFiles.clear();
        } else {
            copyScriptFiles(toPaste, targetDir);
        }
    }

    public boolean copyScriptFiles(List<File> files, File targetDir) {
        if (files == null || targetDir == null || !targetDir.isDirectory()) {
            return false;
        }
        ConflictResolutionContext context = new ConflictResolutionContext(files.size() > 1 || containsFolders(files));
        boolean copiedAny = false;

        for (File source : files) {
            if (context.isCancelled()) {
                break;
            }
            if (!source.exists() || isSameFile(source, targetDir) || isDescendant(targetDir, source)) {
                continue;
            }

            if (source.isDirectory()) {
                File targetSubDir = new File(targetDir, source.getName());
                boolean dirCopied = moveDirectoryContents(source, targetSubDir, false, context);
                if (dirCopied) {
                    copiedAny = true;
                }
            } else {
                boolean fileCopied = moveSingleFile(source, targetDir, false, context);
                if (fileCopied) {
                    copiedAny = true;
                }
            }
        }

        if (copiedAny) {
            refreshScripts(targetDir);
        }
        return copiedAny;
    }

    public File duplicateScriptFile(File source) {
        if (source == null || !source.exists()) {
            return null;
        }
        File parent = source.getParentFile();
        if (parent == null) {
            return null;
        }
        String name = source.getName();
        String baseName = name;
        String ext = "";
        if (!source.isDirectory()) {
            int dot = name.lastIndexOf('.');
            if (dot > 0) {
                baseName = name.substring(0, dot);
                ext = name.substring(dot);
            }
        }
        File dest = new File(parent, baseName + "_copy" + ext);
        int counter = 1;
        while (dest.exists()) {
            dest = new File(parent, baseName + "_copy_" + counter + ext);
            counter++;
        }
        try {
            if (source.isDirectory()) {
                copyDirectoryRecursively(source, dest);
            } else {
                Files.copy(source.toPath(), dest.toPath());
            }
            FILE.success("Created a copy", dest.getName());
            refreshScripts(parent);
            return dest;
        } catch (IOException e) {
            FILE.error("Could not duplicate " + source.getName(), e);
            return null;
        }
    }

    private void copyDirectoryRecursively(File src, File dest) throws IOException {
        if (src.isDirectory()) {
            if (!dest.exists()) {
                dest.mkdirs();
            }
            File[] files = src.listFiles();
            if (files != null) {
                for (File file : files) {
                    copyDirectoryRecursively(file, new File(dest, file.getName()));
                }
            }
        } else {
            Files.copy(src.toPath(), dest.toPath(), StandardCopyOption.REPLACE_EXISTING);
        }
    }

    public boolean hasClipboardContent() {
        return Clipboard.getSystemClipboard().hasFiles() || !clipboardFiles.isEmpty();
    }

    boolean isDescendant(File child, File parent) {
        if (child == null || parent == null) {
            return false;
        }
        try {
            Path childPath = child.toPath().toAbsolutePath().normalize();
            Path parentPath = parent.toPath().toAbsolutePath().normalize();
            return childPath.startsWith(parentPath);
        } catch (Exception e) {
            return false;
        }
    }

    boolean isSameFile(File f1, File f2) {
        if (f1 == null || f2 == null) {
            return false;
        }
        try {
            return f1.toPath().toAbsolutePath().normalize().equals(f2.toPath().toAbsolutePath().normalize());
        } catch (Exception e) {
            return f1.equals(f2);
        }
    }

    boolean isSameDirectory(File dir1, File dir2) {
        return isSameFile(dir1, dir2);
    }

    public boolean canDropFiles(List<File> files, File targetDir) {
        if (files == null || files.isEmpty() || targetDir == null || !targetDir.isDirectory()) {
            return false;
        }
        for (File dragged : files) {
            if (dragged == null || !dragged.exists()) {
                return false;
            }
            if (isSameFile(dragged, targetDir) || isDescendant(targetDir, dragged)) {
                return false;
            }
        }
        for (File dragged : files) {
            if (dragged.getParentFile() == null || !isSameDirectory(dragged.getParentFile(), targetDir)) {
                return true;
            }
        }
        return false;
    }

    private ConflictResolver conflictResolver = FileConflictDialog::show;

    public void setConflictResolver(ConflictResolver conflictResolver) {
        this.conflictResolver = conflictResolver != null ? conflictResolver : FileConflictDialog::show;
    }

    boolean moveFiles(List<File> files, File targetDir) {
        if (files == null || targetDir == null || !targetDir.isDirectory()) {
            return false;
        }
        boolean isInternalProjectMove = (scriptsPath != null);
        ConflictResolutionContext context = new ConflictResolutionContext(files.size() > 1 || containsFolders(files));
        boolean movedAny = false;

        for (File source : files) {
            if (context.isCancelled()) {
                break;
            }
            if (!source.exists() || isSameFile(source, targetDir) || isDescendant(targetDir, source)) {
                continue;
            }
            if (source.getParentFile() != null && isSameDirectory(source.getParentFile(), targetDir)) {
                continue;
            }

            boolean isInternal = isInternalProjectMove && isDescendant(source, scriptsPath.toFile());

            if (source.isDirectory()) {
                File targetSubDir = new File(targetDir, source.getName());
                if (!targetSubDir.exists()) {
                    try {
                        if (isInternal) {
                            Files.move(source.toPath(), targetSubDir.toPath());
                            movedAny = true;
                        } else {
                            boolean dirMoved = moveDirectoryContents(source, targetSubDir, isInternal, context);
                            if (dirMoved) {
                                movedAny = true;
                            }
                        }
                    } catch (IOException e) {
                        boolean dirMoved = moveDirectoryContents(source, targetSubDir, isInternal, context);
                        if (dirMoved) {
                            movedAny = true;
                        }
                    }
                } else {
                    boolean dirMoved = moveDirectoryContents(source, targetSubDir, isInternal, context);
                    if (dirMoved) {
                        movedAny = true;
                    }
                }
            } else {
                boolean fileMoved = moveSingleFile(source, targetDir, isInternal, context);
                if (fileMoved) {
                    movedAny = true;
                }
            }
        }

        if (movedAny) {
            FILE.info("Updated SQL Scripts", "Destination - " + targetDir.getName());
            refreshScripts(targetDir);
        }
        return movedAny;
    }

    private boolean moveDirectoryContents(File sourceDir, File targetDir, boolean isInternal,
            ConflictResolutionContext context) {
        if (!targetDir.exists()) {
            targetDir.mkdirs();
        }
        File[] children = sourceDir.listFiles();
        if (children == null) {
            return false;
        }
        boolean movedAny = false;
        for (File child : children) {
            if (context.isCancelled()) {
                break;
            }
            if (child.isDirectory()) {
                File subTarget = new File(targetDir, child.getName());
                boolean subMoved = moveDirectoryContents(child, subTarget, isInternal, context);
                if (subMoved) {
                    movedAny = true;
                }
                if (isInternal && child.isDirectory() && isEmptyDirectory(child)) {
                    child.delete();
                }
            } else {
                boolean fileMoved = moveSingleFile(child, targetDir, isInternal, context);
                if (fileMoved) {
                    movedAny = true;
                }
            }
        }
        if (isInternal && sourceDir.isDirectory() && isEmptyDirectory(sourceDir)) {
            sourceDir.delete();
        }
        return movedAny;
    }

    private boolean moveSingleFile(File sourceFile, File targetDir, boolean isInternal,
            ConflictResolutionContext context) {
        if (sourceFile == null || !sourceFile.exists() || targetDir == null) {
            return false;
        }
        if (!targetDir.exists()) {
            targetDir.mkdirs();
        }
        File targetFile = new File(targetDir, sourceFile.getName());
        if (!targetFile.exists()) {
            try {
                if (isInternal) {
                    Files.move(sourceFile.toPath(), targetFile.toPath());
                } else {
                    Files.copy(sourceFile.toPath(), targetFile.toPath());
                }
                return true;
            } catch (IOException e) {
                FILE.error("Could not transfer " + sourceFile.getName(), e);
                return false;
            }
        }

        ConflictResolution resolution = context.getAppliedToAll();
        if (resolution == null) {
            ConflictChoice choice = conflictResolver.resolve(sourceFile, targetFile, context.hasMultipleConflicts());
            if (choice == null || choice.resolution() == ConflictResolution.CANCEL) {
                context.setCancelled(true);
                return false;
            }
            resolution = choice.resolution();
            if (choice.applyToAll()) {
                context.setAppliedToAll(resolution);
            }
        }

        try {
            switch (resolution) {
                case REPLACE -> {
                    if (isInternal) {
                        Files.move(sourceFile.toPath(), targetFile.toPath(), StandardCopyOption.REPLACE_EXISTING);
                    } else {
                        Files.copy(sourceFile.toPath(), targetFile.toPath(), StandardCopyOption.REPLACE_EXISTING);
                    }
                    return true;
                }
                case KEEP_BOTH -> {
                    File uniqueTarget = getUniqueDestinationFile(targetDir, sourceFile.getName());
                    if (isInternal) {
                        Files.move(sourceFile.toPath(), uniqueTarget.toPath());
                    } else {
                        Files.copy(sourceFile.toPath(), uniqueTarget.toPath());
                    }
                    return true;
                }
                case SKIP -> {
                    return false;
                }
                case CANCEL -> {
                    context.setCancelled(true);
                    return false;
                }
            }
        } catch (IOException e) {
            FILE.error("Could not transfer " + sourceFile.getName(), e);
            return false;
        }
        return false;
    }

    public static File getUniqueDestinationFile(File targetDir, String originalName) {
        File file = new File(targetDir, originalName);
        if (!file.exists()) {
            return file;
        }

        String baseName = originalName;
        String extension = "";
        int dotIndex = originalName.lastIndexOf('.');
        if (dotIndex > 0) {
            baseName = originalName.substring(0, dotIndex);
            extension = originalName.substring(dotIndex);
        }

        int counter = 1;
        while (file.exists()) {
            file = new File(targetDir, baseName + " (" + counter + ")" + extension);
            counter++;
        }
        return file;
    }

    private boolean isEmptyDirectory(File dir) {
        if (dir == null || !dir.isDirectory()) {
            return false;
        }
        String[] files = dir.list();
        return files == null || files.length == 0;
    }

    private boolean containsFolders(List<File> files) {
        if (files == null)
            return false;
        for (File f : files) {
            if (f != null && f.isDirectory())
                return true;
        }
        return false;
    }

    private class ScriptFileTreeCell extends TreeCell<File> {
        private final HBox container = new HBox(6);
        private final FontIcon icon = new FontIcon("fas-file");
        private final Label nameLabel = new Label();

        ScriptFileTreeCell() {
            container.setAlignment(Pos.CENTER_LEFT);
            icon.setIconSize(12);
            nameLabel.setStyle(
                    "-fx-font-size: 12px; -fx-text-fill: #27272a; -fx-font-family: 'Segoe UI', system-ui, sans-serif;");
            container.getChildren().addAll(icon, nameLabel);

            setOnDragDetected(event -> {
                if (getItem() == null) {
                    return;
                }
                Dragboard db = startDragAndDrop(TransferMode.MOVE, TransferMode.LINK);
                ClipboardContent content = new ClipboardContent();
                content.putFiles(List.of(getItem()));
                db.setContent(content);
                event.consume();
            });

            setOnDragOver(event -> {
                Dragboard db = event.getDragboard();
                if (db.hasFiles()) {
                    File target = resolveDropTarget(getItem());
                    if (canDropFiles(db.getFiles(), target)) {
                        event.acceptTransferModes(TransferMode.COPY_OR_MOVE);
                        if (getItem() != null && getItem().isDirectory()) {
                            setStyle("-fx-background-color: #dbeafe; -fx-background-radius: 3;");
                        }
                    }
                    event.consume();
                }
            });

            setOnDragExited(event -> {
                setStyle(null);
                event.consume();
            });

            setOnDragDropped(event -> {
                Dragboard db = event.getDragboard();
                boolean success = false;
                if (db.hasFiles()) {
                    File target = resolveDropTarget(getItem());
                    if (canDropFiles(db.getFiles(), target)) {
                        success = moveFiles(db.getFiles(), target);
                    }
                }
                setStyle(null);
                event.setDropCompleted(success);
                event.consume();
            });
        }

        @Override
        protected void updateItem(File file, boolean empty) {
            super.updateItem(file, empty);

            if (empty || file == null) {
                setText(null);
                setGraphic(null);
                setContextMenu(createEmptyAreaContextMenu());
                return;
            }

            nameLabel.setText(file.getName());

            if (file.isDirectory()) {
                icon.setIconLiteral(
                        getTreeItem() != null && getTreeItem().isExpanded() ? "fas-folder-open" : "fas-folder");
                icon.setIconColor(Paint.valueOf("#d97706"));
            } else if (file.getName().toLowerCase().endsWith(".sql")) {
                icon.setIconLiteral("fas-file-code");
                icon.setIconColor(Paint.valueOf("#0284c7"));
            } else {
                icon.setIconLiteral("fas-file-alt");
                icon.setIconColor(Paint.valueOf("#71717a"));
            }

            setText(null);
            setGraphic(container);

            ContextMenu menu = new ContextMenu();
            File targetDir = file.isDirectory() ? file : file.getParentFile();

            MenuItem newScriptItem = new MenuItem("New SQL Script");
            newScriptItem.setOnAction(e -> createNewScript(targetDir));

            MenuItem newFolderItem = new MenuItem("New Folder");
            newFolderItem.setOnAction(e -> createNewFolder(targetDir));

            MenuItem cutItem = new MenuItem("Cut");
            cutItem.setOnAction(e -> copyScriptFilesToClipboard(List.of(file), true));

            MenuItem copyItem = new MenuItem("Copy");
            copyItem.setOnAction(e -> copyScriptFilesToClipboard(List.of(file), false));

            MenuItem pasteItem = new MenuItem("Paste");
            pasteItem.setOnAction(e -> pasteScripts(targetDir));

            MenuItem duplicateItem = new MenuItem("Duplicate");
            duplicateItem.setOnAction(e -> duplicateScriptFile(file));

            MenuItem renameItem = new MenuItem("Rename");
            renameItem.setOnAction(e -> renameScriptFile(file));

            MenuItem deleteItem = new MenuItem("Delete");
            deleteItem.setOnAction(e -> deleteScriptFile(file));

            MenuItem revealItem = new MenuItem("Reveal in File Explorer");
            revealItem.setOnAction(e -> revealInExplorer(file));

            MenuItem refreshItem = new MenuItem("Refresh");
            refreshItem.setOnAction(e -> refreshScripts(targetDir));

            menu.setOnShowing(e -> pasteItem.setDisable(!hasClipboardContent()));

            menu.getItems().addAll(
                    newScriptItem,
                    newFolderItem,
                    new SeparatorMenuItem(),
                    cutItem,
                    copyItem,
                    pasteItem,
                    duplicateItem,
                    new SeparatorMenuItem(),
                    renameItem,
                    deleteItem,
                    new SeparatorMenuItem(),
                    revealItem,
                    new SeparatorMenuItem(),
                    refreshItem);
            setContextMenu(menu);
        }
    }
}
