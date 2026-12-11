package com.sqlai.harness.ui;

import java.util.concurrent.CompletableFuture;

import com.sqlai.harness.policy.ApprovalResponse;
import com.sqlai.harness.risk.RiskAssessment;
import com.sqlai.harness.risk.RiskLevel;

import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;

public class ApprovalCardController {

    @FXML
    private Label titleLabel;

    @FXML
    private Label riskBadgeLabel;

    @FXML
    private Label reasonsLabel;

    @FXML
    private TextArea payloadArea;

    @FXML
    private TextField rejectReasonField;

    @FXML
    private Button approveOnceButton;

    @FXML
    private Button approveSessionButton;

    @FXML
    private Button rejectButton;

    private CompletableFuture<ApprovalResponse> responseFuture;

    public void configure(String toolName, String payload, RiskAssessment risk, CompletableFuture<ApprovalResponse> future) {
        this.responseFuture = future;
        titleLabel.setText("Approval Required: " + toolName);
        payloadArea.setText(payload != null ? payload : "");

        if (risk != null) {
            riskBadgeLabel.setText(risk.level().name());
            reasonsLabel.setText(risk.reasons().isEmpty() ? "" : String.join("; ", risk.reasons()));
            if (risk.level() == RiskLevel.DANGEROUS) {
                approveSessionButton.setDisable(true);
            }
        } else {
            riskBadgeLabel.setText("REVIEW");
            reasonsLabel.setText("");
        }
    }

    @FXML
    private void handleApproveOnce() {
        resolve(ApprovalResponse.approveOnce());
    }

    @FXML
    private void handleApproveSession() {
        resolve(ApprovalResponse.approveForSession());
    }

    @FXML
    private void handleReject() {
        String reason = rejectReasonField.getText();
        resolve(ApprovalResponse.reject(reason != null && !reason.isBlank() ? reason.trim() : "User rejected"));
    }

    private void resolve(ApprovalResponse response) {
        approveOnceButton.setDisable(true);
        approveSessionButton.setDisable(true);
        rejectButton.setDisable(true);
        rejectReasonField.setDisable(true);
        if (responseFuture != null && !responseFuture.isDone()) {
            responseFuture.complete(response);
        }
    }
}
