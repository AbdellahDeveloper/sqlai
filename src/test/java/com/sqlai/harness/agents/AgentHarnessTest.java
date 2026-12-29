package com.sqlai.harness.agents;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.sqlai.harness.events.HarnessEvent;
import com.sqlai.harness.events.TimelineItem;
import com.sqlai.harness.events.HarnessEventBus;
import com.sqlai.harness.llm.SlidingWindowCompactionStrategy;
import com.sqlai.harness.model.HarnessConfig;
import com.sqlai.harness.model.HarnessType;
import com.sqlai.harness.model.ModelConfig;
import com.sqlai.harness.model.ModelProviderType;
import com.sqlai.harness.policy.AgentMode;
import com.sqlai.harness.policy.ApprovalMode;
import com.sqlai.harness.policy.ApprovalResponse;
import com.sqlai.harness.policy.DefaultApprovalPolicy;
import com.sqlai.harness.policy.SessionApprovalRegistry;
import com.sqlai.harness.risk.JSqlParserRiskClassifier;
import com.sqlai.harness.tools.ToolExecutionContext;
import com.sqlai.harness.tools.ToolRegistry;

import dev.langchain4j.agent.tool.ToolExecutionRequest;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.model.chat.StreamingChatModel;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.response.ChatResponse;
import dev.langchain4j.model.chat.response.StreamingChatResponseHandler;

class AgentHarnessTest {

    @TempDir
    Path tempDir;

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.EnumSource(ApprovalMode.class)
    void langChain4jHarnessStreamsTokensAndEnforcesApprovalInActMode(ApprovalMode mode) throws Exception {
        Queue<ChatResponse> responses = new ArrayDeque<>();
        ToolExecutionRequest writeReq = ToolExecutionRequest.builder()
                .id("call-1")
                .name("write_file")
                .arguments("{\"path\":\"query.sql\",\"content\":\"SELECT 1;\"}")
                .build();
        responses.add(ChatResponse.builder().aiMessage(AiMessage.from(writeReq)).build());
        responses.add(ChatResponse.builder().aiMessage(AiMessage.from("Done writing query.sql")).build());

        StreamingChatModel fakeModel = new StreamingChatModel() {
            @Override
            public void chat(ChatRequest chatRequest, StreamingChatResponseHandler handler) {
                ChatResponse next = responses.poll();
                if (next.aiMessage().text() != null) {
                    handler.onPartialResponse(next.aiMessage().text());
                }
                handler.onCompleteResponse(next);
            }
        };

        SessionApprovalRegistry sessionRegistry = new SessionApprovalRegistry();
        DefaultApprovalPolicy policy = new DefaultApprovalPolicy(new JSqlParserRiskClassifier(), sessionRegistry);
        LangChain4jAgentHarness harness = new LangChain4jAgentHarness(
                cfg -> fakeModel,
                ToolRegistry.createDefault(),
                policy,
                sessionRegistry,
                new SlidingWindowCompactionStrategy()
        );

        HarnessEventBus bus = new HarnessEventBus();
        List<HarnessEvent> events = new CopyOnWriteArrayList<>();
        bus.subscribe(events::add);

        AtomicBoolean approvalCalled = new AtomicBoolean(false);
        ModelConfig model = ModelConfig.builder()
                .name("TestModel")
                .provider(ModelProviderType.OPENAI)
                .modelId("gpt-4o")
                .apiKey("test")
                .build();

        ToolExecutionContext ctx = new ToolExecutionContext(null, null, tempDir, null, 100, 10, mode);
        AgentRunRequest req = new AgentRunRequest(
                "conv-1",
                "Write SELECT 1 to query.sql",
                AgentMode.ACT,
                model,
                AgentHarnessFacade.builtInHarness(),
                List.of(),
                ctx,
                (id, tool, payload, risk) -> {
                    approvalCalled.set(true);
                    return CompletableFuture.completedFuture(ApprovalResponse.approveOnce());
                }
        );

        harness.run(req, bus).get(10, java.util.concurrent.TimeUnit.SECONDS);

        assertEquals(mode != ApprovalMode.FULL, approvalCalled.get());
        approvalCalled.set(false);
        assertTrue(ctx.confirmCommit("INSERT INTO books VALUES (1)", 1));
        assertEquals(mode == ApprovalMode.ALWAYS, approvalCalled.get());
        assertTrue(Files.exists(tempDir.resolve("scripts/query.sql")));
        assertEquals("SELECT 1;", Files.readString(tempDir.resolve("scripts/query.sql")));
        assertTrue(events.stream().anyMatch(e -> e instanceof HarnessEvent.AssistantCompleted));
    }

