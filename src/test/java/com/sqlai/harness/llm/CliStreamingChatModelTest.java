package com.sqlai.harness.llm;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.sqlai.harness.agents.HarnessFactory;
import com.sqlai.harness.agents.LangChain4jAgentHarness;
import com.sqlai.harness.model.HarnessConfig;
import com.sqlai.harness.model.HarnessType;
import com.sqlai.harness.model.ModelConfig;
import com.sqlai.harness.model.ModelProviderType;
import com.sqlai.harness.model.ReasoningEffort;
import com.sqlai.harness.policy.DefaultApprovalPolicy;
import com.sqlai.harness.policy.SessionApprovalRegistry;
import com.sqlai.harness.risk.JSqlParserRiskClassifier;
import com.sqlai.harness.tools.ToolRegistry;

import dev.langchain4j.data.message.AiMessage;

class CliStreamingChatModelTest {

    @Test
    void modelConfigDisplayIdentifierFormatsCliPrefixes() {
        ModelConfig openCode = ModelConfig.builder()
                .name("GPT-4o")
                .provider(ModelProviderType.OPENCODE)
                .modelId("openai/gpt-4o")
                .build();
        assertEquals("opencode/openai/gpt-4o", openCode.getDisplayIdentifier());

        ModelConfig openCodePrefixed = ModelConfig.builder()
                .name("GPT-4o")
                .provider(ModelProviderType.OPENCODE)
                .modelId("opencode/gpt-4o")
                .build();
        assertEquals("opencode/gpt-4o", openCodePrefixed.getDisplayIdentifier());

        ModelConfig antigravity = ModelConfig.builder()
                .name("Gemini 4 Hydrogen (Medium)")
                .provider(ModelProviderType.ANTIGRAVITY)
                .modelId("gemini-4-hydrogen-medium")
                .build();
        assertEquals("antigravity/gemini-4-hydrogen-medium", antigravity.getDisplayIdentifier());

        ModelConfig openAi = ModelConfig.builder()
                .name("GPT-4o")
                .provider(ModelProviderType.OPENAI)
                .modelId("gpt-4o")
                .build();
        assertEquals("GPT-4o", openAi.getDisplayIdentifier());
    }

    @Test
    void antigravityCliBuildsCommandWithEffortAndStreamJson() throws Exception {
        ModelConfig cfg = ModelConfig.builder()
                .name("Gemini 4 Hydrogen")
                .provider(ModelProviderType.ANTIGRAVITY)
                .modelId("antigravity/gemini-4-hydrogen-medium")
                .reasoningEffort(ReasoningEffort.EXTRA_HIGH)
                .build();

        AntigravityCliStreamingChatModel model = new AntigravityCliStreamingChatModel(cfg);
        List<String> cmd = model.buildCommand();

        assertEquals(List.of("agy", "--input-format", "stream-json", "--output-format", "stream-json",
                "--model", "gemini-4-hydrogen-medium", "--disable-slash-commands", "--sandbox"), cmd.subList(0, 9));
        assertEquals(List.of("--effort", "xhigh"), cmd.subList(9, cmd.size()));
        var event = CliStreamingChatModelSupport.MAPPER.readTree(model.input("hello"));
        assertEquals("user", event.get("event").asText());
        assertEquals("hello", event.at("/message/content").asText());
    }

    @Test
    void openCodeCliBuildsCommandWithJsonFormat() {
        ModelConfig cfg = ModelConfig.builder()
                .name("OpenCode Big Pickle")
                .provider(ModelProviderType.OPENCODE)
                .modelId("opencode/big-pickle")
                .build();

        OpenCodeCliStreamingChatModel model = new OpenCodeCliStreamingChatModel(cfg);
        List<String> cmd = model.buildCommand();

        assertEquals(List.of(
                "opencode",
                "run",
                "--standalone",
                "--format", "json",
                "--model", "opencode/big-pickle"
        ), cmd);
    }

    @Test
    void streamingModelFactoryCreatesCliModels() {
        StreamingModelFactory factory = new StreamingModelFactory();
        ModelConfig agyCfg = ModelConfig.builder()
                .name("AGY")
                .provider(ModelProviderType.ANTIGRAVITY)
                .modelId("gemini-4-hydrogen-low")
                .build();
        ModelConfig ocCfg = ModelConfig.builder()
                .name("OC")
                .provider(ModelProviderType.OPENCODE)
                .modelId("gpt-4o")
                .build();

        assertInstanceOf(AntigravityCliStreamingChatModel.class, factory.create(agyCfg));
        assertInstanceOf(OpenCodeCliStreamingChatModel.class, factory.create(ocCfg));
    }

    @Test
    void harnessFactoryAlwaysReturnsBuiltInHarness() {
        SessionApprovalRegistry registry = new SessionApprovalRegistry();
        HarnessFactory factory = new HarnessFactory(
                ToolRegistry.createDefault(),
                new DefaultApprovalPolicy(new JSqlParserRiskClassifier(), registry),
                registry
        );

        HarnessConfig openCodeHarness = HarnessConfig.builder()
                .name("OpenCode")
                .type(HarnessType.OPENCODE)
                .command("opencode")
                .build();

        assertInstanceOf(LangChain4jAgentHarness.class, factory.create(openCodeHarness));
        assertInstanceOf(LangChain4jAgentHarness.class, factory.create(null));
    }

    @Test
    void parsesToolCallsFromCliOutput() {
        AiMessage toolMsg = CliStreamingChatModelSupport.parseAssistantMessage(
                "```json\n{\"tool_calls\":[{\"name\":\"list_tables\",\"arguments\":{\"schema\":\"public\"}}]}\n```"
        );
        assertTrue(toolMsg.hasToolExecutionRequests());
        assertEquals(1, toolMsg.toolExecutionRequests().size());
        assertEquals("list_tables", toolMsg.toolExecutionRequests().get(0).name());
        assertEquals("{\"schema\":\"public\"}", toolMsg.toolExecutionRequests().get(0).arguments());

        AiMessage textMsg = CliStreamingChatModelSupport.parseAssistantMessage("Here are the tables.");
        assertFalse(textMsg.hasToolExecutionRequests());
        assertEquals("Here are the tables.", textMsg.text());
    }

    @Test
    void exampleJsonInsideProseIsNotExecuted() {
        var message = CliStreamingChatModelSupport.parseAssistantMessage(
                "For example: {\"tool_calls\":[{\"name\":\"list_tables\",\"arguments\":{}}]}");
        assertFalse(message.hasToolExecutionRequests());
    }

    @Test
    @org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable(named = "SQLAI_TEST_OC", matches = ".+")
    void openCodeStream() throws Exception {
        checkCli(ModelProviderType.OPENCODE, System.getenv("SQLAI_TEST_OC"));
    }

    @Test
    @org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable(named = "SQLAI_TEST_AGY", matches = ".+")
    void antigravityStream() throws Exception {
        checkCli(ModelProviderType.ANTIGRAVITY, System.getenv("SQLAI_TEST_AGY"));
    }

    private void checkCli(ModelProviderType provider, String id) throws Exception {
        var config = ModelConfig.builder().name("Smoke test").provider(provider).modelId(id).build();
        new ModelConnectionTest().check(config).get(50, java.util.concurrent.TimeUnit.SECONDS);
    }
}
