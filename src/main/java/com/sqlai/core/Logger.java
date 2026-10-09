package com.isoi.sqlstudio.logger;

public interface Logger {
    public static void info(String source, String prefix, Object obj) {};
    public static void error(String source, String prefix, Object obj) {};
    public static void warn(String source, String prefix, Object obj) {};

    public static void info(String source, Object obj) {};
    public static void error(String source, Object obj) {};
    public static void warn(String source, Object obj) {};
}
