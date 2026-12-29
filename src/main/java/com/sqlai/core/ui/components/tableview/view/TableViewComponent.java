package com.sqlai.core.ui.components.tableview.view;

import static com.sqlai.core.logging.LogCategory.TABLE;

import com.sqlai.core.ui.components.tableview.command.*;
import com.sqlai.core.ui.components.tableview.dialect.DatabaseDialectStrategy;
import com.sqlai.core.ui.components.tableview.dialect.DialectStrategyFactory;
import com.sqlai.core.ui.components.tableview.export.DataExportStrategy;
import com.sqlai.core.ui.components.tableview.export.ExportFormat;
import com.sqlai.core.ui.components.tableview.export.ExportStrategyFactory;
import com.sqlai.core.ui.components.tableview.model.*;
import com.sqlai.core.ui.components.tableview.presentation.*;
import com.sqlai.core.ui.components.tableview.service.ConnectionSupplier;
import com.sqlai.core.ui.components.tableview.service.TableDataService;
import com.sqlai.core.ui.services.AlertNotificationService;
import com.sqlai.core.ui.services.NotificationType;
import javafx.application.Platform;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.FileChooser;
import javafx.stage.Popup;
import org.kordamp.ikonli.javafx.FontIcon;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

public class TableViewComponent extends BorderPane implements AutoCloseable {
    private boolean closed;

    private static final DateTimeFormatter TIME_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final String tableName;
    private final String schemaName;
    private final String dbType;
    private final ConnectionSupplier connectionSupplier;
    private final DatabaseDialectStrategy dialect;
    private final TableDataService service;
    private final boolean readOnlyResult;
    private final TableCommandManager commandManager = new TableCommandManager();

    private final List<DataColumn> columns = new ArrayList<>();
    private final List<DataRow> rows = new ArrayList<>();
    private QueryResult currentResult;

    private int currentPage = 0;
    private int pageSize = 200;
    private final StringProperty currentFilter = new SimpleStringProperty("");
    private String currentSortColumn = null;
    private boolean sortAscending = true;

    private final GridPresentationStrategy gridStrategy = new GridPresentationStrategy();
    private final ChartPresentationStrategy chartStrategy = new ChartPresentationStrategy();
    private final RecordPresentationStrategy recordStrategy = new RecordPresentationStrategy();
    private final List<ViewPresentationStrategy> strategies = List.of(gridStrategy, chartStrategy, recordStrategy);
    private ViewPresentationStrategy activeStrategy = gridStrategy;

    @FXML private StackPane centerContainer;
    @FXML private ProgressIndicator loadingIndicator;
    @FXML private HBox topBar;
    @FXML private FlowPane actionsBar;
    @FXML private VBox modeSidebar;
    @FXML private TextField filterField;
    @FXML private Button filterHelpBtn;
    @FXML private Button clearFilterBtn;
    @FXML private TextField limitField;
    @FXML private Label countLabel;
    @FXML private Label statusLabel;
    @FXML private Button saveBtn;
    @FXML private Button cancelBtn;
    @FXML private Button applyFilterBtn;
    @FXML private Button filterSettingsBtn;
    @FXML private Button refreshBtn;
    @FXML private Button columnsBtn;
    @FXML private Button addRowBtn;
    @FXML private Button duplicateRowBtn;
    @FXML private Button deleteRowBtn;
    @FXML private Button firstPageBtn;
    @FXML private Button prevPageBtn;
    @FXML private Button nextPageBtn;
    @FXML private Button lastPageBtn;
    @FXML private MenuButton exportBtn;

    public TableViewComponent(String tableName, String schemaName, String dbType, ConnectionSupplier connectionSupplier) {
        this.tableName = tableName;
        this.schemaName = schemaName;
        this.dbType = dbType;
        this.connectionSupplier = connectionSupplier;
        this.dialect = DialectStrategyFactory.getStrategy(dbType);
        this.service = new TableDataService(connectionSupplier);
        this.readOnlyResult = false;

        loadFxml();
        initializeControls();
        wireCallbacks();
        loadData();
    }

