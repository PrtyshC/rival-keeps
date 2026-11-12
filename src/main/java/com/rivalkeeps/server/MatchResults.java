package com.rivalkeeps.server;

import java.time.Instant;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;

import com.rivalkeeps.server.db.MatchDao;
import com.rivalkeeps.server.db.MatchRecord;
import com.rivalkeeps.server.db.Storage;
import com.rivalkeeps.shared.Side;

/**
 * Turns a finished match into a saved record (spec 9.4). The save runs on the database writer thread, not on
 * the match tick, so a slow disk never delays a battle. Once the save succeeds, each human player's session gets
 * the rating the database now holds.
 */
final class MatchResults {

    private static final Logger LOG = Logger.getLogger(MatchResults.class.getName());

    private final Storage storage;
    private final SessionRegistry sessions;

    MatchResults(Storage storage, SessionRegistry sessions) {
        this.storage = storage;
        this.sessions = sessions;
    }

    /**
     * Saves the match in the background. b is null for a match against the AI lord, which is saved but not rated.
     * Call only after the match has ended.
     */
    void save(Match match, long seed, Instant startedAt, Session a, Session b) {
        Match.Outcome outcome = match.outcome();
        if (outcome.endReason().equals("CANCELLED")) {
            // The match never started, so there is nothing worth a row in the history.
            return;
        }
        long userA = a.userId();
        long userB = b == null ? storage.botUserId() : b.userId();
        Long winner = outcome.winner() == null ? null : outcome.winner() == Side.A ? userA : userB;
        boolean rated = b != null && outcome.winner() != null;
        List<MatchRecord.EventRow> rows = outcome.events().stream()
                .map(e -> new MatchRecord.EventRow(e.tick(), e.side() == Side.A ? userA : userB, e.type(), e.detail()))
                .toList();
        MatchRecord record = new MatchRecord(userA, userB, winner, outcome.endReason(), seed, outcome.durationMs(),
                startedAt.toString(), Instant.now().toString(), rated, outcome.bestStreak(Side.A),
                outcome.bestStreak(Side.B), rows);
        storage.saveMatch(record).whenComplete((ratings, failure) -> {
            if (failure != null) {
                LOG.log(Level.SEVERE, "match " + match.id() + " could not be saved", failure);
                return;
            }
            if (ratings != null) {
                a.rating(ratings.playerA());
                b.rating(ratings.playerB());
                sessions.announce(a);
                sessions.announce(b);
            }
        });
    }
}
