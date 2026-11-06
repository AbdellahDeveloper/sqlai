package com.sqlai.core.ui.components.tableview.view;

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
import javafx.geometry.Insets;
import javafx.geometry.Orientation;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.layout.*;
import javafx.stage.FileChooser;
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

public class TableViewComponent extends BorderPane {

    private static final DateTimeFormatter TIME_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final String tableName;
    private final String schemaName;
    private final String dbType;
    private final ConnectionSupplier connectionSupplier;
    private final DatabaseDialectStrategy dialect;
    private final TableDataService service;
    private final TableCommandManager commandManager = new TableCommandManager();

    private final List<DataColumn> columns = new ArrayList<>();
    private final List<DataRow> rows = new ArrayList<>();
    private QueryResult currentResult;

    private int currentPage = 0;
    private int pageSize = 200;
    private final StringProperty currentFilter = new SimpleStringProperty("");
    private String currentSortColumn = null;
    private boolean sortAscending = true;

    private final StackPane centerContainer = new StackPane();
    private final ProgressIndicator loadingIndicator = new ProgressIndicator();

    private final GridPresentationStrategy gridStrategy = new GridPresentationStrategy();
    private final ChartPresentationStrategy chartStrategy = new ChartPresentationStrategy();
    private final RecordPresentationStrategy recordStrategy = new RecordPresentationStrategy();
    private final List<ViewPresentationStrategy> strategies = List.of(gridStrategy, chartStrategy, recordStrategy);
    private ViewPresentationStrategy activeStrategy = gridStrategy;

    private final TextField filterField = new TextField();
    private final TextField limitField = new TextField("200");
    private final Label countLabel = new Label("0");
    private final Label statusLabel = new Label("Ready");
    private final Button saveBtn = new Button("Save");
    private final Button cancelBtn = new Button("Cancel");
    private final Button refreshBtn = new Button();
    private final Button columnsBtn = new Button();
    private final Button firstPageBtn = new Button();
    private final Button prevPageBtn = new Button();
    private final Button nextPageBtn = new Button();
    private final Button lastPageBtn = new Button();

    public TableViewComponent(String tableName, String schemaName, String dbType, ConnectionSupplier connectionSupplier) {
        this.tableName = tableName;
        this.schemaName = schemaName;
        this.dbType = dbType;
        this.connectionSupplier = connectionSupplier;
        this.dialect = DialectStrategyFactory.getStrategy(dbType);
        this.service = new TableDataService(connectionSupplier);

        setStyle("-fx-background-color: #ffffff;");
        buildUI();
        wireCallbacks();
        loadData();
    }

    private void buildUI() {
        setTop(buildTopBar());
        setLeft(buildModeSidebar());

        loadingIndicator.setMaxSize(40, 40);
        setCenter(centerContainer);

        setBottom(buildBottomBar());
    }

    private Node buildTopBar() {
        HBox topBox = new HBox(8);
        topBox.setAlignment(Pos.CENTER_LEFT);
        topBox.setPadding(new Insets(6, 10, 6, 10));
        topBox.setStyle("-fx-background-color: #f8fafc; -fx-border-color: #e2e8f0; -fx-border-width: 0 0 1 0;");

        filterField.setPromptText("Enter a SQL expression to filter results (use Ctrl+Space)");
        filterField.setStyle("-fx-background-radius: 4; -fx-font-size: 11px;");
        HBox.setHgrow(filterField, Priority.ALWAYS);
        filterField.setOnAction(e -> applyFilter(filterField.getText()));

        Button applyFilterBtn = new Button();
        FontIcon playIcon = new FontIcon("fas-play");
        playIcon.setIconColor(javafx.scene.paint.Color.web("#0284c7"));
        playIcon.setIconSize(11);
        applyFilterBtn.setGraphic(playIcon);
        applyFilterBtn.setTooltip(new Tooltip("Apply Filter"));
        applyFilterBtn.setStyle("-fx-background-color: transparent; -fx-cursor: hand;");
        applyFilterBtn.setOnAction(e -> applyFilter(filterField.getText()));

        Button clearFilterBtn = new Button();
        FontIcon clearIcon = new FontIcon("fas-eraser");
        clearIcon.setIconColor(javafx.scene.paint.Color.web("#64748b"));
        clearIcon.setIconSize(11);
        clearFilterBtn.setGraphic(clearIcon);
        clearFilterBtn.setTooltip(new Tooltip("Clear Filter"));
        clearFilterBtn.setStyle("-fx-background-color: transparent; -fx-cursor: hand;");
        clearFilterBtn.visibleProperty().bind(currentFilter.isNotEmpty());
        clearFilterBtn.managedProperty().bind(clearFilterBtn.visibleProperty());
        clearFilterBtn.setOnAction(e -> {
            filterField.clear();
            applyFilter("");
        });

        Button filterSettingsBtn = new Button();
        FontIcon filterIcon = new FontIcon("fas-filter");
        filterIcon.setIconColor(javafx.scene.paint.Color.web("#64748b"));
        filterIcon.setIconSize(11);
        filterSettingsBtn.setGraphic(filterIcon);
        filterSettingsBtn.setTooltip(new Tooltip("Custom Filter"));
        filterSettingsBtn.setStyle("-fx-background-color: transparent; -fx-cursor: hand;");
        filterSettingsBtn.setOnAction(e -> showFilterDialog());

        saveBtn.setGraphic(new FontIcon("fas-check"));
        saveBtn.setStyle("-fx-font-size: 11px; -fx-text-fill: #16a34a;");
        saveBtn.visibleProperty().bind(commandManager.dirtyProperty());
        saveBtn.managedProperty().bind(saveBtn.visibleProperty());
        saveBtn.setOnAction(e -> commitChanges());

        cancelBtn.setGraphic(new FontIcon("fas-times"));
        cancelBtn.setStyle("-fx-font-size: 11px; -fx-text-fill: #dc2626;");
        cancelBtn.visibleProperty().bind(commandManager.dirtyProperty());
        cancelBtn.managedProperty().bind(cancelBtn.visibleProperty());
        cancelBtn.setOnAction(e -> revertChanges());

        refreshBtn.setGraphic(new FontIcon("fas-sync-alt"));
        refreshBtn.setTooltip(new Tooltip("Refresh"));
        refreshBtn.setStyle("-fx-font-size: 11px;");
        refreshBtn.setOnAction(e -> loadData());

        columnsBtn.setGraphic(new FontIcon("fas-columns"));
        columnsBtn.setTooltip(new Tooltip("Configure Columns"));
        columnsBtn.setStyle("-fx-font-size: 11px;");
        columnsBtn.setOnAction(e -> showColumnsMenu(columnsBtn));

        topBox.getChildren().addAll(
                filterField,
                applyFilterBtn,
                clearFilterBtn,
                filterSettingsBtn,
                saveBtn,
                cancelBtn,
                refreshBtn,
                columnsBtn
        );

        return topBox;
    }

