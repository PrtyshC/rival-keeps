package com.rivalkeeps.server;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.rivalkeeps.server.sim.MatchState;
import com.rivalkeeps.server.sim.Troop;
import com.rivalkeeps.server.sim.Tower;
import com.rivalkeeps.shared.EntityAction;
import com.rivalkeeps.shared.EntityKind;
import com.rivalkeeps.shared.EntityView;
import com.rivalkeeps.shared.PowerType;
import com.rivalkeeps.shared.Side;
import com.rivalkeeps.shared.Snapshot;
import com.rivalkeeps.shared.UpgradeType;

/**
 * Builds one player's view of the match (plan 7.4). Only that player's gold and cooldowns go in; the
 * opponent's gold never does. Called with the match lock held, so it only reads and copies.
 */
final class SnapshotBuilder {

    /** A troop that moved less than this since the last tick is treated as standing still. */
    private static final double MOVE_EPSILON = 0.01;

    private SnapshotBuilder() {
    }

    /**
     * previousX holds each troop's x from the last tick. A troop that did not move is shown attacking,
     * because the rules stop a troop only when an enemy is in range.
     */
    static Snapshot build(MatchState state, Side me, Map<Long, Double> previousX) {
        List<EntityView> entities = new ArrayList<>();
        for (Troop troop : state.troops()) {
            Double before = previousX.get(troop.id());
            boolean moved = before == null || Math.abs(before - troop.x()) > MOVE_EPSILON;
            EntityAction action = moved ? EntityAction.WALK : EntityAction.ATTACK;
            entities.add(new EntityView(troop.id(), EntityKind.TROOP, troop.def().id().name(), troop.side(),
                    (int) Math.round(troop.x()), troop.hp(), troop.maxHp(), action));
        }
        for (Tower tower : state.towers()) {
            entities.add(new EntityView(tower.id(), EntityKind.BUILDING, tower.def().id().name(), tower.side(),
                    (int) Math.round(tower.x()), tower.hp(), tower.maxHp(), EntityAction.IDLE));
        }
        return new Snapshot(
                state.tick(),
                state.elapsedMs(),
                state.isOvertime(),
                state.gold(me),
                state.streak(me),
                state.castle(Side.A).hp(), state.castle(Side.A).maxHp(),
                state.castle(Side.B).hp(), state.castle(Side.B).maxHp(),
                entities,
                cooldowns(state, me),
                upgrades(state, Side.A),
                upgrades(state, Side.B),
                state.queueSize(Side.A),
                state.queueSize(Side.B),
                state.activePowers(me),
                state.goldenHourLeftMs(me));
    }

    /** The x of every troop now, so the next tick can tell which ones moved. */
    static Map<Long, Double> positions(MatchState state) {
        Map<Long, Double> positions = new HashMap<>();
        for (Troop troop : state.troops()) {
            positions.put(troop.id(), troop.x());
        }
        return positions;
    }

    private static Map<PowerType, Long> cooldowns(MatchState state, Side me) {
        Map<PowerType, Long> left = new EnumMap<>(PowerType.class);
        for (PowerType type : PowerType.values()) {
            left.put(type, state.cooldownLeftMs(me, type));
        }
        return left;
    }

    private static Map<UpgradeType, Integer> upgrades(MatchState state, Side side) {
        Map<UpgradeType, Integer> levels = new EnumMap<>(UpgradeType.class);
        for (UpgradeType type : UpgradeType.values()) {
            int level = state.upgradeLevel(side, type);
            if (level > 0) {
                levels.put(type, level);
            }
        }
        return levels;
    }
}
