package com.rivalkeeps.server.sim;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.rivalkeeps.server.db.SeedConfig;
import com.rivalkeeps.shared.Message;
import com.rivalkeeps.shared.MessageType;
import com.rivalkeeps.shared.PowerType;
import com.rivalkeeps.shared.Side;

/** The sequence time limit: 0.85 s per key, at least 4 s, and a miss when the clock runs out. */
class SequenceTimerTest {

    private static final long SENT = 1_000_000_000L;
    private static final long MS = 1_000_000L;

    /** A match with both minigames started, the clock at SENT, and enough gold for a Streak Shield. */
    private static MatchState match() {
        MatchState s = new MatchState(SeedConfig.get(), 7L, 10_000);
        s.observeWallClock(SENT);
        s.startMinigames();
        return s;
    }

    /** The last SEQ_RESULT sent to side A. Its fields are ok, streak, gold, reason. */
    private static Message lastResult(List<Notice> notices) {
        return notices.stream()
                .filter(n -> n.message().type() == MessageType.SEQ_RESULT && n.to() == Side.A)
                .reduce((a, b) -> b).orElseThrow().message();
    }

    /** The last SEQ_NEW sent to side A. Its fields are id, keys, limit in ms. */
    private static Message lastSequence(List<Notice> notices) {
        return notices.stream()
                .filter(n -> n.message().type() == MessageType.SEQ_NEW && n.to() == Side.A)
                .reduce((a, b) -> b).orElseThrow().message();
    }

    private static Message firstSequence(MatchState s) {
        return lastSequence(s.drainNotices());
    }

    @Test
    void theLimitIsPointEightFiveSecondsPerKeyWithAFourSecondFloor() {
        MatchState s = match();
        assertEquals(4000, SequenceService.limitMs(s, 3), "3 keys: 2.55 s is below the floor");
        assertEquals(4250, SequenceService.limitMs(s, 5), "5 keys: 0.85 s each");
        assertEquals(6800, SequenceService.limitMs(s, 8), "8 keys: 0.85 s each");
    }

    @Test
    void theSequenceSentToTheClientCarriesItsLimit() {
        Message sequence = firstSequence(match());
        assertEquals("4000", sequence.fields().get(2));
    }

    @Test
    void aSequenceAnsweredInTimeKeepsTheStreak() {
        MatchState s = match();
        Message sequence = firstSequence(s);
        s.submitSequence(Side.A, Long.parseLong(sequence.fields().get(0)), sequence.fields().get(1), SENT + 1_000 * MS);
        Message result = lastResult(s.drainNotices());
        assertEquals("1", result.fields().get(0));
        assertEquals("1", result.fields().get(1), "streak goes up");
    }

    @Test
    void aSequenceNotAnsweredInTimeBreaksTheStreakAndStartsTheNextOne() {
        MatchState s = match();
        Message first = firstSequence(s);
        s.submitSequence(Side.A, Long.parseLong(first.fields().get(0)), first.fields().get(1), SENT + 1_000 * MS);
        s.drainNotices();

        // The next sequence has a 4 s limit. Let the clock pass it, then run one tick.
        s.observeWallClock(SENT + 4_000 * MS);
        Simulation.step(s, 50);
        List<Notice> notices = s.drainNotices();
        Message result = lastResult(notices);
        assertEquals("0", result.fields().get(0));
        assertEquals("0", result.fields().get(1), "the streak is broken");
        assertEquals("TIMEOUT", result.fields().get(3));
        assertEquals("4000", lastSequence(notices).fields().get(2), "a new sequence has started");
    }

    @Test
    void streakShieldDoesNotSaveASequenceThatRunsOut() {
        MatchState s = match();
        s.usePower(Side.A, PowerType.STREAK_SHIELD);
        Message first = firstSequence(s);
        s.submitSequence(Side.A, Long.parseLong(first.fields().get(0)), first.fields().get(1), SENT + 1_000 * MS);
        s.drainNotices();
        s.observeWallClock(SENT + 4_000 * MS);
        Simulation.step(s, 50);
        assertEquals("0", lastResult(s.drainNotices()).fields().get(1));
    }

    @Test
    void anAnswerThatArrivesAfterTheDeadlineIsRefusedAndBreaksTheStreak() {
        MatchState s = match();
        Message sequence = firstSequence(s);
        ActionResult result = s.submitSequence(Side.A, Long.parseLong(sequence.fields().get(0)),
                sequence.fields().get(1), SENT + 5_000 * MS);
        assertEquals(ActionResult.SEQUENCE_EXPIRED, result);
        Message verdict = lastResult(s.drainNotices());
        assertEquals("0", verdict.fields().get(0));
        assertEquals("TIMEOUT", verdict.fields().get(3));
    }
}
