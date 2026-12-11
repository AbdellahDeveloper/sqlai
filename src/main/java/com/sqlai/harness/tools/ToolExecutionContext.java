package com.sqlai.harness.tools;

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
        this.dbType = dbType;
        this.connectionConfig = connectionConfig;
        this.projectRoot = projectRoot != null ? projectRoot.toAbsolutePath().normalize() : null;
        this.editorBridge = editorBridge;
        this.rowLimit = rowLimit > 0 ? rowLimit : 200;
        this.statementTimeoutSeconds = statementTimeoutSeconds > 0 ? statementTimeoutSeconds : 30;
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

    public Connection openDatabaseConnection() throws SQLException {
        if (connectionConfig == null || dbType == null || dbType.isBlank()) {
            throw new SQLException("No active database connection configured");
        }
        DatabaseProvider provider = getDatabaseProvider();
        if (provider == null) {
            throw new SQLException("Unsupported database type: " + dbType);
        }
        return provider.createConnection(connectionConfig);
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

    public void cancelActiveStatement() {
        Statement stmt = activeStatement.get();
        if (stmt != null) {
            try {
                stmt.cancel();
            } catch (SQLException ignored) {
            }
        }
    }

    public Path resolveSafeProjectPath(String relativePath) {
        if (projectRoot == null) {
            throw new IllegalStateException("Project root is not configured");
        }
        Objects.requireNonNull(relativePath, "Path cannot be null");
        Path resolved = projectRoot.resolve(relativePath).toAbsolutePath().normalize();
        if (!resolved.startsWith(projectRoot)) {
            throw new SecurityException("Path traversal detected outside project root: " + relativePath);
        }
        return resolved;
    }
}
