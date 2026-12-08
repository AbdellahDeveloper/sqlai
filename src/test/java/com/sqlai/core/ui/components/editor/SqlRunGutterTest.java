package com.sqlai.core.ui.components.editor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.List;
import org.junit.jupiter.api.Test;

class SqlRunGutterTest {

    @Test
    void findsMostRecentPrecedingUseDatabase() {
        String script = """
                USE first_db;
                SELECT * FROM t1;
                use `second db`;
                SELECT * FROM t2;
                USE third_db;
                """;
        List<SqlStatement> statements = SqlStatementSplitter.split(script);

        assertNull(SqlRunGutter.findPrecedingUseDatabase(statements, 1));
        assertEquals("first_db", SqlRunGutter.findPrecedingUseDatabase(statements, 2));
        assertEquals("first_db", SqlRunGutter.findPrecedingUseDatabase(statements, 3));
        assertEquals("`second db`", SqlRunGutter.findPrecedingUseDatabase(statements, 4));
    }

    @Test
    void extractsQuotedAndUnquotedDatabaseNames() {
        assertEquals("mydb", SqlRunGutter.extractUseDatabase("USE mydb;"));
        assertEquals("mydb", SqlRunGutter.extractUseDatabase("  use   mydb  "));
        assertEquals("`my db`", SqlRunGutter.extractUseDatabase("USE `my db`"));
        assertEquals("\"my_db\"", SqlRunGutter.extractUseDatabase("USE \"my_db\";"));
        assertNull(SqlRunGutter.extractUseDatabase("SELECT * FROM users"));
        assertNull(SqlRunGutter.extractUseDatabase(null));
    }
}
