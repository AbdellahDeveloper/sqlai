package com.sqlai.harness.agents;

import java.util.concurrent.CompletableFuture;

import com.sqlai.harness.policy.ApprovalResponse;
import com.sqlai.harness.risk.RiskAssessment;

@FunctionalInterface
public interface ApprovalHandler {

    CompletableFuture<ApprovalResponse> requestApproval(
            String approvalId,
            String toolName,
            String payload,
            RiskAssessment riskAssessment
    );
}
