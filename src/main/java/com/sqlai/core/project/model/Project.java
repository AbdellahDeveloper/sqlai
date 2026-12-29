package com.sqlai.core.project.model;

import com.sqlai.core.db.dto.ConnectionConfig;

import java.nio.file.Path;
import java.time.Instant;
import java.util.Objects;

public class Project {

    private final String name;
    private final Path directoryPath;
    private final Path databasePath;
    private final String dbType;
    private final String host;
    private final int port;
    private final String databaseName;
    private final String username;
    private final String password;
    private final String connectionString;
    private final Instant createdAt;
    private final Instant updatedAt;

    private Project(Builder builder) {
        this.name = Objects.requireNonNull(builder.name, "Project name cannot be null");
        this.directoryPath = builder.directoryPath;
        this.databasePath = builder.databasePath;
        this.dbType = builder.dbType != null ? builder.dbType : "";
        this.host = builder.host != null ? builder.host : "localhost";
        this.port = builder.port;
        this.databaseName = builder.databaseName != null ? builder.databaseName : "";
        this.username = builder.username != null ? builder.username : "";
        this.password = builder.password != null ? builder.password : "";
        this.connectionString = builder.connectionString != null ? builder.connectionString : "";
        this.createdAt = builder.createdAt != null ? builder.createdAt : Instant.now();
        this.updatedAt = builder.updatedAt != null ? builder.updatedAt : this.createdAt;
    }

    public static Builder builder() {
        return new Builder();
    }

    public String getName() {
        return name;
    }

    public Path getDirectoryPath() {
        return directoryPath;
    }

    public Path getDatabasePath() {
        return databasePath;
    }

    public String getDbType() {
        return dbType;
    }

    public String getHost() {
        return host;
    }

    public int getPort() {
        return port;
    }

    public String getDatabaseName() {
        return databaseName;
    }

    public String getUsername() {
        return username;
    }

    public String getPassword() {
        return password;
    }

    public String getConnectionString() {
        return connectionString;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public ConnectionConfig connectionConfig() {
        return !connectionString.isBlank()
                ? new ConnectionConfig(connectionString)
                : new ConnectionConfig(host, port, databaseName, username, !password.isEmpty(), password);
    }

    public String getHostDisplay() {
        if (!connectionString.isBlank()) {
            return "Custom URL";
        }
        if (port > 0) {
            return host + ":" + port;
        }
        return host;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        Project project = (Project) o;
        return Objects.equals(name, project.name);
    }

    @Override
    public int hashCode() {
        return Objects.hash(name);
    }

    public static class Builder {
        private String name;
        private Path directoryPath;
        private Path databasePath;
        private String dbType;
        private String host;
        private int port;
        private String databaseName;
        private String username;
        private String password;
        private String connectionString;
        private Instant createdAt;
        private Instant updatedAt;

        public Builder name(String name) {
            this.name = name;
            return this;
        }

        public Builder directoryPath(Path directoryPath) {
            this.directoryPath = directoryPath;
            return this;
        }

        public Builder databasePath(Path databasePath) {
            this.databasePath = databasePath;
            return this;
        }

        public Builder dbType(String dbType) {
            this.dbType = dbType;
            return this;
        }

        public Builder host(String host) {
            this.host = host;
            return this;
        }

        public Builder port(int port) {
            this.port = port;
            return this;
        }

        public Builder databaseName(String databaseName) {
            this.databaseName = databaseName;
            return this;
        }

        public Builder username(String username) {
            this.username = username;
            return this;
        }

        public Builder password(String password) {
            this.password = password;
            return this;
        }

        public Builder connectionString(String connectionString) {
            this.connectionString = connectionString;
            return this;
        }

        public Builder createdAt(Instant createdAt) {
            this.createdAt = createdAt;
            return this;
        }

        public Builder updatedAt(Instant updatedAt) {
            this.updatedAt = updatedAt;
            return this;
        }

        public Project build() {
            return new Project(this);
        }
    }
}
