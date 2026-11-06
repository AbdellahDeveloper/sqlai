package com.sqlai.core.ui.components.tableview.command;

import java.sql.Connection;
import java.sql.SQLException;

public interface TableCommand {

    void execute(Connection conn) throws SQLException;

    void undo();

    String getDescription();
}

