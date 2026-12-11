package com.sqlai.harness.ui;

import javafx.fxml.FXML;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;

public class MessageItemController {

    @FXML
    private VBox cardRoot;

    @FXML
    private Label roleLabel;

    @FXML
    private Label metaLabel;

    @FXML
    private Label bodyLabel;

    public void setContent(String role, String meta, String body, String styleClass) {
        roleLabel.setText(role != null ? role : "");
        metaLabel.setText(meta != null ? meta : "");
        bodyLabel.setText(body != null ? body : "");
        cardRoot.getStyleClass().removeAll("msg-card-user", "msg-card-assistant", "msg-card-tool", "msg-card-error");
        if (styleClass != null && !styleClass.isBlank()) {
            cardRoot.getStyleClass().add(styleClass);
        }
    }

    public void appendBody(String token) {
        if (token != null) {
            bodyLabel.setText(bodyLabel.getText() + token);
        }
    }

    public void setMeta(String meta) {
        metaLabel.setText(meta != null ? meta : "");
    }
}
