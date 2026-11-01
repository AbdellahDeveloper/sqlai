package com.sqlai.core.db;

import java.sql.Connection;

public class ProstgreSqlMetadataRepository extends PostgreSqlMetadataRepository {

    public ProstgreSqlMetadataRepository(Connection conn) {
        super(conn);
    }
}