    public void exportAsCsv() {
        handleExport(ExportFormat.CSV);
    }

    public void setRowLimit(int limit) {

        if (limit <= 0) {
            return;
        }

        if (readOnlyResult) {
            return;
        }

        pageSize = limit;
        currentPage = 0;

        if (limitField != null) {
            limitField.setText(String.valueOf(limit));
        }

        loadData();
    }

    public TableViewComponent(String title, QueryResult result) {
        this.tableName = title != null && !title.isBlank() ? title : "Result";
        this.schemaName = null;
        this.dbType = "generic";
        this.connectionSupplier = null;
        this.dialect = DialectStrategyFactory.getStrategy("generic");
        this.service = null;
        this.readOnlyResult = true;

        loadFxml();
        initializeControls();
        configureReadOnlyMode();
        wireCallbacks();
        displayQueryResult(result);
    }

    private void configureReadOnlyMode() {
        setLeft(null);
        gridStrategy.setReadOnly(true);
        recordStrategy.setEditable(false);

        Node countBox = countLabel.getParent();
        actionsBar.getChildren().removeAll(countBox, exportBtn);
        hideNode(actionsBar);

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        topBar.getChildren().setAll(spacer, countBox, exportBtn, columnsBtn);
    }

    private static void hideNode(Node node) {
        if (node != null) {
            node.setVisible(false);
            node.setManaged(false);
        }
    }

    private void loadFxml() {
        FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/tableview/table-view.fxml"));
        loader.setRoot(this);
        loader.setController(this);
        try {
            loader.load();
        } catch (IOException e) {
            throw new IllegalStateException("Failed to load table-view.fxml", e);
        }
    }

    private void initializeControls() {
        clearFilterBtn.visibleProperty().bind(currentFilter.isNotEmpty());
        clearFilterBtn.managedProperty().bind(clearFilterBtn.visibleProperty());

        saveBtn.visibleProperty().bind(commandManager.dirtyProperty());
        saveBtn.managedProperty().bind(saveBtn.visibleProperty());

        cancelBtn.visibleProperty().bind(commandManager.dirtyProperty());
        cancelBtn.managedProperty().bind(cancelBtn.visibleProperty());

        if (!readOnlyResult) {
            populateModeSidebar();
        }
        compactWhenNarrow(exportBtn, 37);
        compactWhenNarrow(saveBtn, 26);
        compactWhenNarrow(cancelBtn, 26);
        populateExportMenu();
        updatePaginationButtons();
    }

    private void compactWhenNarrow(Labeled control, int widthInEm) {
        control.setTooltip(new Tooltip(control.getText()));
        control.contentDisplayProperty().bind(javafx.beans.binding.Bindings.createObjectBinding(
                () -> getWidth() < control.getFont().getSize() * widthInEm
                        ? ContentDisplay.GRAPHIC_ONLY : ContentDisplay.LEFT,
                widthProperty(), control.fontProperty()));
    }

    private void populateModeSidebar() {
        ToggleGroup modeGroup = new ToggleGroup();

        for (ViewPresentationStrategy strategy : strategies) {
            ToggleButton btn = new ToggleButton();
            btn.setToggleGroup(modeGroup);
            btn.setTooltip(new Tooltip(strategy.getName()));
            btn.setMaxWidth(Double.MAX_VALUE);

            VBox btnContent = new VBox(2);
            btnContent.setAlignment(Pos.CENTER);

            FontIcon icon = new FontIcon(strategy.getIconLiteral());

            Label label = new Label(strategy.getName());
            label.setStyle("-fx-font-size: 0.8em;");

            btnContent.getChildren().addAll(icon, label);
            btn.setGraphic(btnContent);
            btn.setMinWidth(Region.USE_PREF_SIZE);
            btn.setStyle("-fx-background-color: transparent; -fx-padding: 6 2 6 2; -fx-cursor: hand;");

            btn.selectedProperty().addListener((obs, wasSelected, isSelected) -> {
                if (isSelected) {
                    btn.setStyle("-fx-background-color: #e2e8f0; -fx-padding: 6 2 6 2; -fx-background-radius: 4;");
                    switchPresentationStrategy(strategy);
                } else {
                    btn.setStyle("-fx-background-color: transparent; -fx-padding: 6 2 6 2; -fx-cursor: hand;");
                }
            });

            if (strategy == gridStrategy) {
                btn.setSelected(true);
            }

            modeSidebar.getChildren().add(btn);
        }
    }

