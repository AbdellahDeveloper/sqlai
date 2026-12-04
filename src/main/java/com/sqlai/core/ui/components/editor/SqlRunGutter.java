package com.sqlai.core.ui.components.editor;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.function.Consumer;
import java.util.stream.Collectors;

import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.concurrent.Worker;
import javafx.scene.web.WebEngine;
import javafx.util.Duration;

/**
 * Affiche un bouton Run devant la première ligne de chaque instruction SQL.
 *
 * - Java (SqlStatementSplitter) découpe le script et calcule les lignes de début.
 * - sql-run-gutter.js dessine les boutons dans la marge et signale les clics.
 * - Au clic, on retrouve l'instruction correspondante et on la passe à {@code onRun}.
 */
public final class SqlRunGutter {

    private static final String SCRIPT_RESOURCE = "/monaco/sql-run-gutter.js";

    private final WebEngine engine;
    private final Consumer<String> onRun;

    // Référence forte obligatoire : sinon le ramasse-miettes peut supprimer l'objet
    // et JavaScript ne pourrait plus l'appeler.

    /**
     * @param engine moteur web de MonacoFX
     * @param onRun  reçoit le texte de l'instruction à exécuter (ex. "SELECT ... LIMIT 10")
     */
    public SqlRunGutter(WebEngine engine, Consumer<String> onRun) {
        this.engine = engine;
        this.onRun = onRun;
    }

    /** À appeler juste après new MonacoFX(), avant que la page ne soit chargée. */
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
            // On donne à JavaScript l'objet "sqlRunBridge" avant d'exécuter le script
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

    /** Recalcule les lignes de début d'instruction et met à jour les boutons. */
    private void refreshButtons() {
        List<SqlStatement> statements = SqlStatementSplitter.split(currentText());
        String lines = statements.stream()
                .map(s -> String.valueOf(s.startLine()))
                .collect(Collectors.joining(",", "[", "]"));
        engine.executeScript("window.setRunLines(" + lines + ")");
    }

    /** Retrouve l'instruction qui commence à cette ligne et la lance. */
    private void runStatementAt(int line) {
        for (SqlStatement statement : SqlStatementSplitter.split(currentText())) {
            if (statement.startLine() == line) {
                onRun.accept(statement.text());
                return;
            }
        }
    }

    /**
     * Méthodes appelables depuis JavaScript. La classe et les méthodes doivent être publiques.
     * Platform.runLater : on sort de l'appel JavaScript avant de rappeler executeScript.
     */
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
