package com.sqlai.core.db.exception;

public interface IDatabaseExceptionHandler {
    void show(Exception e);
    void show();
    String getMessage(Exception e);
    String getMessage();
}
