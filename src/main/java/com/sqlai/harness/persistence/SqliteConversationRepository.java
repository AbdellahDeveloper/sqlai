package com.sqlai.harness.persistence;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import com.sqlai.core.project.database.ProjectDatabaseConnectionFactory;
import com.sqlai.core.project.database.SqliteConnectionFactory;
import com.sqlai.core.project.exception.ProjectException;
import com.sqlai.harness.model.ConversationRecord;
import com.sqlai.harness.model.MessageRecord;
import com.sqlai.harness.model.MessageType;

public class SqliteConversationRepository implements ConversationRepository {

    private final ProjectDatabaseConnectionFactory connectionFactory;
    private final HarnessDatabaseInitializer initializer;

    public SqliteConversationRepository() {
        this(new SqliteConnectionFactory(), new HarnessDatabaseInitializer());
    }

    public SqliteConversationRepository(
            ProjectDatabaseConnectionFactory connectionFactory,
            HarnessDatabaseInitializer initializer
    ) {
        this.connectionFactory = Objects.requireNonNull(connectionFactory, "Connection factory cannot be null");
        this.initializer = Objects.requireNonNull(initializer, "Initializer cannot be null");
    }

    @Override
    public void saveConversation(Path projectDbPath, ConversationRecord conversation) {
        Objects.requireNonNull(projectDbPath, "Project DB path cannot be null");
        Objects.requireNonNull(conversation, "Conversation cannot be null");
        try {
            initializer.initializeProject(projectDbPath);
            String sql = """
                INSERT INTO conversations (
                    conversation_id, title, mode, model_id, harness_id, created_at
                ) VALUES (?, ?, ?, ?, ?, ?)
                ON CONFLICT(conversation_id) DO UPDATE SET title=excluded.title,
                    mode=excluded.mode, model_id=excluded.model_id, harness_id=excluded.harness_id
            """;
            try (Connection connection = connectionFactory.getConnection(projectDbPath);
                 PreparedStatement stmt = connection.prepareStatement(sql)) {
                stmt.setString(1, conversation.conversationId());
                stmt.setString(2, conversation.title());
                stmt.setString(3, conversation.mode());
                stmt.setString(4, conversation.modelId());
                stmt.setString(5, conversation.harnessId());
                stmt.setString(6, conversation.createdAt().toString());
                stmt.executeUpdate();
            }
        } catch (SQLException e) {
            throw new ProjectException("Failed to save conversation", e);
        }
    }

    @Override
    public Optional<ConversationRecord> findConversation(Path projectDbPath, String conversationId) {
        if (projectDbPath == null || conversationId == null || conversationId.isBlank()) {
            return Optional.empty();
        }
        try {
            initializer.initializeProject(projectDbPath);
            String sql = "SELECT conversation_id, title, mode, model_id, harness_id, created_at FROM conversations WHERE conversation_id = ?";
            try (Connection connection = connectionFactory.getConnection(projectDbPath);
                 PreparedStatement stmt = connection.prepareStatement(sql)) {
                stmt.setString(1, conversationId);
                try (ResultSet rs = stmt.executeQuery()) {
                    if (rs.next()) {
                        return Optional.of(mapConversation(rs));
                    }
                }
            }
            return Optional.empty();
        } catch (SQLException e) {
            throw new ProjectException("Failed to find conversation", e);
        }
    }

    @Override
    public List<ConversationRecord> listConversations(Path projectDbPath) {
        if (projectDbPath == null) {
            return List.of();
        }
        try {
            initializer.initializeProject(projectDbPath);
            List<ConversationRecord> list = new ArrayList<>();
            String sql = "SELECT conversation_id, title, mode, model_id, harness_id, created_at FROM conversations ORDER BY created_at DESC";
            try (Connection connection = connectionFactory.getConnection(projectDbPath);
                 PreparedStatement stmt = connection.prepareStatement(sql);
                 ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    list.add(mapConversation(rs));
                }
            }
            return list;
        } catch (SQLException e) {
            throw new ProjectException("Failed to list conversations", e);
        }
    }

    @Override
    public void deleteConversation(Path projectDbPath, String conversationId) {
        if (projectDbPath == null || conversationId == null || conversationId.isBlank()) {
            return;
        }
        try {
            initializer.initializeProject(projectDbPath);
            try (Connection connection = connectionFactory.getConnection(projectDbPath)) {
                try (PreparedStatement deleteMsgs = connection.prepareStatement("DELETE FROM messages WHERE conversation_id = ?")) {
                    deleteMsgs.setString(1, conversationId);
                    deleteMsgs.executeUpdate();
                }
                try (PreparedStatement deleteConv = connection.prepareStatement("DELETE FROM conversations WHERE conversation_id = ?")) {
                    deleteConv.setString(1, conversationId);
                    deleteConv.executeUpdate();
                }
            }
        } catch (SQLException e) {
            throw new ProjectException("Failed to delete conversation", e);
        }
    }

    @Override
    public void appendMessage(Path projectDbPath, MessageRecord message) {
        Objects.requireNonNull(projectDbPath, "Project DB path cannot be null");
        Objects.requireNonNull(message, "Message cannot be null");
        try {
            initializer.initializeProject(projectDbPath);
            String sql = """
                INSERT OR REPLACE INTO messages (
                    id, conversation_id, type, content, tool_call_id, tool_name, metadata, created_at
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?)
            """;
            try (Connection connection = connectionFactory.getConnection(projectDbPath);
                 PreparedStatement stmt = connection.prepareStatement(sql)) {
                stmt.setString(1, message.id());
                stmt.setString(2, message.conversationId());
                stmt.setString(3, message.type().name());
                stmt.setString(4, message.content());
                stmt.setString(5, message.toolCallId());
                stmt.setString(6, message.toolName());
                stmt.setString(7, message.metadataJson());
                stmt.setString(8, message.createdAt().toString());
                stmt.executeUpdate();
            }
        } catch (SQLException e) {
            throw new ProjectException("Failed to append message", e);
        }
    }

    @Override
    public List<MessageRecord> listMessages(Path projectDbPath, String conversationId) {
        if (projectDbPath == null || conversationId == null || conversationId.isBlank()) {
            return List.of();
        }
        try {
            initializer.initializeProject(projectDbPath);
            List<MessageRecord> list = new ArrayList<>();
            String sql = "SELECT id, conversation_id, type, content, tool_call_id, tool_name, metadata, created_at FROM messages WHERE conversation_id = ? ORDER BY rowid ASC";
            try (Connection connection = connectionFactory.getConnection(projectDbPath);
                 PreparedStatement stmt = connection.prepareStatement(sql)) {
                stmt.setString(1, conversationId);
                try (ResultSet rs = stmt.executeQuery()) {
                    while (rs.next()) {
                        list.add(new MessageRecord(
                                rs.getString("id"),
                                rs.getString("conversation_id"),
                                MessageType.valueOf(rs.getString("type")),
                                rs.getString("content"),
                                rs.getString("tool_call_id"),
                                rs.getString("tool_name"),
                                rs.getString("metadata"),
                                Instant.parse(rs.getString("created_at"))
                        ));
                    }
                }
            }
            return list;
        } catch (SQLException e) {
            throw new ProjectException("Failed to list messages", e);
        }
    }

    private ConversationRecord mapConversation(ResultSet rs) throws SQLException {
        return new ConversationRecord(
                rs.getString("conversation_id"),
                rs.getString("title"),
                rs.getString("mode"),
                rs.getString("model_id"),
                rs.getString("harness_id"),
                Instant.parse(rs.getString("created_at"))
        );
    }
}
