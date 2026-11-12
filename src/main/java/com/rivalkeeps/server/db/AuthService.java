package com.rivalkeeps.server.db;

import java.security.SecureRandom;
import java.sql.SQLException;
import java.util.Base64;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import com.rivalkeeps.server.SessionRegistry;

/**
 * Register, log in and log out (spec 10, Phase 7). Runs on reader threads: the password work is slow on
 * purpose, and it must never run on the match loop. Failures come back as short codes the client can show.
 * A login token is random and kept in memory; a server restart logs everyone out.
 */
public final class AuthService {

    public static final int MIN_PASSWORD = 6;
    public static final int MAX_PASSWORD = 72;

    /** Compared against when the name is unknown, so a miss takes as long as a wrong password. */
    private static final String NO_SALT = PasswordHasher.newSalt();
    private static final String NO_PASSWORD = "-";
    private static final SecureRandom RANDOM = new SecureRandom();

    /** The outcome: code is "OK" or a reason. user and token are set only when code is OK. */
    public record Result(String code, UserRow user, String token) {
        public boolean ok() {
            return "OK".equals(code);
        }
    }

    private final ReadPool reads;
    private final DbWriter writes;
    private final int startRating;
    private final ConcurrentHashMap<String, Long> tokens = new ConcurrentHashMap<>();

    AuthService(ReadPool reads, DbWriter writes, int startRating) {
        this.reads = reads;
        this.writes = writes;
        this.startRating = startRating;
    }

    public Result register(String name, String password) throws SQLException {
        if (!SessionRegistry.validName(name)) {
            return fail("BAD_NAME");
        }
        if (password.length() < MIN_PASSWORD || password.length() > MAX_PASSWORD) {
            return fail("BAD_PASSWORD");
        }
        String salt = PasswordHasher.newSalt();
        String hash = PasswordHasher.hash(password, salt);
        long id = writes.call(c -> {
            UserDao users = new UserDao(c);
            if (users.findByName(name).isPresent()) {
                return -1L;
            }
            return users.insert(name, hash, salt, startRating);
        });
        if (id < 0) {
            return fail("NAME_TAKEN");
        }
        return issue(new UserRow(id, name, hash, salt, startRating, 0, UserDao.isTestBot(name)));
    }

    public Result login(String name, String password) throws SQLException {
        Optional<UserRow> found = reads.read(c -> new UserDao(c).findByName(name));
        // The AI lord's row has no password, so nobody can log in as it. Test bots have real passwords.
        boolean known = found.isPresent() && !found.get().passwordHash().equals(NO_PASSWORD);
        String salt = known ? found.get().salt() : NO_SALT;
        String hash = known ? found.get().passwordHash() : "";
        boolean correct = PasswordHasher.matches(password, salt, hash);
        if (!known || !correct) {
            return fail("BAD_CREDENTIALS");
        }
        return issue(found.get());
    }

    /** Ends the login behind a token. Unknown tokens are ignored. */
    public void logout(String token) {
        if (token != null) {
            tokens.remove(token);
        }
    }

    /** The account a token belongs to, or -1 when the token is unknown or logged out. */
    public long userIdFor(String token) {
        Long id = token == null ? null : tokens.get(token);
        return id == null ? -1 : id;
    }

    private Result issue(UserRow user) {
        byte[] raw = new byte[32];
        RANDOM.nextBytes(raw);
        String token = Base64.getEncoder().encodeToString(raw);
        tokens.put(token, user.id());
        return new Result("OK", user, token);
    }

    private static Result fail(String code) {
        return new Result(code, null, null);
    }
}
