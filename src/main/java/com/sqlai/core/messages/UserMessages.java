package com.isoi.sqlstudio.messages;

public interface UserMessages {
    void info(String text);
    void success(String text);
    void warning(String text);
    void error(String text);
}
