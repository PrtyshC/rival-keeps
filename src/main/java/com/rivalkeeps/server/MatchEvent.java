package com.rivalkeeps.server;

import com.rivalkeeps.server.sim.ActionResult;
import com.rivalkeeps.shared.Side;

/**
 * One successful player action, kept in memory during the match and saved at its end (spec 9.4, step 2).
 * Only actions that changed the game are logged. Failed requests are not, so the table shows what happened.
 * Sequence results are logged only when the sequence was right; a wrong one leaves no row (known limit).
 */
public record MatchEvent(int tick, Side side, String type, String detail) {

    /** The event for a successful action, or null when the action is not logged or failed. */
    public static MatchEvent of(int tick, Side side, PlayerAction action, ActionResult result) {
        if (result != ActionResult.OK) {
            return null;
        }
        return switch (action) {
            case PlayerAction.BuyTroop buy -> new MatchEvent(tick, side, "BUY_TROOP", buy.type().name());
            case PlayerAction.BuildTower build -> new MatchEvent(tick, side, "BUILD_TOWER",
                    build.type().name() + "@" + build.slot());
            case PlayerAction.BuyUpgrade upgrade -> new MatchEvent(tick, side, "UPGRADE", upgrade.type().name());
            case PlayerAction.UsePower power -> new MatchEvent(tick, side, "POWER", power.type().name());
            case PlayerAction.SubmitSequence ignored -> new MatchEvent(tick, side, "SEQ_OK", "");
            default -> null;
        };
    }
}
