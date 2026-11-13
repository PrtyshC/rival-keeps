package com.rivalkeeps.server;

import java.time.Instant;
import java.util.List;
import java.util.Random;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;
import java.util.logging.Logger;

import com.rivalkeeps.server.ai.AiLord;
import com.rivalkeeps.shared.AiLevel;
import com.rivalkeeps.shared.GameConfig;
import com.rivalkeeps.shared.Message;
import com.rivalkeeps.shared.MessageType;
import com.rivalkeeps.shared.Side;

/**
 * Builds and starts matches, and cleans up when one ends (plan 6.2). The lobby and the queue call it after
 * they have moved the players to IN_MATCH. It runs on reader threads and the lobby timer; the end callback
 * runs on a tick thread, after the match lock is released, and only hands work to other threads.
 */
final class MatchLauncher implements MatchStarter {

    private static final Logger LOG = Logger.getLogger(MatchLauncher.class.getName());

    private final GameConfig config;
    private final MatchManager matches;
    private final SessionRegistry sessions;
    private final MatchResults results;
    private volatile Consumer<Session> afterMatch = player -> { };
    private final AtomicLong matchIds = new AtomicLong(1);

    MatchLauncher(GameConfig config, MatchManager matches, SessionRegistry sessions, MatchResults results) {
        this.config = config;
        this.matches = matches;
        this.sessions = sessions;
        this.results = results;
    }

    /** What to do with each player when their match ends. Set once, before any match starts. */
    void afterMatch(Consumer<Session> handler) {
        this.afterMatch = handler;
    }

    /** Two humans. The caller has already moved both to IN_MATCH. The first player plays side A. */
    @Override
    public void startPlayers(Session first, Session second) {
        long id = matchIds.getAndIncrement();
        long seed = System.nanoTime() ^ id;
        // Ratings cannot change during a match, so the gain for either winner is fixed now.
        int k = (int) config.setting("elo_k");
        int ratingA = first.rating();
        int ratingB = second.rating();
        Match match = new Match(id, config, seed, first, second,
                side -> side == Side.A ? Elo.winnerGain(ratingA, ratingB, k) : Elo.winnerGain(ratingB, ratingA, k));
        Instant startedAt = Instant.now();
        first.seat(new Seat(match, Side.A, second.name()));
        second.seat(new Seat(match, Side.B, first.name()));
        first.send(startMessage(first.seat()));
        second.send(startMessage(second.seat()));
        matches.start(match, () -> finish(match, seed, startedAt, first, second, null));
        LOG.info("match " + id + " started: " + first.name() + " vs " + second.name());
        sessions.announce(first);
        sessions.announce(second);
    }

    /** One human against the AI lord at a chosen level. The caller has already moved the human to IN_MATCH. */
    @Override
    public void startAgainstAi(Session human, AiLevel level) {
        long id = matchIds.getAndIncrement();
        long seed = System.nanoTime() ^ id;
        AiLord ai = new AiLord(config, level, matches.scheduler(), new Random(seed));
        Match match = new Match(id, config, seed, human, ai);
        ai.bind(match);
        Instant startedAt = Instant.now();
        human.seat(new Seat(match, Side.A, AiLord.displayName(level)));
        human.send(startMessage(human.seat()));
        ai.start();
        matches.start(match, () -> finish(match, seed, startedAt, human, null, ai));
        LOG.info("match " + id + " started: " + human.name() + " vs the AI (" + level + ")");
        sessions.announce(human);
    }

    /** MATCH_START for a seat: match id, the side, and the opponent's name. */
    static Message startMessage(Seat seat) {
        return Message.of(MessageType.MATCH_START, Long.toString(seat.match().id()), seat.side().name(),
                seat.opponent());
    }

    /** Runs once, after a match ends for any reason, on a tick thread and outside the match lock. */
    private void finish(Match match, long seed, Instant startedAt, Session a, Session b, AiLord ai) {
        if (ai != null) {
            ai.stop();
        }
        results.save(match, seed, startedAt, a, b);
        for (Session player : b == null ? List.of(a) : List.of(a, b)) {
            afterMatch.accept(player);
        }
    }
}
