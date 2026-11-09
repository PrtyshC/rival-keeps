package com.rivalkeeps.server.db;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** The splitter must not cut a value at a ';' inside quotes or inside a comment. */
class SqlScriptTest {

    @Test
    void aSemicolonInsideQuotesStaysInsideTheStatement() {
        var parts = SqlScript.split("INSERT INTO t VALUES ('explodes once; walks past');\nINSERT INTO t VALUES ('b');");
        assertEquals(2, parts.size());
        assertTrue(parts.get(0).contains("explodes once; walks past"));
    }

    @Test
    void aSemicolonInsideALineCommentIsIgnored() {
        var parts = SqlScript.split("-- note; not a statement\nCREATE TABLE x (a INTEGER);\n");
        assertEquals(1, parts.size());
        assertTrue(parts.get(0).contains("CREATE TABLE x"));
    }
}
