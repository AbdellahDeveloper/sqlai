package com.sqlai.harness.tools;

public final class ExplainQueryTool extends ReadQueryTool {
    public ExplainQueryTool() {
        super("explain_query", "Explain one SELECT without running it", true);
    }
}
