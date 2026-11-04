package com.sqlai.core.ui.components.editor;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.concurrent.Worker;
import javafx.scene.web.WebEngine;
import javafx.util.Duration;

/**
 * Branche l'autocomplétion SQL dans l'éditeur Monaco (MonacoFX).
 *
 * MonacoFX n'a pas d'API Java pour l'autocomplétion : on exécute donc du JavaScript
 * (resources/monaco/sql-completion.js) dans la WebView, une fois Monaco chargé.
 */
public final class SqlCompletionProvider {

    private static final String SCRIPT_RESOURCE = "/monaco/sql-completion.js";

    private final WebEngine engine;
    private boolean registered;
    private String pendingSchemaJson = "{}";
    private String pendingDatabasesJson = "{}";

    public SqlCompletionProvider(WebEngine engine) {
        this.engine = engine;
    }

    /** À appeler juste après new MonacoFX(), avant que la page ne soit chargée. */
    public void install() {
        engine.getLoadWorker().stateProperty().addListener((obs, old, state) -> {
            if (state == Worker.State.SUCCEEDED) {
                waitForMonacoThenRegister();
            }
        });
    }

    /**
     * Donne à l'autocomplétion les vraies tables et colonnes (nom de table -> noms de colonnes).
     * Peut être appelé avant ou après l'installation, et plusieurs fois (changement de connexion).
     * À appeler sur le thread JavaFX.
     */
    public void setSchema(Map<String, List<String>> tablesAndColumns) {
        pendingSchemaJson = toJson(tablesAndColumns);
        if (registered) {
            pushSchema();
        }
    }

    /**
     * Donne à l'autocomplétion les bases de données et leurs tables (nom de base -> noms de tables).
     * Peut être appelé avant ou après l'installation, et plusieurs fois.
     * À appeler sur le thread JavaFX (Platform.runLater si on vient d'un thread d'arrière-plan).
     */
    public void setDatabases(Map<String, List<String>> databasesAndTables) {
        pendingDatabasesJson = toJson(databasesAndTables);
        if (registered) {
            pushDatabases();
        }
    }

    // Monaco se charge de façon asynchrone : on vérifie toutes les 300 ms (15 s max)
    // que `monaco` et `editorView` existent avant d'enregistrer le provider.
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
        try (InputStream in = SqlCompletionProvider.class.getResourceAsStream(SCRIPT_RESOURCE)) {
            if (in == null) {
                throw new IllegalStateException("Ressource introuvable : " + SCRIPT_RESOURCE);
            }
            engine.executeScript(new String(in.readAllBytes(), StandardCharsets.UTF_8));
            registered = true;
            pushSchema();
            pushDatabases();
        } catch (IOException e) {
            throw new IllegalStateException("Lecture de " + SCRIPT_RESOURCE + " impossible", e);
        }
    }

    private void pushSchema() {
        engine.executeScript("window.sqlSchema = " + pendingSchemaJson + ";");
    }

    private void pushDatabases() {
        engine.executeScript("window.sqlDatabases = " + pendingDatabasesJson + ";");
    }

    // JSON écrit à la main pour ne pas ajouter de dépendance : {"cle":["val1","val2"]}
    // Sert aussi bien pour {"table":["col1",...]} que pour {"base":["table1",...]}
    private static String toJson(Map<String, List<String>> map) {
        StringBuilder sb = new StringBuilder("{");
        boolean firstKey = true;
        for (Map.Entry<String, List<String>> entry : map.entrySet()) {
            if (!firstKey) sb.append(',');
            firstKey = false;
            sb.append(quote(entry.getKey())).append(":[");
            boolean firstValue = true;
            for (String value : entry.getValue()) {
                if (!firstValue) sb.append(',');
                firstValue = false;
                sb.append(quote(value));
            }
            sb.append(']');
        }
        return sb.append('}').toString();
    }

    private static String quote(String s) {
        StringBuilder sb = new StringBuilder("\"");
        for (char c : s.toCharArray()) {
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                default -> sb.append(c);
            }
        }
        return sb.append('"').toString();
    }
}