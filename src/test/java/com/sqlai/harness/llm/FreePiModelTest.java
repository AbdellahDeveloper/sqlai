package com.sqlai.harness.llm;

import com.sqlai.harness.ProviderEnvironment;
import com.sqlai.harness.model.ModelProviderType;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.*;

class FreePiModelTest {
    @Test
    void usesConfiguredKeyAndRedactsErrors(@TempDir Path dir) throws Exception {
        Files.writeString(dir.resolve(".env"), "FREEPI_API_KEY=example-key");
        var model = FreePiModel.resolve(new ProviderEnvironment(dir, Map.of())).orElseThrow();
        assertEquals("example-key", model.getApiKey());
        assertEquals("deepseek-v4.1-flash", model.getModelId());
        assertEquals(ModelProviderType.OPENAI_COMPATIBLE, model.getProvider());
        assertTrue(model.isSupportsTools());
        assertTrue(FreePiModel.shared(model));
        assertFalse(model.toString().contains("example-key"));
        assertFalse(model.isDefault());
        assertTrue(FreePiModel.resolve(new ProviderEnvironment(dir, Map.of("FREEPI_API_KEY", ""))).isEmpty());
        var error = FreePiModel.failure(new RuntimeException("HTTP 429 example-key"));
        assertTrue(error.contains("quota"));
        assertFalse(error.contains("example-key"));
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "SQLAI_TEST_FREEPI", matches = "true")
    void liveStreaming() throws Exception {
        var model = FreePiModel.resolve(new ProviderEnvironment(Path.of("."), System.getenv())).orElseThrow();
        new ModelConnectionTest().check(model).get(50, TimeUnit.SECONDS);
    }
}
