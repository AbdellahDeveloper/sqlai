package com.sqlai.harness.ui;

import javafx.fxml.FXML;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import java.util.regex.Pattern;
import javafx.scene.layout.VBox;
import one.jpro.platform.mdfx.MarkdownView;

public class MessageItemController {

    @FXML
    private VBox cardRoot;

    @FXML
    private Label roleLabel;

    @FXML
    private Label metaLabel;

    @FXML
    private Label bodyLabel;

    private final VBox formatted = new VBox(6);
    private static final Pattern MARKUP = Pattern.compile("(?m)(?:^\\s*(?:[#>+~-]|\\d+\\.)|[*_\\x60\\[|<\\\\]|https?://|  $)");
    private static final Pattern FENCE = Pattern.compile("(?ms)^```([^\\n]*)\\n(.*?)^```[ \\t]*$");
    private final StringBuilder rawBody = new StringBuilder();

    @FXML
    private void initialize() {
        formatted.getStyleClass().add("agent-markdown-view");
        formatted.setVisible(false);
        formatted.setManaged(false);
        cardRoot.getChildren().add(formatted);
    }

    public void setContent(String role, String meta, String body, String styleClass) {
        roleLabel.setText(role != null ? role : "");
        roleLabel.setManaged(!roleLabel.getText().isBlank());
        roleLabel.setVisible(roleLabel.isManaged());
        metaLabel.setText(meta != null ? meta : "");
        rawBody.setLength(0);
        if (body != null) {
            rawBody.append(body);
        }

        cardRoot.getStyleClass().removeAll("msg-card-user", "msg-card-assistant", "msg-card-tool", "msg-card-error");
        if (styleClass != null && !styleClass.isBlank()) {
            cardRoot.getStyleClass().add(styleClass);
        }

        if ("msg-card-assistant".equals(styleClass)) {
            finish(rawBody.toString());
        } else {
            formatted.setVisible(false);
            formatted.setManaged(false);
            bodyLabel.setVisible(true);
            bodyLabel.setManaged(true);
            bodyLabel.setText(rawBody.toString());
        }
    }

    public void appendBody(String token) {
        rawBody.append(token);
        formatted.setManaged(false);
        formatted.setVisible(false);
        bodyLabel.setVisible(true);
        bodyLabel.setManaged(true);
        bodyLabel.setText(rawBody.toString());
    }

    public void finish(String body) {
        rawBody.setLength(0);
        rawBody.append(body);
        bodyLabel.setManaged(false);
        bodyLabel.setVisible(false);
        formatted.setManaged(true);
        formatted.setVisible(true);
        formatted.getChildren().clear();
        var blocks = FENCE.matcher(body);
        int start = 0;
        while (blocks.find()) {
            markdown(body.substring(start, blocks.start()));
            String code = blocks.group(2).stripTrailing();
            var area = new TextArea(code);
            area.setEditable(false);
            area.setMinWidth(0);
            area.setPrefRowCount(Math.clamp(code.lines().count(), 2, 12));
            area.getStyleClass().add("approval-sql");
            var button = new AgentButton("fas-copy", "Copy " + (blocks.group(1).strip().equalsIgnoreCase("sql") ? "SQL" : "code"));
            button.setOnAction(event -> copy(code));
            formatted.getChildren().addAll(area, button);
            start = blocks.end();
        }
        markdown(body.substring(start));
    }

    public void showSources(java.util.List<String> sources) {
        if (sources.isEmpty()) {
            return;
        }
        var links = new VBox(3);
        for (var source : sources) {
            try {
                var uri = java.net.URI.create(source);
                if (uri.getHost() == null || uri.getUserInfo() != null
                        || !("https".equals(uri.getScheme()) || "http".equals(uri.getScheme()))) {
                    continue;
                }
                var link = new javafx.scene.control.Hyperlink(source);
                link.setWrapText(true);
                link.setTooltip(new javafx.scene.control.Tooltip(source));
                link.setOnAction(event -> {
                    try {
                        java.awt.Desktop.getDesktop().browse(uri);
                    } catch (Exception e) {
                        link.setText("Could not open " + source);
                    }
                });
                links.getChildren().add(link);
            } catch (IllegalArgumentException ignored) {
            }
        }
        if (!links.getChildren().isEmpty()) {
            var pane = new javafx.scene.control.TitledPane("Search sources (" + links.getChildren().size() + ")", links);
            pane.setExpanded(false);
            formatted.getChildren().add(pane);
        }
    }

    private void markdown(String text) {
        if (!text.isBlank()) {
            if (!MARKUP.matcher(text).find()) {
                var label = new Label(text.strip());
                label.setWrapText(true);
                label.setMinWidth(0);
                formatted.getChildren().add(label);
                return;
            }
            var view = new MarkdownView();
            view.setMdString(text);
            formatted.getChildren().add(view);
        }
    }

    @FXML
    private void copyMessage() {
        copy(rawBody.toString());
    }

    private void copy(String value) {
        var data = new ClipboardContent();
        data.putString(value);
        Clipboard.getSystemClipboard().setContent(data);
    }

    public void setMeta(String meta) {
        metaLabel.setText(meta != null ? meta : "");
    }
}
