package com.sqlai.harness.risk;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import com.sqlai.harness.policy.AgentMode;
import com.sqlai.harness.policy.ApprovalMode;
import com.sqlai.harness.policy.DefaultApprovalPolicy;
import com.sqlai.harness.policy.SessionApprovalRegistry;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import com.sqlai.core.project.security.AesGcmEncryptionService;
import com.sqlai.core.project.security.FileSecurityKeyProvider;

class ClefFlashTest {
    @TempDir Path root;

    private CloudflareSettings settings() {
        return new CloudflareSettings(root, Map.of("CLOUDFLARE_ACCOUNT_ID", "a".repeat(32),
                "CLOUDFLARE_API_TOKEN", "environment"), new AesGcmEncryptionService(new FileSecurityKeyProvider(root.resolve("key"))));
    }

    @Test
    void personalCredentialsAreEncryptedAndCanBeReset() throws Exception {
        var store = settings();
        var personal = new CloudflareSettings.Credentials("b".repeat(32), "private-test-value");
        store.save(personal);
        assertFalse(Files.readString(root.resolve(".security/cloudflare.enc")).contains(personal.token()));
        assertEquals(personal, settings().resolve().orElseThrow());
        assertFalse(personal.toString().contains(personal.token()));
        store.reset();
        assertEquals("environment", store.resolve().orElseThrow().token());
    }

    @Test
    void appliesStricterVerdictAndMasksValues() {
        var classifier = new ClefFlashRiskClassifier(new JSqlParserRiskClassifier(), settings(), (credentials, body) -> {
            assertFalse(body.contains("private"));
            assertTrue(body.contains("clef-flash"));
            String rating = body.contains("DELETE") ? "NORMAL" : "DANGEROUS";
            return "{\"success\":true,\"result\":{\"answers\":{\"risk\":{\"choice\":\"" + rating + "\"}}}}";
        });
        assertEquals(RiskLevel.DANGEROUS, classifier.classify("SELECT 'private' -- private").level());
        assertEquals(RiskLevel.DANGEROUS, classifier.classify("DELETE FROM orders").level());
    }

    @Test
    void destructiveModeUsesClefAndKeepsLocalSafeguards() {
        for (String rating : java.util.List.of("NEEDS_REVIEW", "DANGEROUS", "INVALID")) {
            var classifier = new ClefFlashRiskClassifier(new JSqlParserRiskClassifier(), settings(), (credentials, body) ->
                    "{\"success\":true,\"result\":{\"answers\":{\"risk\":{\"choice\":\"" + rating + "\"}}}}");
            var policy = new DefaultApprovalPolicy(classifier, new SessionApprovalRegistry());
            var create = policy.evaluate(AgentMode.ACT, "run_write_sql", true, "CREATE TABLE books (id INT)");
            var drop = policy.evaluate(AgentMode.ACT, "run_write_sql", true, "DROP TABLE books");
            var replace = policy.evaluate(AgentMode.ACT, "run_write_sql", true, "CREATE OR REPLACE VIEW books AS SELECT 1");
            assertEquals(!rating.equals("NEEDS_REVIEW"), ApprovalMode.DESTRUCTIVE.apply(create, false).needsApproval());
            assertTrue(ApprovalMode.DESTRUCTIVE.apply(drop, false).needsApproval());
            assertTrue(ApprovalMode.DESTRUCTIVE.apply(replace, false).needsApproval());
        }
    }

    @Test
    void serviceFailuresNeverAuthorizeWrites() {
        var classifier = new ClefFlashRiskClassifier(new JSqlParserRiskClassifier(), settings(), (credentials, body) -> "{}");
        assertEquals(RiskLevel.DANGEROUS, classifier.classify("INSERT INTO orders VALUES (1)").level());
        assertEquals(RiskLevel.NORMAL, classifier.classify("SELECT 1").level());
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "SQLAI_TEST_CLEF", matches = "true")
    void liveDecision() throws Exception {
        var store = new CloudflareSettings();
        var clef = new ClefFlashRiskClassifier(store);
        var pair = store.resolve().orElseThrow();
        assertEquals(RiskLevel.NORMAL, clef.check(pair, "SELECT 1"));
        assertEquals(RiskLevel.DANGEROUS, clef.check(pair, "DROP TABLE demo_orders"));
    }
}
