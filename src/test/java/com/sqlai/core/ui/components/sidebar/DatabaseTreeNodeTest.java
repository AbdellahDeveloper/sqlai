package com.sqlai.core.ui.components.sidebar;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class DatabaseTreeNodeTest {

    @Test
    void testNodeCreation() {
        DatabaseTreeNode node = DatabaseTreeNode.of(DatabaseTreeNode.NodeType.TABLE, "users", "TABLE", null);
        assertEquals(DatabaseTreeNode.NodeType.TABLE, node.type());
        assertEquals("users", node.name());
        assertEquals("TABLE", node.subtitle());
        assertNull(node.payload());
    }

    @Test
    void testFactoryMethods() {
        DatabaseTreeNode node = DatabaseTreeNode.of(DatabaseTreeNode.NodeType.DATABASE, "main_db");
        assertEquals(DatabaseTreeNode.NodeType.DATABASE, node.type());
        assertEquals("main_db", node.name());
        assertNull(node.subtitle());

        DatabaseTreeNode colNode = DatabaseTreeNode.of(DatabaseTreeNode.NodeType.COLUMN_PK, "id", "BIGINT");
        assertEquals(DatabaseTreeNode.NodeType.COLUMN_PK, colNode.type());
        assertEquals("id", colNode.name());
        assertEquals("BIGINT", colNode.subtitle());
    }
}
