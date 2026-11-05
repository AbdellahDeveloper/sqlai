package com.sqlai.core.ui.components.editor;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.junit.jupiter.api.Test;

class SqlStatementSplitterTest {

    @Test
    void semicolonInsideStringDoesNotSplit() {
        List<SqlStatement> r = SqlStatementSplitter.split(
                "INSERT INTO notes (txt) VALUES ('a; b');\nSELECT 1;");

        assertEquals(2, r.size());
        assertEquals("INSERT INTO notes (txt) VALUES ('a; b')", r.get(0).text());
        assertEquals(1, r.get(0).startLine());
        assertEquals(2, r.get(1).startLine());
    }

    @Test
    void doubleDashInsideStringIsNotAComment() {
        List<SqlStatement> r = SqlStatementSplitter.split("SELECT 'a--b'; SELECT 2;");

        assertEquals(2, r.size());
        assertEquals("SELECT 'a--b'", r.get(0).text());
        assertEquals("SELECT 2", r.get(1).text());
    }

    @Test
    void leadingCommentsAreRemovedFromTextAndStartLineIsOnCode() {
        List<SqlStatement> r = SqlStatementSplitter.split(
                "-- liste\n/* bloc */\nSELECT * FROM t;");

        assertEquals(1, r.size());
        assertEquals("SELECT * FROM t", r.get(0).text());
        assertEquals(3, r.get(0).startLine());
    }

    @Test
    void commentInsideStatementIsKept() {
        List<SqlStatement> r = SqlStatementSplitter.split(
                "SELECT a, -- col\n  b\nFROM t; -- fin");

        assertEquals(1, r.size());
        assertEquals("SELECT a, -- col\n  b\nFROM t", r.get(0).text());
    }

    @Test
    void multilineStringKeepsLineNumbersCorrect() {
        List<SqlStatement> r = SqlStatementSplitter.split(
                "SELECT 'a\nb;\nc';\nSELECT 4;");

        assertEquals(2, r.size());
        assertEquals(1, r.get(0).startLine());
        assertEquals(4, r.get(1).startLine());
    }

    @Test
    void nullOrBlankScriptGivesNoStatement() {
        assertEquals(0, SqlStatementSplitter.split(null).size());
        assertEquals(0, SqlStatementSplitter.split("  \n -- rien\n").size());
    }
}