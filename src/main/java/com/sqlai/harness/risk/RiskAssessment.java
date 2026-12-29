package com.sqlai.harness.risk;

import java.util.List;

public record RiskAssessment(
        RiskLevel level,
        List<String> reasons,
        List<String> affectedTables
) {
    public static RiskAssessment normal(List<String> affectedTables) {
        return new RiskAssessment(RiskLevel.NORMAL, List.of(), affectedTables != null ? List.copyOf(affectedTables) : List.of());
    }

    public static RiskAssessment needsReview(String reason, List<String> affectedTables) {
        return new RiskAssessment(RiskLevel.NEEDS_REVIEW, List.of(reason), affectedTables != null ? List.copyOf(affectedTables) : List.of());
    }

    public static RiskAssessment dangerous(String reason, List<String> affectedTables) {
        return new RiskAssessment(RiskLevel.DANGEROUS, List.of(reason), affectedTables != null ? List.copyOf(affectedTables) : List.of());
    }
}
