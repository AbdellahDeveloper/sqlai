package com.sqlai.core.ui.components.tableview.service;

import java.sql.Connection;
import java.sql.SQLException;

@FunctionalInterface
public interface ConnectionSupplier {
    Connection getConnection() throws SQLException;
}

