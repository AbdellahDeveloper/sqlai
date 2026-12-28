package com.sqlai.harness.llm;

import java.util.List;

import com.fasterxml.jackson.databind.JsonNode;
import com.sqlai.harness.model.ModelConfig;

import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.model.chat.StreamingChatModel;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.response.ChatResponse;
import dev.langchain4j.model.chat.response.StreamingChatResponseHandler;
import dev.langchain4j.model.output.TokenUsage;

abstract class CliStreamingModel implements StreamingChatModel, CancellableStreamingChatModel {
    protected final ModelConfig config;
    private final CliProcess process = new CliProcess();

    CliStreamingModel(ModelConfig config) {
        this.config = config;
    }

    protected String executable(String fallback) {
        return config.getApiUrl().isBlank() ? fallback : config.getApiUrl().trim();
    }

    public abstract List<String> buildCommand();

    protected void prepare(ProcessBuilder builder) throws java.io.IOException {
    }

    protected String input(String prompt) throws Exception {
        return prompt;
    }

    protected abstract void accept(JsonNode event, Output output);

    @Override
    public final void cancel() {
        process.cancel();
    }

    @Override
    public final void chat(ChatRequest request, StreamingChatResponseHandler handler) {
        try {
            boolean tools = request.toolSpecifications() != null && !request.toolSpecifications().isEmpty();
            Output output = new Output(handler, tools);
            process.run(buildCommand(), this::prepare, input(CliStreamingChatModelSupport.formatPrompt(request)), 120, line -> {
                if (!line.stripLeading().startsWith("{")) {
                    return;
                }
                try {
                    accept(CliStreamingChatModelSupport.MAPPER.readTree(line), output);
                } catch (java.io.IOException e) {
                    throw new IllegalStateException("Invalid CLI event", e);
                }
            });
            String text = output.text.toString();
            if (text.isBlank()) {
                throw new IllegalStateException("CLI returned no assistant text. Check the selected model and CLI login.");
            }
            AiMessage message = tools ? CliStreamingChatModelSupport.parseAssistantMessage(text) : AiMessage.from(text);
            if (!message.hasToolExecutionRequests() && !output.streaming) {
                handler.onPartialResponse(text);
            }
            var response = ChatResponse.builder().aiMessage(message);
            if (output.usage != null) {
                response.tokenUsage(output.usage);
            }
            handler.onCompleteResponse(response.build());
        } catch (Exception e) {
            handler.onError(e);
        }
    }

    protected static final class Output {
        private final StreamingChatResponseHandler handler;
        private final StringBuilder text = new StringBuilder();
        private boolean streaming;
        private TokenUsage usage;

        Output(StreamingChatResponseHandler handler, boolean tools) {
            this.handler = handler;
            streaming = !tools;
        }

        void append(String delta) {
            if (delta.isEmpty()) {
                return;
            }
            text.append(delta);
            if (streaming) {
                handler.onPartialResponse(delta);
            } else {
                String start = text.toString().stripLeading();
                if (!start.isEmpty() && !start.startsWith("{") && start.charAt(0) != 96) {
                    streaming = true;
                    handler.onPartialResponse(text.toString());
                }
            }
        }

        void fallback(String full) {
            if (text.isEmpty()) {
                append(full);
            }
        }

        void usage(JsonNode tokens) {
            if (tokens.isObject()) {
                int in = tokens.path("input_tokens").asInt(tokens.path("input").asInt());
                int out = tokens.path("output_tokens").asInt(tokens.path("output").asInt());
                usage = new TokenUsage(in, out, tokens.path("total_tokens").asInt(in + out));
            }
        }
    }
}
