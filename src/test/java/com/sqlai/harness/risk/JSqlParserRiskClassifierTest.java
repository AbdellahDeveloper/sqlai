package com.sqlai.harness.risk;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class JSqlParserRiskClassifierTest {

    private final JSqlParserRiskClassifier classifier = new JSqlParserRiskClassifier();

    @Test
    void classifiesPlainSelectAsNormal() {
        RiskAssessment assessment = classifier.classify("SELECT id, email FROM users WHERE active = 1");
        assertEquals(RiskLevel.NORMAL, assessment.level());
        assertTrue(assessment.affectedTables().contains("users"));
        assertTrue(assessment.reasons().isEmpty());
    }

    @Test
    void classifiesDeleteWithoutWhereAsDangerous() {
        RiskAssessment assessment = classifier.classify("DELETE FROM orders");
        assertEquals(RiskLevel.DANGEROUS, assessment.level());
        assertTrue(assessment.affectedTables().contains("orders"));
        assertFalse(assessment.reasons().isEmpty());
    }

    @Test
    void classifiesDeleteWithWhereAsNeedsReview() {
        RiskAssessment assessment = classifier.classify("DELETE FROM orders WHERE id = 42");
        assertEquals(RiskLevel.NEEDS_REVIEW, assessment.level());
    }

    @Test
    void classifiesUpdateWithoutWhereAsDangerous() {
        RiskAssessment assessment = classifier.classify("UPDATE users SET active = 0");
        assertEquals(RiskLevel.DANGEROUS, assessment.level());
    }

    @Test
    void classifiesDropAndTruncateAsDangerous() {
        assertEquals(RiskLevel.DANGEROUS, classifier.classify("DROP TABLE users").level());
        assertEquals(RiskLevel.DANGEROUS, classifier.classify("TRUNCATE TABLE sessions").level());
    }

    @Test
    void classifiesMultipleStatementsAsDangerous() {
        RiskAssessment assessment = classifier.classify("SELECT 1; DROP TABLE users;");
        assertEquals(RiskLevel.DANGEROUS, assessment.level());
        assertTrue(assessment.reasons().stream().anyMatch(r -> r.contains("Multiple")));
    }

    @Test
    void classifiesUnparseableSqlAsDangerousFailClosed() {
        RiskAssessment assessment = classifier.classify("NOT VALID SQL @@@ ###");
        assertEquals(RiskLevel.DANGEROUS, assessment.level());
    }
    @Test
    void lockingReadsAndSideEffectsFailReadOnlyChecks() {
        for (String sql : java.util.List.of("SELECT * FROM demo FOR UPDATE", "SELECT nextval('sample')",
                "SELECT * FROM demo INTO OUTFILE 'sample.txt'", "EXPLAIN ANALYZE DELETE FROM demo",
                "WITH modified AS (DELETE FROM demo RETURNING id) SELECT * FROM modified")) {
            assertFalse(classifier.classify(sql).level() == RiskLevel.NORMAL, sql);
        }
    }
}
