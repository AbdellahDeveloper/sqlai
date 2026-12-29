package com.sqlai.harness.policy;

public interface ApprovalPolicy {

    ApprovalVerdict evaluate(AgentMode mode, String toolName, boolean isWriteTool, String sqlPayload);
}
