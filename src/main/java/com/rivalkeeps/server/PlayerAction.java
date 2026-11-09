package com.rivalkeeps.server;

import com.rivalkeeps.server.sim.ActionResult;
import com.rivalkeeps.server.sim.MatchState;
import com.rivalkeeps.shared.PowerType;
import com.rivalkeeps.shared.Side;
import com.rivalkeeps.shared.TowerType;
import com.rivalkeeps.shared.TroopType;
import com.rivalkeeps.shared.UpgradeType;

/**
 * One thing a player asked for. Clients send only the request; MatchState checks it and decides, so a
 * client cannot spend gold it does not have. receivedNanos is taken on the reader thread, when the line
 * arrives, so the minigame timing does not include the wait for the next tick.
 */
public sealed interface PlayerAction permits PlayerAction.BuyTroop, PlayerAction.BuildTower,
        PlayerAction.SellTower, PlayerAction.BuyUpgrade, PlayerAction.UsePower,
        PlayerAction.SubmitSequence, PlayerAction.ClaimItem, PlayerAction.Surrender {

    record BuyTroop(TroopType type) implements PlayerAction {
    }

    record BuildTower(int slot, TowerType type) implements PlayerAction {
    }

    record SellTower(int slot) implements PlayerAction {
    }

    record BuyUpgrade(UpgradeType type) implements PlayerAction {
    }

    record UsePower(PowerType type) implements PlayerAction {
    }

    record SubmitSequence(long seqId, String typedKeys, long receivedNanos) implements PlayerAction {
    }

    record ClaimItem(long itemId) implements PlayerAction {
    }

    record Surrender() implements PlayerAction {
    }

    default ActionResult applyTo(MatchState state, Side side) {
        return switch (this) {
            case BuyTroop buy -> state.buyTroop(side, buy.type());
            case BuildTower build -> state.buildTower(side, build.slot(), build.type());
            case SellTower sell -> state.sellTower(side, sell.slot());
            case BuyUpgrade upgrade -> state.buyUpgrade(side, upgrade.type());
            case UsePower power -> state.usePower(side, power.type());
            case SubmitSequence submit -> state.submitSequence(side, submit.seqId(), submit.typedKeys(),
                    submit.receivedNanos());
            case ClaimItem claim -> state.claimItem(side, claim.itemId());
            case Surrender surrender -> state.surrender(side);
        };
    }
}
