package com.sqlai.harness.agents;

import java.util.Objects;

import com.sqlai.harness.model.HarnessConfig;
import com.sqlai.harness.model.HarnessType;
import com.sqlai.harness.policy.ApprovalPolicy;
import com.sqlai.harness.policy.SessionApprovalRegistry;
import com.sqlai.harness.tools.ToolRegistry;

public class HarnessFactory {

    private final ToolRegistry toolRegistry;
    private final ApprovalPolicy approvalPolicy;
    private final SessionApprovalRegistry sessionApprovalRegistry;

    public HarnessFactory(
            ToolRegistry toolRegistry,
            ApprovalPolicy approvalPolicy,
            SessionApprovalRegistry sessionApprovalRegistry
    ) {
        this.toolRegistry = Objects.requireNonNull(toolRegistry, "Tool registry cannot be null");
        this.approvalPolicy = Objects.requireNonNull(approvalPolicy, "Approval policy cannot be null");
        this.sessionApprovalRegistry = Objects.requireNonNull(sessionApprovalRegistry, "Session registry cannot be null");
    }

    public AgentHarness create(HarnessConfig harnessConfig) {
        if (harnessConfig == null || harnessConfig.getType() == HarnessType.LANGCHAIN4J) {
            return new LangChain4jAgentHarness(toolRegistry, approvalPolicy, sessionApprovalRegistry);
        }
        return new OpenCodeHarness();
    }
}
