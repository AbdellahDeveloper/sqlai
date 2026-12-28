package com.sqlai.harness.risk;

public enum RiskLevel {
    NORMAL(0),
    NEEDS_REVIEW(1),
    DANGEROUS(2);

    private final int severity;

    RiskLevel(int severity) {
        this.severity = severity;
    }

    public int getSeverity() {
        return severity;
    }

    public static RiskLevel stricter(RiskLevel first, RiskLevel second) {
        if (first == null) {
            return second != null ? second : DANGEROUS;
        }
        if (second == null) {
            return first;
        }
        return first.severity >= second.severity ? first : second;
    }
}
