package com.sqlai.core.db;

import com.sqlai.core.db.model.*;

import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.*;

public class MetadataRepository {

    private static final Set<String> DEFAULT_SYSTEM_DATABASES = Set.of(
            "sys",
            "mysql",
            "information_schema",
            "performance_schema",
            "template0",
            "template1"
    );

    protected final Connection conn;
    protected final Set<String> systemDatabases;
    protected final Set<String> systemSchemas;

    public MetadataRepository(Connection conn) {
        this(conn, DEFAULT_SYSTEM_DATABASES, Collections.emptySet());
    }

    public MetadataRepository(Connection conn, Set<String> systemDatabases) {
        this(conn, systemDatabases, Collections.emptySet());
    }

    public MetadataRepository(Connection conn, Set<String> systemDatabases, Set<String> systemSchemas) {
        this.conn = Objects.requireNonNull(conn, "conn cannot be null");
        this.systemDatabases = systemDatabases != null
                ? new HashSet<>(systemDatabases)
                : Collections.emptySet();
        this.systemSchemas = systemSchemas != null
                ? new HashSet<>(systemSchemas)
                : Collections.emptySet();
    }

    public Connection getConnection() {
        return conn;
    }

    protected DatabaseMetaData meta() throws SQLException {
        return conn.getMetaData();
    }

    public Set<String> getSystemDatabases() {
        return Collections.unmodifiableSet(systemDatabases);
    }

    public Set<String> getSystemSchemas() {
        return Collections.unmodifiableSet(systemSchemas);
    }

    public boolean isSystemDatabase(String name) {
        if (name == null) return false;
        return systemDatabases.stream().anyMatch(s -> s.equalsIgnoreCase(name));
    }

    public boolean isSystemSchema(String name) {
        if (name == null) return false;
        return systemSchemas.stream().anyMatch(s -> s.equalsIgnoreCase(name));
    }

    public String getCurrentSchema() {
        try {
            return conn.getSchema();
        } catch (SQLException | AbstractMethodError ignored) {
            return null;
        }
    }

    public Map<String, List<String>> getCompletionSchema() throws SQLException {
        Map<String, List<String>> schema = new LinkedHashMap<>();
        String catalog = supportsSchemas() ? null : resolveCatalog(null);
        String currentSchema = supportsSchemas() ? getCurrentSchema() : null;
        try (ResultSet rs = meta().getColumns(catalog, currentSchema, "%", "%")) {
            while (rs.next()) {
                schema.computeIfAbsent(rs.getString("TABLE_NAME"), k -> new ArrayList<>())
                        .add(rs.getString("COLUMN_NAME"));
            }
        }
        return schema;
    }

    public Map<String, List<String>> getCompletionDatabases() throws SQLException {
        Map<String, List<String>> databases = new LinkedHashMap<>();
        if (supportsSchemas()) {
            List<String> schemas = listSchemas(null, false);
            for (String s : schemas) {
                List<String> tableNames = listTables(null, s).stream()
                        .map(Table::name)
                        .toList();
                databases.put(s, tableNames);
            }
        } else {
            List<String> dbs = listDatabases(false);
            for (String db : dbs) {
                List<String> tableNames = listTables(db, null).stream()
                        .map(Table::name)
                        .toList();
                databases.put(db, tableNames);
            }
        }
        return databases;
    }

    public boolean supportsSchemas() {
        return false;
    }

    public String getDatabaseProductName() throws SQLException {
        return meta().getDatabaseProductName();
    }

    public String getDatabaseProductVersion() throws SQLException {
        return meta().getDatabaseProductVersion();
    }

    public List<String> listDatabases(boolean includeSystems) throws SQLException {
        DatabaseMetaData dbMeta = meta();
        List<String> databases = new ArrayList<>();

        try (ResultSet databasesSet = dbMeta.getCatalogs()) {
            while (databasesSet.next()) {
                String databaseName = databasesSet.getString("TABLE_CAT");
                if (databaseName == null) continue;
                if (!includeSystems && isSystemDatabase(databaseName)) {
                    continue;
                }
                databases.add(databaseName);
            }
        }

        if (databases.isEmpty()) {
            String current = null;
            try {
                current = conn.getCatalog();
            } catch (SQLException ignored) {
            }
            if (current != null && !current.isBlank()) {
                if (includeSystems || !isSystemDatabase(current)) {
                    databases.add(current);
                }
            }
        }

        databases.sort(String.CASE_INSENSITIVE_ORDER);
        return databases;
    }

