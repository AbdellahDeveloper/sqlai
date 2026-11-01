package com.sqlai.core.project;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.sqlai.core.db.dto.ConnectionConfig;
import com.sqlai.core.project.exception.InvalidProjectNameException;
import com.sqlai.core.project.exception.ProjectAlreadyExistsException;
import com.sqlai.core.project.model.Project;
import com.sqlai.core.project.repository.SqliteProjectRepository;
import com.sqlai.core.project.resolver.DefaultProjectPathResolver;
import com.sqlai.core.project.resolver.ProjectPathResolver;
import com.sqlai.core.project.security.AesGcmEncryptionService;
import com.sqlai.core.project.security.EncryptionService;
import com.sqlai.core.project.security.FileSecurityKeyProvider;
import com.sqlai.core.project.security.SecurityKeyProvider;
import com.sqlai.core.project.service.DefaultProjectService;
import com.sqlai.core.project.service.ProjectService;

class DefaultProjectServiceTest {

    @TempDir
    Path tempDir;

    private ProjectService projectService;
    private ProjectPathResolver pathResolver;
    private EncryptionService encryptionService;

    @BeforeEach
    void setUp() {
        pathResolver = new DefaultProjectPathResolver(tempDir.resolve("projects"));
        SecurityKeyProvider keyProvider = new FileSecurityKeyProvider(tempDir.resolve("keys").resolve(".master.key"));
        encryptionService = new AesGcmEncryptionService(keyProvider);
        SqliteProjectRepository repository = new SqliteProjectRepository(pathResolver, encryptionService);
        projectService = new DefaultProjectService(repository, pathResolver);
    }

    @Test
    void testCreateProjectCreatesFolderProjectDbAndIndexDb() throws SQLException {
        String projectName = "SalesAnalytics";
        ConnectionConfig config = new ConnectionConfig("127.0.0.1", 3306, "sales_db", "analyst", true, "secret");
        Project project = projectService.createProject(projectName, "MySQL", config);

        assertNotNull(project);
        assertEquals(projectName, project.getName());

        Path expectedDir = tempDir.resolve("projects").resolve(projectName);
        Path expectedDb = expectedDir.resolve("project.db");
        Path expectedIndex = tempDir.resolve("projects").resolve("index.db");

        assertTrue(Files.exists(expectedDir), "Project folder should exist");
        assertTrue(Files.isDirectory(expectedDir), "Project folder should be a directory");
        assertTrue(Files.exists(expectedDb), "project.db database file should exist");
        assertTrue(Files.isRegularFile(expectedDb), "project.db should be a regular file");
        assertTrue(Files.exists(expectedIndex), "index.db database file should exist");

        try (Connection conn = DriverManager.getConnection("jdbc:sqlite:" + expectedIndex.toAbsolutePath());
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery("SELECT name, username, host, port, db_type FROM projects WHERE name = '" + projectName + "'")) {
            assertTrue(rs.next());
            assertEquals(projectName, rs.getString("name"));
            assertEquals("analyst", rs.getString("username"));
            assertEquals("127.0.0.1", rs.getString("host"));
            assertEquals(3306, rs.getInt("port"));
            assertEquals("MySQL", rs.getString("db_type"));
        }
    }

    @Test
    void testProjectNameMustBeUnique() {
        String projectName = "FinanceDB";
        projectService.createProject(projectName);

        assertThrows(ProjectAlreadyExistsException.class, () -> {
            projectService.createProject(projectName);
        });
    }

    @Test
    void testInvalidProjectNames() {
        assertThrows(InvalidProjectNameException.class, () -> projectService.createProject(null));
        assertThrows(InvalidProjectNameException.class, () -> projectService.createProject(""));
        assertThrows(InvalidProjectNameException.class, () -> projectService.createProject("   "));
        assertThrows(InvalidProjectNameException.class, () -> projectService.createProject("project/name"));
        assertThrows(InvalidProjectNameException.class, () -> projectService.createProject("project\\name"));
        assertThrows(InvalidProjectNameException.class, () -> projectService.createProject("project:name"));
    }

    @Test
    void testCreateProjectWithEncryptedPasswordStorageAndRetrieval() throws SQLException {
        String projectName = "InventorySystem";
        String rawPassword = "super_secret_db_pass_123!";
        ConnectionConfig config = new ConnectionConfig("127.0.0.1", 3306, "inventory_db", "admin", true, rawPassword);

        Project created = projectService.createProject(projectName, "MySQL", config);
        assertNotNull(created);
        assertEquals("MySQL", created.getDbType());
        assertEquals("127.0.0.1", created.getHost());
        assertEquals(3306, created.getPort());
        assertEquals("inventory_db", created.getDatabaseName());
        assertEquals("admin", created.getUsername());
        assertEquals(rawPassword, created.getPassword());

        Path dbPath = pathResolver.resolveDatabasePath(projectName);
        try (Connection conn = DriverManager.getConnection("jdbc:sqlite:" + dbPath.toAbsolutePath());
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery("SELECT password FROM project_info WHERE id = 1")) {
            assertTrue(rs.next());
            String storedPassword = rs.getString("password");
            assertNotNull(storedPassword);
            assertFalse(storedPassword.isEmpty());
            assertNotEquals(rawPassword, storedPassword);
            assertEquals(rawPassword, encryptionService.decrypt(storedPassword));
        }

        Optional<Project> fetched = projectService.getProject(projectName);
        assertTrue(fetched.isPresent());
        assertEquals(projectName, fetched.get().getName());
        assertEquals(rawPassword, fetched.get().getPassword());
    }

    @Test
    void testManualFolderRemovalPrunesFromIndex() throws IOException {
        projectService.createProject("ProjectA");
        projectService.createProject("ProjectB");

        List<Project> beforeDelete = projectService.getAllProjects();
        assertEquals(2, beforeDelete.size());

        Path projectBDir = pathResolver.resolveProjectDirectory("ProjectB");
        Files.walkFileTree(projectBDir, new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {
                Files.deleteIfExists(file);
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult postVisitDirectory(Path dir, IOException exc) throws IOException {
                Files.deleteIfExists(dir);
                return FileVisitResult.CONTINUE;
            }
        });

        assertFalse(Files.exists(projectBDir));

        List<Project> afterManualDelete = projectService.getAllProjects();
        assertEquals(1, afterManualDelete.size());
        assertEquals("ProjectA", afterManualDelete.get(0).getName());
        assertFalse(projectService.projectExists("ProjectB"));
    }

    @Test
    void testGetAllProjectsAndDeletion() {
        projectService.createProject("ProjectAlpha");
        projectService.createProject("ProjectBeta");
        projectService.createProject("ProjectGamma");

        List<Project> all = projectService.getAllProjects();
        assertEquals(3, all.size());
        assertTrue(projectService.projectExists("ProjectAlpha"));
        assertTrue(projectService.projectExists("ProjectBeta"));
        assertTrue(projectService.projectExists("ProjectGamma"));

        projectService.deleteProject("ProjectBeta");
        assertFalse(projectService.projectExists("ProjectBeta"));
        assertEquals(2, projectService.getAllProjects().size());
    }
}