    @Test
    void planModeBlocksWriteToolEvenIfModelRequestsIt() throws Exception {
        Queue<ChatResponse> responses = new ArrayDeque<>();
        ToolExecutionRequest writeReq = ToolExecutionRequest.builder()
                .id("call-2")
                .name("write_file")
                .arguments("{\"path\":\"blocked.sql\",\"content\":\"DROP TABLE x;\"}")
                .build();
        responses.add(ChatResponse.builder().aiMessage(AiMessage.from(writeReq)).build());
        responses.add(ChatResponse.builder().aiMessage(AiMessage.from("Cannot write in Plan mode.")).build());

        StreamingChatModel fakeModel = new StreamingChatModel() {
            @Override
            public void chat(ChatRequest chatRequest, StreamingChatResponseHandler handler) {
                handler.onCompleteResponse(responses.poll());
            }
        };

        SessionApprovalRegistry sessionRegistry = new SessionApprovalRegistry();
        DefaultApprovalPolicy policy = new DefaultApprovalPolicy(new JSqlParserRiskClassifier(), sessionRegistry);
        LangChain4jAgentHarness harness = new LangChain4jAgentHarness(
                cfg -> fakeModel,
                ToolRegistry.createDefault(),
                policy,
                sessionRegistry,
                new SlidingWindowCompactionStrategy()
        );

        ModelConfig model = ModelConfig.builder()
                .name("TestModel")
                .provider(ModelProviderType.OPENAI)
                .modelId("gpt-4o")
                .apiKey("test")
                .build();

        ToolExecutionContext ctx = new ToolExecutionContext(null, null, tempDir, null, 100, 10);
        AgentRunRequest req = new AgentRunRequest(
                "conv-2",
                "Create blocked.sql",
                AgentMode.PLAN,
                model,
                AgentHarnessFacade.builtInHarness(),
                List.of(),
                ctx,
                null
        );

        harness.run(req, new HarnessEventBus()).get(10, java.util.concurrent.TimeUnit.SECONDS);
        assertFalse(Files.exists(tempDir.resolve("scripts/blocked.sql")));
    }

    @Test
    void openCodeHarnessBuildsExpectedCliCommand() {
        OpenCodeHarness openCode = new OpenCodeHarness();
        HarnessConfig config = HarnessConfig.builder()
                .name("OpenCode")
                .type(HarnessType.OPENCODE)
                .command("opencode")
                .defaultArgs("run --model gpt-4o")
                .build();

        List<String> cmd = openCode.buildCommand(config, "Explain schema");
        assertEquals(List.of("opencode", "run", "--model", "gpt-4o", "Explain schema"), cmd);
    }

    @Test
    void cancellationRejectsPendingApprovalWithoutExecuting() throws Exception {
        var approval = new CompletableFuture<ApprovalResponse>();
        var entered = new CompletableFuture<Void>();
        var registry = new SessionApprovalRegistry();
        var harness = new LangChain4jAgentHarness(config -> new StreamingChatModel() {
            public void chat(ChatRequest request, StreamingChatResponseHandler handler) {
                var call = ToolExecutionRequest.builder().id("a").name("write_file")
                        .arguments("{\"path\":\"forbidden.sql\",\"content\":\"SELECT 1\"}").build();
                handler.onCompleteResponse(ChatResponse.builder().aiMessage(AiMessage.from(call)).build());
            }
        }, ToolRegistry.createDefault(), new DefaultApprovalPolicy(new JSqlParserRiskClassifier(), registry),
                registry, new SlidingWindowCompactionStrategy());
        var model = ModelConfig.builder().name("Fake").modelId("fake").provider(ModelProviderType.OPENAI).build();
        var request = new AgentRunRequest("chat", "test", AgentMode.ACT, model, AgentHarnessFacade.builtInHarness(),
                List.of(), new ToolExecutionContext(null, null, tempDir, null, 10, 5), (id, name, sql, risk) -> {
                    entered.complete(null);
                    return approval;
                });
        var run = harness.run(request, new HarnessEventBus());
        entered.get(3, java.util.concurrent.TimeUnit.SECONDS);
        harness.cancel();
        run.get(3, java.util.concurrent.TimeUnit.SECONDS);
        assertFalse(approval.complete(ApprovalResponse.approveOnce()));
        assertFalse(Files.exists(tempDir.resolve("scripts/forbidden.sql")));
    }