    private Node buildModeSidebar() {
        VBox sidebar = new VBox(4);
        sidebar.setAlignment(Pos.TOP_CENTER);
        sidebar.setPadding(new Insets(8, 4, 8, 4));
        sidebar.setStyle("-fx-background-color: #f8fafc; -fx-border-color: #e2e8f0; -fx-border-width: 0 1 0 0;");
        sidebar.setPrefWidth(54);

        ToggleGroup modeGroup = new ToggleGroup();

        for (ViewPresentationStrategy strategy : strategies) {
            ToggleButton btn = new ToggleButton();
            btn.setToggleGroup(modeGroup);
            btn.setTooltip(new Tooltip(strategy.getName()));
            btn.setMaxWidth(Double.MAX_VALUE);

            VBox btnContent = new VBox(2);
            btnContent.setAlignment(Pos.CENTER);

            FontIcon icon = new FontIcon(strategy.getIconLiteral());
            icon.setIconSize(12);

            Label label = new Label(strategy.getName());
            label.setStyle("-fx-font-size: 9px;");

            btnContent.getChildren().addAll(icon, label);
            btn.setGraphic(btnContent);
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

            sidebar.getChildren().add(btn);
        }

        return sidebar;
    }

    private Node buildBottomBar() {
        VBox bottomContainer = new VBox();
        bottomContainer.setStyle("-fx-background-color: #f8fafc; -fx-border-color: #e2e8f0; -fx-border-width: 1 0 0 0;");

        HBox actionsBar = new HBox(6);
        actionsBar.setAlignment(Pos.CENTER_LEFT);
        actionsBar.setPadding(new Insets(4, 10, 4, 10));

        Button addRowBtn = new Button();
        addRowBtn.setGraphic(new FontIcon("fas-plus"));
        addRowBtn.setTooltip(new Tooltip("Add Row"));
        addRowBtn.setStyle("-fx-font-size: 11px;");
        addRowBtn.setOnAction(e -> addNewRow());

        Button duplicateRowBtn = new Button();
        duplicateRowBtn.setGraphic(new FontIcon("fas-copy"));
        duplicateRowBtn.setTooltip(new Tooltip("Duplicate Row"));
        duplicateRowBtn.setStyle("-fx-font-size: 11px;");
        duplicateRowBtn.setOnAction(e -> duplicateSelectedRow());

        Button deleteRowBtn = new Button();
        deleteRowBtn.setGraphic(new FontIcon("fas-minus"));
        deleteRowBtn.setTooltip(new Tooltip("Delete Row"));
        deleteRowBtn.setStyle("-fx-font-size: 11px;");
        deleteRowBtn.setOnAction(e -> deleteSelectedRows());

        firstPageBtn.setGraphic(new FontIcon("fas-step-backward"));
        firstPageBtn.setOnAction(e -> {
            if (currentPage > 0) {
                currentPage = 0;
                loadData();
            }
        });

        prevPageBtn.setGraphic(new FontIcon("fas-chevron-left"));
        prevPageBtn.setOnAction(e -> {
            if (currentPage > 0) {
                currentPage--;
                loadData();
            }
        });

        nextPageBtn.setGraphic(new FontIcon("fas-chevron-right"));
        nextPageBtn.setOnAction(e -> {
            currentPage++;
            loadData();
        });

        lastPageBtn.setGraphic(new FontIcon("fas-step-forward"));
        lastPageBtn.setOnAction(e -> {
            if (currentResult != null && pageSize > 0) {
                currentPage = Math.max(0, (currentResult.totalRowCount() - 1) / pageSize);
                loadData();
            }
        });

        limitField.setPrefWidth(55);
        limitField.setStyle("-fx-font-size: 11px; -fx-alignment: CENTER;");
        limitField.setOnAction(e -> {
            try {
                int limit = Integer.parseInt(limitField.getText().trim());
                if (limit > 0) {
                    pageSize = limit;
                    currentPage = 0;
                    loadData();
                }
            } catch (NumberFormatException ignored) {
            }
        });

        FontIcon countIcon = new FontIcon("fas-list-ol");
        countIcon.setIconSize(10);
        countIcon.setIconColor(javafx.scene.paint.Color.web("#0284c7"));
        HBox countBox = new HBox(4, countIcon, countLabel);
        countBox.setAlignment(Pos.CENTER);
        countLabel.setStyle("-fx-font-size: 11px; -fx-font-weight: bold; -fx-text-fill: #1e293b;");

        MenuButton exportBtn = new MenuButton("Export data");
        exportBtn.setGraphic(new FontIcon("fas-file-export"));
        exportBtn.setStyle("-fx-font-size: 11px;");
        for (ExportFormat fmt : ExportFormat.values()) {
            MenuItem item = new MenuItem(fmt.getDescription());
            item.setOnAction(e -> handleExport(fmt));
            exportBtn.getItems().add(item);
        }

        actionsBar.getChildren().addAll(
                addRowBtn,
                duplicateRowBtn,
                deleteRowBtn,
                new Separator(Orientation.VERTICAL),
                firstPageBtn,
                prevPageBtn,
                nextPageBtn,
                lastPageBtn,
                limitField,
                countBox,
                new Separator(Orientation.VERTICAL),
                exportBtn
        );

        statusLabel.setStyle("-fx-font-size: 10px; -fx-text-fill: #64748b; -fx-padding: 2 10 4 10;");

        bottomContainer.getChildren().addAll(actionsBar, statusLabel);
        updatePaginationButtons();
        return bottomContainer;
    }

