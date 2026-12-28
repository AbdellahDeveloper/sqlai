package com.sqlai.harness.ui;

import java.util.concurrent.CompletableFuture;

import com.sqlai.harness.policy.ApprovalResponse;
import com.sqlai.harness.risk.RiskAssessment;
import com.sqlai.harness.risk.RiskLevel;

import javafx.fxml.FXML;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.layout.VBox;
import javafx.application.Platform;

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
    private VBox approvalRoot;

    @FXML
    private Label queryLabel;

    @FXML
    private AgentButton approveOnceButton;

    @FXML
    private AgentButton rejectButton;

    private CompletableFuture<ApprovalResponse> responseFuture;

    public void configure(String toolName, String payload, RiskAssessment risk, CompletableFuture<ApprovalResponse> future) {
        this.responseFuture = future;
        if ("commit_transaction".equals(toolName)) {
            approveOnceButton.setText("Commit");
            approveOnceButton.setHint("Commit the pending database changes");
            rejectButton.setText("Roll back");
            rejectButton.setIcon("fas-undo");
            rejectButton.setHint("Roll back the pending database changes");
        }
        future.whenComplete((response, error) -> {
            if (Platform.isFxApplicationThread()) {
                dismiss();
            } else {
                Platform.runLater(this::dismiss);
            }
        });
        boolean search = com.sqlai.harness.tools.WebSearchTool.NAME.equals(toolName);
        titleLabel.setText("commit_transaction".equals(toolName) ? "Commit changes?" : "Allow " + toolName + "?");
        titleLabel.setManaged(!search);
        titleLabel.setVisible(!search);
        titleLabel.getParent().setManaged(!search);
        queryLabel.setManaged(search);
        queryLabel.setVisible(search);
        payloadArea.setManaged(!search);
        payloadArea.setVisible(!search);
        if (search) {
            queryLabel.setText(payload);
            approveOnceButton.setText("Search");
            approveOnceButton.setIcon("fas-search");
            approveOnceButton.setHint("Send this search query");
        } else {
            payloadArea.setText(payload);
        }
        boolean dangerous = risk != null && risk.level() == RiskLevel.DANGEROUS;
        riskBadgeLabel.setManaged(dangerous);
        riskBadgeLabel.setVisible(dangerous);
        if (risk != null) {
            riskBadgeLabel.setText("High risk");
            reasonsLabel.setText(risk.reasons().isEmpty() ? "" : String.join("\n", risk.reasons()) + (risk.affectedTables().isEmpty() ? "" : "\nTables: " + String.join(", ", risk.affectedTables())));
        } else {
            reasonsLabel.setText("");
        }
    }

    @FXML
    private void handleApproveOnce() {
        resolve(ApprovalResponse.approveOnce());
    }

    @FXML
    private void handleReject() {
        resolve(ApprovalResponse.reject(null));
    }

    private void dismiss() {
        if (approvalRoot.getParent() instanceof VBox container) {
            container.getChildren().remove(approvalRoot);
        }
    }

    private void resolve(ApprovalResponse response) {
        responseFuture.complete(response);
    }
}
