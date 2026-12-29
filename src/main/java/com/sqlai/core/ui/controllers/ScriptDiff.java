package com.sqlai.core.ui.controllers;

import static com.sqlai.core.logging.LogCategory.FILE;

import com.sqlai.harness.tools.ScriptReview.Change;
import eu.mihosoft.monacofx.MonacoFX;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.scene.control.Label;
import javafx.scene.layout.StackPane;
import javafx.util.Duration;
import netscape.javascript.JSObject;

final class ScriptDiff extends StackPane {
    private final MonacoFX editor = new MonacoFX();
    private Change change;
    private boolean ready;
    private int fontSize = 14;

    ScriptDiff(Change change) {
        this.change = change;
        getChildren().add(editor);
        var engine = editor.getWebEngine();
        var poll = new Timeline();
        poll.setCycleCount(150);
        poll.getKeyFrames().add(new KeyFrame(Duration.millis(100), event -> {
            if (!Boolean.TRUE.equals(engine.executeScript("typeof editorView !== 'undefined' && !!editorView"))) {
                return;
            }
            poll.stop();
            try {
                engine.executeScript("""
                    document.getElementById('container').style.display = 'none';
                    var host = document.createElement('div');
                    host.style.cssText = 'position:fixed;top:0;bottom:0;left:0;right:0';
                    document.body.appendChild(host);
                    monaco.editor.defineTheme('sql-review', {
                        base:'vs', inherit:true, rules:[],
                        colors:{'diffEditor.insertedTextBackground':'#27ae6055',
                                'diffEditor.removedTextBackground':'#e5393555'}
                    });
                    monaco.editor.setTheme('sql-review');
                    var review = monaco.editor.createDiffEditor(host, {
                        readOnly:true, originalEditable:false, renderSideBySide:false,
                        automaticLayout:true, ignoreTrimWhitespace:false, minimap:{enabled:false}
                    });
                    var beforeSql = monaco.editor.createModel('', 'sql');
                    var afterSql = monaco.editor.createModel('', 'sql');
                    review.setModel({original:beforeSql, modified:afterSql});
                    """);
                ready = true;
                setFontSize(fontSize);
                show(this.change);
            } catch (RuntimeException ex) {
                unavailable();
            }
        }));
        poll.setOnFinished(e -> unavailable());
        poll.play();
    }

    void setFontSize(int size) {
        fontSize = size;
        if (ready) {
            editor.getWebEngine().executeScript("review.updateOptions({fontSize:" + size + "}); review.layout()");
        }
    }

    private void unavailable() {
        FILE.error("Could not load the SQL comparison");
        getChildren().setAll(new Label("Could not load the SQL comparison."));
    }

    Change change() {
        return change;
    }

    void show(Change next) {
        change = next;
        if (ready) {
            var engine = editor.getWebEngine();
            ((JSObject) engine.executeScript("beforeSql")).call("setValue", next.created() ? "" : next.original());
            ((JSObject) engine.executeScript("afterSql")).call("setValue", next.proposed());
        }
    }
}
