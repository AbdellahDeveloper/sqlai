package com.sqlai.harness.llm;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sqlai.harness.agents.AgentHarnessFacade;
import com.sqlai.harness.agents.AgentRunRequest;
import com.sqlai.harness.agents.LangChain4jAgentHarness;
import com.sqlai.harness.events.HarnessEvent;
import com.sqlai.harness.events.HarnessEventBus;
import com.sqlai.core.project.security.AesGcmEncryptionService;
import com.sqlai.harness.model.ModelProviderType;
import com.sqlai.harness.persistence.SqliteModelRepository;
import com.sqlai.harness.persistence.SqliteHarnessRepository;
import com.sqlai.harness.persistence.SqliteConversationRepository;
import com.sqlai.harness.policy.AgentMode;
import com.sqlai.harness.policy.ApprovalMode;
import com.sqlai.harness.policy.ApprovalResponse;
import com.sqlai.harness.policy.DefaultApprovalPolicy;
import com.sqlai.harness.policy.SessionApprovalRegistry;
import com.sqlai.harness.risk.JSqlParserRiskClassifier;
import com.sqlai.harness.tools.ToolExecutionContext;
import com.sqlai.harness.tools.ToolRegistry;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

class OllamaServiceTest {
    private final ObjectMapper json = new ObjectMapper();
    private final List<JsonNode> chats = new CopyOnWriteArrayList<>();
    private HttpServer server;
    private String url;
    private volatile String requiredHeader = "Bearer test";

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        url = "http://127.0.0.1:" + server.getAddress().getPort();
        server.createContext("/api/tags", exchange -> respond(exchange, """
                {"models":[{"name":"sql:7b"},{"name":"small"},{"name":"embed"},{"name":"remote:cloud"}]}
                """));
        server.createContext("/api/show", exchange -> respond(exchange, switch (json.readTree(exchange.getRequestBody()).path("model").asText()) {
            case "sql:7b" -> """
                    {"capabilities":["completion","tools"],"model_info":{"general.architecture":"qwen","qwen.context_length":32768}}
                    """;
            case "small" -> """
                    {"capabilities":["completion"],"model_info":{"general.architecture":"phi","phi.context_length":4096}}
                    """;
            default -> """
                    {"capabilities":["embedding"]}
                    """;
        }));
        server.createContext("/api/chat", exchange -> {
            var request = json.readTree(exchange.getRequestBody());
            chats.add(request);
            boolean tool = request.path("tools").isArray() && request.path("messages").size() == 2;
            respond(exchange, (tool ? """
                    {"model":"sql:7b","message":{"role":"assistant","content":"","tool_calls":[{"function":{"name":"write_file","arguments":{"path":"test.sql","content":"SELECT 1;"}}}]},"done":false}
                    """ : """
                    {"model":"sql:7b","message":{"role":"assistant","content":"O"},"done":false}
                    {"model":"sql:7b","message":{"role":"assistant","content":"K"},"done":false}
                    """) + """
                    {"model":"sql:7b","message":{"role":"assistant","content":""},"done":true,"done_reason":"stop","prompt_eval_count":50,"eval_count":2}
                    """);
        });
        server.start();
    }

    private void respond(HttpExchange exchange, String body) throws IOException {
        try (exchange) {
            if (!java.util.Objects.equals(requiredHeader, exchange.getRequestHeaders().getFirst("Authorization"))) {
                exchange.sendResponseHeaders(401, -1);
                return;
            }
            byte[] data = body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", exchange.getRequestURI().getPath().endsWith("/chat")
                    ? "application/x-ndjson" : "application/json");
            exchange.sendResponseHeaders(200, data.length);
            exchange.getResponseBody().write(data);
        }
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    @Test
    void discoversChatModelsAndChecksConnection() throws Exception {
        var models = new OllamaService(url + "/api/", "test").discover();
        assertEquals(2, models.size());
        assertTrue(models.getFirst().isSupportsTools());
        assertEquals(8192, models.getFirst().getContextWindow());
        assertFalse(models.getLast().isSupportsTools());
        assertEquals(4096, models.getLast().getContextWindow());
        new ModelConnectionTest().check(models.getLast()).get(10, TimeUnit.SECONDS);
        assertEquals(4096, chats.getFirst().at("/options/num_ctx").asInt());
        assertEquals("small", chats.getFirst().path("model").asText());
        assertTrue(chats.getFirst().path("stream").asBoolean());
    }

    @Test
    void importsWithoutKeysAndPreservesExistingSettings(@TempDir Path folder) throws Exception {
        requiredHeader = null;
        var repository = new SqliteModelRepository(folder.resolve("index.db"), new AesGcmEncryptionService());
        var facade = new AgentHarnessFacade(repository, new SqliteHarnessRepository(),
                new SqliteConversationRepository(), new HarnessEventBus());
        var models = facade.discoverAndImportModels(ModelProviderType.OLLAMA, url, "");
        assertEquals(2, models.size());
        var model = models.getFirst().toBuilder().name("Custom").isDefault(true).build();
        facade.saveModel(model);
        assertTrue(facade.discoverAndImportModels(ModelProviderType.OLLAMA, url + "/api", "").isEmpty());
        var saved = repository.findDefault().orElseThrow();
        assertEquals("Custom", saved.getName());
        assertTrue(saved.getApiKey().isBlank());
        assertEquals(2, repository.findAll().size());
        new ModelConnectionTest().check(saved).get(10, TimeUnit.SECONDS);
    }

    @Test
    void handlesEndpointsAndAuthentication() {
        assertEquals(OllamaService.DEFAULT_URL, OllamaService.baseUrl(""));
        assertEquals(url, OllamaService.baseUrl(url + "/v1/"));
        assertThrows(IllegalArgumentException.class, () -> OllamaService.baseUrl("file:///tmp"));
        assertThrows(IllegalArgumentException.class, () -> OllamaService.baseUrl("http://user:password@localhost"));
        assertThrows(IllegalStateException.class, () -> new OllamaService(url, "").discover());
    }

    @Test
    void runsToolAndSendsResultBackToOllama(@TempDir Path folder) throws Exception {
        var model = new OllamaService(url, "test").discover().getFirst();
        var sessions = new SessionApprovalRegistry();
        var harness = new LangChain4jAgentHarness(new StreamingModelFactory()::create, ToolRegistry.createDefault(),
                new DefaultApprovalPolicy(new JSqlParserRiskClassifier(), sessions), sessions, new SlidingWindowCompactionStrategy());
        var bus = new HarnessEventBus();
        var events = new CopyOnWriteArrayList<HarnessEvent>();
        bus.subscribe(events::add);
        var context = new ToolExecutionContext(null, null, folder, null, 100, 10, ApprovalMode.ALWAYS);
        var request = new AgentRunRequest("local", "Save test.sql", AgentMode.ACT, model,
                AgentHarnessFacade.builtInHarness(), List.of(), context,
                (id, tool, payload, risk) -> CompletableFuture.completedFuture(ApprovalResponse.approveOnce()));
        harness.run(request, bus).get(15, TimeUnit.SECONDS);
        assertEquals(2, chats.size(), events::toString);
        assertEquals("SELECT 1;", Files.readString(folder.resolve("scripts/test.sql")));
        assertEquals("tool", chats.getLast().at("/messages/3/role").asText());
        assertTrue(events.stream().anyMatch(event -> event instanceof HarnessEvent.AssistantCompleted done
                && done.fullText().equals("OK")), events::toString);
    }
}
