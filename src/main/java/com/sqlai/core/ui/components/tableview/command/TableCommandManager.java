package com.sqlai.core.ui.components.tableview.command;

import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class TableCommandManager {

    private final List<TableCommand> pendingCommands = new ArrayList<>();
    private final BooleanProperty dirtyProperty = new SimpleBooleanProperty(false);

    public void addCommand(TableCommand command) {
        if (command != null) {
            pendingCommands.add(command);
            dirtyProperty.set(true);
        }
    }

    public List<TableCommand> getPendingCommands() {
        return Collections.unmodifiableList(pendingCommands);
    }

    public BooleanProperty dirtyProperty() {
        return dirtyProperty;
    }

    public boolean isDirty() {
        return dirtyProperty.get();
    }

    public void commitAll(Connection conn) throws SQLException {
        boolean autoCommit = conn.getAutoCommit();
        try {
            conn.setAutoCommit(false);
            for (TableCommand cmd : pendingCommands) {
                cmd.execute(conn);
            }
            conn.commit();
            pendingCommands.clear();
            dirtyProperty.set(false);
        } catch (SQLException ex) {
            conn.rollback();
            throw ex;
        } finally {
            conn.setAutoCommit(autoCommit);
        }
    }

    public void rollbackAll() {
        for (int i = pendingCommands.size() - 1; i >= 0; i--) {
            pendingCommands.get(i).undo();
        }
        pendingCommands.clear();
        dirtyProperty.set(false);
    }

    public void clear() {
        pendingCommands.clear();
        dirtyProperty.set(false);
    }
}

