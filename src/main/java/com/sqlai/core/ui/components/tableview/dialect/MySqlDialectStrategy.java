package com.sqlai.core.ui.components.tableview.dialect;

public class MySqlDialectStrategy implements DatabaseDialectStrategy {

    @Override
    public String quoteIdentifier(String name) {
        if (name == null || name.isBlank()) {
            return "";
        }
        return "`" + name.replace("`", "``") + "`";
    }
}

