package com.sqlai.core.db.provider;

import static com.sqlai.core.logging.LogCategory.CONNECTION;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Properties;

import com.sqlai.core.db.DatabaseProvider;
import com.sqlai.core.db.MetadataRepository;
import com.sqlai.core.db.MySqlMetadataRepository;
import com.sqlai.core.db.connections.ConnectionLog;
import com.sqlai.core.db.dto.ConnectionConfig;
import com.sqlai.core.db.exception.IDatabaseExceptionHandler;
import com.sqlai.core.db.exception.MySqlDatabaseExceptionHandler;
import com.sqlai.core.ui.services.AlertNotificationService;
import com.sqlai.core.ui.services.NotificationType;

public class MySqlProvider implements DatabaseProvider {

    @Override
    public void shutdown() {
        com.mysql.cj.jdbc.AbandonedConnectionCleanupThread.checkedShutdown();
    }

    private final IDatabaseExceptionHandler exceptionHandler = new MySqlDatabaseExceptionHandler();

    @Override
    public String formatSql(String sql) {
        return com.github.vertical_blank.sqlformatter.SqlFormatter.of(
                com.github.vertical_blank.sqlformatter.languages.Dialect.MySql).format(sql);
    }

    @Override
    public String readOnlyTransactionSql() {
        return "START TRANSACTION READ ONLY";
    }

    @Override
    public boolean commitsDdlImmediately() {
        return true;
    }

    @Override
    public void selectDatabase(Connection connection, String name) throws SQLException {
        connection.setCatalog(name);
    }

    @Override
    public String getId() {
        return "mysql";
    }

    @Override
    public String getDisplayName() {
        return "MySQL";
    }

    @Override
    public int getDefaultPort() {
        return 3306;
    }

    @Override
    public String getDefaultUsername() {
        return "root";
    }

    @Override
    public String getConnectionStringTemplate() {
        return "jdbc:mysql://{username}:{password}@{host}:{port}/{database}";
    }

    @Override
    public Connection createConnection(ConnectionConfig config) throws SQLException {
        return ConnectionLog.open(this, config,
                () -> DriverManager.getConnection(buildConnectionUrl(config), buildConnectionProperties(config, false)));
    }

    @Override
    public Connection createScriptConnection(ConnectionConfig config) throws SQLException {
        return ConnectionLog.open(this, config,
                () -> DriverManager.getConnection(buildConnectionUrl(config), buildConnectionProperties(config, true)));
    }

    @Override
    public void executeScript(Connection connection, String script) throws SQLException {
        if (connection == null || script == null || script.isBlank()) {
            return;
        }
        boolean previousAutoCommit = connection.getAutoCommit();
        if (previousAutoCommit) {
            connection.setAutoCommit(false);
        }
        try (Statement statement = connection.createStatement()) {
            DatabaseProvider.drainResults(statement, statement.execute(script));
            if (previousAutoCommit) {
                connection.commit();
            }
        } catch (SQLException ex) {
            if (previousAutoCommit) {
                try {
                    connection.rollback();
                } catch (SQLException rollbackEx) {
                    ex.addSuppressed(rollbackEx);
                }
            }
            throw ex;
        } finally {
            if (previousAutoCommit) {
                try {
                    connection.setAutoCommit(true);
                } catch (SQLException ignored) {
                }
            }
        }
    }

    public String buildConnectionUrl(ConnectionConfig config) {
        if (config.isConnectionString()) {
            return config.getConnectionString();
        }
        String db = config.getDatabase() != null ? config.getDatabase() : "";
        return "jdbc:mysql://" + config.getHost() + ":" + config.getPort() + "/" + db;
    }

    public Properties buildConnectionProperties(ConnectionConfig config, boolean allowMultiQueries) {
        Properties properties = new Properties();
        if (allowMultiQueries) {
            properties.setProperty("allowMultiQueries", "true");
        }
        if (!config.isConnectionString()) {
            if (config.getUsername() != null) {
                properties.setProperty("user", config.getUsername());
            }
            if (config.getPassword() != null) {
                properties.setProperty("password", config.getPassword());
            }
        }
        return properties;
    }

    @Override
    public boolean testConnection(ConnectionConfig config) {
        long startTime = System.currentTimeMillis();
        try (Connection connection = createConnection(config)) {
            long latency = System.currentTimeMillis() - startTime;
            AlertNotificationService.getInstance().show(CONNECTION,
                NotificationType.SUCCESS,
                "Successfully connected to MySQL database in " + latency + " ms."
            );
            return true;
        } catch (Exception e) {
            exceptionHandler.show(e);
            return false;
        }
    }

    @Override
    public MetadataRepository createMetadataRepository(Connection connection) {
        return new MySqlMetadataRepository(connection);
    }
}
