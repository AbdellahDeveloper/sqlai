package com.sqlai.harness.policy;

import com.sqlai.harness.risk.RiskAssessment;

public record ApprovalVerdict(
        boolean allowed,
        boolean needsApproval,
        RiskAssessment riskAssessment,
        String reason
) {
    public static ApprovalVerdict allowDirectly() {
        return new ApprovalVerdict(true, false, null, null);
    }

    public static ApprovalVerdict requireApproval(RiskAssessment riskAssessment, String reason) {
        return new ApprovalVerdict(true, true, riskAssessment, reason);
    }

    public static ApprovalVerdict deny(String reason) {
        return new ApprovalVerdict(false, false, null, reason);
    }
}
