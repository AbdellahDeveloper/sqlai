package com.sqlai.harness.persistence;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import com.sqlai.harness.model.ConversationRecord;
import com.sqlai.harness.model.MessageRecord;

public interface ConversationRepository {

    void saveConversation(Path projectDbPath, ConversationRecord conversation);

    Optional<ConversationRecord> findConversation(Path projectDbPath, String conversationId);

    List<ConversationRecord> listConversations(Path projectDbPath);

    void deleteConversation(Path projectDbPath, String conversationId);

    void appendMessage(Path projectDbPath, MessageRecord message);

    List<MessageRecord> listMessages(Path projectDbPath, String conversationId);
}
