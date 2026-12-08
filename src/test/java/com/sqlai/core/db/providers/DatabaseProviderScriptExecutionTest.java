package com.sqlai.core.db.providers;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.sqlai.core.db.provider.MySqlProvider;
import com.sqlai.core.db.provider.PostgreSqlProvider;

class DatabaseProviderScriptExecutionTest {

    private final MySqlProvider mySqlProvider = new MySqlProvider();
    private final PostgreSqlProvider postgreSqlProvider = new PostgreSqlProvider();

    @Test
    void mysqlExecutesAtOnceDrainsResultsAndCommitsAtomically() throws SQLException {
        List<String> events = new ArrayList<>();
        Connection conn = createStubConnection(events, false, false);

        String script = "USE freedb_BS8fcABB;\n\nCREATE TABLE Persons (PersonID int PRIMARY KEY);";
        mySqlProvider.executeScript(conn, script);

        assertEquals(List.of(
                "setAutoCommit(false)",
                "execute:" + script,
                "getUpdateCount->0",
                "getMoreResults->false",
                "getUpdateCount->0",
                "getMoreResults->false",
                "getUpdateCount->-1",
                "commit",
                "setAutoCommit(true)"
        ), events);
    }

    @Test
    void mysqlRollsBackWhenLaterStatementThrows() {
        List<String> events = new ArrayList<>();
        Connection conn = createStubConnection(events, true, false);

        SQLException thrown = assertThrows(SQLException.class, () ->
                mySqlProvider.executeScript(conn, "USE freedb_BS8fcABB; CREATE TABLE Broken (;"));

        assertEquals("syntax error on statement 2", thrown.getMessage());
        assertEquals(List.of(
                "setAutoCommit(false)",
                "execute:USE freedb_BS8fcABB; CREATE TABLE Broken (;",
                "getUpdateCount->0",
                "getMoreResults->throws",
                "rollback",
                "setAutoCommit(true)"
        ), events);
    }

    @Test
    void mysqlDrainsMixedResultSetAndUpdateCount() throws SQLException {
        List<String> events = new ArrayList<>();
        Connection conn = createStubConnection(events, false, true);

        String script = "SELECT 1; INSERT INTO persons VALUES (1);";
        mySqlProvider.executeScript(conn, script);

        assertEquals(List.of(
                "setAutoCommit(false)",
                "execute:" + script,
                "getMoreResults->false",
                "getUpdateCount->1",
                "getMoreResults->false",
                "getUpdateCount->-1",
                "commit",
                "setAutoCommit(true)"
        ), events);
    }

    @Test
    void postgreSqlExecutesAtOnceAndDrainsResultsWithoutForcingAutoCommitOff() throws SQLException {
        List<String> events = new ArrayList<>();
        Connection conn = createStubConnection(events, false, false);

        String script = "CREATE TABLE Persons (PersonID int PRIMARY KEY); INSERT INTO Persons VALUES (1);";
        postgreSqlProvider.executeScript(conn, script);

        assertFalse(events.contains("setAutoCommit(false)"));
        assertFalse(events.contains("commit"));
        assertEquals(List.of(
                "execute:" + script,
                "getUpdateCount->0",
                "getMoreResults->false",
                "getUpdateCount->0",
                "getMoreResults->false",
                "getUpdateCount->-1"
        ), events);
    }

    @Test
    void postgreSqlSurfacesErrorsFromLaterStatements() {
        List<String> events = new ArrayList<>();
        Connection conn = createStubConnection(events, true, false);

        SQLException thrown = assertThrows(SQLException.class, () ->
                postgreSqlProvider.executeScript(conn, "SELECT 1; CREATE TABLE Broken (;"));

        assertEquals("syntax error on statement 2", thrown.getMessage());
    }

    @Test
    void blankScriptIsIgnoredForBothProviders() throws SQLException {
        List<String> events = new ArrayList<>();
        Connection conn = createStubConnection(events, false, false);

        mySqlProvider.executeScript(conn, "   ");
        postgreSqlProvider.executeScript(conn, null);

        assertTrue(events.isEmpty());
    }

    private static Connection createStubConnection(
            List<String> events,
            boolean failSecondResult,
            boolean firstResultIsResultSet) {
        final boolean[] autoCommit = {true};
        final int[] resultIndex = {0};

        Statement stmtProxy = (Statement) Proxy.newProxyInstance(
                Statement.class.getClassLoader(),
                new Class<?>[]{Statement.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "execute" -> {
                        events.add("execute:" + args[0]);
                        resultIndex[0] = 0;
                        yield firstResultIsResultSet;
                    }
                    case "getUpdateCount" -> {
                        int count;
                        if (firstResultIsResultSet) {
                            count = resultIndex[0] == 1 ? 1 : -1;
                        } else {
                            count = resultIndex[0] < 2 ? 0 : -1;
                        }
                        events.add("getUpdateCount->" + count);
                        yield count;
                    }
                    case "getMoreResults" -> {
                        resultIndex[0]++;
                        if (failSecondResult && resultIndex[0] == 1) {
                            events.add("getMoreResults->throws");
                            throw new SQLException("syntax error on statement 2");
                        }
                        events.add("getMoreResults->false");
                        yield false;
                    }
                    case "close" -> null;
                    default -> throw new UnsupportedOperationException(method.getName());
                });

        return (Connection) Proxy.newProxyInstance(
                Connection.class.getClassLoader(),
                new Class<?>[]{Connection.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getAutoCommit" -> autoCommit[0];
                    case "setAutoCommit" -> {
                        autoCommit[0] = (Boolean) args[0];
                        events.add("setAutoCommit(" + autoCommit[0] + ")");
                        yield null;
                    }
                    case "createStatement" -> stmtProxy;
                    case "commit" -> {
                        events.add("commit");
                        yield null;
                    }
                    case "rollback" -> {
                        events.add("rollback");
                        yield null;
                    }
                    case "close" -> null;
                    default -> throw new UnsupportedOperationException(method.getName());
                });
    }
}
