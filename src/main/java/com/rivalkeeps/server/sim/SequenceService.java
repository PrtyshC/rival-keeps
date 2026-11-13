package com.rivalkeeps.server.sim;

import com.rivalkeeps.shared.Message;
import com.rivalkeeps.shared.MessageType;
import com.rivalkeeps.shared.PowerType;
import com.rivalkeeps.shared.Side;

/**
 * One side's arrow minigame (spec 3.6): the sequence on screen, the streak, the time limit, and the payout.
 * The server checks each answer and times it on its own clock, so a client cannot claim a result it did not
 * earn. A sequence that is not answered in time breaks the streak, the same as a wrong answer, but Streak
 * Shield does not save it. Runs on the match thread, inside the match lock.
 */
final class SequenceService {

    private static final char[] ARROWS = {'U', 'D', 'L', 'R'};
    private static final double NS_PER_MS = 1_000_000.0;
    /** Result reasons sent in SEQ_RESULT, so the client can say why the streak ended. */
    static final String OK = "OK";
    static final String WRONG = "WRONG";
    static final String FAST = "FAST";
    static final String TIMEOUT = "TIMEOUT";

    private final Side side;
    private int streak;
    private long currentId;
    private String keys = "";
    private long sentAtNanos;
    /** No sequence is open until the countdown ends, so nothing can time out before then. */
    private long deadlineNanos = Long.MAX_VALUE;

    SequenceService(Side side) {
        this.side = side;
    }

    int streak() {
        return streak;
    }

    /** Starts the next sequence. Its length follows the streak, and the side is told its time limit too. */
    void begin(MatchState s) {
        int length = Economy.sequenceLength(s.config(), streak);
        StringBuilder arrows = new StringBuilder();
        for (int i = 0; i < length; i++) {
            arrows.append(ARROWS[s.rng().nextInt(ARROWS.length)]);
        }
        keys = arrows.toString();
        currentId = s.nextId();
        sentAtNanos = s.wallNanos();
        long limitMs = limitMs(s, length);
        deadlineNanos = sentAtNanos + (long) (limitMs * NS_PER_MS);
        s.tell(side, Message.of(MessageType.SEQ_NEW, Long.toString(currentId), keys, Long.toString(limitMs)));
    }

    /** The time allowed for a sequence: 0.85 s per key, but never less than the minimum (plan 3.6). */
    static long limitMs(MatchState s, int length) {
        double perKey = s.config().setting("sequence_ms_per_key") * length;
        return Math.round(Math.max(s.config().setting("sequence_min_ms"), perKey));
    }

    /** Called on every tick. The open sequence is a miss once the wall clock passes its deadline. */
    void expireIfDue(MatchState s) {
        if (s.wallNanos() >= deadlineNanos) {
            breakStreak(s, TIMEOUT);
        }
    }

    /**
     * Checks an answer. A right answer pays, raises the streak, and rolls one random drop. A wrong key keeps
     * the streak only under Streak Shield. A sequence typed too fast counts as wrong and always resets the
     * streak. An answer that arrives after the deadline breaks the streak and is refused. Either way, the next
     * sequence starts at once.
     */
    ActionResult submit(MatchState s, long id, String typed, long receivedNanos) {
        if (s.isEnded()) {
            return ActionResult.MATCH_OVER;
        }
        if (id != currentId) {
            return ActionResult.STALE_SEQUENCE;
        }
        if (receivedNanos >= deadlineNanos) {
            breakStreak(s, TIMEOUT);
            return ActionResult.SEQUENCE_EXPIRED;
        }
        boolean tooFast = receivedNanos - sentAtNanos
                < keys.length() * s.config().setting("min_ms_per_key") * NS_PER_MS;
        boolean ok = typed.equals(keys) && !tooFast;
        long gold = 0;
        if (ok) {
            double goldenHour = s.side(side).isGoldenHour() ? s.config().setting("golden_hour_multiplier") : 1;
            gold = Math.round(Economy.sequenceGold(s.config(), keys.length(), streak) * goldenHour);
            Economy.addGold(s, side, gold);
            streak++;
            RandomDrops.apply(s, side, RandomDrops.roll(s.config(), s.rng()));
        } else if (tooFast || !s.isPowerActive(side, PowerType.STREAK_SHIELD)) {
            streak = 0;
        } else {
            s.show(side, "STREAK_SAVED");
        }
        String reason = ok ? OK : tooFast ? FAST : WRONG;
        s.tell(side, Message.of(MessageType.SEQ_RESULT, ok ? "1" : "0", Integer.toString(streak),
                Long.toString(gold), reason));
        begin(s);
        return ActionResult.OK;
    }

    /** A miss the player did not type: the streak goes to zero, and the next sequence starts. */
    private void breakStreak(MatchState s, String reason) {
        streak = 0;
        s.tell(side, Message.of(MessageType.SEQ_RESULT, "0", "0", "0", reason));
        begin(s);
    }
}
