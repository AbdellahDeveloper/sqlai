package com.sqlai.harness.tools;

import static com.sqlai.core.logging.LogCategory.FILE;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public final class ScriptReview {
    public record Change(Path path, String name, String original, String proposed) {
        public boolean created() {
            return original == null;
        }
    }

    private final Path root;
    private final Map<Path, Change> pending = new LinkedHashMap<>();
    private final Runnable update;

    public ScriptReview(Path project, Runnable update) {
        root = project;
        this.update = update;
    }

    public synchronized List<Change> changes() {
        return List.copyOf(pending.values());
    }

    public synchronized Change find(Path path) {
        return pending.get(path);
    }

    public synchronized void append(Path path, String text, String sql) throws IOException {
        var scripts = new SqlScripts(root);
        String name = scripts.relative(path);
        if (!scripts.resolve(name).equals(path)) {
            throw new IOException("Choose a file under SQL Scripts");
        }
        stage(name, text.isEmpty() ? sql : text + "\n" + sql, false);
    }

    public String stage(String name, String content, boolean createOnly) throws IOException {
        return stage(name, ignored -> content, createOnly);
    }

    synchronized String stage(String name, java.util.function.UnaryOperator<String> edit, boolean createOnly) throws IOException {
        var scripts = new SqlScripts(root);
        Path path = scripts.resolve(name);
        Change previous = pending.get(path);
        if (createOnly && (previous != null || Files.exists(path))) {
            throw new java.nio.file.FileAlreadyExistsException(name);
        }
        String original = previous == null ? current(path) : previous.original();
        String content = edit.apply(previous == null ? original : previous.proposed());
        if (Objects.equals(content, original)) {
            pending.remove(path);
        } else {
            pending.put(path, new Change(path, scripts.relative(path), original, content));
        }
        if (pending.containsKey(path)) {
            FILE.info(original == null ? "New script awaiting review" : "Script changes awaiting review", name);
        }
        update.run();
        return original != null && original.equals(content) ? "No changes to " + name
                : "Proposed changes to " + name + " awaiting user acceptance. Do not run this script until accepted.";
    }

    private String current(Path path) throws IOException {
        return Files.notExists(path) ? null : Files.readString(path);
    }

    public synchronized void resolve(Change change, boolean accept) throws IOException {
        if (pending.get(change.path()) != change) {
            throw new IOException("The proposal changed. Review the latest version.");
        }
        if (accept) {
            var scripts = new SqlScripts(root);
            Path path = scripts.resolve(change.name());
            if (!Objects.equals(current(path), change.original())) {
                throw new IOException(change.name() + " changed on disk. Your version was preserved.");
            }
            scripts.save(change.name(), change.proposed(), change.created());
        }
        pending.remove(change.path());
        if (accept) {
            FILE.success("Script saved", change.name());
        } else {
            FILE.info("Proposed changes rejected", change.name());
        }
    }
}
