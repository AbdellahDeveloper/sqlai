package com.sqlai.harness.tools;

import static com.sqlai.core.logging.LogCategory.SQL;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Set;

import com.sqlai.core.ui.components.tableview.model.QueryResult;
import com.sqlai.core.ui.components.tableview.service.TableDataService;
import net.sf.jsqlparser.parser.CCJSqlParserUtil;

final class SqlExecution {
    private SqlExecution() {
    }

    static String read(ToolExecutionContext context, String sql, boolean explain) throws Exception {
        return execute(context, explain ? context.getDatabaseProvider().explainSql(sql) : sql, true, false, false);
    }

    static String write(ToolExecutionContext context, String sql, boolean script) throws Exception {
        var statements = CCJSqlParserUtil.parseStatements(sql);
        if (statements.isEmpty() || (!script && statements.size() != 1) || statements.size() > 50) {
            throw new IllegalArgumentException("Use one statement or a SQL file of up to 50 statements");
        }
        boolean ddl = false;
        for (var statement : statements) {
            switch (statement) {
                case net.sf.jsqlparser.statement.select.Select ignored -> { }
                case net.sf.jsqlparser.statement.insert.Insert ignored -> { }
                case net.sf.jsqlparser.statement.update.Update ignored -> { }
                case net.sf.jsqlparser.statement.delete.Delete ignored -> { }
                case net.sf.jsqlparser.statement.create.table.CreateTable ignored -> ddl = true;
                case net.sf.jsqlparser.statement.create.index.CreateIndex ignored -> ddl = true;
                case net.sf.jsqlparser.statement.create.view.CreateView ignored -> ddl = true;
                case net.sf.jsqlparser.statement.alter.Alter ignored -> ddl = true;
                case net.sf.jsqlparser.statement.drop.Drop ignored -> ddl = true;
                case net.sf.jsqlparser.statement.truncate.Truncate ignored -> ddl = true;
                default -> throw new IllegalArgumentException("Unsupported SQL or transaction control");
            }
        }
        boolean implicit = ddl && context.getDatabaseProvider().commitsDdlImmediately();
        if (implicit && statements.size() > 1) {
            throw new IllegalArgumentException("Run auto-committing schema changes individually");
        }
        return execute(context, sql, false, script, implicit);
    }

    private static String execute(ToolExecutionContext context, String sql, boolean read, boolean script,
                                  boolean implicit) throws Exception {
        var provider = context.getDatabaseProvider();
        try (Connection connection = context.openDatabaseConnection(script)) {
            connection.setReadOnly(read);
            connection.setAutoCommit(false);
            try (Statement statement = connection.createStatement()) {
                context.registerActiveStatement(statement);
                statement.setQueryTimeout(context.getStatementTimeoutSeconds());
                statement.setMaxRows(context.getRowLimit());
                if (read) {
                    statement.execute(provider.readOnlyTransactionSql());
                }
                context.checkCancelled();
                long start = System.currentTimeMillis();
                boolean rows = statement.execute(sql);
                QueryResult result = null;
                int affected = 0;
                while (rows || statement.getUpdateCount() != -1) {
                    if (rows) {
                        try (var rs = statement.getResultSet()) {
                            long now = System.currentTimeMillis();
                            result = TableDataService.readResultSet(rs, Set.of(), now - start, now);
                        }
                    } else {
                        affected += statement.getUpdateCount();
                    }
                    rows = statement.getMoreResults();
                }
                context.checkCancelled();
                if (read) {
                    connection.rollback();
                } else if (implicit || context.confirmCommit(sql, affected)) {
                    context.checkCancelled();
                    connection.commit();
                    SQL.success("Assistant changes committed", affected + " rows affected");
                } else {
                    connection.rollback();
                    SQL.warning("Assistant transaction rolled back", "Commit declined or cancelled");
                    return "Error: User declined commit. Transaction rolled back. Do not retry.";
                }
                if (result != null && context.getEditorBridge() != null) {
                    context.getEditorBridge().showResult(result);
                }
                String status = read ? "" : "Committed. Rows affected: " + affected + "\n";
                return result == null ? status : status + ToolArgs.formatResult(result, context.getRowLimit());
            } catch (Exception e) {
                try {
                    connection.rollback();
                } catch (SQLException rollback) {
                    e.addSuppressed(rollback);
                }
                SQL.error(read ? "Assistant query failed" : "Assistant SQL change failed", e);
                throw e;
            } finally {
                context.clearActiveStatement();
            }
        }
    }
}
