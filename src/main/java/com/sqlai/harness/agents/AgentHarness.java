package com.sqlai.harness.agents;

import java.util.concurrent.CompletableFuture;

import com.sqlai.harness.events.HarnessEventBus;

public interface AgentHarness {

    CompletableFuture<Void> run(AgentRunRequest request, HarnessEventBus eventBus);

    void cancel();
}
