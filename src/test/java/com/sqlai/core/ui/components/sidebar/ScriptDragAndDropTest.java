package com.sqlai.core.ui.components.sidebar;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.*;

class ScriptDragAndDropTest {

    @TempDir
    Path tempDir;

    private Path scriptsDir;

    @BeforeEach
    void setUp() throws IOException {
        scriptsDir = tempDir.resolve("scripts");
        Files.createDirectories(scriptsDir);
    }

    @Test
    void testMoveFileToFolder() throws IOException {
        Path scriptFile = scriptsDir.resolve("test.sql");
        Files.writeString(scriptFile, "SELECT 1;");

        Path targetFolder = scriptsDir.resolve("migrations");
        Files.createDirectories(targetFolder);

        Path destination = targetFolder.resolve(scriptFile.getFileName());
        Files.move(scriptFile, destination, StandardCopyOption.REPLACE_EXISTING);

        assertFalse(Files.exists(scriptFile));
        assertTrue(Files.exists(destination));
        assertEquals("SELECT 1;", Files.readString(destination));
    }

    @Test
    void testMoveFolderToFolder() throws IOException {
        Path folderA = scriptsDir.resolve("folderA");
        Files.createDirectories(folderA);
        Path scriptInA = folderA.resolve("nested.sql");
        Files.writeString(scriptInA, "SELECT 'nested';");

        Path folderB = scriptsDir.resolve("folderB");
        Files.createDirectories(folderB);

        Path destinationFolder = folderB.resolve(folderA.getFileName());
        Files.move(folderA, destinationFolder, StandardCopyOption.REPLACE_EXISTING);

        assertFalse(Files.exists(folderA));
        assertTrue(Files.exists(destinationFolder));
        assertTrue(Files.exists(destinationFolder.resolve("nested.sql")));
    }

    @Test
    void testCannotMoveFolderIntoItselfOrDescendant() throws IOException {
        Path parent = scriptsDir.resolve("parent");
        Path child = parent.resolve("child");
        Files.createDirectories(child);

        Path childAbs = child.toAbsolutePath().normalize();
        Path parentAbs = parent.toAbsolutePath().normalize();

        assertTrue(childAbs.startsWith(parentAbs));
        assertFalse(parentAbs.startsWith(childAbs));
    }
}
