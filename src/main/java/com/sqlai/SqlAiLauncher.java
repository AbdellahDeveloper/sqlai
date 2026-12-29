package com.sqlai;

import java.io.File;
import java.net.URLClassLoader;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.StringJoiner;

public final class SqlAiLauncher {
    private SqlAiLauncher() {}

    public static void main(String[] args) throws Exception {
        var modules = new StringJoiner(File.pathSeparator);
        var classes = new StringJoiner(File.pathSeparator);
        for (Path path : dependencies()) {
            String name = path.getFileName().toString();
            if (name.startsWith("javafx-") || name.startsWith("jdk-jsobject-")) {
                modules.add(path.toString());
            } else {
                classes.add(path.toString());
            }
        }
        var command = new ArrayList<>(List.of(
                Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                "--module-path", modules.toString(),
                "--add-modules=javafx.controls,javafx.fxml,javafx.web",
                "--enable-native-access=javafx.graphics,javafx.media,javafx.web,ALL-UNNAMED",
                "-cp", classes.toString(), "com.sqlai.SqlAiApplication"));
        command.addAll(List.of(args));
        Process app = new ProcessBuilder(command).inheritIO().start();
        try {
            int status = app.waitFor();
            if (status != 0) {
                throw new IllegalStateException("SQLAI exited with status " + status);
            }
        } finally {
            if (app.isAlive()) {
                app.destroy();
            }
        }
    }

    private static List<Path> dependencies() throws java.net.URISyntaxException {
        var paths = new ArrayList<Path>();
        if (SqlAiLauncher.class.getClassLoader() instanceof URLClassLoader loader) {
            for (var url : loader.getURLs()) {
                paths.add(Path.of(url.toURI()));
            }
        } else {
            for (String entry : System.getProperty("java.class.path").split(File.pathSeparator)) {
                paths.add(Path.of(entry));
            }
        }
        return paths;
    }
}
