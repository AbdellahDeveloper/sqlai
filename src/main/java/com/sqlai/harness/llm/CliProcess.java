package com.sqlai.harness.llm;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

final class CliProcess {
    interface Setup {
        void prepare(ProcessBuilder builder) throws IOException;
    }

    private volatile Process process;
    private volatile boolean cancelled;

    void cancel() {
        cancelled = true;
        stop(process);
    }

    private static void stop(Process target) {
        if (target != null && target.isAlive()) {
            target.descendants().forEach(ProcessHandle::destroyForcibly);
            target.destroyForcibly();
        }
    }

    void run(List<String> command, Setup setup, String input, int seconds, Consumer<String> output) {
        var timedOut = new AtomicBoolean();
        try {
            var builder = new ProcessBuilder(new java.util.ArrayList<>(command)).redirectError(ProcessBuilder.Redirect.DISCARD);
            builder.environment().remove("CLOUDFLARE_API_TOKEN");
            builder.environment().remove("CLOUDFLARE_ACCOUNT_ID");
            var directory = Files.createTempDirectory("sqlai-cli-");
            directory.toFile().deleteOnExit();
            builder.directory(directory.toFile());
            setup.prepare(builder);
            if (cancelled || Thread.currentThread().isInterrupted()) {
                throw new CancellationException();
            }
            process = builder.start();
            Process running = process;
            if (cancelled) {
                throw new CancellationException();
            }
            CompletableFuture.delayedExecutor(seconds, TimeUnit.SECONDS).execute(() -> {
                if (running.isAlive()) {
                    timedOut.set(true);
                    stop(running);
                }
            });
            try (var writer = running.outputWriter(StandardCharsets.UTF_8)) {
                writer.write(input);
            }
            try (var reader = running.inputReader(StandardCharsets.UTF_8)) {
                String line;
                while ((line = reader.readLine()) != null && !cancelled) {
                    if (!line.isBlank()) {
                        output.accept(line);
                    }
                }
            }
            int exit = running.waitFor();
            if (cancelled) {
                throw new CancellationException();
            }
            if (timedOut.get()) {
                throw new IllegalStateException("CLI timed out after " + seconds + " seconds");
            }
            if (exit != 0) {
                throw new IllegalStateException("CLI exited with code " + exit + ". Check the model and CLI login.");
            }
        } catch (IOException e) {
            throw new IllegalStateException("CLI communication failed. Check the executable and permissions.", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new CancellationException();
        } finally {
            stop(process);
        }
    }
}
