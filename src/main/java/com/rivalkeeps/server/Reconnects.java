package com.rivalkeeps.server;

import com.rivalkeeps.server.db.Storage;
import com.rivalkeeps.shared.Message;
import com.rivalkeeps.shared.MessageType;

/**
 * What happens when a connection drops and when a player comes back (spec 8.5). A player who drops in
 * the lobby is simply gone. A player who drops in a match keeps their session: the match pauses, the name
 * stays taken, and the login token stays good, so RECONNECT (or a normal log-in) puts them back in their
 * seat. Runs on reader threads and tick threads. Each change to one session happens under that session's
 * monitor, so a drop, a return and the end of the match cannot interleave. No match lock is held here.
 */
final class Reconnects {

    private final Storage storage;
    private final SessionRegistry sessions;
    private final ChallengeService challenges;
    private final MatchmakingQueue queue;
    private final FriendService friends;

    Reconnects(Storage storage, SessionRegistry sessions, ChallengeService challenges, MatchmakingQueue queue,
            FriendService friends) {
        this.storage = storage;
        this.sessions = sessions;
        this.challenges = challenges;
        this.queue = queue;
        this.friends = friends;
    }

    /** The player's connection closed. Called once per connection, from the thread that noticed. */
    void dropped(Session gone, MessageSink connection) {
        synchronized (gone) {
            if (!gone.detach(connection)) {
                // The player is already on a newer connection; this old one closing changes nothing.
                return;
            }
            gone.disconnected();
            challenges.cancelFor(gone);
            queue.onDisconnect(gone);
            Seat seat = gone.seat();
            if (seat == null) {
                forget(gone);
            } else {
                seat.match().leave(seat.side());
            }
        }
        sessions.announce(gone);
    }

    /**
     * The match of a seated player has ended. They go back to the lobby, or, if they never came back, their
     * session ends here. Called from a tick thread, outside the match lock.
     */
    void matchOver(Session player) {
        synchronized (player) {
            player.seat(null);
            if (!player.moveTo(PlayerState.IN_MATCH, PlayerState.LOBBY)
                    && player.state() == PlayerState.DISCONNECTED) {
                forget(player);
            }
        }
        sessions.announce(player);
    }

    /** RECONNECT|token from a client whose socket died. The token must belong to a session that still exists. */
    void reconnect(ClientConnection from, String token) {
        Session session = sessions.findByToken(token);
        if (from.session() != null || session == null || !attach(from, session)) {
            from.send(Message.of(MessageType.AUTH_FAIL, "SESSION_EXPIRED"));
        }
    }

    /**
     * Moves a session onto a new connection and puts the player back where they were: in their match seat,
     * or in the lobby. Returns false when the session ended in the meantime.
     */
    boolean attach(ClientConnection from, Session session) {
        Seat seat;
        synchronized (session) {
            if (sessions.find(session.name()) != session || !from.bindSession(session)) {
                return false;
            }
            MessageSink old = session.attach(from);
            if (old instanceof ClientConnection stale && stale != from) {
                // The server had not noticed the old socket was dead. Close it without touching the session.
                stale.unbindSession();
                stale.close();
            }
            challenges.cancelFor(session);
            queue.onDisconnect(session);
            seat = session.seat();
            // IN_MATCH with no seat yet means a match is being built for them right now; leave that be.
            boolean playing = seat != null || session.state() == PlayerState.IN_MATCH;
            session.reconnected(playing ? PlayerState.IN_MATCH : PlayerState.LOBBY);
            from.send(Message.of(MessageType.AUTH_OK, session.token(), session.name(),
                    Integer.toString(session.rating())));
            if (seat != null) {
                from.send(MatchLauncher.startMessage(seat));
                seat.match().rejoin(seat.side());
            }
        }
        friends.refresh(session);
        sessions.announce(session);
        return true;
    }

    /** Caller holds the session's monitor. The session is over: the name and the token are free again. */
    private void forget(Session gone) {
        sessions.remove(gone);
        storage.auth().logout(gone.token());
    }
}
