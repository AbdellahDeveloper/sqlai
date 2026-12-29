package com.sqlai.harness.tools;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.Locale;

import com.sqlai.core.project.resolver.ProjectPathResolver;

public final class SqlScripts {
    static final String PATH_HINT = "Relative .sql path under SQL Scripts, for example reports/sales.sql";
    private final Path root;

    SqlScripts(Path project) {
        if (project == null) {
            throw new IllegalStateException("No active SQL Scripts folder");
        }
        root = ProjectPathResolver.scriptsDirectory(project.toAbsolutePath().normalize());
        validate(root);
    }

    private static void validate(Path path) {
        if (Files.notExists(path, LinkOption.NOFOLLOW_LINKS)) {
            return;
        }
        try {
            var attributes = Files.readAttributes(path, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
            if (attributes.isSymbolicLink() || attributes.isOther()
                    || !path.toRealPath().equals(path.toRealPath(LinkOption.NOFOLLOW_LINKS))) {
                throw new SecurityException("Linked paths are not allowed in SQL Scripts");
            }
        } catch (IOException e) {
            throw new SecurityException("Cannot verify SQL Scripts path", e);
        }
    }

    Path resolve(String name) {
        return resolve(name, false);
    }

    private Path resolve(String name, boolean folder) {
        String path = name.replace('\\', '/');
        if (folder && (path.isEmpty() || path.equals(".") || path.equals("./"))) {
            return root;
        }
        if (path.startsWith("/") || path.contains(":") || !folder && !path.toLowerCase(Locale.ROOT).endsWith(".sql")) {
            throw new SecurityException(PATH_HINT);
        }
        Path result = root;
        for (String part : path.split("/")) {
            if (part.isBlank() || part.endsWith(".") || part.endsWith(" ")
                    || part.matches("(?i)(con|prn|aux|nul|com[1-9]|lpt[1-9])(\\..*)?")) {
                throw new SecurityException(PATH_HINT);
            }
            result = result.resolve(part);
            if (!result.startsWith(root)) {
                throw new SecurityException(PATH_HINT);
            }
            validate(result);
        }
        return result;
    }

    String relative(Path path) {
        return root.relativize(path).toString().replace('\\', '/');
    }

    public static String references(Path project, java.util.List<java.io.File> files) {
        var scripts = new SqlScripts(project);
        var names = new java.util.LinkedHashSet<String>();
        for (var file : files) {
            Path path = file.toPath().toAbsolutePath().normalize();
            if (!path.startsWith(scripts.root)) {
                throw new SecurityException("Only files and folders under SQL Scripts can be referenced.");
            }
            String name = scripts.relative(path);
            boolean folder = Files.isDirectory(path, LinkOption.NOFOLLOW_LINKS);
            if (!scripts.resolve(name, folder).equals(path) || !folder && !Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)
                    || name.contains("\"") || name.chars().anyMatch(Character::isISOControl)) {
                throw new SecurityException(PATH_HINT);
            }
            names.add("@\"" + (name.isEmpty() ? "." : name) + (folder ? "/" : "") + "\"");
        }
        return String.join(" ", names);
    }

    String list(String folder, java.util.List<ScriptReview.Change> changes) throws IOException {
        Path directory = resolve(folder, true);
        var names = new java.util.TreeSet<String>();
        changes.stream().filter(change -> change.path().startsWith(directory)).forEach(change -> names.add(change.name()));
        if (Files.isDirectory(directory)) {
            try (var paths = Files.find(directory, 16, (path, attrs) -> attrs.isRegularFile()
                    && path.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".sql"))) {
                paths.limit(500).map(this::relative).forEach(names::add);
            }
        }
        return names.isEmpty() ? "No SQL files found." : String.join("\n", names);
    }

    Path save(String name, String content, boolean createOnly) throws IOException {
        Path target = resolve(name);
        Files.createDirectories(target.getParent());
        validate(root);
        target = resolve(name);
        if (createOnly) {
            Files.writeString(target, content, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
        } else {
            Path temporary = Files.createTempFile(target.getParent(), ".sqlai-", ".tmp");
            try {
                Files.writeString(temporary, content);
                Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING);
            } finally {
                Files.deleteIfExists(temporary);
            }
        }
        return target;
    }
}
