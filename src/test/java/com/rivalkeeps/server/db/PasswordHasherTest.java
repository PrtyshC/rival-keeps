package com.rivalkeeps.server.db;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class PasswordHasherTest {

    @Test
    void theRightPasswordMatchesAndAWrongOneDoesNot() {
        String salt = PasswordHasher.newSalt();
        String hash = PasswordHasher.hash("correct horse", salt);
        assertTrue(PasswordHasher.matches("correct horse", salt, hash));
        assertFalse(PasswordHasher.matches("correct horsE", salt, hash));
    }

    @Test
    void theSamePasswordWithAnotherSaltGivesAnotherHash() {
        String first = PasswordHasher.hash("secret1", PasswordHasher.newSalt());
        String second = PasswordHasher.hash("secret1", PasswordHasher.newSalt());
        assertNotEquals(first, second);
    }
}
