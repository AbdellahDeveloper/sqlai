package com.sqlai.core.ui.components.editor;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.concurrent.Worker;
import javafx.scene.web.WebEngine;
import javafx.util.Duration;

public final class SqlRunGutter {

    private static final String SCRIPT_RESOURCE = "/monaco/sql-run-gutter.js";
    private static final Pattern USE_STATEMENT_PATTERN = Pattern.compile(
            "^\\s*USE\\s+(`[^`]+`|\"[^\"]+\"|[^\\s;]+)\\s*;?\\s*$",
            Pattern.CASE_INSENSITIVE);

    private final WebEngine engine;
    private final BiConsumer<String, String> onRun;

    public SqlRunGutter(WebEngine engine, Consumer<String> onRun) {
        this(engine, (statement, useDb) -> onRun.accept(statement));
    }

    public SqlRunGutter(WebEngine engine, BiConsumer<String, String> onRun) {
        this.engine = engine;
        this.onRun = onRun;
    }

    public void install() {
        engine.getLoadWorker().stateProperty().addListener((obs, old, state) -> {
            if (state == Worker.State.SUCCEEDED) {
                waitForMonacoThenRegister();
            }
        });
    }

    private void waitForMonacoThenRegister() {
        Timeline poll = new Timeline();
        poll.setCycleCount(50);
        poll.getKeyFrames().add(new KeyFrame(Duration.millis(300), e -> {
            if (isMonacoReady()) {
                poll.stop();
                register();
            }
        }));
        poll.play();
    }

    private boolean isMonacoReady() {
        try {
            Object ready = engine.executeScript(
                    "typeof monaco !== 'undefined' && typeof editorView !== 'undefined' && editorView != null");
            return Boolean.TRUE.equals(ready);
        } catch (RuntimeException ex) {
            return false;
        }
    }

    private void register() {
        try (InputStream in = SqlRunGutter.class.getResourceAsStream(SCRIPT_RESOURCE)) {
            if (in == null) {
                throw new IllegalStateException("Ressource introuvable : " + SCRIPT_RESOURCE);
            }
            engine.setOnAlert(event -> handleBridgeMessage(event.getData()));
            engine.executeScript(new String(in.readAllBytes(), StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new IllegalStateException("Lecture de " + SCRIPT_RESOURCE + " impossible", e);
        }
    }

    private String currentText() {
        Object text = engine.executeScript("editorView.getValue()");
        return text == null ? "" : text.toString();
    }

    private void refreshButtons() {
        List<SqlStatement> statements = SqlStatementSplitter.split(currentText());
        String lines = statements.stream()
                .map(s -> String.valueOf(s.startLine()))
                .collect(Collectors.joining(",", "[", "]"));
        engine.executeScript("window.setRunLines(" + lines + ")");
    }

    private void runStatementAt(int line) {
        List<SqlStatement> statements = SqlStatementSplitter.split(currentText());
        String precedingUseDb = findPrecedingUseDatabase(statements, line);
        for (SqlStatement statement : statements) {
            if (statement.startLine() == line) {
                onRun.accept(statement.text(), precedingUseDb);
                return;
            }
        }
    }

    static String findPrecedingUseDatabase(List<SqlStatement> statements, int line) {
        String lastDb = null;
        for (SqlStatement statement : statements) {
            if (statement.startLine() >= line) {
                break;
            }
            String db = extractUseDatabase(statement.text());
            if (db != null) {
                lastDb = db;
            }
        }
        return lastDb;
    }

    static String extractUseDatabase(String statementText) {
        if (statementText == null) {
            return null;
        }
        Matcher matcher = USE_STATEMENT_PATTERN.matcher(statementText);
        return matcher.matches() ? matcher.group(1) : null;
    }

    private void handleBridgeMessage(String message) {
        if (message == null || !message.startsWith("sqlrun:")) {
            return;
        }
        String[] parts = message.split(":");
        switch (parts[1]) {
            case "refresh" -> Platform.runLater(this::refreshButtons);
            case "run" -> {
                int line = Integer.parseInt(parts[2]);
                Platform.runLater(() -> runStatementAt(line));
            }
            default -> { }
        }
    }
}
