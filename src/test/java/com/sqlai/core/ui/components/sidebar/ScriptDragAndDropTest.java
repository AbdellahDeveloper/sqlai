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

    @Test
    void testRenameScriptFile() throws IOException {
        Path scriptFile = scriptsDir.resolve("original.sql");
        Files.writeString(scriptFile, "SELECT 1;");

        Path renamed = scriptFile.resolveSibling("renamed.sql");
        Files.move(scriptFile, renamed, StandardCopyOption.REPLACE_EXISTING);

        assertFalse(Files.exists(scriptFile));
        assertTrue(Files.exists(renamed));
        assertEquals("SELECT 1;", Files.readString(renamed));
    }

    @Test
    void testDeleteScriptFileAndDirectory() throws IOException {
        Path folder = scriptsDir.resolve("to_delete");
        Files.createDirectories(folder);
        Path file = folder.resolve("item.sql");
        Files.writeString(file, "SELECT 1;");

        assertTrue(Files.exists(file));

        try (var stream = Files.walk(folder)) {
            stream.sorted(java.util.Comparator.reverseOrder())
                  .forEach(p -> {
                      try {
                          Files.delete(p);
                      } catch (IOException ignored) {}
                  });
        }

        assertFalse(Files.exists(folder));
        assertFalse(Files.exists(file));
    }

    @Test
    void testResolveDropTarget() throws IOException {
        SidebarController controller = new SidebarController();
        controller.setProjectScriptsPath(scriptsDir);

        File rootDir = controller.getRootScriptsDir();
        assertEquals(scriptsDir.toFile().getCanonicalPath(), rootDir.getCanonicalPath());

        File targetNull = controller.resolveDropTarget(null);
        assertEquals(rootDir.getCanonicalPath(), targetNull.getCanonicalPath());

        Path rootFile = scriptsDir.resolve("root.sql");
        Files.writeString(rootFile, "-- root");
        File targetRootFile = controller.resolveDropTarget(rootFile.toFile());
        assertEquals(rootDir.getCanonicalPath(), targetRootFile.getCanonicalPath());

        Path subFolder = scriptsDir.resolve("sub");
        Files.createDirectories(subFolder);
        File targetSubFolder = controller.resolveDropTarget(subFolder.toFile());
        assertEquals(subFolder.toFile().getCanonicalPath(), targetSubFolder.getCanonicalPath());

        Path fileInSub = subFolder.resolve("nested.sql");
        Files.writeString(fileInSub, "-- nested");
        File targetNested = controller.resolveDropTarget(fileInSub.toFile());
        assertEquals(subFolder.toFile().getCanonicalPath(), targetNested.getCanonicalPath());

        controller.shutdown();
    }

    @Test
    void testCanDropAndMoveFileFromSubfolderToRoot() throws IOException {
        SidebarController controller = new SidebarController();
        controller.setProjectScriptsPath(scriptsDir);

        Path subFolder = scriptsDir.resolve("sub");
        Files.createDirectories(subFolder);
        Path nestedFile = subFolder.resolve("nested.sql");
        Files.writeString(nestedFile, "SELECT 42;");

        File rootDir = controller.getRootScriptsDir();

        assertTrue(controller.canDropFiles(List.of(nestedFile.toFile()), rootDir));

        boolean moved = controller.moveFiles(List.of(nestedFile.toFile()), rootDir);
        assertTrue(moved);

        assertFalse(Files.exists(nestedFile));
        assertTrue(Files.exists(scriptsDir.resolve("nested.sql")));
        assertEquals("SELECT 42;", Files.readString(scriptsDir.resolve("nested.sql")));

        assertFalse(controller.canDropFiles(List.of(scriptsDir.resolve("nested.sql").toFile()), rootDir));

        controller.shutdown();
    }

    @Test
    void testCanDropAndMoveFolderFromSubfolderToRoot() throws IOException {
        SidebarController controller = new SidebarController();
        controller.setProjectScriptsPath(scriptsDir);

        Path parentFolder = scriptsDir.resolve("parentDir");
        Path childFolder = parentFolder.resolve("childDir");
        Files.createDirectories(childFolder);
        Path scriptInChild = childFolder.resolve("child.sql");
        Files.writeString(scriptInChild, "SELECT 100;");

        File rootDir = controller.getRootScriptsDir();

        assertTrue(controller.canDropFiles(List.of(childFolder.toFile()), rootDir));

        boolean moved = controller.moveFiles(List.of(childFolder.toFile()), rootDir);
        assertTrue(moved);

        assertFalse(Files.exists(childFolder));
        assertTrue(Files.exists(scriptsDir.resolve("childDir")));
        assertTrue(Files.exists(scriptsDir.resolve("childDir").resolve("child.sql")));

        assertFalse(controller.canDropFiles(List.of(scriptsDir.resolve("childDir").toFile()), rootDir));

        controller.shutdown();
    }

    @Test
    void testFileConflictReplace() throws IOException {
        SidebarController controller = new SidebarController();
        controller.setProjectScriptsPath(scriptsDir);

        Path subFolder = scriptsDir.resolve("subA");
        Files.createDirectories(subFolder);
        Path sourceFile = subFolder.resolve("query.sql");
        Files.writeString(sourceFile, "SELECT 'from sub';");

        Path destFile = scriptsDir.resolve("query.sql");
        Files.writeString(destFile, "SELECT 'original root';");

        controller.setConflictResolver((src, dst, isMulti) -> new ConflictChoice(ConflictResolution.REPLACE, false));

        boolean moved = controller.moveFiles(List.of(sourceFile.toFile()), scriptsDir.toFile());
        assertTrue(moved);

        assertFalse(Files.exists(sourceFile));
        assertTrue(Files.exists(destFile));
        assertEquals("SELECT 'from sub';", Files.readString(destFile));

        controller.shutdown();
    }

    @Test
    void testFileConflictKeepBoth() throws IOException {
        SidebarController controller = new SidebarController();
        controller.setProjectScriptsPath(scriptsDir);

        Path subFolder = scriptsDir.resolve("subB");
        Files.createDirectories(subFolder);
        Path sourceFile = subFolder.resolve("data.sql");
        Files.writeString(sourceFile, "SELECT 'incoming';");

        Path destFile = scriptsDir.resolve("data.sql");
        Files.writeString(destFile, "SELECT 'existing';");

        controller.setConflictResolver((src, dst, isMulti) -> new ConflictChoice(ConflictResolution.KEEP_BOTH, false));

        boolean moved = controller.moveFiles(List.of(sourceFile.toFile()), scriptsDir.toFile());
        assertTrue(moved);

        assertFalse(Files.exists(sourceFile));
        assertTrue(Files.exists(destFile));
        assertEquals("SELECT 'existing';", Files.readString(destFile));

        Path keptBothFile = scriptsDir.resolve("data (1).sql");
        assertTrue(Files.exists(keptBothFile));
        assertEquals("SELECT 'incoming';", Files.readString(keptBothFile));

        controller.shutdown();
    }

    @Test
    void testFileConflictSkip() throws IOException {
        SidebarController controller = new SidebarController();
        controller.setProjectScriptsPath(scriptsDir);

        Path subFolder = scriptsDir.resolve("subC");
        Files.createDirectories(subFolder);
        Path sourceFile = subFolder.resolve("skipme.sql");
        Files.writeString(sourceFile, "SELECT 'to skip';");

        Path destFile = scriptsDir.resolve("skipme.sql");
        Files.writeString(destFile, "SELECT 'stay here';");

        controller.setConflictResolver((src, dst, isMulti) -> new ConflictChoice(ConflictResolution.SKIP, false));

        boolean moved = controller.moveFiles(List.of(sourceFile.toFile()), scriptsDir.toFile());
        assertFalse(moved);

        assertTrue(Files.exists(sourceFile));
        assertEquals("SELECT 'to skip';", Files.readString(sourceFile));
        assertTrue(Files.exists(destFile));
        assertEquals("SELECT 'stay here';", Files.readString(destFile));

        controller.shutdown();
    }

    @Test
    void testFolderConflictMergeWithReplace() throws IOException {
        SidebarController controller = new SidebarController();
        controller.setProjectScriptsPath(scriptsDir);

        Path destFolder = scriptsDir.resolve("myFolder");
        Files.createDirectories(destFolder);
        Path destExistingFile = destFolder.resolve("existing.sql");
        Files.writeString(destExistingFile, "SELECT 'old existing';");
        Path destCollidingFile = destFolder.resolve("collide.sql");
        Files.writeString(destCollidingFile, "SELECT 'dest collide';");

        Path otherDir = scriptsDir.resolve("otherDir");
        Files.createDirectories(otherDir);
        Path sourceFolder = otherDir.resolve("myFolder");
        Files.createDirectories(sourceFolder);
        Path sourceNewFile = sourceFolder.resolve("new.sql");
        Files.writeString(sourceNewFile, "SELECT 'brand new';");
        Path sourceCollidingFile = sourceFolder.resolve("collide.sql");
        Files.writeString(sourceCollidingFile, "SELECT 'source incoming collide';");

        controller.setConflictResolver((src, dst, isMulti) -> new ConflictChoice(ConflictResolution.REPLACE, true));

        boolean moved = controller.moveFiles(List.of(sourceFolder.toFile()), scriptsDir.toFile());
        assertTrue(moved);

        assertTrue(Files.exists(destFolder.resolve("existing.sql")));
        assertEquals("SELECT 'old existing';", Files.readString(destFolder.resolve("existing.sql")));
        assertTrue(Files.exists(destFolder.resolve("new.sql")));
        assertEquals("SELECT 'brand new';", Files.readString(destFolder.resolve("new.sql")));
        assertTrue(Files.exists(destFolder.resolve("collide.sql")));
        assertEquals("SELECT 'source incoming collide';", Files.readString(destFolder.resolve("collide.sql")));

        assertFalse(Files.exists(sourceFolder));

        controller.shutdown();
    }

    @Test
    void testFolderConflictMergeWithKeepBoth() throws IOException {
        SidebarController controller = new SidebarController();
        controller.setProjectScriptsPath(scriptsDir);

        Path destFolder = scriptsDir.resolve("targetDir");
        Files.createDirectories(destFolder);
        Path destFile = destFolder.resolve("script.sql");
        Files.writeString(destFile, "SELECT 'keep original';");

        Path sourceDir = scriptsDir.resolve("sourceDir");
        Files.createDirectories(sourceDir);
        Path incomingFolder = sourceDir.resolve("targetDir");
        Files.createDirectories(incomingFolder);
        Path incomingFile = incomingFolder.resolve("script.sql");
        Files.writeString(incomingFile, "SELECT 'keep copy';");

        controller.setConflictResolver((src, dst, isMulti) -> new ConflictChoice(ConflictResolution.KEEP_BOTH, true));

        boolean moved = controller.moveFiles(List.of(incomingFolder.toFile()), scriptsDir.toFile());
        assertTrue(moved);

        assertTrue(Files.exists(destFile));
        assertEquals("SELECT 'keep original';", Files.readString(destFile));

        Path copyFile = destFolder.resolve("script (1).sql");
        assertTrue(Files.exists(copyFile));
        assertEquals("SELECT 'keep copy';", Files.readString(copyFile));

        assertFalse(Files.exists(incomingFolder));

        controller.shutdown();
    }

    @Test
    void testFolderConflictMergeWithSkip() throws IOException {
        SidebarController controller = new SidebarController();
        controller.setProjectScriptsPath(scriptsDir);

        Path destFolder = scriptsDir.resolve("sharedFolder");
        Files.createDirectories(destFolder);
        Path destFile = destFolder.resolve("common.sql");
        Files.writeString(destFile, "SELECT 'dest version';");

        Path tempSourceRoot = scriptsDir.resolve("tempRoot");
        Files.createDirectories(tempSourceRoot);
        Path incomingFolder = tempSourceRoot.resolve("sharedFolder");
        Files.createDirectories(incomingFolder);
        Path incomingFile = incomingFolder.resolve("common.sql");
        Files.writeString(incomingFile, "SELECT 'source version to skip';");
        Path nonConflictingFile = incomingFolder.resolve("unique.sql");
        Files.writeString(nonConflictingFile, "SELECT 'unique moved';");

        controller.setConflictResolver((src, dst, isMulti) -> new ConflictChoice(ConflictResolution.SKIP, true));

        boolean moved = controller.moveFiles(List.of(incomingFolder.toFile()), scriptsDir.toFile());
        assertTrue(moved);

        assertTrue(Files.exists(destFolder.resolve("unique.sql")));
        assertEquals("SELECT 'unique moved';", Files.readString(destFolder.resolve("unique.sql")));

        assertTrue(Files.exists(destFile));
        assertEquals("SELECT 'dest version';", Files.readString(destFile));

        assertTrue(Files.exists(incomingFolder));
        assertTrue(Files.exists(incomingFile));
        assertEquals("SELECT 'source version to skip';", Files.readString(incomingFile));

        controller.shutdown();
    }

    @Test
    void testGetUniqueDestinationFile() {
        File dir = scriptsDir.toFile();
        File unique1 = SidebarController.getUniqueDestinationFile(dir, "new_script.sql");
        assertEquals("new_script.sql", unique1.getName());

        File f1 = new File(dir, "dup.sql");
        try {
            f1.createNewFile();
            File unique2 = SidebarController.getUniqueDestinationFile(dir, "dup.sql");
            assertEquals("dup (1).sql", unique2.getName());

            File f2 = new File(dir, "dup (1).sql");
            f2.createNewFile();
            File unique3 = SidebarController.getUniqueDestinationFile(dir, "dup.sql");
            assertEquals("dup (2).sql", unique3.getName());
        } catch (IOException ignored) {
        }
    }
    @Test
    void testDuplicateScriptFile() throws IOException {
        SidebarController controller = new SidebarController();
        controller.setProjectScriptsPath(scriptsDir);

        Path script = scriptsDir.resolve("my_query.sql");
        Files.writeString(script, "SELECT 42;");

        File duplicate1 = controller.duplicateScriptFile(script.toFile());
        assertNotNull(duplicate1);
        assertTrue(duplicate1.exists());
        assertEquals("my_query_copy.sql", duplicate1.getName());
        assertEquals("SELECT 42;", Files.readString(duplicate1.toPath()));
        assertTrue(Files.exists(script));

        File duplicate2 = controller.duplicateScriptFile(script.toFile());
        assertNotNull(duplicate2);
        assertTrue(duplicate2.exists());
        assertEquals("my_query_copy_1.sql", duplicate2.getName());

        controller.shutdown();
    }

    @Test
    void testDuplicateDirectory() throws IOException {
        SidebarController controller = new SidebarController();
        controller.setProjectScriptsPath(scriptsDir);

        Path folder = scriptsDir.resolve("queries");
        Files.createDirectories(folder);
        Files.writeString(folder.resolve("q1.sql"), "SELECT 1;");

        File duplicateDir = controller.duplicateScriptFile(folder.toFile());
        assertNotNull(duplicateDir);
        assertTrue(duplicateDir.exists());
        assertTrue(duplicateDir.isDirectory());
        assertEquals("queries_copy", duplicateDir.getName());
        assertTrue(Files.exists(duplicateDir.toPath().resolve("q1.sql")));
        assertEquals("SELECT 1;", Files.readString(duplicateDir.toPath().resolve("q1.sql")));

        controller.shutdown();
    }

    @Test
    void testCopyScriptFilesToSubdirectory() throws IOException {
        SidebarController controller = new SidebarController();
        controller.setProjectScriptsPath(scriptsDir);

        Path script = scriptsDir.resolve("original.sql");
        Files.writeString(script, "SELECT 'orig';");

        Path sub = scriptsDir.resolve("backup");
        Files.createDirectories(sub);

        boolean copied = controller.copyScriptFiles(List.of(script.toFile()), sub.toFile());
        assertTrue(copied);
        assertTrue(Files.exists(script));
        assertTrue(Files.exists(sub.resolve("original.sql")));
        assertEquals("SELECT 'orig';", Files.readString(sub.resolve("original.sql")));

        controller.shutdown();
    }

    @Test
    void testCopyScriptFilesConflictKeepBoth() throws IOException {
        SidebarController controller = new SidebarController();
        controller.setProjectScriptsPath(scriptsDir);

        Path targetDir = scriptsDir.resolve("archive");
        Files.createDirectories(targetDir);
        Files.writeString(targetDir.resolve("data.sql"), "SELECT 'old';");

        Path sourceDir = scriptsDir.resolve("source");
        Files.createDirectories(sourceDir);
        Path sourceFile = sourceDir.resolve("data.sql");
        Files.writeString(sourceFile, "SELECT 'new';");

        controller.setConflictResolver((src, dst, multi) -> new ConflictChoice(ConflictResolution.KEEP_BOTH, false));

        boolean copied = controller.copyScriptFiles(List.of(sourceFile.toFile()), targetDir.toFile());
        assertTrue(copied);
        assertTrue(Files.exists(sourceFile));
        assertEquals("SELECT 'new';", Files.readString(sourceFile));

        assertTrue(Files.exists(targetDir.resolve("data.sql")));
        assertEquals("SELECT 'old';", Files.readString(targetDir.resolve("data.sql")));

        assertTrue(Files.exists(targetDir.resolve("data (1).sql")));
        assertEquals("SELECT 'new';", Files.readString(targetDir.resolve("data (1).sql")));

        controller.shutdown();
    }
}