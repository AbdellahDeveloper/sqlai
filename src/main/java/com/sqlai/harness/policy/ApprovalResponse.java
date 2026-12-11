package com.sqlai.harness.policy;

public record ApprovalResponse(
        ApprovalDecision decision,
        String editedPayload,
        String rejectionReason
) {
    public static ApprovalResponse approveOnce() {
        return new ApprovalResponse(ApprovalDecision.APPROVE_ONCE, null, null);
    }

    public static ApprovalResponse approveForSession() {
        return new ApprovalResponse(ApprovalDecision.APPROVE_FOR_SESSION, null, null);
    }

    public static ApprovalResponse reject(String reason) {
        return new ApprovalResponse(ApprovalDecision.REJECT, null, reason != null ? reason : "User rejected");
    }
}
