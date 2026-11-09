package com.rivalkeeps.server.sim;

import com.rivalkeeps.shared.Message;
import com.rivalkeeps.shared.MessageType;
import com.rivalkeeps.shared.PowerType;
import com.rivalkeeps.shared.Side;

/**
 * One side's arrow minigame (spec 3.6): the sequence on screen, the streak, and the payout. The server
 * checks each answer and times it on its own clock, so a client cannot claim a result it did not earn.
 * Runs on the match thread, inside the match lock.
 */
final class SequenceService {

    private static final char[] ARROWS = {'U', 'D', 'L', 'R'};
    private static final double NS_PER_MS = 1_000_000.0;

    private final Side side;
    private int streak;
    private long currentId;
    private String keys = "";
    private long sentAtNanos;

    SequenceService(Side side) {
        this.side = side;
    }

    int streak() {
        return streak;
    }

    /** Starts the next sequence. Its length follows the streak, and the side is told about it. */
    void begin(MatchState s) {
        int length = Economy.sequenceLength(s.config(), streak);
        StringBuilder arrows = new StringBuilder();
        for (int i = 0; i < length; i++) {
            arrows.append(ARROWS[s.rng().nextInt(ARROWS.length)]);
        }
        keys = arrows.toString();
        currentId = s.nextId();
        sentAtNanos = s.wallNanos();
        s.tell(side, Message.of(MessageType.SEQ_NEW, Long.toString(currentId), keys));
    }

    /**
     * Checks an answer. A right answer pays, raises the streak, and rolls one random drop. A wrong key keeps
     * the streak only under Streak Shield. A sequence typed too fast counts as wrong and always resets the
     * streak. Either way, the next sequence starts at once.
     */
    ActionResult submit(MatchState s, long id, String typed, long receivedNanos) {
        if (s.isEnded()) {
            return ActionResult.MATCH_OVER;
        }
        if (id != currentId) {
            return ActionResult.STALE_SEQUENCE;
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
        }
        s.tell(side, Message.of(MessageType.SEQ_RESULT, ok ? "1" : "0", Integer.toString(streak),
                Long.toString(gold)));
        begin(s);
        return ActionResult.OK;
    }
}
