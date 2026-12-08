package com.sqlai.core.ui.components.tableview.dialect;

public class DefaultDialectStrategy implements DatabaseDialectStrategy {

    @Override
    public String quoteIdentifier(String name) {
        if (name == null || name.isBlank()) {
            return "";
        }
        return "\"" + name.replace("\"", "\"\"") + "\"";
    }
}

