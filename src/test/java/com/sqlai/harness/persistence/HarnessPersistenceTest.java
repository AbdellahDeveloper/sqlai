package com.sqlai.harness.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.sqlai.core.project.database.SqliteConnectionFactory;
import com.sqlai.core.project.security.AesGcmEncryptionService;
import com.sqlai.core.project.security.FileSecurityKeyProvider;
import com.sqlai.harness.model.ConversationRecord;
import com.sqlai.harness.model.HarnessConfig;
import com.sqlai.harness.model.HarnessType;
import com.sqlai.harness.model.MessageRecord;
import com.sqlai.harness.model.MessageType;
import com.sqlai.harness.model.ModelConfig;
import com.sqlai.harness.model.ModelProviderType;

class HarnessPersistenceTest {

    @TempDir
    Path tempDir;

    @Test
    void modelRepositoryEncryptsApiKeyInIndexDbAndDecryptsOnRead() throws Exception {
        Path indexDb = tempDir.resolve("index.db");
        Path keyFile = tempDir.resolve(".security").resolve(".master.key");
        AesGcmEncryptionService encryptionService = new AesGcmEncryptionService(new FileSecurityKeyProvider(keyFile));
        SqliteModelRepository repository = new SqliteModelRepository(indexDb, encryptionService);

        ModelConfig model = ModelConfig.builder()
                .name("GPT-4o")
                .reasoningEffort(com.sqlai.harness.model.ReasoningEffort.LOW)
                .provider(ModelProviderType.OPENAI)
                .modelId("gpt-4o")
                .apiUrl("https://api.openai.com/v1")
                .apiKey("sk-secret-test-key-12345")
                .contextWindow(128000)
                .supportsTools(true)
                .isDefault(true)
                .build();

        repository.save(model);

        assertTrue(keyFile.toFile().exists());

        try (Connection conn = new SqliteConnectionFactory().getConnection(indexDb);
             PreparedStatement stmt = conn.prepareStatement("SELECT api_key FROM models WHERE id = ?")) {
            stmt.setString(1, model.getId());
            try (ResultSet rs = stmt.executeQuery()) {
                assertTrue(rs.next());
                String storedRaw = rs.getString("api_key");
                assertNotEquals("sk-secret-test-key-12345", storedRaw);
                assertFalse(storedRaw.contains("sk-secret"));
            }
        }

        Optional<ModelConfig> loaded = repository.findById(model.getId());
        assertTrue(loaded.isPresent());
        assertEquals(model.getReasoningEffort(), loaded.get().getReasoningEffort());
        assertEquals("sk-secret-test-key-12345", loaded.get().getApiKey());
        assertEquals("GPT-4o", loaded.get().getName());
        assertTrue(loaded.get().isDefault());

        ModelConfig second = ModelConfig.builder()
                .name("Claude Sonnet")
                .provider(ModelProviderType.ANTHROPIC)
                .modelId("claude-3-7-sonnet-20250219")
                .apiKey("sk-ant-key")
                .isDefault(true)
                .build();
        repository.save(second);

        Optional<ModelConfig> defaultModel = repository.findDefault();
        assertTrue(defaultModel.isPresent());
        assertEquals(second.getId(), defaultModel.get().getId());
        assertFalse(repository.findById(model.getId()).orElseThrow().isDefault());

        repository.deleteById(model.getId());
        assertEquals(1, repository.findAll().size());
    }

    @Test
    void harnessRepositoryCrudForOpenCode() {
        Path indexDb = tempDir.resolve("index.db");
        SqliteHarnessRepository repository = new SqliteHarnessRepository(indexDb);

        HarnessConfig openCode = HarnessConfig.builder()
                .name("OpenCode")
                .type(HarnessType.OPENCODE)
                .command("opencode")
                .defaultArgs("run")
                .enabled(true)
                .build();

        repository.save(openCode);
        List<HarnessConfig> all = repository.findAll();
        assertEquals(1, all.size());
        assertEquals(HarnessType.OPENCODE, all.get(0).getType());
        assertEquals("opencode", all.get(0).getCommand());

        repository.deleteById(openCode.getId());
        assertTrue(repository.findAll().isEmpty());
    }

    @Test
    void conversationRepositoryPersistsConversationsAndMessages() {
        Path projectDb = tempDir.resolve("project.db");
        SqliteConversationRepository repository = new SqliteConversationRepository();

        ConversationRecord conv = ConversationRecord.create("Analyze users", "PLAN", "model-1", "harness-1");
        repository.saveConversation(projectDb, conv);

        MessageRecord userMsg = MessageRecord.of(conv.conversationId(), MessageType.USER, "List all tables");
        MessageRecord toolUse = MessageRecord.tool(conv.conversationId(), MessageType.TOOL_USE, "{}", "call-1", "list_tables", null);
        MessageRecord toolResult = MessageRecord.tool(conv.conversationId(), MessageType.TOOL_RESULT, "users, orders", "call-1", "list_tables", null);
        repository.appendMessage(projectDb, userMsg);
        repository.appendMessage(projectDb, toolUse);
        repository.appendMessage(projectDb, toolResult);

        repository.saveConversation(projectDb, new ConversationRecord(conv.conversationId(), "Renamed", "ACT",
                "model-2", conv.harnessId(), conv.createdAt()));
        assertEquals("Renamed", repository.findConversation(projectDb, conv.conversationId()).orElseThrow().title());
        assertEquals(1, repository.listConversations(projectDb).size());
        List<MessageRecord> messages = repository.listMessages(projectDb, conv.conversationId());
        assertEquals(3, messages.size());
        assertEquals(MessageType.USER, messages.get(0).type());
        assertEquals(MessageType.TOOL_USE, messages.get(1).type());
        assertEquals(MessageType.TOOL_RESULT, messages.get(2).type());

        repository.deleteConversation(projectDb, conv.conversationId());
        assertTrue(repository.listConversations(projectDb).isEmpty());
        assertTrue(repository.listMessages(projectDb, conv.conversationId()).isEmpty());
    }

    @Test
    void batchRemovalRollsBackOnFailureAndPreservesUncheckedModels() throws Exception {
        var path = tempDir.resolve("models.db");
        var repo = new SqliteModelRepository(path, new AesGcmEncryptionService(new FileSecurityKeyProvider(tempDir.resolve("key"))));
        var first = ModelConfig.builder().id("a").name("Alpha").modelId("a").provider(ModelProviderType.OPENAI).build();
        repo.saveAll(List.of(first, first.toBuilder().id("b").build(), first.toBuilder().id("c").build()));
        try (var db = new SqliteConnectionFactory().getConnection(path); var stmt = db.createStatement()) {
            stmt.execute("CREATE TRIGGER prevent_delete BEFORE DELETE ON models WHEN OLD.id='b' BEGIN SELECT RAISE(ABORT, 'blocked'); END");
            org.junit.jupiter.api.Assertions.assertThrows(com.sqlai.core.project.exception.ProjectException.class,
                    () -> repo.deleteByIds(List.of("a", "b")));
            assertEquals(3, repo.findAll().size());
            stmt.execute("DROP TRIGGER prevent_delete");
        }
        repo.deleteByIds(List.of("a", "b"));
        assertEquals(List.of("c"), repo.findAll().stream().map(ModelConfig::getId).toList());
    }
}
