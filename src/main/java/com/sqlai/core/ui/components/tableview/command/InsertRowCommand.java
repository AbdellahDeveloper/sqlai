package com.sqlai.core.ui.components.tableview.command;

import com.sqlai.core.ui.components.tableview.dialect.DatabaseDialectStrategy;
import com.sqlai.core.ui.components.tableview.model.DataColumn;
import com.sqlai.core.ui.components.tableview.model.DataRow;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

public class InsertRowCommand implements TableCommand {

    private final String tableName;
    private final String schemaName;
    private final DatabaseDialectStrategy dialect;
    private final DataRow row;
    private final List<DataColumn> columns;
    private final List<DataRow> targetRowsList;

    public InsertRowCommand(String tableName, String schemaName, DatabaseDialectStrategy dialect,
                            DataRow row, List<DataColumn> columns, List<DataRow> targetRowsList) {
        this.tableName = tableName;
        this.schemaName = schemaName;
        this.dialect = dialect;
        this.row = row;
        this.columns = columns;
        this.targetRowsList = targetRowsList;
    }

    @Override
    public void execute(Connection conn) throws SQLException {
        List<DataColumn> insertCols = new ArrayList<>();
        List<Object> insertVals = new ArrayList<>();

        for (DataColumn col : columns) {
            Object val = row.getValue(col.getIndex());
            if (val != null) {
                insertCols.add(col);
                insertVals.add(val);
            }
        }

        if (insertCols.isEmpty()) {
            return;
        }

        StringBuilder sb = new StringBuilder();
        sb.append("INSERT INTO ").append(dialect.qualifyTable(schemaName, tableName)).append(" (");
        for (int i = 0; i < insertCols.size(); i++) {
            if (i > 0) sb.append(", ");
            sb.append(dialect.quoteIdentifier(insertCols.get(i).getName()));
        }
        sb.append(") VALUES (");
        for (int i = 0; i < insertCols.size(); i++) {
            if (i > 0) sb.append(", ");
            sb.append("?");
        }
        sb.append(")");

        try (PreparedStatement ps = conn.prepareStatement(sb.toString())) {
            for (int i = 0; i < insertVals.size(); i++) {
                ps.setObject(i + 1, insertVals.get(i));
            }
            ps.executeUpdate();
        }
        row.commit();
    }

    @Override
    public void undo() {
        targetRowsList.remove(row);
    }

    @Override
    public String getDescription() {
        return "Insert new row";
    }
}

