package com.sqlai.harness.policy;

import java.util.List;
import java.util.Objects;

import com.sqlai.harness.risk.RiskAssessment;
import com.sqlai.harness.risk.RiskClassifier;
import com.sqlai.harness.risk.RiskLevel;

public class DefaultApprovalPolicy implements ApprovalPolicy {

    private final RiskClassifier riskClassifier;
    private final SessionApprovalRegistry sessionApprovalRegistry;

    public DefaultApprovalPolicy(RiskClassifier riskClassifier, SessionApprovalRegistry sessionApprovalRegistry) {
        this.riskClassifier = Objects.requireNonNull(riskClassifier, "Risk classifier cannot be null");
        this.sessionApprovalRegistry = Objects.requireNonNull(sessionApprovalRegistry, "Session registry cannot be null");
    }

    @Override
    public ApprovalVerdict evaluate(AgentMode mode, String toolName, boolean isWriteTool, String sqlPayload) {
        AgentMode effectiveMode = mode != null ? mode : AgentMode.PLAN;

        if (effectiveMode == AgentMode.PLAN && isWriteTool) {
            return ApprovalVerdict.deny("Tool '" + toolName + "' is disabled in Plan mode (read-only)");
        }

        if (!isWriteTool) {
            if (sqlPayload != null && !sqlPayload.isBlank()) {
                RiskAssessment assessment = riskClassifier.classify(sqlPayload);
                if (assessment.level() != RiskLevel.NORMAL) {
                    return ApprovalVerdict.deny("Read-only query tool rejected non-SELECT SQL: " + String.join("; ", assessment.reasons()));
                }
            }
            return ApprovalVerdict.allowDirectly();
        }

        RiskAssessment assessment = (sqlPayload != null && !sqlPayload.isBlank())
                ? riskClassifier.classify(sqlPayload)
                : RiskAssessment.needsReview("Write action '" + toolName + "' modifies workspace or database", List.of());

        if (assessment.level() != RiskLevel.DANGEROUS && sessionApprovalRegistry.isApprovedForSession(toolName)) {
            return ApprovalVerdict.allowDirectly();
        }

        String reason = assessment.reasons().isEmpty()
                ? "Action '" + toolName + "' requires approval"
                : String.join("; ", assessment.reasons());
        return ApprovalVerdict.requireApproval(assessment, reason);
    }
}
