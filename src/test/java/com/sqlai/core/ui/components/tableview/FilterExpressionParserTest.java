package com.sqlai.core.ui.components.tableview;

import com.sqlai.core.ui.components.tableview.dialect.MySqlDialectStrategy;
import com.sqlai.core.ui.components.tableview.dialect.PostgreSqlDialectStrategy;
import com.sqlai.core.ui.components.tableview.model.FilterExpressionParser;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class FilterExpressionParserTest {

    private final MySqlDialectStrategy mysql = new MySqlDialectStrategy();
    private final PostgreSqlDialectStrategy postgres = new PostgreSqlDialectStrategy();

    @Test
    void testGlobalSingleKeyword() {
        String sql = FilterExpressionParser.parse("szdz", List.of("id", "name"), mysql);
        assertEquals(
                "LOWER(CAST(`id` AS CHAR)) LIKE '%szdz%' ESCAPE '!' OR LOWER(CAST(`name` AS CHAR)) LIKE '%szdz%' ESCAPE '!'",
                sql
        );
    }

    @Test
    void testGlobalMultipleKeywordsWithEscapedComma() {
        String sql = FilterExpressionParser.parse("alice, New\\, York", List.of("city"), mysql);
        assertEquals(
                "LOWER(CAST(`city` AS CHAR)) LIKE '%alice%' ESCAPE '!' OR LOWER(CAST(`city` AS CHAR)) LIKE '%new, york%' ESCAPE '!'",
                sql
        );
    }

    @Test
    void testColumnScopedFiltersWithAndWildcardsAndEscapes() {
        String sql = FilterExpressionParser.parse(
                "\"first_name\":\"a*, b?\" and \"code\":\"100\\*, x\\?y\"",
                List.of("first_name", "code", "other"),
                postgres
        );
        assertEquals(
                "(CAST(\"first_name\" AS TEXT) ILIKE 'a%' ESCAPE '!' OR CAST(\"first_name\" AS TEXT) ILIKE 'b_' ESCAPE '!') "
                        + "AND (CAST(\"code\" AS TEXT) ILIKE '%100*%' ESCAPE '!' OR CAST(\"code\" AS TEXT) ILIKE '%x?y%' ESCAPE '!')",
                sql
        );
    }

    @Test
    void testParenthesesAndOrPrecedence() {
        String sql = FilterExpressionParser.parse(
                "(\"a\":\"1\" or \"b\":\"2\") and \"c\":\"3\"",
                List.of("a", "b", "c"),
                mysql
        );
        assertEquals(
                "((LOWER(CAST(`a` AS CHAR)) LIKE '%1%' ESCAPE '!') OR (LOWER(CAST(`b` AS CHAR)) LIKE '%2%' ESCAPE '!')) "
                        + "AND (LOWER(CAST(`c` AS CHAR)) LIKE '%3%' ESCAPE '!')",
                sql
        );
    }

    @Test
    void testWordsContainingAndOrAreNotSplitAsOperators() {
        String sql = FilterExpressionParser.parse("land, order", List.of("name"), mysql);
        assertEquals(
                "LOWER(CAST(`name` AS CHAR)) LIKE '%land%' ESCAPE '!' OR LOWER(CAST(`name` AS CHAR)) LIKE '%order%' ESCAPE '!'",
                sql
        );
    }

    @Test
    void testEscapesSqlLikeSpecialCharactersAndQuotes() {
        String sql = FilterExpressionParser.parse("\"note\":\"50%_off! 'hi'\"", List.of("note"), mysql);
        assertEquals(
                "LOWER(CAST(`note` AS CHAR)) LIKE '%50!%!_off!! ''hi''%' ESCAPE '!'",
                sql
        );
    }

    @Test
    void testBlankFilterReturnsEmpty() {
        assertEquals("", FilterExpressionParser.parse("   ", List.of("id"), mysql));
        assertEquals("", FilterExpressionParser.parse("abc", List.of(), mysql));
    }
}
