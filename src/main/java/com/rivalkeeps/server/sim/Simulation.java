package com.rivalkeeps.server.sim;

import com.rivalkeeps.shared.Message;
import com.rivalkeeps.shared.MessageType;
import com.rivalkeeps.shared.Side;

/**
 * Advances one match by one tick (spec 8.2). It has no threads, sockets, or clock reads. The caller
 * passes dtMs, so a test can run thousands of ticks at once, and the same seed and inputs always give the
 * same result. The order of the phases below is the rule book for one tick.
 */
public final class Simulation {

    private Simulation() {
    }

    public static void step(MatchState s, long dtMs) {
        if (s.isEnded()) {
            return;
        }
        s.beginTick(dtMs);
        s.expireSequences();
        s.items().expire(s);
        for (Side side : Side.values()) {
            Economy.payPassiveIncome(s, side, dtMs);
        }
        Spawner.step(s, dtMs);
        Combat.towersAct(s, dtMs);
        Combat.troopsAct(s, dtMs);
        s.removeDead();
        resolveEnd(s, dtMs);
    }

    /**
     * Checks the meteor first, then the castles. A meteor that lands on the same tick as the buyer's castle
     * falls means the meteor wins. A buyer whose castle falls during the fall loses, and the meteor fizzles.
     */
    private static void resolveEnd(MatchState s, long dtMs) {
        MeteorFall meteor = s.meteorFall();
        if (meteor != null) {
            meteor.advance(dtMs);
            if (meteor.hasLanded()) {
                s.tellBoth(Message.of(MessageType.EVENT, "METEOR_IMPACT", meteor.buyer().opponent().name()));
                s.castle(meteor.buyer().opponent()).damage(Integer.MAX_VALUE);
                s.endMatch(meteor.buyer(), EndReason.METEOR);
                return;
            }
            if (s.castle(meteor.buyer()).isDead()) {
                s.clearMeteor();
                s.endMatch(meteor.buyer().opponent(), EndReason.CASTLE);
                return;
            }
        }
        boolean aDead = s.castle(Side.A).isDead();
        boolean bDead = s.castle(Side.B).isDead();
        if (aDead && bDead) {
            s.endMatch(null, EndReason.CASTLE);
        } else if (aDead) {
            s.endMatch(Side.B, EndReason.CASTLE);
        } else if (bDead) {
            s.endMatch(Side.A, EndReason.CASTLE);
        }
    }
}
