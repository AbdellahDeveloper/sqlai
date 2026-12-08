package com.sqlai.core.ui.components.tableview;

import com.sqlai.core.ui.components.tableview.dialect.DatabaseDialectStrategy;
import com.sqlai.core.ui.components.tableview.dialect.DialectStrategyFactory;
import com.sqlai.core.ui.components.tableview.dialect.MySqlDialectStrategy;
import com.sqlai.core.ui.components.tableview.dialect.PostgreSqlDialectStrategy;
import com.sqlai.core.ui.components.tableview.model.DataQueryRequest;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class DialectStrategyTest {

    @Test
    void testMySqlDialectQuoting() {
        MySqlDialectStrategy mysql = new MySqlDialectStrategy();
        assertEquals("`actor`", mysql.quoteIdentifier("actor"));
        assertEquals("`schema`.`table`", mysql.qualifyTable("schema", "table"));
    }

    @Test
    void testPostgreSqlDialectQuoting() {
        PostgreSqlDialectStrategy pg = new PostgreSqlDialectStrategy();
        assertEquals("\"actor\"", pg.quoteIdentifier("actor"));
        assertEquals("\"public\".\"table\"", pg.qualifyTable("public", "table"));
    }

    @Test
    void testBuildSelectQueryWithFilterAndSort() {
        DatabaseDialectStrategy dialect = new MySqlDialectStrategy();
        DataQueryRequest request = DataQueryRequest.builder()
                .tableName("actor")
                .schemaName("sakila")
                .filterExpression("actor_id > 10")
                .sortColumn("first_name")
                .sortAscending(false)
                .limit(200)
                .offset(400)
                .build();

        String sql = dialect.buildSelectQuery(request);
        assertEquals("SELECT * FROM `sakila`.`actor` WHERE (actor_id > 10) ORDER BY `first_name` DESC LIMIT 200 OFFSET 400", sql);
    }

    @Test
    void testBuildCountQueryWithFilter() {
        DatabaseDialectStrategy dialect = new PostgreSqlDialectStrategy();
        DataQueryRequest request = DataQueryRequest.builder()
                .tableName("customer")
                .filterExpression("active = 1")
                .build();

        String sql = dialect.buildCountQuery(request);
        assertEquals("SELECT COUNT(*) FROM \"customer\" WHERE (active = 1)", sql);
    }

    @Test
    void testDialectStrategyFactory() {
        assertInstanceOf(MySqlDialectStrategy.class, DialectStrategyFactory.getStrategy("MySQL"));
        assertInstanceOf(PostgreSqlDialectStrategy.class, DialectStrategyFactory.getStrategy("PostgreSQL"));
        assertNotNull(DialectStrategyFactory.getStrategy("Unknown"));
    }

    @Test
    void testBuildQuickSearchExpression() {
        MySqlDialectStrategy mysql = new MySqlDialectStrategy();
        assertEquals(
                "LOWER(CAST(`id` AS CHAR)) LIKE '%sz''dz%' OR LOWER(CAST(`name` AS CHAR)) LIKE '%sz''dz%'",
                mysql.buildQuickSearchExpression("sz'dz", List.of("id", "name"))
        );

        PostgreSqlDialectStrategy pg = new PostgreSqlDialectStrategy();
        assertEquals(
                "CAST(\"id\" AS TEXT) ILIKE '%szdz%' OR CAST(\"name\" AS TEXT) ILIKE '%szdz%'",
                pg.buildQuickSearchExpression("szdz", List.of("id", "name"))
        );
    }
}

