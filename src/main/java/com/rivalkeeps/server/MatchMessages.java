package com.rivalkeeps.server;

import java.util.function.ToIntFunction;

import com.rivalkeeps.server.sim.ActionResult;
import com.rivalkeeps.shared.Message;
import com.rivalkeeps.shared.MessageType;
import com.rivalkeeps.shared.Side;

/**
 * The message texts a match sends, kept out of Match so the match loop stays small. The end message is built
 * per player: each one gets the same winner and reason, and its own rating change.
 */
final class MatchMessages {

    private MatchMessages() {
    }

    /** MATCH_END for one player: winner (or DRAW), reason, and this player's change (+gain, -gain, or 0). */
    static Message end(Side me, Side winner, String reason, ToIntFunction<Side> gainFor) {
        String winnerText = winner == null ? "DRAW" : winner.name();
        int gain = winner == null ? 0 : gainFor.applyAsInt(winner);
        int change = winner == null ? 0 : me == winner ? gain : -gain;
        return Message.of(MessageType.MATCH_END, winnerText, reason, Integer.toString(change));
    }

    /** Plain words for an error code, so the client can show something readable. */
    static String describe(ActionResult result) {
        return result.name().toLowerCase().replace('_', ' ');
    }
}
