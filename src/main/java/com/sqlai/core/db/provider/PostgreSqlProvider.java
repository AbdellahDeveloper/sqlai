package com.sqlai.core.db.provider;

import static com.sqlai.core.logging.LogCategory.CONNECTION;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.List;

import com.sqlai.core.db.DatabaseProvider;
import com.sqlai.core.db.MetadataRepository;
import com.sqlai.core.db.PostgreSqlMetadataRepository;
import com.sqlai.core.db.connections.ConnectionLog;
import com.sqlai.core.db.dto.ConnectionConfig;
import com.sqlai.core.db.exception.IDatabaseExceptionHandler;
import com.sqlai.core.db.exception.PostgreSqlDatabaseExceptionHandler;
import com.sqlai.core.ui.services.AlertNotificationService;
import com.sqlai.core.ui.services.NotificationType;

public class PostgreSqlProvider implements DatabaseProvider {

    private final IDatabaseExceptionHandler exceptionHandler = new PostgreSqlDatabaseExceptionHandler();

    @Override
    public String formatSql(String sql) {
        return com.github.vertical_blank.sqlformatter.SqlFormatter.of(
                com.github.vertical_blank.sqlformatter.languages.Dialect.PostgreSql).format(sql);
    }

    @Override
    public String readOnlyTransactionSql() {
        return "SET TRANSACTION READ ONLY";
    }

    @Override
    public boolean commitsDdlImmediately() {
        return false;
    }

    @Override
    public void selectDatabase(Connection connection, String name) throws SQLException {
        if (!name.equals(connection.getCatalog())) {
            throw new SQLException("Choose a connection to the requested PostgreSQL database");
        }
    }

    @Override
    public String getId() {
        return "postgresql";
    }

    @Override
    public String getDisplayName() {
        return "PostgreSQL";
    }

    @Override
    public int getDefaultPort() {
        return 5432;
    }

    @Override
    public String getDefaultUsername() {
        return "postgres";
    }

    @Override
    public String getConnectionStringTemplate() {
        return "jdbc:postgresql://{username}:{password}@{host}:{port}/{database}";
    }

    @Override
    public Connection openDatabase(ConnectionConfig config, String database, boolean script) throws SQLException {
        if (database == null || database.isBlank()) {
            return createConnection(config);
        }
        String encoded = java.net.URLEncoder.encode(database, java.nio.charset.StandardCharsets.UTF_8).replace("+", "%20");
        if (config.isConnectionString()) {
            String url = config.getConnectionString();
            var matcher = java.util.regex.Pattern.compile("^(jdbc:postgresql:(?://[^/?]+/)?)[^?]*(.*)$").matcher(url);
            if (!matcher.matches()) {
                throw new SQLException("Unsupported PostgreSQL connection URL");
            }
            ConnectionConfig target = new ConnectionConfig(matcher.group(1) + encoded + matcher.group(2));
            return ConnectionLog.open(this, target, () -> DriverManager.getConnection(target.getConnectionString()));
        }
        return createConnection(new ConnectionConfig(config.getHost(), config.getPort(), encoded,
                config.getUsername(), config.hasPassword(), config.getPassword()));
    }

    @Override
    public Connection createConnection(ConnectionConfig config) throws SQLException {
        if (config.isConnectionString()) {
            return ConnectionLog.open(this, config, () -> DriverManager.getConnection(config.getConnectionString()));
        }
        String db = config.getDatabase() != null ? config.getDatabase() : "";
        String url = "jdbc:postgresql://" + config.getHost() + ":" + config.getPort() + "/" + db;
        return ConnectionLog.open(this, config,
                () -> DriverManager.getConnection(url, config.getUsername(), config.getPassword()));
    }

    @Override
    public boolean testConnection(ConnectionConfig config) {
        long startTime = System.currentTimeMillis();
        try (Connection connection = createConnection(config)) {
            long latency = System.currentTimeMillis() - startTime;
            AlertNotificationService.getInstance().show(CONNECTION,
                    NotificationType.SUCCESS,
                    "Successfully connected to PostgreSQL database in " + latency + " ms.");
            return true;
        } catch (Exception e) {
            exceptionHandler.show(e);
            return false;
        }
    }

    @Override
    public MetadataRepository createMetadataRepository(Connection connection) {
        return new PostgreSqlMetadataRepository(connection);
    }

    @Override
    public boolean supportsSchemas() {
        return true;
    }

    @Override
    public List<String> listSchemas(MetadataRepository repo, String database) throws SQLException {
        if (repo == null) {
            return List.of();
        }
        return repo.listSchemas(database, false);
    }
}
