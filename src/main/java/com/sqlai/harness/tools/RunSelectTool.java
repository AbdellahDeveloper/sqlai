package com.sqlai.harness.tools;

public final class RunSelectTool extends ReadQueryTool {
    public RunSelectTool() {
        super("run_select", "Run one read-only SELECT with a row limit and timeout", false);
    }
}