    private void populateExportMenu() {
        for (ExportFormat fmt : ExportFormat.values()) {
            MenuItem item = new MenuItem(fmt.getDescription());
            item.setOnAction(e -> handleExport(fmt));
            exportBtn.getItems().add(item);
        }
    }

    @FXML
    private void handleApplyFilter() {
        applyFilter(filterField.getText());
    }

    @FXML
    private void handleClearFilter() {
        filterField.clear();
        applyFilter("");
    }

    @FXML
    private void handleShowFilterDialog() {
        showFilterDialog();
    }

    @FXML
    private void handleShowFilterHelp() {
        showFilterHelpPopup();
    }

    @FXML
    private void handleSaveChanges() {
        commitChanges();
    }

    @FXML
    private void handleRevertChanges() {
        revertChanges();
    }

    @FXML
    private void handleRefresh() {
        loadData();
    }

    @FXML
    private void handleShowColumnsMenu() {
        showColumnsMenu(columnsBtn);
    }

    @FXML
    private void handleAddRow() {
        addNewRow();
    }

    @FXML
    private void handleDuplicateRow() {
        duplicateSelectedRow();
    }

    @FXML
    private void handleDeleteRow() {
        deleteSelectedRows();
    }

    @FXML
    private void handleFirstPage() {
        if (currentPage > 0) {
            currentPage = 0;
            loadData();
        }
    }

    @FXML
    private void handlePrevPage() {
        if (currentPage > 0) {
            currentPage--;
            loadData();
        }
    }

    @FXML
    private void handleNextPage() {
        currentPage++;
        loadData();
    }

    @FXML
    private void handleLastPage() {
        if (currentResult != null && pageSize > 0) {
            currentPage = Math.max(0, (currentResult.totalRowCount() - 1) / pageSize);
            loadData();
        }
    }

    @FXML
    private void handleLimitChanged() {
        try {
            int limit = Integer.parseInt(limitField.getText().trim());
            if (limit > 0) {
                pageSize = limit;
                currentPage = 0;
                loadData();
            }
        } catch (NumberFormatException ignored) {
        }
    }

    private void wireCallbacks() {
        gridStrategy.setRowSelectCallback(row -> recordStrategy.onSelectedRowChanged(row));

        if (readOnlyResult) {
            return;
        }

        java.util.function.BiConsumer<DataRow, Integer> editCallback = (row, colIndex) -> {
            DataColumn col = columns.get(colIndex);
            Object oldVal = row.getOriginalValue(colIndex);
            Object newVal = row.getValue(colIndex);
            UpdateCellCommand cmd = new UpdateCellCommand(tableName, schemaName, dialect,
                    row, col, columns, oldVal, newVal);
            commandManager.addCommand(cmd);
        };

        gridStrategy.setCellEditCallback(editCallback);
        recordStrategy.setCellEditCallback(editCallback);

        gridStrategy.setSortCallback((colName, isAsc) -> {
            this.currentSortColumn = colName;
            this.sortAscending = isAsc;
            loadData();
        });

        gridStrategy.setAddRowCallback(this::addNewRow);
        gridStrategy.setDuplicateRowCallback(this::duplicateSelectedRow);
        gridStrategy.setDeleteRowCallback(this::deleteSelectedRows);
    }

    private void switchPresentationStrategy(ViewPresentationStrategy strategy) {
        this.activeStrategy = strategy;
        centerContainer.getChildren().setAll(strategy.getViewNode());
        if (currentResult != null) {
            strategy.updateData(currentResult, columns);
        }
    }

