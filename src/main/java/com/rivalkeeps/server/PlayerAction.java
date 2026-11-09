package com.rivalkeeps.server;

import com.rivalkeeps.server.sim.ActionResult;
import com.rivalkeeps.server.sim.MatchState;
import com.rivalkeeps.shared.Side;
import com.rivalkeeps.shared.TowerType;
import com.rivalkeeps.shared.TroopType;

/**
 * One thing a player asked for. Clients send only the request; MatchState checks it and decides, so a
 * client cannot spend gold it does not have. Phase 4 has the two shop actions; more come in later phases.
 */
public sealed interface PlayerAction permits PlayerAction.BuyTroop, PlayerAction.BuildTower {

    record BuyTroop(TroopType type) implements PlayerAction {
    }

    record BuildTower(int slot, TowerType type) implements PlayerAction {
    }

    default ActionResult applyTo(MatchState state, Side side) {
        return switch (this) {
            case BuyTroop buy -> state.buyTroop(side, buy.type());
            case BuildTower build -> state.buildTower(side, build.slot(), build.type());
        };
    }
}
