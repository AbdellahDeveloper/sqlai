package com.sqlai.core.ui.components.tableview.export;

public enum ExportFormat {
    CSV("CSV (*.csv)", ".csv"),
    JSON("JSON (*.json)", ".json"),
    SQL_INSERT("SQL INSERT (*.sql)", ".sql"),
    TSV("TSV / Clipboard (*.tsv)", ".tsv");

    private final String description;
    private final String extension;

    ExportFormat(String description, String extension) {
        this.description = description;
        this.extension = extension;
    }

    public String getDescription() {
        return description;
    }

    public String getExtension() {
        return extension;
    }
}