    public List<String> listSchemas(boolean includeSystems) throws SQLException {
        return listSchemas(null, includeSystems);
    }

    public List<String> listSchemas(String database, boolean includeSystems) throws SQLException {
        DatabaseMetaData dbMeta = meta();
        List<String> schemas = new ArrayList<>();

        try (ResultSet rs = (database != null) ? dbMeta.getSchemas(database, null) : dbMeta.getSchemas()) {
            while (rs.next()) {
                String schemaName = rs.getString("TABLE_SCHEM");
                if (schemaName == null) continue;
                if (!includeSystems && isSystemSchema(schemaName)) {
                    continue;
                }
                schemas.add(schemaName);
            }
        } catch (SQLException e) {
            try (ResultSet rs = dbMeta.getSchemas()) {
                while (rs.next()) {
                    String schemaName = rs.getString("TABLE_SCHEM");
                    if (schemaName == null) continue;
                    if (!includeSystems && isSystemSchema(schemaName)) {
                        continue;
                    }
                    schemas.add(schemaName);
                }
            }
        }

        schemas.sort(String.CASE_INSENSITIVE_ORDER);
        return schemas;
    }

    protected String resolveCatalog(String database) {
        if (database != null && !database.isBlank()) {
            return database;
        }
        try {
            String catalog = conn.getCatalog();
            if (catalog != null && !catalog.isBlank()) {
                return catalog;
            }
        } catch (SQLException ignored) {
        }
        return null;
    }

    public List<Table> listTables() throws SQLException {
        return listTables(resolveCatalog(null), null, new String[] {"TABLE", "VIEW"});
    }

    public List<Table> listTables(String database) throws SQLException {
        return listTables(resolveCatalog(database), null, new String[] {"TABLE", "VIEW"});
    }

    public List<Table> listTables(String database, String schema) throws SQLException {
        return listTables(database, schema, new String[] {"TABLE", "VIEW"});
    }

    public List<Table> listTables(String database, String schema, String[] types) throws SQLException {
        DatabaseMetaData dbMeta = meta();
        List<Table> tables = new ArrayList<>();

        try (ResultSet rs = dbMeta.getTables(database, schema, "%", types != null ? types : new String[] {"TABLE", "VIEW"})) {
            while (rs.next()) {
                String tableCat = rs.getString("TABLE_CAT");
                String tableSchem = rs.getString("TABLE_SCHEM");
                if (schema == null && isSystemSchema(tableSchem)) {
                    continue;
                }
                if (database == null && isSystemDatabase(tableCat)) {
                    continue;
                }
                String effectiveSchema = (tableSchem != null && !tableSchem.isBlank()) ? tableSchem : tableCat;
                tables.add(new Table(rs.getString("TABLE_NAME"), rs.getString("TABLE_TYPE"), effectiveSchema));
            }
        }

        tables.sort(Comparator.comparing(Table::name, String.CASE_INSENSITIVE_ORDER));
        return tables;
    }

    public List<Table> listViews(String database) throws SQLException {
        return listTables(database, null, new String[] {"VIEW"});
    }

    public List<Table> listViews(String database, String schema) throws SQLException {
        return listTables(database, schema, new String[] {"VIEW"});
    }

    public boolean tableExists(String database, String table) throws SQLException {
        return tableExists(database, null, table);
    }

    public boolean tableExists(String database, String schema, String table) throws SQLException {
        if (table == null) return false;
        DatabaseMetaData dbMeta = meta();
        String escape = dbMeta.getSearchStringEscape();
        String pattern = escapePattern(table, escape);
        try (ResultSet rs = dbMeta.getTables(database, schema, pattern, null)) {
            while (rs.next()) {
                String tableName = rs.getString("TABLE_NAME");
                if (table.equalsIgnoreCase(tableName)) {
                    return true;
                }
            }
        }
        return false;
    }

    public boolean databaseExists(String database) throws SQLException {
        if (database == null) return false;
        List<String> dbs = listDatabases(true);
        return dbs.stream().anyMatch(d -> d.equalsIgnoreCase(database));
    }