    private void wireCallbacks() {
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

        gridStrategy.setRowSelectCallback(row -> {
            recordStrategy.onSelectedRowChanged(row);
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

    public void loadData() {
        centerContainer.getChildren().setAll(loadingIndicator);
        statusLabel.setText("Fetching data...");

        DataQueryRequest request = DataQueryRequest.builder()
                .tableName(tableName)
                .schemaName(schemaName)
                .filterExpression(currentFilter.get())
                .sortColumn(currentSortColumn)
                .sortAscending(sortAscending)
                .limit(pageSize)
                .offset(currentPage * pageSize)
                .build();

        service.fetchData(request, dialect).thenAcceptAsync(result -> {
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
        }, Platform::runLater).exceptionallyAsync(ex -> {
            centerContainer.getChildren().setAll(activeStrategy.getViewNode());
            statusLabel.setText("Error: " + ex.getMessage());
            updatePaginationButtons();
            AlertNotificationService.getInstance().show(NotificationType.ERROR,
                    "Failed to query table: " + ex.getMessage(), ex);
            return null;
        }, Platform::runLater);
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
            AlertNotificationService.getInstance().show(NotificationType.SUCCESS,
                    "Changes saved to database successfully.");
            loadData();
        } catch (SQLException ex) {
            AlertNotificationService.getInstance().show(NotificationType.ERROR,
                    "Failed to save changes: " + ex.getMessage(), ex);
        }
    }

    private void revertChanges() {
        commandManager.rollbackAll();
        loadData();
    }

    private void handleExport(ExportFormat format) {
        DataExportStrategy strategy = ExportStrategyFactory.getStrategy(format);
        String exported = strategy.export(columns, rows, tableName);

        if (format == ExportFormat.TSV) {
            ClipboardContent content = new ClipboardContent();
            content.putString(exported);
            Clipboard.getSystemClipboard().setContent(content);
            AlertNotificationService.getInstance().show(NotificationType.SUCCESS,
                    "Table data copied to clipboard as TSV.");
            return;
        }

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
                AlertNotificationService.getInstance().show(NotificationType.SUCCESS,
                        "Exported successfully to " + file.getName());
            } catch (IOException ex) {
                AlertNotificationService.getInstance().show(NotificationType.ERROR,
                        "Failed to export: " + ex.getMessage(), ex);
            }
        }
    }

    public String getTableName() {
        return tableName;
    }
}

