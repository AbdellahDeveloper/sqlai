package com.sqlai.harness.tools;

public interface EditorBridge {

    ScriptReview review();

    void preview(ScriptReview.Change change);

    void resolve(ScriptReview.Change change, boolean accept) throws java.io.IOException;

    String getActiveFileName();

    String getEditorText();

    String getSelectedText();

    void insertSql(String sql);

    void scriptSaved(java.nio.file.Path directory);

    void showResult(com.sqlai.core.ui.components.tableview.model.QueryResult result);
}
