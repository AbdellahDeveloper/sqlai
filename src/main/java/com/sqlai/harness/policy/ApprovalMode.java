package com.sqlai.harness.policy;

import com.sqlai.harness.risk.RiskAssessment;
import com.sqlai.harness.risk.RiskLevel;

import java.util.List;

public enum ApprovalMode {
    FULL("Full Mode - No Approval Required", "Run allowed tools, send web queries and commit changes without asking. Plan stays read-only."),
    ALWAYS("Always Approve", "Ask before every tool call and before committing database changes."),
    DESTRUCTIVE("Approve Destructive Only", "Ask for high-risk SQL, unavailable risk checks and file replacements. Other actions, web searches and commits run automatically.");

    private final String label;
    private final String description;

    ApprovalMode(String label, String description) {
        this.label = label;
        this.description = description;
    }

    public String description() {
        return description;
    }

    public ApprovalVerdict apply(ApprovalVerdict verdict, boolean replacesFile) {
        if (!verdict.allowed()) {
            return verdict;
        }
        return switch (this) {
            case FULL -> ApprovalVerdict.allowDirectly();
            case ALWAYS -> verdict.needsApproval() ? verdict
                    : ApprovalVerdict.requireApproval(RiskAssessment.normal(List.of()), "Review tool call");
            case DESTRUCTIVE -> {
                if (replacesFile) {
                    String warning = "This action can overwrite an existing SQL script.";
                    yield ApprovalVerdict.requireApproval(RiskAssessment.dangerous(warning, List.of()), warning);
                }
                yield verdict.riskAssessment() != null && verdict.riskAssessment().level() == RiskLevel.DANGEROUS
                        ? verdict : ApprovalVerdict.allowDirectly();
            }
        };
    }

    @Override
    public String toString() {
        return label;
    }
}
