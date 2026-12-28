package com.sqlai.harness.risk;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;

import net.sf.jsqlparser.JSQLParserException;
import net.sf.jsqlparser.parser.CCJSqlParserUtil;
import net.sf.jsqlparser.statement.Statement;
import net.sf.jsqlparser.statement.Statements;
import net.sf.jsqlparser.statement.alter.Alter;
import net.sf.jsqlparser.statement.create.index.CreateIndex;
import net.sf.jsqlparser.statement.create.table.CreateTable;
import net.sf.jsqlparser.statement.create.view.CreateView;
import net.sf.jsqlparser.statement.delete.Delete;
import net.sf.jsqlparser.statement.drop.Drop;
import net.sf.jsqlparser.statement.grant.Grant;
import net.sf.jsqlparser.statement.insert.Insert;
import net.sf.jsqlparser.statement.select.PlainSelect;
import net.sf.jsqlparser.statement.select.Select;
import net.sf.jsqlparser.statement.truncate.Truncate;
import net.sf.jsqlparser.statement.update.Update;
import net.sf.jsqlparser.util.TablesNamesFinder;

public class JSqlParserRiskClassifier implements RiskClassifier {

    @Override
    public RiskAssessment classify(String sql) {
        if (sql == null || sql.isBlank()) {
            return RiskAssessment.dangerous("SQL statement is empty", List.of());
        }

        if (sql.contains("/*!") || sql.matches("(?is).*?(?:\\b(?:INTO\\s+(?:OUTFILE|DUMPFILE)|OUTFILE|DUMPFILE|FOR\\s+(?:NO\\s+KEY\\s+)?(?:UPDATE|SHARE)|LOCK\\s+IN|NEXTVAL|SETVAL|PG_ADVISORY_LOCK|GET_LOCK|LOAD_FILE|PG_READ_FILE)\\b).*")) {
            return RiskAssessment.dangerous("SQL contains a potentially mutating, locking or file operation", List.of());
        }
        Statements statements;
        try {
            statements = CCJSqlParserUtil.parseStatements(sql);
        } catch (JSQLParserException e) {
            return RiskAssessment.dangerous("Unable to parse SQL statement safely: " + e.getMessage(), List.of());
        }

        if (statements == null || statements.isEmpty()) {
            return RiskAssessment.dangerous("No executable SQL statements found", List.of());
        }

        if (statements.size() > 1) {
            List<String> tables = collectTables(statements);
            return RiskAssessment.dangerous("Multiple SQL statements detected in a single execution", tables);
        }

        Statement statement = statements.get(0);
        List<String> tables = extractTables(statement);
        List<String> reasons = new ArrayList<>();
        RiskLevel level = classifySingle(statement, reasons);

        return new RiskAssessment(level, Collections.unmodifiableList(reasons), tables);
    }

    private RiskLevel classifySingle(Statement statement, List<String> reasons) {
        if (statement instanceof Select select) {
            if (select instanceof PlainSelect plainSelect && plainSelect.getIntoTables() != null && !plainSelect.getIntoTables().isEmpty()) {
                reasons.add("SELECT INTO creates or writes to a table");
                return RiskLevel.NEEDS_REVIEW;
            }
            if (select instanceof PlainSelect plainSelect && plainSelect.getForUpdateTable() != null) {
                reasons.add("SELECT FOR UPDATE acquires row locks");
                return RiskLevel.NEEDS_REVIEW;
            }
            if (select.toString().matches("(?is).*\\b(?:INSERT|DELETE|UPDATE|MERGE|CALL|COPY)\\b.*")) {
                reasons.add("Possible write inside a read query");
                return RiskLevel.DANGEROUS;
            }
            return RiskLevel.NORMAL;
        }

        if (statement instanceof Delete delete) {
            if (delete.getWhere() == null) {
                reasons.add("DELETE statement has no WHERE clause");
                return RiskLevel.DANGEROUS;
            }
            reasons.add("DELETE statement modifies existing rows");
            return RiskLevel.NEEDS_REVIEW;
        }

        if (statement instanceof Update update) {
            if (update.getWhere() == null) {
                reasons.add("UPDATE statement has no WHERE clause");
                return RiskLevel.DANGEROUS;
            }
            reasons.add("UPDATE statement modifies existing rows");
            return RiskLevel.NEEDS_REVIEW;
        }

        if (statement instanceof Insert) {
            reasons.add("INSERT statement adds rows to the database");
            return RiskLevel.NEEDS_REVIEW;
        }

        if (statement instanceof Drop) {
            reasons.add("DROP statement permanently removes database objects");
            return RiskLevel.DANGEROUS;
        }

        if (statement instanceof Truncate) {
            reasons.add("TRUNCATE statement removes all rows from a table");
            return RiskLevel.DANGEROUS;
        }

        if (statement instanceof Alter) {
            reasons.add("ALTER statement modifies schema structure");
            return RiskLevel.DANGEROUS;
        }

        if (statement instanceof Grant) {
            reasons.add("GRANT statement modifies database permissions");
            return RiskLevel.DANGEROUS;
        }

        if (statement instanceof CreateTable || statement instanceof CreateIndex || statement instanceof CreateView) {
            if (statement.toString().matches("(?is)^CREATE\\s+(?:TABLE|INDEX|VIEW)\\s+.*")) {
                reasons.add("CREATE statement adds a database object");
                return RiskLevel.NEEDS_REVIEW;
            }
            reasons.add("Schema operation may replace existing objects");
            return RiskLevel.DANGEROUS;
        }

        reasons.add("Unclassified SQL statement type requires review: " + statement.getClass().getSimpleName());
        return RiskLevel.NEEDS_REVIEW;
    }

    private List<String> collectTables(Statements statements) {
        List<String> all = new ArrayList<>();
        for (Statement stmt : statements) {
            for (String table : extractTables(stmt)) {
                if (!all.contains(table)) {
                    all.add(table);
                }
            }
        }
        return Collections.unmodifiableList(all);
    }

    private List<String> extractTables(Statement statement) {
        try {
            TablesNamesFinder<Void> finder = new TablesNamesFinder<>();
            Set<String> tables = finder.getTables(statement);
            return List.copyOf(tables);
        } catch (Exception e) {
            return List.of();
        }
    }
}
