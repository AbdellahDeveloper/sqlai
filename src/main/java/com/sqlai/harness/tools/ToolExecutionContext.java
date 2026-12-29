package com.sqlai.harness.tools;

import com.sqlai.harness.policy.ApprovalMode;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicReference;

import com.sqlai.core.db.DatabaseProvider;
import com.sqlai.core.db.DatabaseRegistry;
import com.sqlai.core.db.dto.ConnectionConfig;

public class ToolExecutionContext {

    private final ApprovalMode approvalMode;
    private WebSearchTool webSearch;

    public ApprovalMode approvalMode() {
        return approvalMode;
    }

    public void enableSearch(com.sqlai.harness.web.WebSearchProvider provider) {
        webSearch = new WebSearchTool(provider);
    }

    public WebSearchTool webSearch() {
        return webSearch;
    }

    private boolean rolledBack;

    public boolean consumeRollback() {
        boolean rollback = rolledBack;
        rolledBack = false;
        return rollback;
    }

    private volatile boolean cancelled;
    private java.util.function.BiPredicate<String, Integer> commitReview = (sql, count) -> false;
    private final String dbType;
    private final ConnectionConfig connectionConfig;
    private final Path projectRoot;
    private final EditorBridge editorBridge;
    private final int rowLimit;
    private final int statementTimeoutSeconds;
    private final AtomicReference<Statement> activeStatement = new AtomicReference<>();

    public ToolExecutionContext(
            String dbType,
            ConnectionConfig connectionConfig,
            Path projectRoot,
            EditorBridge editorBridge,
            int rowLimit,
            int statementTimeoutSeconds
    ) {
        this(dbType, connectionConfig, projectRoot, editorBridge, rowLimit, statementTimeoutSeconds, ApprovalMode.ALWAYS);
    }

    public ToolExecutionContext(String dbType, ConnectionConfig connectionConfig, Path projectRoot,
                                EditorBridge editorBridge, int rowLimit, int statementTimeoutSeconds, ApprovalMode approvalMode) {
        this.approvalMode = Objects.requireNonNull(approvalMode);
        this.dbType = dbType;
        this.connectionConfig = connectionConfig;
        this.projectRoot = projectRoot != null ? projectRoot.toAbsolutePath().normalize() : null;
        this.editorBridge = editorBridge;
        this.rowLimit = rowLimit > 0 ? rowLimit : 200;
        this.statementTimeoutSeconds = statementTimeoutSeconds > 0 ? statementTimeoutSeconds : 30;
    }

    public void setCommitReview(java.util.function.BiPredicate<String, Integer> review) {
        this.commitReview = Objects.requireNonNull(review);
    }

    public boolean confirmCommit(String sql, int count) {
        rolledBack = cancelled || !commitReview.test(sql, count);
        return !rolledBack && !cancelled && !Thread.currentThread().isInterrupted();
    }

    public String getDbType() {
        return dbType;
    }

    public ConnectionConfig getConnectionConfig() {
        return connectionConfig;
    }

    public Path getProjectRoot() {
        return projectRoot;
    }

    public EditorBridge getEditorBridge() {
        return editorBridge;
    }

    public int getRowLimit() {
        return rowLimit;
    }

    public int getStatementTimeoutSeconds() {
        return statementTimeoutSeconds;
    }

    private String database;

    public void selectDatabase(String name) {
        database = name == null ? "" : name.strip();
    }

    public String database() {
        return database != null ? database : connectionConfig == null ? null : connectionConfig.getDatabase();
    }

    public String catalog(Connection connection) throws SQLException {
        String name = database();
        if (name == null || name.isBlank()) {
            name = connection.getCatalog();
        }
        if (name == null || name.isBlank()) {
            throw new SQLException("Select a database in the assistant database field.");
        }
        return name;
    }

    public Connection openDatabaseConnection() throws SQLException {
        return openDatabaseConnection(false);
    }

    public Connection openDatabaseConnection(boolean script) throws SQLException {
        if (connectionConfig == null || dbType == null || dbType.isBlank()) {
            throw new SQLException("No active database connection configured");
        }
        DatabaseProvider provider = getDatabaseProvider();
        if (provider == null) {
            throw new SQLException("Unsupported database type: " + dbType);
        }
        return provider.openDatabase(connectionConfig, database(), script);
    }

    public DatabaseProvider getDatabaseProvider() {
        if (dbType == null || dbType.isBlank()) {
            return null;
        }
        return DatabaseRegistry.getById(dbType)
                .or(() -> DatabaseRegistry.getByDisplayName(dbType))
                .orElse(null);
    }

    public void registerActiveStatement(Statement statement) {
        activeStatement.set(statement);
    }

    public void clearActiveStatement() {
        activeStatement.set(null);
    }

    public void checkCancelled() throws SQLException {
        if (cancelled || Thread.currentThread().isInterrupted()) {
            throw new SQLException("Cancelled");
        }
    }

    public void cancelActiveStatement() {
        cancelled = true;
        Statement stmt = activeStatement.get();
        if (stmt != null) {
            try {
                stmt.cancel();
            } catch (SQLException ignored) {
            }
        }
    }

    ScriptReview review() {
        return editorBridge == null ? null : editorBridge.review();
    }

    ScriptReview.Change pending(Path path) {
        return review() == null ? null : review().find(path);
    }

    SqlScripts scripts() {
        return new SqlScripts(projectRoot);
    }

    public Path resolveSafeProjectPath(String relativePath) {
        return scripts().resolve(relativePath);
    }
}