    public void displayQueryResult(QueryResult result) {
        if (result == null) {
            return;
        }
        this.currentResult = result;
        this.columns.clear();
        this.columns.addAll(result.columns());
        this.rows.clear();
        this.rows.addAll(result.rows());
        this.commandManager.clear();

        activeStrategy.updateData(result, columns);
        centerContainer.getChildren().setAll(activeStrategy.getViewNode());

        countLabel.setText(String.valueOf(result.totalRowCount()));
        String timeStr = result.fetchedAt().format(TIME_FORMATTER);
        double totalSec = result.fetchTimeMs() / 1000.0;
        double querySec = result.queryTimeMs() / 1000.0;
        statusLabel.setText(String.format("%d row(s) fetched - %.3fs (%.3fs fetch), on %s",
                result.rows().size(), totalSec, querySec, timeStr));
        updatePaginationButtons();
    }

    @Override
    public void close() {
        closed = true;
        if (service != null) {
            service.close();
        }
    }

    public void loadData() {
        if (closed || readOnlyResult || service == null) {
            return;
        }
        centerContainer.getChildren().setAll(loadingIndicator);
        statusLabel.setText("Fetching data...");

        DataQueryRequest request = DataQueryRequest.builder()
                .tableName(tableName)
                .schemaName(schemaName)
                .filterExpression(resolveFilterExpression(currentFilter.get()))
                .sortColumn(currentSortColumn)
                .sortAscending(sortAscending)
                .limit(pageSize)
                .offset(currentPage * pageSize)
                .build();

        service.fetchData(request, dialect).thenAcceptAsync(result -> {
            if (closed) return;
            displayQueryResult(result);
            TABLE.success("Table data loaded", tableName + " - " + result.rows().size() + " rows - " + result.queryTimeMs() + " ms");
        }, Platform::runLater)
                .exceptionallyAsync(ex -> {
            if (closed) return null;
            Throwable root = unwrapException(ex);
            centerContainer.getChildren().setAll(activeStrategy.getViewNode());
            statusLabel.setText("Error: " + root.getMessage());
            updatePaginationButtons();
            AlertNotificationService.getInstance().show(TABLE, NotificationType.ERROR,
                    "Failed to query table: " + root.getMessage(), root);
            return null;
        }, Platform::runLater);
    }

    private String resolveFilterExpression(String rawFilter) {
        if (rawFilter == null || rawFilter.isBlank() || columns.isEmpty()) {
            return "";
        }
        List<String> colNames = columns.stream().map(DataColumn::getName).toList();
        return FilterExpressionParser.parse(rawFilter, colNames, dialect);
    }

    private void showFilterHelpPopup() {
        if (filterHelpBtn == null || filterHelpBtn.getScene() == null || filterHelpBtn.getScene().getWindow() == null) {
            return;
        }
        Popup popup = new Popup();
        popup.setAutoHide(true);

        VBox content = new VBox(6);
        content.setPadding(new Insets(10, 12, 10, 12));
        content.setMaxWidth(360);
        content.setStyle("-fx-background-color: #1e293b; -fx-background-radius: 6; "
                + "-fx-border-color: #334155; -fx-border-radius: 6; "
                + "-fx-effect: dropshadow(gaussian, rgba(0,0,0,0.25), 10, 0, 0, 3);");

        Label title = new Label("Filter Syntax");
        title.setStyle("-fx-font-size: 12px; -fx-font-weight: bold; -fx-text-fill: #f8fafc;");

        Label body = new Label(
                "• By columns (combine with and / or and parentheses):\n"
                + "  (\"COLUMN_NAME\":\"FILTER\" or \"COLUMN_NAME2\":\"FILTER\") and \"COLUMN_NAME3\":\"FILTER\"\n"
                + "• All columns:\n"
                + "  FILTER\n\n"
                + "Filter rules:\n"
                + "• Separate keywords with , (use \\, for a literal comma)\n"
                + "• * matches multiple characters (use \\* for literal *)\n"
                + "• ? matches a single character (use \\? for literal ?)"
        );
        body.setWrapText(true);
        body.setStyle("-fx-font-size: 11px; -fx-text-fill: #e2e8f0;");

        content.getChildren().addAll(title, body);
        popup.getContent().add(content);

        javafx.geometry.Bounds bounds = filterHelpBtn.localToScreen(filterHelpBtn.getBoundsInLocal());
        if (bounds != null) {
            popup.show(filterHelpBtn, bounds.getMinX(), bounds.getMinY());
            double popupHeight = content.prefHeight(360) + 12;
            popup.setY(Math.max(0, bounds.getMinY() - popupHeight));
        }
    }

