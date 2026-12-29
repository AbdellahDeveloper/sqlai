package com.sqlai.harness.llm;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import com.sqlai.harness.model.ModelConfig;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.model.chat.response.ChatResponse;
import dev.langchain4j.model.chat.response.StreamingChatResponseHandler;

public final class ModelConnectionTest {
    public CompletableFuture<Void> check(ModelConfig config) {
        var result = new CompletableFuture<Void>();
        Thread.startVirtualThread(() -> {
            try {
                var model = new StreamingModelFactory().create(config);
                result.whenComplete((v, error) -> {
                    if (error != null && model instanceof CancellableStreamingChatModel cli) {
                        cli.cancel();
                    }
                });
                model.chat(ChatRequest.builder().messages(UserMessage.from("Reply with OK")).build(),
                        new StreamingChatResponseHandler() {
                            public void onCompleteResponse(ChatResponse response) {
                                if (response.aiMessage().text() == null || response.aiMessage().text().isBlank()) {
                                    onError(new IllegalStateException("No text returned"));
                                } else {
                                    result.complete(null);
                                }
                            }

                            public void onError(Throwable error) {
                                result.completeExceptionally(error);
                            }
                        });
            } catch (Exception e) {
                result.completeExceptionally(e);
            }
        });
        return result.orTimeout(config.getProvider() == com.sqlai.harness.model.ModelProviderType.OLLAMA ? 120 : 45, TimeUnit.SECONDS);
    }
}
