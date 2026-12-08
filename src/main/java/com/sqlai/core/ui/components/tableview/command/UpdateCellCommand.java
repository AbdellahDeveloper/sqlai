package com.sqlai.core.ui.components.tableview.command;

import com.sqlai.core.ui.components.tableview.dialect.DatabaseDialectStrategy;
import com.sqlai.core.ui.components.tableview.model.DataColumn;
import com.sqlai.core.ui.components.tableview.model.DataRow;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.List;

public class UpdateCellCommand implements TableCommand {

    private final String tableName;
    private final String schemaName;
    private final DatabaseDialectStrategy dialect;
    private final DataRow row;
    private final DataColumn column;
    private final List<DataColumn> allColumns;
    private final Object oldValue;
    private final Object newValue;

    public UpdateCellCommand(String tableName, String schemaName, DatabaseDialectStrategy dialect,
                             DataRow row, DataColumn column, List<DataColumn> allColumns,
                             Object oldValue, Object newValue) {
        this.tableName = tableName;
        this.schemaName = schemaName;
        this.dialect = dialect;
        this.row = row;
        this.column = column;
        this.allColumns = allColumns;
        this.oldValue = oldValue;
        this.newValue = newValue;
    }

    @Override
    public void execute(Connection conn) throws SQLException {
        StringBuilder sb = new StringBuilder();
        sb.append("UPDATE ").append(dialect.qualifyTable(schemaName, tableName))
          .append(" SET ").append(dialect.quoteIdentifier(column.getName())).append(" = ? WHERE ");

        List<DataColumn> pkColumns = allColumns.stream().filter(DataColumn::isPrimaryKey).toList();
        List<DataColumn> whereColumns = !pkColumns.isEmpty() ? pkColumns : allColumns;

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
            ps.setObject(1, newValue);
            int paramIndex = 2;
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
        row.setValue(column.getIndex(), oldValue);
    }

    @Override
    public String getDescription() {
        return "Update " + column.getName() + " to '" + newValue + "'";
    }
}

