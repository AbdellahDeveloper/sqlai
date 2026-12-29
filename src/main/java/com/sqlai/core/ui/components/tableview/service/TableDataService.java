package com.sqlai.core.ui.components.tableview.service;

import com.sqlai.core.db.ConnectionScope;
import com.sqlai.core.ui.components.tableview.dialect.DatabaseDialectStrategy;
import com.sqlai.core.ui.components.tableview.model.*;

import java.sql.*;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class TableDataService implements AutoCloseable {
    private final ConnectionScope connections = new ConnectionScope();

    private final ConnectionSupplier connectionSupplier;
    private final ExecutorService executor = Executors.newFixedThreadPool(2, r -> {
        Thread t = new Thread(r, "table-data-worker");
        t.setDaemon(true);
        return t;
    });

    public TableDataService(ConnectionSupplier connectionSupplier) {
        this.connectionSupplier = connectionSupplier;
    }

    @Override
    public void close() {
        executor.shutdown();
        connections.close();
    }

    public CompletableFuture<QueryResult> fetchData(DataQueryRequest request, DatabaseDialectStrategy dialect) {
        return CompletableFuture.supplyAsync(() -> {
            if (executor.isShutdown()) throw new java.util.concurrent.CancellationException();
            try (var lease = connections.track(connectionSupplier.getConnection())) {
                Connection conn = lease.connection();
                Set<String> pkNames = getPrimaryKeyNames(conn, request.getSchemaName(), request.getTableName());

                long startTime = System.currentTimeMillis();
                String sql = dialect.buildSelectQuery(request);

                QueryResult partial;
                try (Statement stmt = conn.createStatement()) {
                    long queryStart = System.currentTimeMillis();
                    try (ResultSet rs = stmt.executeQuery(sql)) {
                        long queryTime = System.currentTimeMillis() - queryStart;
                        partial = readResultSet(rs, pkNames, queryTime, startTime);
                    }
                }

                long totalFetchTime = System.currentTimeMillis() - startTime;

                int totalCount = partial.rows().size();
                try {
                    String countSql = dialect.buildCountQuery(request);
                    try (Statement countStmt = conn.createStatement();
                         ResultSet countRs = countStmt.executeQuery(countSql)) {
                        if (countRs.next()) {
                            totalCount = countRs.getInt(1);
                        }
                    }
                } catch (SQLException ignored) {
                }

                return new QueryResult(partial.columns(), partial.rows(), totalCount, partial.queryTimeMs(), totalFetchTime);
            } catch (SQLException e) {
                throw new RuntimeException(e);
            }
        }, executor);
    }

    public static QueryResult readResultSet(ResultSet rs, Set<String> pkNames, long queryTimeMs, long fetchStartTimeMs) throws SQLException {
        List<DataColumn> columns = new ArrayList<>();
        List<DataRow> rows = new ArrayList<>();
        ResultSetMetaData md = rs.getMetaData();
        int colCount = md.getColumnCount();

        for (int i = 1; i <= colCount; i++) {
            String colName = md.getColumnLabel(i);
            String typeName = md.getColumnTypeName(i);
            int sqlType = md.getColumnType(i);
            boolean isNullable = md.isNullable(i) != ResultSetMetaData.columnNoNulls;
            boolean isAutoIncrement = false;
            try {
                isAutoIncrement = md.isAutoIncrement(i);
            } catch (SQLException ignored) {
            }
            boolean isPk = pkNames != null && pkNames.contains(colName.toLowerCase());

            ColumnTypeCategory cat = ColumnTypeCategory.fromSqlType(sqlType, typeName);
            columns.add(new DataColumn(i - 1, colName, typeName, cat, isPk, isNullable, isAutoIncrement));
        }

        int rowIndex = 0;
        while (rs.next()) {
            List<Object> values = new ArrayList<>(colCount);
            for (int i = 1; i <= colCount; i++) {
                values.add(rs.getObject(i));
            }
            rows.add(new DataRow(rowIndex++, values));
        }

        long fetchTimeMs = System.currentTimeMillis() - fetchStartTimeMs;
        return new QueryResult(columns, rows, rows.size(), queryTimeMs, fetchTimeMs);
    }

    private Set<String> getPrimaryKeyNames(Connection conn, String schema, String table) {
        Set<String> pks = new HashSet<>();
        try {
            DatabaseMetaData meta = conn.getMetaData();
            readPrimaryKeys(meta, null, schema, table, pks);
            if (pks.isEmpty() && schema != null && !schema.isBlank()) {
                readPrimaryKeys(meta, schema, null, table, pks);
            }
        } catch (SQLException ignored) {
        }
        return pks;
    }

    private void readPrimaryKeys(DatabaseMetaData meta, String catalog, String schema, String table, Set<String> pks) {
        try (ResultSet rs = meta.getPrimaryKeys(catalog, schema, table)) {
            while (rs.next()) {
                String col = rs.getString("COLUMN_NAME");
                if (col != null) {
                    pks.add(col.toLowerCase());
                }
            }
        } catch (SQLException ignored) {
        }
    }
}

