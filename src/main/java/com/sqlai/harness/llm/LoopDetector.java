package com.sqlai.harness.llm;

import java.util.HashMap;
import java.util.Map;

public class LoopDetector {

    private final int maxSteps;
    private final int maxIdenticalCalls;
    private final int maxConsecutiveErrors;

    private int steps = 0;
    private int consecutiveErrors = 0;
    private final Map<String, Integer> callCounts = new HashMap<>();

    public LoopDetector() {
        this(20, 3, 4);
    }

    public LoopDetector(int maxSteps, int maxIdenticalCalls, int maxConsecutiveErrors) {
        this.maxSteps = maxSteps;
        this.maxIdenticalCalls = maxIdenticalCalls;
        this.maxConsecutiveErrors = maxConsecutiveErrors;
    }

    public boolean canProceedStep() {
        return steps < maxSteps;
    }

    public void recordStep() {
        steps++;
    }

    public int getSteps() {
        return steps;
    }

    public boolean recordToolCall(String toolName, String argumentsJson) {
        String key = (toolName != null ? toolName : "") + "::" + (argumentsJson != null ? argumentsJson.trim() : "");
        int count = callCounts.merge(key, 1, Integer::sum);
        return count <= maxIdenticalCalls;
    }

    public boolean recordToolOutcome(boolean success) {
        if (success) {
            consecutiveErrors = 0;
            return true;
        }
        consecutiveErrors++;
        return consecutiveErrors < maxConsecutiveErrors;
    }
}
