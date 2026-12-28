package com.sqlai.harness.agents;

import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import com.sqlai.harness.events.HarnessEvent;
import com.sqlai.harness.events.HarnessEventBus;
import com.sqlai.harness.model.HarnessConfig;

public class OpenCodeHarness implements AgentHarness {

    private final AtomicBoolean cancelled = new AtomicBoolean(false);
    private final AtomicReference<Process> activeProcess = new AtomicReference<>();

    @Override
    public CompletableFuture<Void> run(AgentRunRequest request, HarnessEventBus eventBus) {
        cancelled.set(false);
        return CompletableFuture.runAsync(() -> {
            eventBus.publish(new HarnessEvent.RunStarted(request.conversationId(), request.prompt(), request.mode()));
            try {
                HarnessConfig config = request.harnessConfig();
                if (config == null || config.getCommand().isBlank()) {
                    throw new IllegalStateException("Harness command is not configured");
                }

                List<String> command = buildCommand(config, request.prompt());
                ProcessBuilder pb = new ProcessBuilder(command);
                pb.redirectErrorStream(true);

                String workDir = config.getWorkingDirectory();
                if (workDir != null && !workDir.isBlank()) {
                    pb.directory(new File(workDir));
                } else if (request.context() != null && request.context().getProjectRoot() != null) {
                    pb.directory(request.context().getProjectRoot().toFile());
                }

                Process process = pb.start();
                activeProcess.set(process);

                StringBuilder fullOutput = new StringBuilder();
                try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = reader.readLine()) != null && !cancelled.get()) {
                        String chunk = line + "\n";
                        fullOutput.append(chunk);
                        eventBus.publish(new HarnessEvent.TokenStreamed(request.conversationId(), chunk));
                    }
                }

                int exitCode = process.waitFor();
                if (!cancelled.get()) {
                    if (exitCode != 0 && fullOutput.isEmpty()) {
                        fullOutput.append("Harness exited with code ").append(exitCode);
                    }
                    eventBus.publish(new HarnessEvent.AssistantCompleted(request.conversationId(), fullOutput.toString()));
                }
                eventBus.publish(new HarnessEvent.RunFinished(request.conversationId(), cancelled.get(), 1));
            } catch (Exception e) {
                eventBus.publish(new HarnessEvent.AgentError(request.conversationId(), e.getMessage(), e));
                eventBus.publish(new HarnessEvent.RunFinished(request.conversationId(), cancelled.get(), 1));
            } finally {
                activeProcess.set(null);
            }
        });
    }

    @Override
    public void cancel() {
        cancelled.set(true);
        Process process = activeProcess.get();
        if (process != null && process.isAlive()) {
            process.destroyForcibly();
        }
    }

    List<String> buildCommand(HarnessConfig config, String prompt) {
        List<String> cmd = new ArrayList<>();
        cmd.add(config.getCommand().trim());
        String args = config.getDefaultArgs();
        if (args != null && !args.isBlank()) {
            Arrays.stream(args.trim().split("\\s+"))
                    .filter(s -> !s.isBlank())
                    .forEach(cmd::add);
        }
        cmd.add(prompt);
        return cmd;
    }
}