    protected static String escapePattern(String value, String escape) {
        if (value == null) return null;
        if (escape == null || escape.isEmpty()) return value;
        return value.replace(escape, escape + escape)
                .replace("_", escape + "_")
                .replace("%", escape + "%");
    }

    public List<PrimaryKey> listPrimaryKeys(String database, String table) throws SQLException {
        return listPrimaryKeys(database, null, table);
    }

    public List<PrimaryKey> listPrimaryKeys(String database, String schema, String table) throws SQLException {
        Objects.requireNonNull(table, "table");
        DatabaseMetaData dbMeta = meta();
        List<PrimaryKey> primaryKeys = new ArrayList<>();

        try (ResultSet rs = dbMeta.getPrimaryKeys(database, schema, table)) {
            while (rs.next()) {
                String constraintName = rs.getString("PK_NAME");
                String columnName = rs.getString("COLUMN_NAME");
                short keySeq = rs.getShort("KEY_SEQ");
                if (columnName != null) {
                    primaryKeys.add(new PrimaryKey(
                            constraintName != null ? constraintName : "PRIMARY",
                            columnName,
                            keySeq
                    ));
                }
            }
        }

        primaryKeys.sort(Comparator.comparingInt(PrimaryKey::keySeq));
        return primaryKeys;
    }

    public List<Column> listColumns(String database, String table) throws SQLException {
        Objects.requireNonNull(table, "table");
        return listColumns(resolveCatalog(database), null, table);
    }

    public List<Column> listColumns(String database, String schema, String table) throws SQLException {
        Objects.requireNonNull(table, "table");
        DatabaseMetaData dbMeta = meta();
        List<Column> columns = new ArrayList<>();
        Set<String> pkColumnNames = new HashSet<>();
        for (PrimaryKey pk : listPrimaryKeys(database, schema, table)) {
            pkColumnNames.add(pk.columnName().toLowerCase());
        }
        String escape = dbMeta.getSearchStringEscape();

        try (ResultSet columnsSet = dbMeta.getColumns(database, schema, escapePattern(table, escape), "%")) {
            while (columnsSet.next()) {
                String columnName = columnsSet.getString("COLUMN_NAME");
                String columnType = columnsSet.getString("TYPE_NAME");
                int columnSize = columnsSet.getInt("COLUMN_SIZE");

                boolean isPrimary = columnName != null && pkColumnNames.contains(columnName.toLowerCase());
                boolean isNullable = "YES".equalsIgnoreCase(columnsSet.getString("IS_NULLABLE"));
                boolean isAutoIncrement = "YES".equalsIgnoreCase(columnsSet.getString("IS_AUTOINCREMENT"));

                columns.add(new Column(columnName, columnType, columnSize, isNullable, isPrimary, isAutoIncrement));
            }
        }

        return columns;
    }

    public List<ForeignKey> listForeignKeys(String database, String table) throws SQLException {
        Objects.requireNonNull(table, "table");
        return listForeignKeys(resolveCatalog(database), null, table);
    }

    public List<ForeignKey> listForeignKeys(String database, String schema, String table) throws SQLException {
        Objects.requireNonNull(table, "table");
        DatabaseMetaData dbMeta = meta();
        List<ForeignKey> foreignKeys = new ArrayList<>();

        try (ResultSet foreignKeysSet = dbMeta.getImportedKeys(database, schema, table)) {
            while (foreignKeysSet.next()) {
                String columnName = foreignKeysSet.getString("FKCOLUMN_NAME");
                String foreignKeyName = foreignKeysSet.getString("FK_NAME");
                String referencedTable = foreignKeysSet.getString("PKTABLE_NAME");
                String referencedColumn = foreignKeysSet.getString("PKCOLUMN_NAME");

                foreignKeys.add(new ForeignKey(foreignKeyName, columnName, referencedTable, referencedColumn));
            }
        }

        return foreignKeys;
    }

    public List<ForeignKey> listExportedKeys(String database, String table) throws SQLException {
        return listExportedKeys(database, null, table);
    }

