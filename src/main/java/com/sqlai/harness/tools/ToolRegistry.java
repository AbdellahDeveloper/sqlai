package com.sqlai.harness.tools;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.sqlai.harness.policy.AgentMode;

import dev.langchain4j.agent.tool.ToolSpecification;

public class ToolRegistry {

    private final Map<String, HarnessTool> tools = new LinkedHashMap<>();

    public void register(HarnessTool tool) {
        if (tool != null) {
            tools.put(tool.name(), tool);
        }
    }

    public Optional<HarnessTool> find(String name) {
        return Optional.ofNullable(tools.get(name));
    }

    public List<ToolSpecification> specificationsForMode(AgentMode mode) {
        AgentMode effective = mode != null ? mode : AgentMode.PLAN;
        return tools.values().stream()
                .filter(tool -> effective == AgentMode.ACT || !tool.isWriteTool())
                .map(HarnessTool::specification)
                .toList();
    }

    public Collection<HarnessTool> allTools() {
        return Collections.unmodifiableCollection(tools.values());
    }

    public static ToolRegistry createDefault() {
        ToolRegistry registry = new ToolRegistry();
        registry.register(new ListTablesTool());
        registry.register(new DescribeTableTool());
        registry.register(new SearchSchemaTool());
        registry.register(new ExplainQueryTool());
        registry.register(new RunSelectTool());
        registry.register(new RunWriteSqlTool());
        registry.register(new GetEditorStateTool());
        registry.register(new AddSqlToEditorTool());
        registry.register(new ListSqlFilesTool());
        registry.register(new RunSqlFileTool());
        registry.register(new ReadProjectFileTool());
        registry.register(new WriteProjectFileTool(true));
        registry.register(new UpdateProjectFileTool());
        registry.register(new WriteProjectFileTool());
        return registry;
    }
}
