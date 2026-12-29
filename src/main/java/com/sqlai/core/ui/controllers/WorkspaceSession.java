package com.sqlai.core.ui.controllers;

import static com.sqlai.core.logging.LogCategory.SQL;

import com.sqlai.core.db.DatabaseProvider;
import com.sqlai.core.db.TransactionManager;
import com.sqlai.core.db.dto.ConnectionConfig;
import com.sqlai.core.ui.components.tableview.model.QueryResult;
import com.sqlai.core.ui.components.tableview.service.TableDataService;
import com.sqlai.core.ui.services.AlertNotificationService;
import com.sqlai.core.ui.services.NotificationType;
import com.sqlai.harness.risk.JSqlParserRiskClassifier;
import com.sqlai.harness.risk.RiskLevel;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Set;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import javafx.application.Platform;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonType;

final class WorkspaceSession implements AutoCloseable {
    @FunctionalInterface
    interface Operation {
        void execute() throws SQLException;
    }

    private final TransactionManager transactions = new TransactionManager();
    private final java.util.concurrent.ExecutorService executor = Executors.newSingleThreadExecutor(Thread.ofVirtual().factory());
    private final AtomicReference<Statement> active = new AtomicReference<>();
    private final Runnable refresh;
    final QueryHistory history = new QueryHistory();
    private boolean busy;
    private boolean pending;
    private boolean closed;
    private volatile boolean stopping;
    private boolean query;
    private int limit;

    WorkspaceSession(Runnable refresh) {
        this.refresh = refresh;
    }

    boolean idle() {
        return !busy && !closed;
    }

    boolean canStop() {
        return query && !stopping;
    }

    boolean pending() {
        return pending;
    }

    boolean automatic() {
        return transactions.isAutoCommit();
    }

    String status() {
        String state = automatic() ? "Auto-Commit" : pending ? "Manual - pending transaction" : "Manual";
        if (limit > 0) state += " - " + limit + " rows max";
        return state + (stopping ? " - stopping" : busy ? " - running" : "");
    }

    void limit(int rows) {
        limit = rows;
        refresh.run();
    }

    boolean allowLeave() {
        if (busy) {
            AlertNotificationService.getInstance().show(NotificationType.WARNING, "Stop the active query or wait for it to finish first.");
            return false;
        }
        return !pending || confirm("Roll back the pending SQL editor transaction and leave?");
    }

    private boolean confirm(String question) {
        var alert = new Alert(Alert.AlertType.CONFIRMATION, question, ButtonType.YES, ButtonType.CANCEL);
        alert.setHeaderText("Pending transaction");
        return alert.showAndWait().orElse(ButtonType.CANCEL) == ButtonType.YES;
    }

    void autoCommit(boolean enabled) {
        if (enabled && pending && !confirm("Commit the pending transaction and enable Auto-Commit?")) {
            refresh.run();
            return;
        }
        submit("Change Auto-Commit", () -> transactions.setAutoCommit(enabled), () -> pending = false);
    }

    void finish(boolean commit, Runnable success) {
        submit(commit ? "Commit" : "Rollback", commit ? transactions::commit : transactions::rollback, () -> {
            pending = false;
            success.run();
        });
    }

    void connect(DatabaseProvider provider, ConnectionConfig config, String database, Runnable success) {
        submit("Connect to database", () -> transactions.switchDatabase(provider, config, database), success);
    }

    void openProject(DatabaseProvider provider, ConnectionConfig config, String database, Runnable success, Runnable failure) {
        submit("Connect to project", () -> transactions.switchDatabase(provider, config, database), success, failure);
    }

    private void submit(String name, Operation operation, Runnable success) {
        submit(name, operation, success, () -> {});
    }

    private void submit(String name, Operation operation, Runnable success, Runnable failure) {
        if (!idle()) return;
        busy = true;
        refresh.run();
        executor.execute(() -> {
            try {
                operation.execute();
                if (!stopping) SQL.success(name, "Completed");
                Platform.runLater(() -> {
                    if (!closed) success.run();
                });
            } catch (SQLException | RuntimeException ex) {
                boolean cancelled = stopping;
                Platform.runLater(() -> {
                    if (closed) return;
                    failure.run();
                    if (!cancelled) AlertNotificationService.getInstance().showFailure(SQL, name + " failed", ex.getMessage(), ex);
                });
            } finally {
                Platform.runLater(() -> {
                    query = busy = stopping = false;
                    if (!closed) refresh.run();
                });
            }
        });
    }

    void stop() {
        if (!canStop()) return;
        stopping = true;
        refresh.run();
        Statement statement = active.get();
        if (statement != null) Thread.startVirtualThread(() -> {
            try {
                if (active.get() == statement) statement.cancel();
            } catch (SQLException ex) {
                SQL.error("Could not cancel query", ex);
            }
        });
    }

    void execute(DatabaseProvider provider, ConnectionConfig config, String database, String sql,
                 boolean explain, Consumer<QueryResult> success, Consumer<String> failure) {
        if (!idle() || sql == null || sql.isBlank()) return;
        if (explain && new JSqlParserRiskClassifier().classify(sql).level() != RiskLevel.NORMAL) {
            AlertNotificationService.getInstance().show(NotificationType.WARNING, "Select one read-only SELECT to explain.");
            return;
        }
        String command = explain ? provider.explainSql(sql) : sql;
        String target = database == null || database.isBlank() ? provider.getDisplayName() : database;
        query = true;
        var result = new AtomicReference<QueryResult>();
        submit("SQL execution", () -> {
            SQL.info("Executing SQL", target);
            String outcome = "Failed";
            long start = System.currentTimeMillis();
            try {
                var connection = transactions.getConnection(provider, config);
                if (database != null && !database.isBlank() && !database.equals(connection.getCatalog())) {
                    provider.selectDatabase(connection, database);
                }
                try (Statement statement = connection.createStatement()) {
                    active.set(statement);
                    if (limit > 0 && !explain) statement.setMaxRows(limit);
                    if (stopping) return;
                    if (!automatic()) Platform.runLater(() -> pending = true);
                    boolean rows = statement.execute(command);
                    long duration = System.currentTimeMillis() - start;
                    long affected = 0;
                    long returned = 0;
                    while (!stopping && (rows || statement.getUpdateCount() != -1)) {
                        if (rows) {
                            try (var rs = statement.getResultSet()) {
                                result.set(TableDataService.readResultSet(rs, Set.of(), duration, start));
                                returned += result.get().rows().size();
                            }
                        } else {
                            affected += statement.getUpdateCount();
                        }
                        rows = statement.getMoreResults();
                    }
                    outcome = returned + " rows returned - " + affected + " rows affected";
                }
            } catch (SQLException ex) {
                if (!stopping) Platform.runLater(() -> failure.accept(ex.getMessage()));
                throw ex;
            } finally {
                active.set(null);
                String summary = (stopping ? "Stop requested" : outcome) + " - " + (System.currentTimeMillis() - start) + " ms";
                SQL.info(target, summary);
                Platform.runLater(() -> history.add(target, command, summary));
            }
        }, () -> {
            if (!stopping) success.accept(result.get());
        });
    }

    @Override
    public void close() {
        closed = true;
        stop();
        executor.shutdownNow();
        transactions.shutdown();
    }
}
