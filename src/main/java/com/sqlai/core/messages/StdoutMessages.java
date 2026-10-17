package com.isoi.sqlstudio.messages;

public class StdoutMessages implements UserMessages {

    @Override
    public void info(String text) {
        System.out.println("[INFO] " + text);
    }

    @Override
    public void success(String text) {
        System.out.println("[OK] " + text);
    }

    @Override
    public void warning(String text) {
        System.out.println("[ATTENTION] " + text);
    }

    @Override
    public void error(String text) {
        System.out.println("[ERREUR] " + text);
    }
}
