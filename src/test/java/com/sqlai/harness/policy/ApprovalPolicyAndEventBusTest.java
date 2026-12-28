package com.sqlai.harness.policy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;

import com.sqlai.harness.events.HarnessEvent;
import com.sqlai.harness.events.HarnessEventBus;
import com.sqlai.harness.risk.JSqlParserRiskClassifier;
import com.sqlai.harness.risk.RiskLevel;

class ApprovalPolicyAndEventBusTest {

    @Test
    void approvalModesRespectDenialsAndRisk() {
        var policy = new DefaultApprovalPolicy(new JSqlParserRiskClassifier(), new SessionApprovalRegistry());
        var blocked = policy.evaluate(AgentMode.PLAN, "run_write_sql", true, "DROP TABLE orders");
        var read = policy.evaluate(AgentMode.ACT, "list_tables", false, null);
        var insert = policy.evaluate(AgentMode.ACT, "run_write_sql", true, "INSERT INTO orders VALUES (1)");
        var drop = policy.evaluate(AgentMode.ACT, "run_write_sql", true, "DROP TABLE orders");
        for (var mode : ApprovalMode.values()) {
            assertFalse(mode.apply(blocked, false).allowed());
            assertEquals(mode == ApprovalMode.ALWAYS, mode.apply(read, false).needsApproval());
            assertEquals(mode == ApprovalMode.ALWAYS, mode.apply(insert, false).needsApproval());
            assertEquals(mode != ApprovalMode.FULL, mode.apply(drop, false).needsApproval());
            assertEquals(mode != ApprovalMode.FULL, mode.apply(read, true).needsApproval());
        }
    }

    @Test
    void planModeDeniesWriteToolsAndNonSelectQueries() {
        SessionApprovalRegistry registry = new SessionApprovalRegistry();
        DefaultApprovalPolicy policy = new DefaultApprovalPolicy(new JSqlParserRiskClassifier(), registry);

        ApprovalVerdict writeVerdict = policy.evaluate(AgentMode.PLAN, "run_write_sql", true, "DELETE FROM users WHERE id = 1");
        assertFalse(writeVerdict.allowed());

        ApprovalVerdict disguisedSelect = policy.evaluate(AgentMode.PLAN, "run_select", false, "DROP TABLE users");
        assertFalse(disguisedSelect.allowed());

        ApprovalVerdict selectVerdict = policy.evaluate(AgentMode.PLAN, "run_select", false, "SELECT * FROM users");
        assertTrue(selectVerdict.allowed());
        assertFalse(selectVerdict.needsApproval());
    }

    @Test
    void actModeRequiresApprovalAndSupportsSessionApprovalForNonDangerous() {
        SessionApprovalRegistry registry = new SessionApprovalRegistry();
        DefaultApprovalPolicy policy = new DefaultApprovalPolicy(new JSqlParserRiskClassifier(), registry);

        ApprovalVerdict insertVerdict = policy.evaluate(AgentMode.ACT, "run_write_sql", true, "INSERT INTO logs(msg) VALUES ('ok')");
        assertTrue(insertVerdict.allowed());
        assertTrue(insertVerdict.needsApproval());
        assertEquals(RiskLevel.NEEDS_REVIEW, insertVerdict.riskAssessment().level());

        registry.approveToolForSession("run_write_sql");
        ApprovalVerdict afterSession = policy.evaluate(AgentMode.ACT, "run_write_sql", true, "INSERT INTO logs(msg) VALUES ('ok')");
        assertTrue(afterSession.allowed());
        assertFalse(afterSession.needsApproval());

        ApprovalVerdict dangerous = policy.evaluate(AgentMode.ACT, "run_write_sql", true, "DROP TABLE users");
        assertTrue(dangerous.allowed());
        assertTrue(dangerous.needsApproval());
        assertEquals(RiskLevel.DANGEROUS, dangerous.riskAssessment().level());
    }

    @Test
    void eventBusDispatchesTypedAndUntypedSubscribers() throws Exception {
        HarnessEventBus bus = new HarnessEventBus();
        AtomicInteger allCount = new AtomicInteger();
        AtomicInteger tokenCount = new AtomicInteger();

        try (AutoCloseable sub1 = bus.subscribe(e -> allCount.incrementAndGet());
             AutoCloseable sub2 = bus.subscribe(HarnessEvent.TokenStreamed.class, e -> tokenCount.incrementAndGet())) {
            bus.publish(new HarnessEvent.TokenStreamed("conv-1", "SELECT"));
            bus.publish(new HarnessEvent.ModeChanged(AgentMode.PLAN, AgentMode.ACT));
        }

        assertEquals(2, allCount.get());
        assertEquals(1, tokenCount.get());
    }
}
