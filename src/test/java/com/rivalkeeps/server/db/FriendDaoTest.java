package com.rivalkeeps.server.db;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Friend requests against a real temporary database (spec Phase 8 tests). */
class FriendDaoTest {

    @TempDir
    Path dir;

    private Connection conn;
    private FriendDao dao;
    private long alice;
    private long bob;

    @BeforeEach
    void setUp() throws Exception {
        conn = Database.open(Database.fileUrl(dir.resolve("f.db")));
        Database.initialize(conn);
        UserDao users = new UserDao(conn);
        alice = users.insert("alice", "h", "s", 1000);
        bob = users.insert("bobby", "h", "s", 1100);
        dao = new FriendDao(conn);
    }

    @AfterEach
    void tearDown() throws Exception {
        conn.close();
    }

    @Test
    void aDuplicateRequestSaysAlreadySent() throws Exception {
        assertEquals("OK", dao.request(alice, "bobby"));
        assertEquals("ALREADY_SENT", dao.request(alice, "bobby"));
        assertEquals(1, rows());
    }

    @Test
    void requestsInBothDirectionsBecomeOneAcceptedRow() throws Exception {
        assertEquals("OK", dao.request(alice, "bobby"));
        assertEquals("ACCEPTED", dao.request(bob, "alice"));
        assertEquals(1, rows());
        assertEquals(List.of(new FriendDao.Friend("bobby", 1100)), dao.friends(alice));
        assertEquals(List.of(new FriendDao.Friend("alice", 1000)), dao.friends(bob));
        assertEquals("ALREADY_FRIENDS", dao.request(alice, "bobby"));
    }

    @Test
    void acceptChangesTheStatusAndOnlyTheReceiverCanAccept() throws Exception {
        dao.request(alice, "bobby");
        assertEquals(List.of("alice"), dao.requestsTo(bob));
        assertTrue(dao.requestsTo(alice).isEmpty(), "the sender has nothing to answer");
        assertFalse(dao.accept(alice, "bobby"), "the sender cannot accept their own request");
        assertTrue(dao.friends(bob).isEmpty());

        assertTrue(dao.accept(bob, "alice"));
        assertEquals("ACCEPTED", status());
        assertTrue(dao.requestsTo(bob).isEmpty());
        assertFalse(dao.accept(bob, "alice"), "a second accept finds no open request");
    }

    @Test
    void declineDeletesTheRequestSoItCanBeSentAgain() throws Exception {
        dao.request(alice, "bobby");
        assertTrue(dao.decline(bob, "alice"));
        assertEquals(0, rows());
        assertEquals("OK", dao.request(alice, "bobby"));
    }

    @Test
    void removeEndsAFriendshipFromEitherSide() throws Exception {
        dao.request(alice, "bobby");
        assertFalse(dao.remove(alice, "bobby"), "a pending request is not a friendship");
        dao.accept(bob, "alice");
        assertTrue(dao.remove(alice, "bobby"));
        assertTrue(dao.friends(bob).isEmpty());
    }

    @Test
    void unknownUsersSelfAndTheAiLordAreRefused() throws Exception {
        assertEquals("NO_SUCH_USER", dao.request(alice, "nobody"));
        assertEquals("SELF", dao.request(alice, "alice"));
        assertEquals("NO_SUCH_USER", dao.request(alice, "Lord Varek (AI)"));
        assertEquals(0, rows());
    }

    private int rows() throws Exception {
        try (Statement st = conn.createStatement(); ResultSet r = st.executeQuery("SELECT COUNT(*) FROM friendships")) {
            r.next();
            return r.getInt(1);
        }
    }

    private String status() throws Exception {
        try (Statement st = conn.createStatement(); ResultSet r = st.executeQuery("SELECT status FROM friendships")) {
            r.next();
            return r.getString(1);
        }
    }
}
