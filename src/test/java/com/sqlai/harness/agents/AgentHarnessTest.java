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
import com.sqlai.harness.events.HarnessEventBus;
import com.sqlai.harness.llm.SlidingWindowCompactionStrategy;
import com.sqlai.harness.model.HarnessConfig;
import com.sqlai.harness.model.HarnessType;
import com.sqlai.harness.model.ModelConfig;
import com.sqlai.harness.model.ModelProviderType;
import com.sqlai.harness.policy.AgentMode;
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

    @Test
    void langChain4jHarnessStreamsTokensAndEnforcesApprovalInActMode() throws Exception {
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

        ToolExecutionContext ctx = new ToolExecutionContext(null, null, tempDir, null, 100, 10);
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

        harness.run(req, bus).get();

        assertTrue(approvalCalled.get());
        assertTrue(Files.exists(tempDir.resolve("query.sql")));
        assertEquals("SELECT 1;", Files.readString(tempDir.resolve("query.sql")));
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

        harness.run(req, new HarnessEventBus()).get();
        assertFalse(Files.exists(tempDir.resolve("blocked.sql")));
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
}
