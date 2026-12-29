package com.sqlai.harness.web;

import com.sqlai.harness.web.McpSearchProvider.Engine;
import java.util.prefs.Preferences;

public final class SearchSettings {
    private final Preferences prefs = Preferences.userNodeForPackage(SearchSettings.class);

    public Engine engine() {
        return Engine.valueOf(prefs.get("engine", Engine.EXA.name()));
    }

    public String endpoint(Engine engine) {
        return prefs.get(engine.name() + ".endpoint", engine.url);
    }

    public String tool(Engine engine) {
        return prefs.get(engine.name() + ".tool", engine.tool);
    }

    public McpSearchProvider provider() {
        var engine = engine();
        return new McpSearchProvider(engine, endpoint(engine), tool(engine));
    }

    public void save(Engine engine, String url, String tool) {
        new McpSearchProvider(engine, url, tool);
        if (engine.configurable()) {
            prefs.put(engine.name() + ".endpoint", url.strip());
            prefs.put(engine.name() + ".tool", tool.strip());
        }
        prefs.put("engine", engine.name());
    }
}
