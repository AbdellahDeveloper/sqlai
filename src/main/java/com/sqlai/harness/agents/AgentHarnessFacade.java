package com.sqlai.harness.agents;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicReference;

import com.sqlai.harness.events.TimelineItem;
import com.sqlai.harness.events.HarnessEventBus;
import com.sqlai.harness.llm.CliModelDiscoveryService;
import com.sqlai.harness.llm.OllamaService;
import com.sqlai.harness.model.ConversationRecord;
import com.sqlai.harness.model.HarnessConfig;
import com.sqlai.harness.model.HarnessType;
import com.sqlai.harness.model.MessageRecord;
import com.sqlai.harness.model.MessageType;
import com.sqlai.harness.model.ModelConfig;
import com.sqlai.harness.model.ModelProviderType;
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
import com.sqlai.harness.risk.ClefFlashRiskClassifier;
import com.sqlai.harness.risk.CloudflareSettings;
import com.sqlai.harness.tools.ToolExecutionContext;
import com.sqlai.harness.tools.ToolRegistry;

import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.UserMessage;

public class AgentHarnessFacade {

    private final CloudflareSettings cloudflare = new CloudflareSettings();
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
        ApprovalPolicy policy = new DefaultApprovalPolicy(new ClefFlashRiskClassifier(cloudflare), sessionApprovalRegistry);
        this.harnessFactory = new HarnessFactory(ToolRegistry.createDefault(), policy, sessionApprovalRegistry);
    }

    public CloudflareSettings cloudflare() {
        return cloudflare;
    }

    public void saveConversation(Path path, ConversationRecord conversation) {
        conversationRepository.saveConversation(path, conversation);
    }

    public void deleteConversation(Path path, String id) {
        conversationRepository.deleteConversation(path, id);
    }

    public HarnessEventBus getEventBus() {
        return eventBus;
    }

    public List<ModelConfig> listModels() {
        return modelRepository.findAll();
    }

    public List<ModelConfig> availableModels() {
        return com.sqlai.harness.llm.FreePiModel.available(listModels());
    }

    public ModelConfig saveModel(ModelConfig model) {
        if (com.sqlai.harness.llm.FreePiModel.shared(model)) throw new IllegalArgumentException("Shared model is read-only");
        return modelRepository.save(model);
    }

    public void deleteModels(List<String> ids) {
        modelRepository.deleteByIds(ids);
    }

    public void deleteModel(String id) {
        modelRepository.deleteById(id);
    }

    public Optional<ModelConfig> findDefaultModel() {
        return modelRepository.findDefault().or(() -> availableModels().stream().findFirst());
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
            ToolExecutionContext context,
            ApprovalHandler approvalHandler
    ) {
        return sendMessage(projectDbPath, conversation, prompt, mode, modelConfig, builtInHarness(), context, approvalHandler);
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
        AgentHarness harness = harnessFactory.create(harnessConfig);
        if (!runningHarness.compareAndSet(null, harness)) {
            return CompletableFuture.failedFuture(new IllegalStateException("An agent run is already in progress"));
        }
        return CompletableFuture.supplyAsync(() -> {
            List<ChatMessage> history = loadChatHistory(projectDbPath, conversation.conversationId());
            if (projectDbPath != null) {
                conversationRepository.saveConversation(projectDbPath, conversation);
                conversationRepository.appendMessage(projectDbPath, new TimelineItem.User(prompt, mode.getDisplayName()).save(conversation.conversationId()));
            }
            return new AgentRunRequest(conversation.conversationId(), prompt, mode, modelConfig,
                    harnessConfig, history, context, approvalHandler);
        }).thenCompose(request -> {
            var subscription = eventBus.subscribeTimeline((chat, item) -> {
                if (conversation.conversationId().equals(chat) && projectDbPath != null) {
                    conversationRepository.appendMessage(projectDbPath, item.save(chat));
                }
            });
            return harness.run(request, eventBus).whenComplete((v, error) -> {
                try {
                    subscription.close();
                } catch (Exception ex) {
                    throw new IllegalStateException("Unable to close conversation listener", ex);
                }
            });
        }).whenComplete((v, error) -> runningHarness.compareAndSet(harness, null));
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

    public List<ModelConfig> discoverAndImportModels(ModelProviderType provider, String command, String apiKey) {
        CliModelDiscoveryService discoveryService = new CliModelDiscoveryService();
        List<ModelConfig> discovered = switch (provider) {
            case OLLAMA -> new OllamaService(command, apiKey).discover();
            case ANTIGRAVITY -> discoveryService.discoverAntigravityModels(command);
            case OPENCODE -> discoveryService.discoverOpenCodeModels(command);
            default -> List.of();
        };
        if (discovered.isEmpty()) {
            return List.of();
        }
        Set<String> existingKeys = new HashSet<>();
        for (ModelConfig m : listModels()) {
            existingKeys.add(modelKey(m));
        }
        List<ModelConfig> toImport = new ArrayList<>();
        for (ModelConfig candidate : discovered) {
            String key = modelKey(candidate);
            if (existingKeys.add(key)) {
                toImport.add(candidate);
            }
        }
        return modelRepository.saveAll(toImport);
    }

    private static String modelKey(ModelConfig model) {
        String endpoint = "";
        if (model.getProvider() == ModelProviderType.OLLAMA) {
            try {
                endpoint = OllamaService.baseUrl(model.getApiUrl());
            } catch (IllegalArgumentException ignored) {
                endpoint = model.getApiUrl();
            }
        }
        return model.getProvider().name() + "|" + endpoint + "|" + model.getModelId().toLowerCase(java.util.Locale.ROOT);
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
        for (MessageRecord rec : records) {
            if (rec.content() == null || rec.content().isBlank()) {
                continue;
            }
            if (rec.type() == MessageType.USER) {
                history.add(UserMessage.from(rec.content()));
            } else if (rec.type() == MessageType.ASSISTANT) {
                history.add(AiMessage.from(rec.content()));
            }
        }
        return history;
    }
}
