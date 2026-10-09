package com.isoi.sqlstudio.logger;

public class ConsoleLogger implements Logger {

    public static int infoCount;
    public static int errorCount;
    public static int warnCount;

    private ConsoleLogger() {};

    public static void info(String source, String prefix, Object obj) {
        System.out.println("[" + source + "] " + prefix + " " + obj);
    }

    public static void error(String source, String prefix, Object obj) {
        System.err.println("[" + source + "] " + prefix + " " + obj);
    }

    public static void warn(String source, String prefix, Object obj) {
        System.out.println("[" + source + "] " + prefix + " " + obj);
    }

    public static void info(String source, Object obj) {
        info(source, "- INFO (#" + infoCount++ + ")", obj);
    };
    public static void error(String source, Object obj) {
        error(source, "- ERREUR (#" + errorCount++ + ")", obj);
    };
    public static void warn(String source, Object obj) {
        warn(source, "- AVERTISSEMENT (#" + warnCount++ + ")", obj);
    };

}
