package com.sqlai.harness.agents;

import com.sqlai.core.db.dto.ConnectionConfig;
import com.sqlai.harness.model.ModelConfig;
import com.sqlai.harness.model.ModelProviderType;
import com.sqlai.harness.policy.AgentMode;
import com.sqlai.harness.tools.ToolExecutionContext;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class AgentSystemPromptTest {
    private String prompt(AgentMode mode, String database, boolean tools) {
        var config = new ConnectionConfig("private-host", 3306, "original", "private-user", true, "private-password");
        var context = new ToolExecutionContext("MySQL", config, null, null, 50, 10);
        context.selectDatabase(database);
        var model = ModelConfig.builder().name("Test").modelId("test").provider(ModelProviderType.OPENAI)
                .supportsTools(tools).build();
        return AgentSystemPrompt.build(new AgentRunRequest("test", "private-question", mode, model,
                AgentHarnessFacade.builtInHarness(), List.of(), context, null));
    }

    @Test
    void scopesInstructionsToCurrentWorkspace() {
        String act = prompt(AgentMode.ACT, "library", true);
        assertTrue(act.contains("Act"));
        assertTrue(act.contains("MySQL"));
        assertTrue(act.contains("library"));
        assertTrue(act.contains("update_file"));
        assertFalse(act.contains("private-"));
        assertFalse(act.contains("original"));
        assertFalse(act.contains("web_search"));
    }

    @Test
    void distinguishesReadOnlyAndUnavailableTools() {
        String plan = prompt(AgentMode.PLAN, "", true);
        assertTrue(plan.contains("Plan"));
        assertTrue(plan.contains("read-only"));
        assertTrue(plan.contains("not selected"));
        assertFalse(plan.contains("update_file"));
        String offline = prompt(AgentMode.ACT, "library", false);
        assertTrue(offline.contains("No tools"));
        assertFalse(offline.contains("run_write_sql"));
        assertFalse(offline.contains("update_file"));
    }
}
