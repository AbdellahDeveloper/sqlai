package com.sqlai.core.db;

import java.sql.Connection;
import java.util.Set;

public class MySqlMetadataRepository extends MetadataRepository {

    private static final Set<String> MYSQL_SYSTEM_DATABASES = Set.of(
            "sys",
            "mysql",
            "information_schema",
            "performance_schema"
    );

    private static final Set<String> MYSQL_SYSTEM_SCHEMAS = Set.of(
            "sys",
            "mysql",
            "information_schema",
            "performance_schema"
    );

    public MySqlMetadataRepository(Connection conn) {
        super(conn, MYSQL_SYSTEM_DATABASES, MYSQL_SYSTEM_SCHEMAS);
    }
}
