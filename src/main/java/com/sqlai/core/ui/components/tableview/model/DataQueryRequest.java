package com.sqlai.core.ui.components.tableview.model;

public class DataQueryRequest {

    private final String tableName;
    private final String schemaName;
    private final String filterExpression;
    private final String sortColumn;
    private final boolean sortAscending;
    private final int limit;
    private final int offset;

    private DataQueryRequest(Builder builder) {
        this.tableName = builder.tableName;
        this.schemaName = builder.schemaName;
        this.filterExpression = builder.filterExpression;
        this.sortColumn = builder.sortColumn;
        this.sortAscending = builder.sortAscending;
        this.limit = builder.limit;
        this.offset = builder.offset;
    }

    public static Builder builder() {
        return new Builder();
    }

    public String getTableName() {
        return tableName;
    }

    public String getSchemaName() {
        return schemaName;
    }

    public String getFilterExpression() {
        return filterExpression;
    }

    public String getSortColumn() {
        return sortColumn;
    }

    public boolean isSortAscending() {
        return sortAscending;
    }

    public int getLimit() {
        return limit;
    }

    public int getOffset() {
        return offset;
    }

    public static class Builder {
        private String tableName;
        private String schemaName;
        private String filterExpression;
        private String sortColumn;
        private boolean sortAscending = true;
        private int limit = 200;
        private int offset = 0;

        public Builder tableName(String tableName) {
            this.tableName = tableName;
            return this;
        }

        public Builder schemaName(String schemaName) {
            this.schemaName = schemaName;
            return this;
        }

        public Builder filterExpression(String filterExpression) {
            this.filterExpression = filterExpression;
            return this;
        }

        public Builder sortColumn(String sortColumn) {
            this.sortColumn = sortColumn;
            return this;
        }

        public Builder sortAscending(boolean sortAscending) {
            this.sortAscending = sortAscending;
            return this;
        }

        public Builder limit(int limit) {
            this.limit = limit;
            return this;
        }

        public Builder offset(int offset) {
            this.offset = offset;
            return this;
        }

        public DataQueryRequest build() {
            return new DataQueryRequest(this);
        }
    }
}

