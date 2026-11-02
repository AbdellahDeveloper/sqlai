package com.sqlai.core.ui.components.sidebar;

public class ConflictResolutionContext {

    private ConflictResolution appliedToAll;
    private boolean cancelled;
    private final boolean multipleConflicts;

    public ConflictResolutionContext(boolean multipleConflicts) {
        this.multipleConflicts = multipleConflicts;
    }

    public ConflictResolution getAppliedToAll() {
        return appliedToAll;
    }

    public void setAppliedToAll(ConflictResolution appliedToAll) {
        this.appliedToAll = appliedToAll;
    }

    public boolean isCancelled() {
        return cancelled;
    }

    public void setCancelled(boolean cancelled) {
        this.cancelled = cancelled;
    }

    public boolean hasMultipleConflicts() {
        return multipleConflicts;
    }
}

