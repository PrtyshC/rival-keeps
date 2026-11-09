package com.rivalkeeps.server;

import static com.rivalkeeps.server.PlayerState.IN_MATCH;
import static com.rivalkeeps.server.PlayerState.LOBBY;
import static com.rivalkeeps.server.PlayerState.QUEUED;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.LongSupplier;

import com.rivalkeeps.shared.GameConfig;
import com.rivalkeeps.shared.Message;
import com.rivalkeeps.shared.MessageType;

/**
 * Players waiting for a random match (plan 6.2). Every tick it pairs players whose ratings are close enough.
 * The window starts at match_rating_window and grows every rating_widen_every_ms. A player who has waited
 * ai_wait_ms with nobody close gets an AI match. Joining, leaving and pairing all happen under one lock, so
 * a player cannot be paired after they have left.
 */
public final class MatchmakingQueue {

    private record Entry(Session session, long joinedMs) {
    }

    private final SessionRegistry registry;
    private final MatchStarter starter;
    private final LongSupplier clockMs;
    private final double baseWindow;
    private final double widenBy;
    private final long widenEveryMs;
    private final long aiWaitMs;
    private final Object lock = new Object();
    private final List<Entry> waiting = new ArrayList<>();

    public MatchmakingQueue(SessionRegistry registry, MatchStarter starter, GameConfig config,
            LongSupplier clockMs) {
        this.registry = registry;
        this.starter = starter;
        this.clockMs = clockMs;
        this.baseWindow = config.setting("match_rating_window");
        this.widenBy = config.setting("rating_window_widen");
        this.widenEveryMs = (long) config.setting("rating_widen_every_ms");
        this.aiWaitMs = (long) config.setting("ai_wait_ms");
    }

    public void join(Session player) {
        synchronized (lock) {
            if (!player.moveTo(LOBBY, QUEUED)) {
                player.send(Message.of(MessageType.ERROR, "BUSY",
                        "you are already in a match, challenge or queue"));
                return;
            }
            waiting.add(new Entry(player, clockMs.getAsLong()));
        }
        player.send(Message.of(MessageType.QUEUE_STATUS, "WAITING", "0"));
        registry.broadcastPlayers();
    }

    public void leave(Session player) {
        boolean removed;
        synchronized (lock) {
            removed = waiting.removeIf(e -> e.session() == player);
            if (removed) {
                player.moveTo(QUEUED, LOBBY);
            }
        }
        if (removed) {
            player.send(Message.of(MessageType.QUEUE_STATUS, "CANCELLED", "0"));
            registry.broadcastPlayers();
        }
    }

    /** A dropped player leaves the queue with no message, because there is no connection left to send to. */
    public void onDisconnect(Session player) {
        synchronized (lock) {
            waiting.removeIf(e -> e.session() == player);
        }
    }

    /** Runs once a second on the lobby timer thread. Starts matches outside the lock. */
    public void tick() {
        long now = clockMs.getAsLong();
        List<Session[]> pairs = new ArrayList<>();
        List<Session> aiMatches = new ArrayList<>();
        List<Entry> stillWaiting = new ArrayList<>();
        synchronized (lock) {
            waiting.sort(Comparator.comparingLong(Entry::joinedMs));
            Set<Entry> taken = new HashSet<>();
            for (Entry e : waiting) {
                if (taken.contains(e)) {
                    continue;
                }
                Entry partner = closestPartner(e, taken, now);
                if (partner != null && claimBoth(e.session(), partner.session())) {
                    taken.add(e);
                    taken.add(partner);
                    pairs.add(new Session[] {e.session(), partner.session()});
                } else if (partner == null && now - e.joinedMs() >= aiWaitMs && claim(e.session())) {
                    taken.add(e);
                    aiMatches.add(e.session());
                } else {
                    stillWaiting.add(e);
                }
            }
            waiting.removeIf(taken::contains);
        }
        for (Session[] pair : pairs) {
            starter.startPlayers(pair[0], pair[1]);
        }
        for (Session player : aiMatches) {
            starter.startAgainstAi(player);
        }
        for (Entry e : stillWaiting) {
            long seconds = (now - e.joinedMs()) / 1000;
            e.session().send(Message.of(MessageType.QUEUE_STATUS, "WAITING", Long.toString(seconds)));
        }
        if (!pairs.isEmpty() || !aiMatches.isEmpty()) {
            registry.broadcastPlayers();
        }
    }

    /** Caller holds the lock. The closest-rated waiting player that fits either player's window, or null. */
    private Entry closestPartner(Entry e, Set<Entry> taken, long now) {
        Entry best = null;
        double bestGap = Double.MAX_VALUE;
        double myWindow = window(now - e.joinedMs());
        for (Entry other : waiting) {
            if (other == e || taken.contains(other)) {
                continue;
            }
            double gap = Math.abs(e.session().rating() - other.session().rating());
            double allowed = Math.max(myWindow, window(now - other.joinedMs()));
            if (gap <= allowed && gap < bestGap) {
                best = other;
                bestGap = gap;
            }
        }
        return best;
    }

    /** The rating window after waiting this long: the base, plus widenBy for every full widenEveryMs. */
    double window(long waitedMs) {
        return baseWindow + widenBy * (waitedMs / widenEveryMs);
    }

    /** Moves a queued player to IN_MATCH. False if they are no longer queued. */
    private static boolean claim(Session player) {
        return player.moveTo(QUEUED, IN_MATCH);
    }

    /** Both or neither. A half-claimed pair would leave one player stuck in IN_MATCH with no match. */
    private static boolean claimBoth(Session a, Session b) {
        if (!claim(a)) {
            return false;
        }
        if (claim(b)) {
            return true;
        }
        a.moveTo(IN_MATCH, QUEUED);
        return false;
    }
}
