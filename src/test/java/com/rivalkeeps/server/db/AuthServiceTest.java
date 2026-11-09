package com.rivalkeeps.server.db;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.rivalkeeps.server.ai.AiLord;

/** Accounts: register, log in, log out, refusals with short codes, and that accounts survive a restart. */
class AuthServiceTest {

    @TempDir
    Path dir;

    @Test
    void registerThenLoginWorks() throws Exception {
        try (Storage storage = Storage.open(dir.resolve("a.db"))) {
            AuthService auth = storage.auth();
            AuthService.Result made = auth.register("alice", "secret1");
            assertTrue(made.ok());
            assertNotNull(made.token());
            assertEquals(1000, made.user().rating());
            assertTrue(auth.login("alice", "secret1").ok());
        }
    }

    @Test
    void aDuplicateNameIsRefused() throws Exception {
        try (Storage storage = Storage.open(dir.resolve("b.db"))) {
            storage.auth().register("alice", "secret1");
            assertEquals("NAME_TAKEN", storage.auth().register("alice", "other22").code());
        }
    }

    @Test
    void aWrongPasswordAndAnUnknownNameGiveTheSameAnswer() throws Exception {
        try (Storage storage = Storage.open(dir.resolve("c.db"))) {
            storage.auth().register("alice", "secret1");
            assertEquals("BAD_CREDENTIALS", storage.auth().login("alice", "wrong-one").code());
            assertEquals("BAD_CREDENTIALS", storage.auth().login("nobody", "secret1").code());
        }
    }

    @Test
    void badNamesAndShortPasswordsAreRefused() throws Exception {
        try (Storage storage = Storage.open(dir.resolve("d.db"))) {
            assertEquals("BAD_NAME", storage.auth().register("a!", "secret1").code());
            assertEquals("BAD_PASSWORD", storage.auth().register("alice", "abc").code());
        }
    }

    @Test
    void theAiLordAccountCannotBeLoggedInTo() throws Exception {
        try (Storage storage = Storage.open(dir.resolve("e.db"))) {
            assertEquals("BAD_CREDENTIALS", storage.auth().login(AiLord.NAME, "anything").code());
        }
    }

    @Test
    void logoutEndsTheToken() throws Exception {
        try (Storage storage = Storage.open(dir.resolve("f.db"))) {
            AuthService.Result made = storage.auth().register("alice", "secret1");
            assertEquals(made.user().id(), storage.auth().userIdFor(made.token()));
            storage.auth().logout(made.token());
            assertEquals(-1, storage.auth().userIdFor(made.token()));
        }
    }

    @Test
    void accountsAndRatingsSurviveARestart() throws Exception {
        Path file = dir.resolve("g.db");
        try (Storage storage = Storage.open(file)) {
            storage.auth().register("alice", "secret1");
        }
        try (Storage storage = Storage.open(file)) {
            AuthService.Result back = storage.auth().login("alice", "secret1");
            assertTrue(back.ok());
            assertFalse(back.user().bot());
            assertEquals(1000, back.user().rating());
        }
    }
}
