package com.rivalkeeps.server;

import java.sql.SQLException;
import java.util.logging.Level;
import java.util.logging.Logger;

import com.rivalkeeps.server.db.AuthService;
import com.rivalkeeps.server.db.Storage;
import com.rivalkeeps.shared.Message;
import com.rivalkeeps.shared.MessageCodec;
import com.rivalkeeps.shared.MessageType;
import com.rivalkeeps.shared.ProtocolException;

/**
 * Register, log in and log out (spec 7.2). Runs on the client's reader thread, because the password check
 * is slow and must not run on the match loop. A name that is already online is refused, but only after the
 * password is checked, so the answer does not reveal who is online.
 */
final class LoginHandler {

    private static final Logger LOG = Logger.getLogger(LoginHandler.class.getName());

    private final Storage storage;
    private final SessionRegistry sessions;
    private final ChallengeService challenges;
    private final MatchmakingQueue queue;
    private final FriendService friends;
    private final Reconnects reconnects;

    LoginHandler(Storage storage, SessionRegistry sessions, ChallengeService challenges, MatchmakingQueue queue,
            FriendService friends, Reconnects reconnects) {
        this.friends = friends;
        this.reconnects = reconnects;
        this.storage = storage;
        this.sessions = sessions;
        this.challenges = challenges;
        this.queue = queue;
    }

    void register(ClientConnection from, Message message) {
        attempt(from, message, true);
    }

    void login(ClientConnection from, Message message) {
        attempt(from, message, false);
    }

    private void attempt(ClientConnection from, Message message, boolean register) {
        if (from.session() != null) {
            from.send(Message.of(MessageType.ERROR, "ALREADY_LOGGED_IN", "you are already logged in"));
            return;
        }
        String name = message.fields().get(0);
        String password;
        try {
            password = MessageCodec.decodeText(message.fields().get(1));
        } catch (ProtocolException e) {
            from.send(Message.of(MessageType.AUTH_FAIL, "BAD_CREDENTIALS"));
            return;
        }
        AuthService.Result result;
        try {
            AuthService auth = storage.auth();
            result = register ? auth.register(name, password) : auth.login(name, password);
        } catch (SQLException e) {
            LOG.log(Level.SEVERE, "account check failed for " + name, e);
            from.send(Message.of(MessageType.AUTH_FAIL, "SERVER_ERROR"));
            return;
        }
        if (!result.ok()) {
            from.send(Message.of(MessageType.AUTH_FAIL, result.code()));
            return;
        }
        Session player = sessions.add(result.user(), result.token(), from);
        if (player == null) {
            storage.auth().logout(result.token());
            // A player who dropped out of a match and logs in again takes their seat back (spec 8.5).
            Session existing = sessions.find(name);
            if (existing == null || existing.state() != PlayerState.DISCONNECTED
                    || !reconnects.attach(from, existing)) {
                from.send(Message.of(MessageType.AUTH_FAIL, "ALREADY_ONLINE"));
            }
            return;
        }
        if (!from.bindSession(player)) {
            // The connection dropped while logging in. Nobody is left to tell.
            sessions.remove(player);
            storage.auth().logout(result.token());
            return;
        }
        from.send(Message.of(MessageType.AUTH_OK, result.token(), name, Integer.toString(player.rating())));
        friends.refresh(player);
        sessions.announce(player);
    }

    /** Only from the lobby. The state is claimed with compare-and-set, so a challenge cannot slip in between. */
    void logout(ClientConnection from) {
        Session player = from.session();
        if (player == null) {
            from.send(Message.of(MessageType.ERROR, "NOT_LOGGED_IN", "log in first"));
            return;
        }
        if (!player.moveTo(PlayerState.LOBBY, PlayerState.DISCONNECTED)) {
            from.send(Message.of(MessageType.ERROR, "LOGOUT_BUSY", "finish your match or cancel your search first"));
            return;
        }
        from.unbindSession();
        player.detach(from);
        sessions.remove(player);
        challenges.cancelFor(player);
        queue.onDisconnect(player);
        storage.auth().logout(player.token());
        from.send(Message.of(MessageType.LOGGED_OUT));
        sessions.announce(player);
    }
}
