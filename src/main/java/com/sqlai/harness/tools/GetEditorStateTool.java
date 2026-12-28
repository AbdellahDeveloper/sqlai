package com.sqlai.harness.tools;

import dev.langchain4j.agent.tool.ToolSpecification;

public class GetEditorStateTool implements HarnessTool {

    @Override
    public String name() {
        return "get_editor_state";
    }

    @Override
    public ToolSpecification specification() {
        return ToolSpecification.builder()
                .name(name())
                .description("Read the active SQL editor filename, full text, and current selection.")
                .build();
    }

    @Override
    public boolean isWriteTool() {
        return false;
    }

    @Override
    public String execute(String argumentsJson, ToolExecutionContext context) {
        EditorBridge bridge = context.getEditorBridge();
        if (bridge == null) {
            return "No active SQL editor is open.";
        }
        return "active_file: " + bridge.getActiveFileName()
                + "\nselection:\n" + bridge.getSelectedText()
                + "\ncontent:\n" + bridge.getEditorText();
    }
}
