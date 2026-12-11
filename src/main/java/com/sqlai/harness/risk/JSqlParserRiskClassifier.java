package com.sqlai.harness.risk;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import net.sf.jsqlparser.JSQLParserException;
import net.sf.jsqlparser.parser.CCJSqlParserUtil;
import net.sf.jsqlparser.statement.DescribeStatement;
import net.sf.jsqlparser.statement.ExplainStatement;
import net.sf.jsqlparser.statement.ShowStatement;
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

    private final Map<String, RiskAssessment> cache = new ConcurrentHashMap<>();

    @Override
    public RiskAssessment classify(String sql) {
        if (sql == null || sql.isBlank()) {
            return RiskAssessment.dangerous("SQL statement is empty", List.of());
        }

        String normalizedKey = hashSql(sql.trim().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT));
        return cache.computeIfAbsent(normalizedKey, k -> evaluate(sql));
    }

    private RiskAssessment evaluate(String sql) {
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
            return RiskLevel.NORMAL;
        }

        if (statement instanceof ExplainStatement || statement instanceof ShowStatement || statement instanceof DescribeStatement) {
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
            reasons.add("DDL CREATE statement modifies schema");
            return RiskLevel.NEEDS_REVIEW;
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

    private String hashSql(String normalizedSql) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(normalizedSql.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            return normalizedSql;
        }
    }
}
