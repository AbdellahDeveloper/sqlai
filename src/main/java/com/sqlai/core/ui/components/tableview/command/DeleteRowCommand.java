package com.sqlai.core.ui.components.tableview.command;

import com.sqlai.core.ui.components.tableview.dialect.DatabaseDialectStrategy;
import com.sqlai.core.ui.components.tableview.model.DataColumn;
import com.sqlai.core.ui.components.tableview.model.DataRow;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.List;

public class DeleteRowCommand implements TableCommand {

    private final String tableName;
    private final String schemaName;
    private final DatabaseDialectStrategy dialect;
    private final DataRow row;
    private final List<DataColumn> columns;
    private final List<DataRow> targetRowsList;
    private final int originalIndex;

    public DeleteRowCommand(String tableName, String schemaName, DatabaseDialectStrategy dialect,
                            DataRow row, List<DataColumn> columns, List<DataRow> targetRowsList) {
        this.tableName = tableName;
        this.schemaName = schemaName;
        this.dialect = dialect;
        this.row = row;
        this.columns = columns;
        this.targetRowsList = targetRowsList;
        this.originalIndex = targetRowsList.indexOf(row);
    }

    @Override
    public void execute(Connection conn) throws SQLException {
        if (row.isNewRow()) {
            return;
        }

        StringBuilder sb = new StringBuilder();
        sb.append("DELETE FROM ").append(dialect.qualifyTable(schemaName, tableName)).append(" WHERE ");

        List<DataColumn> pkColumns = columns.stream().filter(DataColumn::isPrimaryKey).toList();
        List<DataColumn> whereColumns = !pkColumns.isEmpty() ? pkColumns : columns;

        for (int i = 0; i < whereColumns.size(); i++) {
            if (i > 0) sb.append(" AND ");
            sb.append(dialect.quoteIdentifier(whereColumns.get(i).getName()));
            Object origVal = row.getOriginalValue(whereColumns.get(i).getIndex());
            if (origVal == null) {
                sb.append(" IS NULL");
            } else {
                sb.append(" = ?");
            }
        }

        try (PreparedStatement ps = conn.prepareStatement(sb.toString())) {
            int paramIndex = 1;
            for (DataColumn wc : whereColumns) {
                Object origVal = row.getOriginalValue(wc.getIndex());
                if (origVal != null) {
                    ps.setObject(paramIndex++, origVal);
                }
            }
            ps.executeUpdate();
        }
    }

    @Override
    public void undo() {
        if (!targetRowsList.contains(row)) {
            int idx = Math.min(originalIndex, targetRowsList.size());
            if (idx >= 0) {
                targetRowsList.add(idx, row);
            } else {
                targetRowsList.add(row);
            }
        }
        row.setDeleted(false);
    }

    @Override
    public String getDescription() {
        return "Delete row #" + (row.getRowIndex() + 1);
    }
}

