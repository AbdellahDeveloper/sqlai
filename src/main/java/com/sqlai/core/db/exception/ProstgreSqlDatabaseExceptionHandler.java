package com.sqlai.core.db.exception;

public class ProstgreSqlDatabaseExceptionHandler extends PostgreSqlDatabaseExceptionHandler {

    public ProstgreSqlDatabaseExceptionHandler() {
        super();
    }

    public ProstgreSqlDatabaseExceptionHandler(Exception exception) {
        super(exception);
    }
}
