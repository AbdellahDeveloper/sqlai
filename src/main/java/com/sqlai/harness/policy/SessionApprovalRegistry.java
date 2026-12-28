package com.sqlai.harness.policy;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public class SessionApprovalRegistry {

    private final Set<String> approvedTools = ConcurrentHashMap.newKeySet();

    public void approveToolForSession(String toolName) {
        if (toolName != null && !toolName.isBlank()) {
            approvedTools.add(toolName);
        }
    }

    public boolean isApprovedForSession(String toolName) {
        return toolName != null && approvedTools.contains(toolName);
    }

    public void clear() {
        approvedTools.clear();
    }
}
