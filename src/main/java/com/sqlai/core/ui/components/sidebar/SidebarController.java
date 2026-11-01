package com.sqlai.core.ui.components.sidebar;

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
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

import com.sqlai.core.db.DatabaseProvider;
import com.sqlai.core.db.DatabaseRegistry;
import com.sqlai.core.db.MetadataRepository;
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
import javafx.scene.control.Button;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.control.TextInputDialog;
import javafx.scene.control.TreeCell;
import javafx.scene.control.TreeItem;
import javafx.scene.control.TreeView;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.Dragboard;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.TransferMode;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Paint;
import org.kordamp.ikonli.javafx.FontIcon;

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

    private boolean dbExpanded = true;
    private boolean scriptsExpanded = true;

    private final ExecutorService backgroundExecutor = Executors.newFixedThreadPool(2, r -> {
        Thread t = new Thread(r, "sidebar-metadata-worker");
        t.setDaemon(true);
        return t;
    });

    private MetadataRepository metadataRepository;
    private String databaseName = "Database";
    private Path scriptsPath;
    private Consumer<Table> tableSelectHandler;
    private Consumer<File> fileOpenHandler;

    @FXML
    public void initialize() {
        if (dbTreeView != null) {
            dbTreeView.setShowRoot(false);
            dbTreeView.setCellFactory(tv -> new DatabaseTreeCell());
            dbTreeView.setOnMouseClicked(event -> {
                if (event.getButton() == MouseButton.PRIMARY && event.getClickCount() == 2) {
                    TreeItem<DatabaseTreeNode> selected = dbTreeView.getSelectionModel().getSelectedItem();
                    if (selected != null && selected.getValue() != null) {
                        DatabaseTreeNode node = selected.getValue();
                        if ((node.type() == DatabaseTreeNode.NodeType.TABLE || node.type() == DatabaseTreeNode.NodeType.VIEW)
                                && node.payload() instanceof Table table) {
                            if (tableSelectHandler != null) {
                                tableSelectHandler.accept(table);
                            }
                        }
                    }
                }
            });
        }

        if (scriptTreeView != null) {
            scriptTreeView.setShowRoot(false);
            scriptTreeView.setCellFactory(tv -> new ScriptFileTreeCell());
            scriptTreeView.setOnMouseClicked(event -> {
                if (event.getButton() == MouseButton.PRIMARY && event.getClickCount() == 2) {
                    TreeItem<File> selected = scriptTreeView.getSelectionModel().getSelectedItem();
                    if (selected != null && selected.getValue() != null && selected.getValue().isFile()) {
                        if (fileOpenHandler != null) {
                            fileOpenHandler.accept(selected.getValue());
                        }
                    }
                }
            });
            scriptTreeView.setOnDragOver(event -> {
                Dragboard db = event.getDragboard();
                if (db.hasFiles() && scriptsPath != null) {
                    event.acceptTransferModes(TransferMode.MOVE);
                }
                event.consume();
            });
            scriptTreeView.setOnDragDropped(event -> {
                Dragboard db = event.getDragboard();
                boolean success = false;
                if (db.hasFiles() && scriptsPath != null) {
                    success = moveFiles(db.getFiles(), scriptsPath.toFile());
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
    }

    private void setupHeaderHover(HBox header) {
        if (header == null) return;
        header.setOnMouseEntered(e -> header.setStyle("-fx-background-color: #e4e4e7; -fx-cursor: hand; -fx-border-color: #d4d4d8; -fx-border-width: 0 0 1 0; -fx-padding: 6 8 6 8;"));
        header.setOnMouseExited(e -> header.setStyle("-fx-background-color: #f4f4f5; -fx-cursor: hand; -fx-border-color: #e4e4e7; -fx-border-width: 0 0 1 0; -fx-padding: 6 8 6 8;"));
    }

    private void setupButtonHover(Button btn) {
        if (btn == null) return;
        btn.setOnMouseEntered(e -> btn.setStyle("-fx-background-color: #d4d4d8; -fx-padding: 2 4 2 4; -fx-cursor: hand; -fx-background-radius: 3;"));
        btn.setOnMouseExited(e -> btn.setStyle("-fx-background-color: transparent; -fx-padding: 2 4 2 4; -fx-cursor: hand; -fx-background-radius: 3;"));
    }

    @FXML
    private void handleToggleDatabaseSection(MouseEvent event) {
        if (isActionBtn(event.getTarget())) return;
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
    private void handleRefreshDatabase(ActionEvent event) {
        refreshDatabase();
    }

    @FXML
    private void handleToggleScriptsSection(MouseEvent event) {
        if (isActionBtn(event.getTarget())) return;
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
    private void handleRefreshScripts(ActionEvent event) {
        refreshScripts();
    }

    private boolean isActionBtn(Object target) {
        if (target instanceof Node node) {
            Node current = node;
            while (current != null && current != dbHeader && current != scriptsHeader) {
                if (current instanceof Button) return true;
                current = current.getParent();
            }
        }
        return false;
    }

    public void initProject(Project project) {
        if (project == null) return;

        Path projectDir = project.getDirectoryPath();
        if (projectDir != null) {
            setProjectScriptsPath(projectDir.resolve("scripts"));
        }

        String dbType = project.getDbType();
        Optional<DatabaseProvider> providerOpt = DatabaseRegistry.getById(dbType)
                .or(() -> DatabaseRegistry.getByDisplayName(dbType));

        if (providerOpt.isPresent()) {
            DatabaseProvider provider = providerOpt.get();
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
                        project.getPassword()
                );
            }

            CompletableFuture.supplyAsync(() -> {
                try {
                    Connection conn = provider.createConnection(config);
                    return MetadataRepository.forProvider(provider, conn);
                } catch (Exception e) {
                    return null;
                }
            }).thenAcceptAsync(repo -> {
                if (repo != null) {
                    setMetadataRepository(repo, project.getDatabaseName());
                }
            }, Platform::runLater);
        }
    }

    public void setProjectScriptsPath(Path scriptsPath) {
        this.scriptsPath = scriptsPath;
        refreshScripts();
    }

    public void setMetadataRepository(MetadataRepository repo, String dbName) {
        this.metadataRepository = repo;
        this.databaseName = (dbName != null && !dbName.isBlank()) ? dbName : "Database";
        refreshDatabase();
    }

    public void setOnTableSelected(Consumer<Table> handler) {
        this.tableSelectHandler = handler;
    }

    public void setOnFileOpen(Consumer<File> handler) {
        this.fileOpenHandler = handler;
    }

    public void refreshDatabase() {
        if (dbTreeView == null) return;

        if (metadataRepository == null) {
            TreeItem<DatabaseTreeNode> notConnected = new TreeItem<>(
                    DatabaseTreeNode.of(DatabaseTreeNode.NodeType.EMPTY, "Not connected to database")
            );
            dbTreeView.setRoot(notConnected);
            return;
        }

        LazyDatabaseTreeItem rootItem = new LazyDatabaseTreeItem(
                DatabaseTreeNode.of(DatabaseTreeNode.NodeType.DATABASE, databaseName),
                backgroundExecutor,
                this::loadDatabaseChildren
        );
        dbTreeView.setRoot(rootItem);
        rootItem.setExpanded(true);
    }

    public void refreshScripts() {
        refreshScripts(null);
    }

    public void refreshScripts(File targetToExpand) {
        if (scriptTreeView == null || scriptsPath == null) {
            if (scriptTreeView != null) scriptTreeView.setRoot(null);
            return;
        }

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
            TreeItem<File> rootItem = createScriptNode(scriptsPath.toFile());
            rootItem.setExpanded(true);
            restoreExpandedPaths(rootItem, expandedPaths);
            scriptTreeView.setRoot(rootItem);
        } catch (IOException e) {
            scriptTreeView.setRoot(null);
        }
    }

    private void collectExpandedPaths(TreeItem<File> item, java.util.Set<String> expanded) {
        if (item == null) return;
        if (item.isExpanded() && item.getValue() != null) {
            expanded.add(item.getValue().getAbsolutePath());
        }
        for (TreeItem<File> child : item.getChildren()) {
            collectExpandedPaths(child, expanded);
        }
    }

    private void restoreExpandedPaths(TreeItem<File> item, java.util.Set<String> expanded) {
        if (item == null) return;
        if (item.getValue() != null && expanded.contains(item.getValue().getAbsolutePath())) {
            item.setExpanded(true);
            for (TreeItem<File> child : item.getChildren()) {
                restoreExpandedPaths(child, expanded);
            }
        }
    }

    public void createNewScript() {
        TextInputDialog dialog = new TextInputDialog("script.sql");
        dialog.setTitle("New SQL Script");
        dialog.setHeaderText("Create a new SQL script file");
        dialog.setContentText("File name:");

        Optional<String> result = dialog.showAndWait();
        result.ifPresent(name -> {
            String trimmed = name.trim();
            if (!trimmed.isEmpty()) {
                if (!trimmed.endsWith(".sql")) {
                    trimmed += ".sql";
                }
                File targetDir = getTargetScriptDirectory();
                File newFile = new File(targetDir, trimmed);
                try {
                    if (!newFile.exists()) {
                        newFile.createNewFile();
                    }
                    refreshScripts();
                    if (fileOpenHandler != null) {
                        fileOpenHandler.accept(newFile);
                    }
                } catch (IOException ignored) {
                }
            }
        });
    }

    public void createNewFolder() {
        TextInputDialog dialog = new TextInputDialog("new_folder");
        dialog.setTitle("New Folder");
        dialog.setHeaderText("Create a new folder");
        dialog.setContentText("Folder name:");

        Optional<String> result = dialog.showAndWait();
        result.ifPresent(name -> {
            String trimmed = name.trim();
            if (!trimmed.isEmpty()) {
                File targetDir = getTargetScriptDirectory();
                File newFolder = new File(targetDir, trimmed);
                if (!newFolder.exists()) {
                    newFolder.mkdirs();
                }
                refreshScripts();
            }
        });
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
        return scriptsPath != null ? scriptsPath.toFile() : new File(".");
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
                        Arrays.sort(files, Comparator.comparing(File::isFile).thenComparing(File::getName, String.CASE_INSENSITIVE_ORDER));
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

    private List<TreeItem<DatabaseTreeNode>> loadDatabaseChildren() throws SQLException {
        if (metadataRepository == null) {
            return List.of();
        }

        List<TreeItem<DatabaseTreeNode>> children = new ArrayList<>();

        List<Table> tables;
        try {
            tables = metadataRepository.listTables();
        } catch (SQLException e) {
            tables = List.of();
        }

        final List<Table> finalTables = tables.stream()
                .filter(t -> !t.isView())
                .toList();

        LazyDatabaseTreeItem tablesFolder = new LazyDatabaseTreeItem(
                DatabaseTreeNode.of(DatabaseTreeNode.NodeType.TABLES_FOLDER, "Tables (" + finalTables.size() + ")"),
                backgroundExecutor,
                () -> finalTables.stream().map(this::buildTableNode).toList()
        );
        children.add(tablesFolder);
        Platform.runLater(() -> tablesFolder.setExpanded(true));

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
        LazyDatabaseTreeItem viewsFolder = new LazyDatabaseTreeItem(
                DatabaseTreeNode.of(DatabaseTreeNode.NodeType.VIEWS_FOLDER, "Views (" + finalViews.size() + ")"),
                backgroundExecutor,
                () -> finalViews.stream().map(this::buildViewNode).toList()
        );
        children.add(viewsFolder);

        return children;
    }

    private TreeItem<DatabaseTreeNode> buildTableNode(Table table) {
        return new LazyDatabaseTreeItem(
                DatabaseTreeNode.of(DatabaseTreeNode.NodeType.TABLE, table.name(), null, table),
                backgroundExecutor,
                () -> loadTableDetails(table.name())
        );
    }

    private TreeItem<DatabaseTreeNode> buildViewNode(Table view) {
        return new LazyDatabaseTreeItem(
                DatabaseTreeNode.of(DatabaseTreeNode.NodeType.VIEW, view.name(), null, view),
                backgroundExecutor,
                () -> loadViewDetails(view.name())
        );
    }

    private List<TreeItem<DatabaseTreeNode>> loadTableDetails(String tableName) throws SQLException {
        List<TreeItem<DatabaseTreeNode>> details = new ArrayList<>();

        try {
            List<Column> columns = metadataRepository.listColumns(null, tableName);
            TreeItem<DatabaseTreeNode> columnsFolder = new TreeItem<>(
                    DatabaseTreeNode.of(DatabaseTreeNode.NodeType.COLUMNS_FOLDER, "Columns (" + columns.size() + ")")
            );
            for (Column col : columns) {
                DatabaseTreeNode.NodeType nodeType = col.primaryKey()
                        ? DatabaseTreeNode.NodeType.COLUMN_PK
                        : DatabaseTreeNode.NodeType.COLUMN;
                String subtitle = col.typeName() + (col.size() > 0 ? "(" + col.size() + ")" : "") + (col.nullable() ? " NULL" : " NOT NULL");
                columnsFolder.getChildren().add(new TreeItem<>(
                        DatabaseTreeNode.of(nodeType, col.name(), subtitle, col)
                ));
            }
            details.add(columnsFolder);
        } catch (Exception e) {
            details.add(new TreeItem<>(DatabaseTreeNode.of(DatabaseTreeNode.NodeType.ERROR, "Columns: " + e.getMessage())));
        }

        try {
            List<ForeignKey> fks = metadataRepository.listForeignKeys(null, tableName);
            TreeItem<DatabaseTreeNode> fksFolder = new TreeItem<>(
                    DatabaseTreeNode.of(DatabaseTreeNode.NodeType.FKS_FOLDER, "Foreign Keys (" + fks.size() + ")")
            );
            for (ForeignKey fk : fks) {
                String subtitle = fk.column() + " -> " + fk.referencedTable() + "(" + fk.referencedColumn() + ")";
                fksFolder.getChildren().add(new TreeItem<>(
                        DatabaseTreeNode.of(DatabaseTreeNode.NodeType.FOREIGN_KEY, fk.name(), subtitle, fk)
                ));
            }
            details.add(fksFolder);
        } catch (Exception e) {
            details.add(new TreeItem<>(DatabaseTreeNode.of(DatabaseTreeNode.NodeType.ERROR, "Foreign Keys: " + e.getMessage())));
        }

        try {
            List<Index> indexes = metadataRepository.listIndexes(null, tableName);
            TreeItem<DatabaseTreeNode> indexesFolder = new TreeItem<>(
                    DatabaseTreeNode.of(DatabaseTreeNode.NodeType.INDEXES_FOLDER, "Indexes (" + indexes.size() + ")")
            );
            for (Index idx : indexes) {
                String subtitle = (idx.columnName() != null ? idx.columnName() : "") + (idx.unique() ? " [UNIQUE]" : "");
                indexesFolder.getChildren().add(new TreeItem<>(
                        DatabaseTreeNode.of(DatabaseTreeNode.NodeType.INDEX, idx.name(), subtitle, idx)
                ));
            }
            details.add(indexesFolder);
        } catch (Exception e) {
            details.add(new TreeItem<>(DatabaseTreeNode.of(DatabaseTreeNode.NodeType.ERROR, "Indexes: " + e.getMessage())));
        }

        try {
            List<Constraint> constraints = metadataRepository.listConstraints(null, tableName);
            TreeItem<DatabaseTreeNode> constraintsFolder = new TreeItem<>(
                    DatabaseTreeNode.of(DatabaseTreeNode.NodeType.CONSTRAINTS_FOLDER, "Constraints (" + constraints.size() + ")")
            );
            for (Constraint c : constraints) {
                String subtitle = c.type() + (c.definition() != null ? ": " + c.definition() : "");
                constraintsFolder.getChildren().add(new TreeItem<>(
                        DatabaseTreeNode.of(DatabaseTreeNode.NodeType.CONSTRAINT, c.name(), subtitle, c)
                ));
            }
            details.add(constraintsFolder);
        } catch (Exception e) {
            details.add(new TreeItem<>(DatabaseTreeNode.of(DatabaseTreeNode.NodeType.ERROR, "Constraints: " + e.getMessage())));
        }

        return details;
    }

    private List<TreeItem<DatabaseTreeNode>> loadViewDetails(String viewName) throws SQLException {
        List<TreeItem<DatabaseTreeNode>> details = new ArrayList<>();
        try {
            List<Column> columns = metadataRepository.listColumns(null, viewName);
            TreeItem<DatabaseTreeNode> columnsFolder = new TreeItem<>(
                    DatabaseTreeNode.of(DatabaseTreeNode.NodeType.COLUMNS_FOLDER, "Columns (" + columns.size() + ")")
            );
            for (Column col : columns) {
                String subtitle = col.typeName() + (col.size() > 0 ? "(" + col.size() + ")" : "");
                columnsFolder.getChildren().add(new TreeItem<>(
                        DatabaseTreeNode.of(DatabaseTreeNode.NodeType.COLUMN, col.name(), subtitle, col)
                ));
            }
            details.add(columnsFolder);
        } catch (Exception e) {
            details.add(new TreeItem<>(DatabaseTreeNode.of(DatabaseTreeNode.NodeType.ERROR, "Columns: " + e.getMessage())));
        }
        return details;
    }

    public void shutdown() {
        backgroundExecutor.shutdownNow();
    }

    private boolean isDescendant(File child, File parent) {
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

    private boolean moveFiles(List<File> files, File targetDir) {
        if (files == null || targetDir == null || !targetDir.isDirectory()) {
            return false;
        }
        boolean movedAny = false;
        for (File source : files) {
            if (!source.exists() || source.equals(targetDir) || isDescendant(targetDir, source)) {
                continue;
            }
            if (source.getParentFile() != null && source.getParentFile().equals(targetDir)) {
                continue;
            }
            Path targetPath = targetDir.toPath().resolve(source.getName());
            try {
                if (scriptsPath != null && !isDescendant(source, scriptsPath.toFile())) {
                    if (source.isDirectory()) {
                        copyDirectory(source.toPath(), targetPath);
                    } else {
                        Files.copy(source.toPath(), targetPath, StandardCopyOption.REPLACE_EXISTING);
                    }
                    movedAny = true;
                } else {
                    if (!Files.exists(targetPath)) {
                        Files.move(source.toPath(), targetPath);
                        movedAny = true;
                    } else if (Files.isRegularFile(source.toPath()) && Files.isRegularFile(targetPath)) {
                        Files.move(source.toPath(), targetPath, StandardCopyOption.REPLACE_EXISTING);
                        movedAny = true;
                    }
                }
            } catch (IOException ignored) {
            }
        }
        if (movedAny) {
            refreshScripts(targetDir);
        }
        return movedAny;
    }

    private void copyDirectory(Path source, Path target) throws IOException {
        try (var stream = Files.walk(source)) {
            stream.forEach(src -> {
                try {
                    Path dest = target.resolve(source.relativize(src));
                    if (Files.isDirectory(src)) {
                        if (!Files.exists(dest)) {
                            Files.createDirectories(dest);
                        }
                    } else {
                        Files.copy(src, dest, StandardCopyOption.REPLACE_EXISTING);
                    }
                } catch (IOException ignored) {
                }
            });
        }
    }

    private class ScriptFileTreeCell extends TreeCell<File> {
        private final HBox container = new HBox(6);
        private final FontIcon icon = new FontIcon("fas-file");
        private final Label nameLabel = new Label();

        ScriptFileTreeCell() {
            container.setAlignment(Pos.CENTER_LEFT);
            icon.setIconSize(12);
            nameLabel.setStyle("-fx-font-size: 12px; -fx-text-fill: #27272a; -fx-font-family: 'Segoe UI', system-ui, sans-serif;");
            container.getChildren().addAll(icon, nameLabel);

            setOnDragDetected(event -> {
                if (getItem() == null) {
                    return;
                }
                Dragboard db = startDragAndDrop(TransferMode.MOVE);
                ClipboardContent content = new ClipboardContent();
                content.putFiles(List.of(getItem()));
                db.setContent(content);
                event.consume();
            });

            setOnDragOver(event -> {
                Dragboard db = event.getDragboard();
                if (db.hasFiles() && getItem() != null && getItem().isDirectory()) {
                    File targetDir = getItem();
                    boolean canDrop = true;
                    for (File dragged : db.getFiles()) {
                        if (dragged.equals(targetDir) || isDescendant(targetDir, dragged)) {
                            canDrop = false;
                            break;
                        }
                        if (dragged.getParentFile() != null && dragged.getParentFile().equals(targetDir)) {
                            canDrop = false;
                            break;
                        }
                    }
                    if (canDrop) {
                        event.acceptTransferModes(TransferMode.MOVE);
                        setStyle("-fx-background-color: #dbeafe; -fx-background-radius: 3;");
                    }
                }
                event.consume();
            });

            setOnDragExited(event -> {
                setStyle(null);
                event.consume();
            });

            setOnDragDropped(event -> {
                Dragboard db = event.getDragboard();
                boolean success = false;
                if (db.hasFiles() && getItem() != null && getItem().isDirectory()) {
                    success = moveFiles(db.getFiles(), getItem());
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
                setContextMenu(null);
                return;
            }

            nameLabel.setText(file.getName());

            if (file.isDirectory()) {
                icon.setIconLiteral(getTreeItem() != null && getTreeItem().isExpanded() ? "fas-folder-open" : "fas-folder");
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
            MenuItem newScriptItem = new MenuItem("New SQL Script");
            newScriptItem.setOnAction(e -> createNewScript());
            MenuItem newFolderItem = new MenuItem("New Folder");
            newFolderItem.setOnAction(e -> createNewFolder());
            MenuItem refreshItem = new MenuItem("Refresh");
            refreshItem.setOnAction(e -> refreshScripts());

            menu.getItems().addAll(newScriptItem, newFolderItem, refreshItem);
            setContextMenu(menu);
        }
    }
}