    @Test
    void repeatedRequestsEndTheOuterLoop() throws Exception {
        var registry = new SessionApprovalRegistry();
        var count = new java.util.concurrent.atomic.AtomicInteger();
        var harness = new LangChain4jAgentHarness(config -> new StreamingChatModel() {
            public void chat(ChatRequest request, StreamingChatResponseHandler handler) {
                var call = ToolExecutionRequest.builder().id("tool-" + count.incrementAndGet()).name("list_sql_files")
                        .arguments("{}").build();
                handler.onCompleteResponse(ChatResponse.builder().aiMessage(AiMessage.from(call)).build());
            }
        }, ToolRegistry.createDefault(), new DefaultApprovalPolicy(new JSqlParserRiskClassifier(), registry),
                registry, new SlidingWindowCompactionStrategy());
        var model = ModelConfig.builder().name("Test").modelId("test").provider(ModelProviderType.OPENAI).build();
        var request = new AgentRunRequest("loop", "list", AgentMode.PLAN, model, AgentHarnessFacade.builtInHarness(),
                List.of(), new ToolExecutionContext(null, null, tempDir, null, 10, 5), null);
        var bus = new HarnessEventBus();
        var errors = new CopyOnWriteArrayList<HarnessEvent.AgentError>();
        bus.subscribe(HarnessEvent.AgentError.class, errors::add);
        harness.run(request, bus).get(3, java.util.concurrent.TimeUnit.SECONDS);
        assertEquals(4, count.get());
        assertEquals(1, errors.size());
    }

    @Test
    void searchRequiresExplicitOptInAndApprovalForEachQuery() throws Exception {
        for (boolean enabled : List.of(false, true)) {
            var context = new ToolExecutionContext(null, null, tempDir, null, 10, 5);
            var sent = new CopyOnWriteArrayList<String>();
            var reviewed = new CopyOnWriteArrayList<String>();
            if (enabled) {
                context.enableSearch(new com.sqlai.harness.web.WebSearchProvider() {
                    public String name() {
                        return "Test provider";
                    }

                    public String search(String query) {
                        sent.add(query);
                        return "Source https://example.org/select";
                    }
                });
            }
            var registry = new SessionApprovalRegistry();
            var harness = new LangChain4jAgentHarness(config -> new StreamingChatModel() {
                int step;
                public void chat(ChatRequest request, StreamingChatResponseHandler handler) {
                    assertEquals(enabled, request.toolSpecifications().stream().anyMatch(t -> t.name().equals("web_search")));
                    if (++step == 3) {
                        handler.onCompleteResponse(ChatResponse.builder().aiMessage(AiMessage.from("Done")).build());
                        return;
                    }
                    var call = ToolExecutionRequest.builder().name("web_search").id("q" + step)
                            .arguments("{\"query\":\"docs " + step + "\"}").build();
                    handler.onPartialResponse("Search " + step);
                    var reply = AiMessage.builder().text("Search " + step).toolExecutionRequests(List.of(call)).build();
                    handler.onCompleteResponse(ChatResponse.builder().aiMessage(reply).build());
                }
            }, ToolRegistry.createDefault(), new DefaultApprovalPolicy(new JSqlParserRiskClassifier(), registry),
                    registry, new SlidingWindowCompactionStrategy());
            var config = ModelConfig.builder().name("Test").provider(ModelProviderType.OPENAI).modelId("mock").build();
            var run = new AgentRunRequest("chat", "test", AgentMode.PLAN, config, AgentHarnessFacade.builtInHarness(),
                    List.of(), context, (id, tool, query, risk) -> {
                        reviewed.add(query);
                        return CompletableFuture.completedFuture(query.endsWith("1") ? ApprovalResponse.reject("No") : ApprovalResponse.approveOnce());
                    });
            var bus = new HarnessEventBus();
            var statuses = new CopyOnWriteArrayList<HarnessEvent.ToolStatus>();
            bus.subscribe(HarnessEvent.ToolCallCompleted.class, event -> statuses.add(event.status()));
            var timeline = new CopyOnWriteArrayList<TimelineItem>();
            bus.subscribeTimeline((chat, item) -> timeline.add(item));
            var sources = new CopyOnWriteArrayList<String>();
            bus.subscribe(HarnessEvent.AssistantCompleted.class, event -> sources.addAll(event.sources()));
            harness.run(run, bus).get(5, java.util.concurrent.TimeUnit.SECONDS);
            if (enabled) {
                assertEquals(List.of(HarnessEvent.ToolStatus.REJECTED, HarnessEvent.ToolStatus.DONE), statuses);
                assertEquals(List.of("Assistant", "Call", "Result", "Assistant", "Call", "Result", "Assistant", "Finished"),
                        timeline.stream().map(item -> item.getClass().getSimpleName()).toList());
                assertEquals("", ((TimelineItem.Result) timeline.get(2)).output());
                assertEquals(new TimelineItem.Assistant("Search 2", List.of(), true), timeline.get(3));
            }
            assertEquals(enabled ? List.of("docs 1", "docs 2") : List.of(), reviewed);
            assertEquals(enabled ? List.of("docs 2") : List.of(), sent);
            assertEquals(enabled ? List.of("https://example.org/select") : List.of(), sources);
        }
    }
}