    public List<ForeignKey> listExportedKeys(String database, String schema, String table) throws SQLException {
        Objects.requireNonNull(table, "table");
        DatabaseMetaData dbMeta = meta();
        List<ForeignKey> exportedKeys = new ArrayList<>();

        try (ResultSet rs = dbMeta.getExportedKeys(database, schema, table)) {
            while (rs.next()) {
                String columnName = rs.getString("FKCOLUMN_NAME");
                String foreignKeyName = rs.getString("FK_NAME");
                String foreignTable = rs.getString("FKTABLE_NAME");
                String primaryColumn = rs.getString("PKCOLUMN_NAME");

                exportedKeys.add(new ForeignKey(foreignKeyName, columnName, foreignTable, primaryColumn));
            }
        }

        return exportedKeys;
    }

    public List<Index> listIndexes(String database, String table) throws SQLException {
        return listIndexes(database, null, table);
    }

    public List<Index> listIndexes(String database, String schema, String table) throws SQLException {
        Objects.requireNonNull(table, "table");
        DatabaseMetaData dbMeta = meta();
        List<Index> indexes = new ArrayList<>();

        try (ResultSet rs = dbMeta.getIndexInfo(database, schema, table, false, false)) {
            while (rs.next()) {
                String indexName = rs.getString("INDEX_NAME");
                if (indexName == null) {
                    continue;
                }
                String columnName = rs.getString("COLUMN_NAME");
                boolean nonUnique = rs.getBoolean("NON_UNIQUE");
                short ordinalPosition = rs.getShort("ORDINAL_POSITION");
                String ascOrDesc = rs.getString("ASC_OR_DESC");
                boolean descending = "D".equalsIgnoreCase(ascOrDesc);

                indexes.add(new Index(indexName, columnName, !nonUnique, ordinalPosition, descending));
            }
        }

        return indexes;
    }

    public List<Constraint> listConstraints(String database, String table) throws SQLException {
        return listConstraints(database, null, table);
    }

    public List<Constraint> listConstraints(String database, String schema, String table) throws SQLException {
        Objects.requireNonNull(table, "table");
        List<Constraint> constraints = new ArrayList<>();

        try {
            for (PrimaryKey pk : listPrimaryKeys(database, schema, table)) {
                constraints.add(new Constraint(pk.constraintName(), table, "PRIMARY KEY", pk.columnName()));
            }
        } catch (SQLException ignored) {
        }

        try {
            for (ForeignKey fk : listForeignKeys(database, schema, table)) {
                constraints.add(new Constraint(fk.name(), table, "FOREIGN KEY", fk.column() + " -> " + fk.referencedTable() + "(" + fk.referencedColumn() + ")"));
            }
        } catch (SQLException ignored) {
        }

        try {
            for (Index idx : listIndexes(database, schema, table)) {
                if (idx.unique() && (idx.name() == null || !idx.name().equalsIgnoreCase("PRIMARY"))) {
                    constraints.add(new Constraint(idx.name(), table, "UNIQUE", idx.columnName()));
                }
            }
        } catch (SQLException ignored) {
        }

        return constraints;
    }

    public Table getTable(String database, String table) throws SQLException {
        return getTable(database, null, table);
    }

    public Table getTable(String database, String schema, String table) throws SQLException {
        Objects.requireNonNull(table, "table");
        List<Column> columns = listColumns(database, schema, table);
        List<PrimaryKey> primaryKeys = listPrimaryKeys(database, schema, table);
        List<ForeignKey> foreignKeys = listForeignKeys(database, schema, table);
        List<Index> indexes = listIndexes(database, schema, table);

        return new Table(table, "TABLE", columns, primaryKeys, foreignKeys, indexes);
    }

    public static MetadataRepository forConnection(Connection connection) throws SQLException {
        if (connection == null) {
            throw new IllegalArgumentException("connection cannot be null");
        }
        String productName = "";
        try {
            productName = connection.getMetaData().getDatabaseProductName();
        } catch (SQLException ignored) {
        }
        if (productName != null) {
            String lower = productName.toLowerCase();
            if (lower.contains("mysql") || lower.contains("mariadb")) {
                return new MySqlMetadataRepository(connection);
            }
            if (lower.contains("postgres")) {
                return new PostgreSqlMetadataRepository(connection);
            }
        }
        return new MetadataRepository(connection);
    }

    public static MetadataRepository forProvider(DatabaseProvider provider, Connection connection) {
        if (provider != null) {
            return provider.createMetadataRepository(connection);
        }
        try {
            return forConnection(connection);
        } catch (SQLException e) {
            return new MetadataRepository(connection);
        }
    }
}
