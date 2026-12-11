package com.sqlai.harness.agents;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicReference;

import com.sqlai.harness.events.HarnessEvent;
import com.sqlai.harness.events.HarnessEventBus;
import com.sqlai.harness.model.ConversationRecord;
import com.sqlai.harness.model.HarnessConfig;
import com.sqlai.harness.model.HarnessType;
import com.sqlai.harness.model.MessageRecord;
import com.sqlai.harness.model.MessageType;
import com.sqlai.harness.model.ModelConfig;
import com.sqlai.harness.persistence.ConversationRepository;
import com.sqlai.harness.persistence.HarnessRepository;
import com.sqlai.harness.persistence.ModelRepository;
import com.sqlai.harness.persistence.SqliteConversationRepository;
import com.sqlai.harness.persistence.SqliteHarnessRepository;
import com.sqlai.harness.persistence.SqliteModelRepository;
import com.sqlai.harness.policy.AgentMode;
import com.sqlai.harness.policy.ApprovalPolicy;
import com.sqlai.harness.policy.DefaultApprovalPolicy;
import com.sqlai.harness.policy.SessionApprovalRegistry;
import com.sqlai.harness.risk.JSqlParserRiskClassifier;
import com.sqlai.harness.tools.ToolExecutionContext;
import com.sqlai.harness.tools.ToolRegistry;

import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.UserMessage;

public class AgentHarnessFacade {

    private final ModelRepository modelRepository;
    private final HarnessRepository harnessRepository;
    private final ConversationRepository conversationRepository;
    private final HarnessEventBus eventBus;
    private final SessionApprovalRegistry sessionApprovalRegistry;
    private final HarnessFactory harnessFactory;
    private final AtomicReference<AgentHarness> runningHarness = new AtomicReference<>();

    public AgentHarnessFacade() {
        this(
                new SqliteModelRepository(),
                new SqliteHarnessRepository(),
                new SqliteConversationRepository(),
                new HarnessEventBus()
        );
    }

    public AgentHarnessFacade(
            ModelRepository modelRepository,
            HarnessRepository harnessRepository,
            ConversationRepository conversationRepository,
            HarnessEventBus eventBus
    ) {
        this.modelRepository = Objects.requireNonNull(modelRepository);
        this.harnessRepository = Objects.requireNonNull(harnessRepository);
        this.conversationRepository = Objects.requireNonNull(conversationRepository);
        this.eventBus = Objects.requireNonNull(eventBus);
        this.sessionApprovalRegistry = new SessionApprovalRegistry();
        ApprovalPolicy policy = new DefaultApprovalPolicy(new JSqlParserRiskClassifier(), sessionApprovalRegistry);
        this.harnessFactory = new HarnessFactory(ToolRegistry.createDefault(), policy, sessionApprovalRegistry);
    }

    public HarnessEventBus getEventBus() {
        return eventBus;
    }

    public List<ModelConfig> listModels() {
        return modelRepository.findAll();
    }

    public ModelConfig saveModel(ModelConfig model) {
        return modelRepository.save(model);
    }

    public void deleteModel(String id) {
        modelRepository.deleteById(id);
    }

    public Optional<ModelConfig> findDefaultModel() {
        return modelRepository.findDefault().or(() -> listModels().stream().findFirst());
    }

    public List<HarnessConfig> listHarnesses() {
        return harnessRepository.findAll();
    }

    public HarnessConfig saveHarness(HarnessConfig harness) {
        return harnessRepository.save(harness);
    }

    public void deleteHarness(String id) {
        harnessRepository.deleteById(id);
    }

    public List<ConversationRecord> listConversations(Path projectDbPath) {
        return conversationRepository.listConversations(projectDbPath);
    }

    public List<MessageRecord> listMessages(Path projectDbPath, String conversationId) {
        return conversationRepository.listMessages(projectDbPath, conversationId);
    }

    public ConversationRecord createConversation(Path projectDbPath, String title, AgentMode mode, String modelId, String harnessId) {
        ConversationRecord record = ConversationRecord.create(title, mode.name(), modelId, harnessId);
        if (projectDbPath != null) {
            conversationRepository.saveConversation(projectDbPath, record);
        }
        return record;
    }

    public CompletableFuture<Void> sendMessage(
            Path projectDbPath,
            ConversationRecord conversation,
            String prompt,
            AgentMode mode,
            ModelConfig modelConfig,
            HarnessConfig harnessConfig,
            ToolExecutionContext context,
            ApprovalHandler approvalHandler
    ) {
        if (projectDbPath != null) {
            conversationRepository.saveConversation(projectDbPath, conversation);
            conversationRepository.appendMessage(projectDbPath, MessageRecord.of(conversation.conversationId(), MessageType.USER, prompt));
        }

        List<ChatMessage> history = loadChatHistory(projectDbPath, conversation.conversationId());
        AgentHarness harness = harnessFactory.create(harnessConfig);
        runningHarness.set(harness);

        AutoCloseable assistantPersister = eventBus.subscribe(HarnessEvent.AssistantCompleted.class, event -> {
            if (event.conversationId().equals(conversation.conversationId()) && projectDbPath != null) {
                conversationRepository.appendMessage(projectDbPath, MessageRecord.of(conversation.conversationId(), MessageType.ASSISTANT, event.fullText()));
            }
        });

        AgentRunRequest request = new AgentRunRequest(
                conversation.conversationId(),
                prompt,
                mode,
                modelConfig,
                harnessConfig,
                history,
                context,
                approvalHandler
        );

        return harness.run(request, eventBus).whenComplete((v, ex) -> {
            runningHarness.compareAndSet(harness, null);
            try {
                assistantPersister.close();
            } catch (Exception ignored) {
            }
        });
    }

    public void cancelCurrentRun() {
        AgentHarness current = runningHarness.get();
        if (current != null) {
            current.cancel();
        }
    }

    public void clearSessionApprovals() {
        sessionApprovalRegistry.clear();
    }

    public static HarnessConfig builtInHarness() {
        return HarnessConfig.builder()
                .id("builtin-langchain4j")
                .name("Built-in Agent (LangChain4j)")
                .type(HarnessType.LANGCHAIN4J)
                .command("")
                .defaultArgs("")
                .enabled(true)
                .build();
    }

    private List<ChatMessage> loadChatHistory(Path projectDbPath, String conversationId) {
        if (projectDbPath == null) {
            return List.of();
        }
        List<MessageRecord> records = conversationRepository.listMessages(projectDbPath, conversationId);
        List<ChatMessage> history = new ArrayList<>();
        int lastIndex = Math.max(0, records.size() - 1);
        for (int i = 0; i < lastIndex; i++) {
            MessageRecord rec = records.get(i);
            if (rec.type() == MessageType.USER) {
                history.add(UserMessage.from(rec.content()));
            } else if (rec.type() == MessageType.ASSISTANT) {
                history.add(AiMessage.from(rec.content()));
            }
        }
        return history;
    }
}
