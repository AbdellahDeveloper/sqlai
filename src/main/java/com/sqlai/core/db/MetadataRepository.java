package main.java.com.sqlai.core.db;

import main.java.com.sqlai.core.model.ColumnInfo;
import main.java.com.sqlai.core.model.ForeignKeyInfo;
import main.java.com.sqlai.core.model.TableInfo;

import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.*;

public class MetadataRepository {
    private final Connection conn;
    private static final Set<String> SYSTEM_DATABASES = Set.of("sys", "mysql", "information_schema", "performance_schema"); // MYSQL uniquement

    public MetadataRepository(Connection conn) {
        this.conn = conn;
    }

    private DatabaseMetaData meta() throws SQLException {
        return conn.getMetaData();
    }

    public List<String> listDatabases(boolean includeSystems) throws SQLException {
        DatabaseMetaData dbMeta = meta();
        List<String> databases = new ArrayList<>();

        try (ResultSet databasesSet = dbMeta.getCatalogs()) {

            while (databasesSet.next()) {
                String databaseName = databasesSet.getString("TABLE_CAT");
                if (!includeSystems && SYSTEM_DATABASES.contains(databaseName))
                    continue;

                databases.add(databaseName);
            }
        }

        databases.sort(String.CASE_INSENSITIVE_ORDER);
        return databases;

    }

    public List<TableInfo> listTables(String database) throws SQLException {
        Objects.requireNonNull(database, "database");
        DatabaseMetaData dbMeta = meta();
        List<TableInfo> tables = new ArrayList<>();

        try (ResultSet rs = dbMeta.getTables(database, null, "%", new String[] {"TABLE", "VIEW"})) {

            while (rs.next()) {
                tables.add(new TableInfo(rs.getString("TABLE_NAME"), rs.getString("TABLE_TYPE")));
            }
        }

        return tables;
    }

    private static String escapePattern(String value, String escape) {
        return value.replace(escape, escape + escape)
                .replace("_", escape + "_")
                .replace("%", escape + "%");
    }

    public List<ColumnInfo> listColumns(String database, String table) throws SQLException {
        Objects.requireNonNull(table, "table");
        Objects.requireNonNull(database, "database");
        DatabaseMetaData dbMeta = meta();
        List<ColumnInfo> columns = new ArrayList<>();
        Set<String> primaryKeys = new HashSet<>();
        String escape = dbMeta.getSearchStringEscape();

        try (ResultSet primaryKeysSet = dbMeta.getPrimaryKeys(database, null, table)) {

            while (primaryKeysSet.next()) {
                primaryKeys.add(primaryKeysSet.getString("COLUMN_NAME"));
            }
        }

        try (ResultSet columnsSet = dbMeta.getColumns(database, null, escapePattern(table, escape), "%")) {
            while (columnsSet.next()) {
                String columnName = columnsSet.getString("COLUMN_NAME");
                String columnType = columnsSet.getString("TYPE_NAME");
                int columnSize = columnsSet.getInt("COLUMN_SIZE");

                boolean isPrimary = primaryKeys.contains(columnName);
                boolean isNullable = "YES".equals(columnsSet.getString("IS_NULLABLE"));
                boolean isAutoIncrement = "YES".equals(columnsSet.getString("IS_AUTOINCREMENT"));

                columns.add(new ColumnInfo(columnName, columnType, columnSize, isNullable, isPrimary, isAutoIncrement));
            }
        }

        return columns;
    }

    public List<ForeignKeyInfo> listForeignKeys(String database, String table) throws SQLException {
        Objects.requireNonNull(table, "table");
        Objects.requireNonNull(database, "database");
        DatabaseMetaData dbMeta = meta();
        List<ForeignKeyInfo> foreignKeys = new ArrayList<>();

        try (ResultSet foreignKeysSet = dbMeta.getImportedKeys(database, null, table)) {

            while (foreignKeysSet.next()) {
                String columnName = foreignKeysSet.getString("FKCOLUMN_NAME");
                String foreignKeyName = foreignKeysSet.getString("FK_NAME");
                String referencedTable = foreignKeysSet.getString("PKTABLE_NAME");
                String referencedColumn = foreignKeysSet.getString("PKCOLUMN_NAME");

                foreignKeys.add(new ForeignKeyInfo(foreignKeyName, columnName, referencedTable, referencedColumn));
            }
        }

        return foreignKeys;
    }
}
