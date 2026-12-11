package com.sqlai.harness.tools;

public interface EditorBridge {

    String getActiveFileName();

    String getEditorText();

    String getSelectedText();

    void insertSql(String sql);
}
