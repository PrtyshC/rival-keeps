package com.rivalkeeps.server;

import static com.rivalkeeps.server.PlayerState.CHALLENGING;
import static com.rivalkeeps.server.PlayerState.IN_MATCH;
import static com.rivalkeeps.server.PlayerState.LOBBY;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

import com.rivalkeeps.shared.Message;
import com.rivalkeeps.shared.MessageType;

/**
 * Player-to-player challenges (plan 6.2, 8.3). A challenger goes LOBBY to CHALLENGING while a challenge is
 * open. Accepting takes two compare-and-set steps, so two accepts racing for one player cannot both win.
 * Runs on the reader threads and the lobby timer thread. Messages go out after the lock is released.
 */
final class ChallengeService {

    private record Challenge(long id, Session from, Session to, ScheduledFuture<?> expiry) {
    }

    private final SessionRegistry registry;
    private final MatchStarter starter;
    private final ScheduledExecutorService timers;
    private final long expiryMs;
    private final AtomicLong ids = new AtomicLong(1);
    private final Object lock = new Object();
    private final Map<Long, Challenge> pending = new HashMap<>();

    ChallengeService(SessionRegistry registry, MatchStarter starter, ScheduledExecutorService timers,
            long expiryMs) {
        this.registry = registry;
        this.starter = starter;
        this.timers = timers;
        this.expiryMs = expiryMs;
    }

    void challenge(Session from, String targetName) {
        Session to = registry.find(targetName);
        if (to == null || to == from) {
            error(from, "NOT_ONLINE", "that player is not online");
            return;
        }
        if (!from.moveTo(LOBBY, CHALLENGING)) {
            error(from, "BUSY", "finish your current challenge or queue first");
            return;
        }
        // Checked before the challenge is sent. The compare-and-set on accept is what really decides.
        if (to.state() != LOBBY) {
            from.moveTo(CHALLENGING, LOBBY);
            error(from, "TARGET_BUSY", "that player is busy");
            return;
        }
        long id = ids.getAndIncrement();
        synchronized (lock) {
            // The expiry is scheduled under the lock, so it cannot run before the challenge is recorded.
            ScheduledFuture<?> expiry = timers.schedule(() -> expire(id), expiryMs, TimeUnit.MILLISECONDS);
            pending.put(id, new Challenge(id, from, to, expiry));
        }
        to.send(Message.of(MessageType.CHALLENGE_IN, Long.toString(id), from.name()));
        from.send(Message.of(MessageType.CHALLENGE_UPDATE, Long.toString(id), "PENDING"));
        registry.broadcastPlayers();
    }

    /** The target says yes. Only one accept can win: the challenger and then the target must each still be free. */
    void accept(Session target, long id) {
        Challenge c = take(id, target);
        if (c == null) {
            error(target, "NO_CHALLENGE", "that challenge is no longer open");
            return;
        }
        c.expiry().cancel(false);
        if (!c.from().moveTo(CHALLENGING, IN_MATCH)) {
            // The challenger left or was cancelled. Nothing to undo.
            notify(target, Message.of(MessageType.CHALLENGE_UPDATE, Long.toString(id), "CANCELLED"));
            return;
        }
        if (!target.moveTo(LOBBY, IN_MATCH)) {
            // The target just accepted another challenge. Put the challenger back in the lobby.
            c.from().moveTo(IN_MATCH, LOBBY);
            notify(c.from(), Message.of(MessageType.CHALLENGE_UPDATE, Long.toString(id), "CANCELLED"));
            error(target, "TARGET_BUSY", "you are already in a match");
            registry.broadcastPlayers();
            return;
        }
        c.from().send(Message.of(MessageType.CHALLENGE_UPDATE, Long.toString(id), "ACCEPTED"));
        starter.startPlayers(c.from(), target);
    }

    void decline(Session target, long id) {
        Challenge c = take(id, target);
        if (c == null) {
            error(target, "NO_CHALLENGE", "that challenge is no longer open");
            return;
        }
        close(c, "DECLINED");
    }

    /** Called when a player's connection drops: their open challenges end, and the other side is told. */
    void cancelFor(Session gone) {
        List<Challenge> mine = new ArrayList<>();
        synchronized (lock) {
            for (Challenge c : new ArrayList<>(pending.values())) {
                if (c.from() == gone || c.to() == gone) {
                    pending.remove(c.id());
                    mine.add(c);
                }
            }
        }
        for (Challenge c : mine) {
            close(c, "CANCELLED");
        }
    }

    private void expire(long id) {
        Challenge c;
        synchronized (lock) {
            c = pending.remove(id);
        }
        if (c != null) {
            close(c, "EXPIRED");
        }
    }

    /** Removes the challenge if it is open and was sent to this target. Returns null otherwise. */
    private Challenge take(long id, Session target) {
        synchronized (lock) {
            Challenge c = pending.get(id);
            if (c == null || c.to() != target) {
                return null;
            }
            pending.remove(id);
            return c;
        }
    }

    /** Ends a challenge that is already out of the map: the challenger goes back to the lobby. */
    private void close(Challenge c, String status) {
        c.expiry().cancel(false);
        c.from().moveTo(CHALLENGING, LOBBY);
        Message update = Message.of(MessageType.CHALLENGE_UPDATE, Long.toString(c.id()), status);
        notify(c.from(), update);
        notify(c.to(), update);
        registry.broadcastPlayers();
    }

    /** A player who has dropped off has no connection left to tell. */
    private static void notify(Session who, Message message) {
        if (who.state() != PlayerState.DISCONNECTED) {
            who.send(message);
        }
    }

    private static void error(Session who, String code, String text) {
        who.send(Message.of(MessageType.ERROR, code, text));
    }
}
