package com.sqlai.core.db;

import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Set;

import com.sqlai.core.db.model.Column;
import com.sqlai.core.db.model.Constraint;
import com.sqlai.core.db.model.ForeignKey;
import com.sqlai.core.db.model.Index;
import com.sqlai.core.db.model.PrimaryKey;
import com.sqlai.core.db.model.Table;

public class PostgreSqlMetadataRepository extends MetadataRepository {

    private static final Set<String> POSTGRES_SYSTEM_DATABASES = Set.of(
            "template0",
            "template1",
            "rdsadmin",
            "azure_sys");

    private static final Set<String> POSTGRES_SYSTEM_SCHEMAS = Set.of(
            "pg_catalog",
            "information_schema",
            "pg_toast");

    public PostgreSqlMetadataRepository(Connection conn) {
        super(conn, POSTGRES_SYSTEM_DATABASES, POSTGRES_SYSTEM_SCHEMAS);
    }

    @Override
    public boolean isSystemSchema(String name) {
        if (name == null)
            return false;
        String lower = name.toLowerCase();
        if (lower.startsWith("pg_"))
            return true;
        return super.isSystemSchema(name);
    }

    @Override
    public String getCurrentSchema() {
        try {
            String schema = conn.getSchema();
            if (schema != null && !schema.isBlank()) {
                return schema;
            }
        } catch (SQLException | AbstractMethodError ignored) {
        }
        return "public";
    }

    @Override
    public boolean supportsSchemas() {
        return true;
    }

    protected String resolveCatalog(String database) {
        if (database != null && !database.isBlank()) {
            return database;
        }
        try {
            return conn.getCatalog();
        } catch (SQLException ignored) {
            return null;
        }
    }

    @Override
    public List<Table> listTables(String database, String schema, String[] types) throws SQLException {
        String catalog = resolveCatalog(database);
        DatabaseMetaData dbMeta = meta();
        List<Table> tables = new ArrayList<>();

        try (ResultSet rs = dbMeta.getTables(catalog, schema, "%",
                types != null ? types : new String[] { "TABLE", "VIEW" })) {
            while (rs.next()) {
                String tableCat = rs.getString("TABLE_CAT");
                String tableSchem = rs.getString("TABLE_SCHEM");
                if (schema == null && isSystemSchema(tableSchem)) {
                    continue;
                }
                String effectiveSchema = (tableSchem != null && !tableSchem.isBlank()) ? tableSchem : tableCat;
                tables.add(new Table(rs.getString("TABLE_NAME"), rs.getString("TABLE_TYPE"), effectiveSchema));
            }
        }

        tables.sort(Comparator.comparing(Table::name, String.CASE_INSENSITIVE_ORDER));
        return tables;
    }

    @Override
    public List<PrimaryKey> listPrimaryKeys(String database, String schema, String table) throws SQLException {
        Objects.requireNonNull(table, "table");
        String catalog = resolveCatalog(database);
        return super.listPrimaryKeys(catalog, schema, table);
    }

    @Override
    public List<Column> listColumns(String database, String schema, String table) throws SQLException {
        Objects.requireNonNull(table, "table");
        String catalog = resolveCatalog(database);
        return super.listColumns(catalog, schema, table);
    }

    @Override
    public List<ForeignKey> listForeignKeys(String database, String schema, String table) throws SQLException {
        Objects.requireNonNull(table, "table");
        String catalog = resolveCatalog(database);
        return super.listForeignKeys(catalog, schema, table);
    }

    @Override
    public List<ForeignKey> listExportedKeys(String database, String schema, String table) throws SQLException {
        Objects.requireNonNull(table, "table");
        String catalog = resolveCatalog(database);
        return super.listExportedKeys(catalog, schema, table);
    }

    @Override
    public List<Index> listIndexes(String database, String schema, String table) throws SQLException {
        Objects.requireNonNull(table, "table");
        String catalog = resolveCatalog(database);
        return super.listIndexes(catalog, schema, table);
    }

    @Override
    public List<Constraint> listConstraints(String database, String schema, String table) throws SQLException {
        Objects.requireNonNull(table, "table");
        String catalog = resolveCatalog(database);
        return super.listConstraints(catalog, schema, table);
    }
}
