package com.rivalkeeps.server.db;

import java.util.List;

/**
 * Everything one finished match leaves behind, already in database terms: user ids, not sides. The server
 * builds it at match end, from the events the match buffered in memory. winner is null for a draw.
 * rated is false for matches against the AI lord, which are saved but do not move ratings. The best streaks
 * are each player's longest minigame streak in this match; the save keeps the larger of it and the stored one.
 */
public record MatchRecord(long playerA, long playerB, Long winner, String endReason, long seed, long durationMs,
        String startedAt, String endedAt, boolean rated, int bestStreakA, int bestStreakB, List<EventRow> events) {

    /** One buffered player action, such as a troop bought or a tower built. */
    public record EventRow(int tick, long userId, String type, String detail) {
    }

    public MatchRecord {
        events = List.copyOf(events);
    }
}
