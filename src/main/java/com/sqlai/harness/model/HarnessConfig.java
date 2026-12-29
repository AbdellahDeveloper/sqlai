package com.sqlai.harness.model;

import java.util.Objects;
import java.util.UUID;

public final class HarnessConfig {

    private final String id;
    private final String name;
    private final HarnessType type;
    private final String command;
    private final String defaultArgs;
    private final String workingDirectory;
    private final boolean enabled;

    private HarnessConfig(Builder builder) {
        this.id = builder.id;
        this.name = Objects.requireNonNull(builder.name, "Harness name cannot be null");
        this.type = Objects.requireNonNull(builder.type, "Harness type cannot be null");
        this.command = builder.command != null ? builder.command : "";
        this.defaultArgs = builder.defaultArgs != null ? builder.defaultArgs : "";
        this.workingDirectory = builder.workingDirectory != null ? builder.workingDirectory : "";
        this.enabled = builder.enabled;
    }

    public static Builder builder() {
        return new Builder();
    }

    public Builder toBuilder() {
        return new Builder()
                .id(id)
                .name(name)
                .type(type)
                .command(command)
                .defaultArgs(defaultArgs)
                .workingDirectory(workingDirectory)
                .enabled(enabled);
    }

    public String getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public HarnessType getType() {
        return type;
    }

    public String getCommand() {
        return command;
    }

    public String getDefaultArgs() {
        return defaultArgs;
    }

    public String getWorkingDirectory() {
        return workingDirectory;
    }

    public boolean isEnabled() {
        return enabled;
    }

    @Override
    public String toString() {
        return name + " (" + type.getDisplayName() + ")";
    }

    public static final class Builder {
        private String id = UUID.randomUUID().toString();
        private String name;
        private HarnessType type = HarnessType.OPENCODE;
        private String command = "opencode";
        private String defaultArgs = "run";
        private String workingDirectory = "";
        private boolean enabled = true;

        public Builder id(String id) {
            if (id != null && !id.isBlank()) {
                this.id = id;
            }
            return this;
        }

        public Builder name(String name) {
            this.name = name;
            return this;
        }

        public Builder type(HarnessType type) {
            this.type = type;
            return this;
        }

        public Builder command(String command) {
            this.command = command;
            return this;
        }

        public Builder defaultArgs(String defaultArgs) {
            this.defaultArgs = defaultArgs;
            return this;
        }

        public Builder workingDirectory(String workingDirectory) {
            this.workingDirectory = workingDirectory;
            return this;
        }

        public Builder enabled(boolean enabled) {
            this.enabled = enabled;
            return this;
        }

        public HarnessConfig build() {
            return new HarnessConfig(this);
        }
    }
}