    private static Throwable unwrapException(Throwable ex) {
        Throwable current = ex;
        while (current.getCause() != null && (current instanceof java.util.concurrent.CompletionException
                || current instanceof RuntimeException)) {
            current = current.getCause();
        }
        return current;
    }

    private void updatePaginationButtons() {
        int totalRows = currentResult != null ? currentResult.totalRowCount() : 0;
        int totalPages = pageSize > 0 ? (int) Math.ceil((double) totalRows / pageSize) : 0;

        boolean hasPrev = currentPage > 0 && totalPages > 1;
        boolean hasNext = currentPage < totalPages - 1 && totalPages > 1;

        firstPageBtn.setDisable(!hasPrev);
        prevPageBtn.setDisable(!hasPrev);
        nextPageBtn.setDisable(!hasNext);
        lastPageBtn.setDisable(!hasNext);
    }

    private void applyFilter(String filter) {
        this.currentFilter.set(filter != null ? filter.trim() : "");
        this.currentPage = 0;
        loadData();
    }

    private void showFilterDialog() {
        Dialog<String> dialog = new Dialog<>();
        dialog.setTitle("Filter Table Data");
        dialog.setHeaderText("Create a filter expression for " + tableName);

        ButtonType applyBtnType = new ButtonType("Apply", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(applyBtnType, ButtonType.CANCEL);

        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(10);
        grid.setPadding(new Insets(15));

        ComboBox<String> colCombo = new ComboBox<>();
        for (DataColumn col : columns) {
            colCombo.getItems().add(col.getName());
        }
        if (!colCombo.getItems().isEmpty()) {
            colCombo.getSelectionModel().selectFirst();
        }

        ComboBox<String> opCombo = new ComboBox<>();
        opCombo.getItems().addAll("=", "!=", ">", "<", ">=", "<=", "LIKE", "IS NULL", "IS NOT NULL");
        opCombo.getSelectionModel().selectFirst();

        TextField valField = new TextField();
        valField.setPromptText("Filter value");

        colCombo.setMaxWidth(Double.MAX_VALUE);
        opCombo.setMaxWidth(Double.MAX_VALUE);
        valField.setMaxWidth(Double.MAX_VALUE);
        GridPane.setHgrow(colCombo, Priority.ALWAYS);
        GridPane.setHgrow(opCombo, Priority.ALWAYS);
        GridPane.setHgrow(valField, Priority.ALWAYS);

        grid.add(new Label("Column:"), 0, 0);
        grid.add(colCombo, 1, 0);
        grid.add(new Label("Operator:"), 0, 1);
        grid.add(opCombo, 1, 1);
        grid.add(new Label("Value:"), 0, 2);
        grid.add(valField, 1, 2);

        dialog.getDialogPane().setContent(grid);
        dialog.setResultConverter(btn -> {
            if (btn == applyBtnType && colCombo.getValue() != null) {
                String col = dialect.quoteIdentifier(colCombo.getValue());
                String op = opCombo.getValue();
                if ("IS NULL".equals(op) || "IS NOT NULL".equals(op)) {
                    return col + " " + op;
                }
                String val = valField.getText();
                if ("LIKE".equalsIgnoreCase(op)) {
                    return col + " LIKE '%" + val.replace("'", "''") + "%'";
                }
                return col + " " + op + " '" + val.replace("'", "''") + "'";
            }
            return null;
        });

        dialog.showAndWait().ifPresent(filterExpr -> {
            filterField.setText(filterExpr);
            applyFilter(filterExpr);
        });
    }

    private void showColumnsMenu(Node anchor) {
        ContextMenu menu = new ContextMenu();
        for (DataColumn col : columns) {
            CheckMenuItem item = new CheckMenuItem(col.getName());
            item.selectedProperty().bindBidirectional(col.visibleProperty());
            menu.getItems().add(item);
        }
        menu.show(anchor, javafx.geometry.Side.BOTTOM, 0, 0);
    }

    private void addNewRow() {
        DataRow newRow = DataRow.createNewRow(rows.size(), columns.size());
        rows.add(newRow);
        gridStrategy.getRows().add(newRow);
        InsertRowCommand cmd = new InsertRowCommand(tableName, schemaName, dialect,
                newRow, columns, gridStrategy.getRows());
        commandManager.addCommand(cmd);
        gridStrategy.getTableView().scrollTo(newRow);
        gridStrategy.getTableView().getSelectionModel().select(newRow);
    }

    private void duplicateSelectedRow() {
        DataRow selected = gridStrategy.getTableView().getSelectionModel().getSelectedItem();
        if (selected == null) {
            return;
        }
        List<Object> valuesCopy = new ArrayList<>(selected.getValues());
        DataRow copyRow = new DataRow(rows.size(), valuesCopy);
        copyRow.setNewRow(true);
        rows.add(copyRow);
        gridStrategy.getRows().add(copyRow);
        InsertRowCommand cmd = new InsertRowCommand(tableName, schemaName, dialect,
                copyRow, columns, gridStrategy.getRows());
        commandManager.addCommand(cmd);
        gridStrategy.getTableView().scrollTo(copyRow);
        gridStrategy.getTableView().getSelectionModel().select(copyRow);
    }

    private void deleteSelectedRows() {
        List<DataRow> selected = new ArrayList<>(gridStrategy.getTableView().getSelectionModel().getSelectedItems());
        if (selected.isEmpty()) {
            return;
        }
        for (DataRow row : selected) {
            row.setDeleted(true);
            DeleteRowCommand cmd = new DeleteRowCommand(tableName, schemaName, dialect,
                    row, columns, gridStrategy.getRows());
            commandManager.addCommand(cmd);
            gridStrategy.getRows().remove(row);
        }
    }

    private void commitChanges() {
        try (Connection conn = connectionSupplier.getConnection()) {
            commandManager.commitAll(conn);
            AlertNotificationService.getInstance().show(TABLE, NotificationType.SUCCESS,
                    "Changes saved to database successfully.");
            loadData();
        } catch (SQLException ex) {
            AlertNotificationService.getInstance().show(TABLE, NotificationType.ERROR,
                    "Failed to save changes: " + ex.getMessage(), ex);
        }
    }

    private void revertChanges() {
        commandManager.rollbackAll();
        TABLE.info("Pending table edits discarded", tableName);
        loadData();
    }

    private void handleExport(ExportFormat format) {
        DataExportStrategy strategy = ExportStrategyFactory.getStrategy(format);
        String exported = strategy.export(columns, rows, tableName);

        FileChooser fileChooser = new FileChooser();
        fileChooser.setTitle("Export " + tableName);
        fileChooser.setInitialFileName(tableName + format.getExtension());
        fileChooser.getExtensionFilters().add(
                new FileChooser.ExtensionFilter(format.getDescription(), "*" + format.getExtension())
        );

        File file = fileChooser.showSaveDialog(getScene() != null ? getScene().getWindow() : null);
        if (file != null) {
            try {
                Files.writeString(file.toPath(), exported, StandardCharsets.UTF_8);
                AlertNotificationService.getInstance().show(TABLE, NotificationType.SUCCESS,
                        "Exported successfully to " + file.getName());
            } catch (IOException ex) {
                AlertNotificationService.getInstance().show(TABLE, NotificationType.ERROR,
                        "Failed to export: " + ex.getMessage(), ex);
            }
        }
    }

    public String getTableName() {
        return tableName;
    }
}

