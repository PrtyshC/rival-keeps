package com.rivalkeeps.server.sim;

import com.rivalkeeps.shared.Arena;

import com.rivalkeeps.shared.MovementType;
import com.rivalkeeps.shared.Side;
import com.rivalkeeps.shared.TargetKind;
import com.rivalkeeps.shared.TroopDef;

/**
 * Who hits whom (spec 3.8 and 3.9). Pure lookups: nothing here changes the match.
 *
 * Troop priority is: enemy troop first, then enemy building, then enemy castle. Siege units and sappers
 * never pick troops. Air units never pick walls. Towers pick only troops, and the one nearest their own castle.
 */
final class Targeting {

    private Targeting() {
    }

    /** The first enemy a troop can hit in range, or null. */
    static Entity troopTarget(MatchState s, Troop troop) {
        Side enemy = troop.side().opponent();
        double range = Modifiers.troopRange(s, troop.side(), troop.def());
        if (canHitTroops(troop.def())) {
            Troop unit = nearestEnemyTroop(s, troop, range);
            if (unit != null) {
                return unit;
            }
        }
        Tower building = nearestEnemyBuilding(s, troop, range);
        if (building != null) {
            return building;
        }
        Castle castle = s.castle(enemy);
        return inRange(troop.x(), castle.x(), range) ? castle : null;
    }

    /** A siege unit cannot pass an enemy troop that is in its range, even though it cannot hit that troop. */
    static boolean enemyTroopInRange(MatchState s, Troop troop) {
        return nearestEnemyTroop(s, troop, Modifiers.troopRange(s, troop.side(), troop.def())) != null;
    }

    /** The enemy troop nearest this tower's own castle, among those its target kind allows. */
    static Troop towerTarget(MatchState s, Tower tower) {
        double range = Modifiers.towerRange(s, tower.side(), tower.def());
        double ownEdge = Arena.castleEdge(tower.side());
        Troop best = null;
        double bestCloseness = Double.MAX_VALUE;
        for (Troop troop : s.troops()) {
            if (troop.side() == tower.side() || troop.isDead()) {
                continue;
            }
            if (!canBeHit(tower.def().targets(), troop.movement())) {
                continue;
            }
            if (!inRange(tower.x(), troop.x(), range)) {
                continue;
            }
            double closeness = Math.abs(troop.x() - ownEdge);
            if (closeness < bestCloseness) {
                best = troop;
                bestCloseness = closeness;
            }
        }
        return best;
    }

    private static boolean canHitTroops(TroopDef def) {
        return def.movement() != MovementType.SIEGE && !def.explodesOnce();
    }

    private static Troop nearestEnemyTroop(MatchState s, Troop from, double range) {
        Troop best = null;
        double bestDistance = Double.MAX_VALUE;
        for (Troop other : s.troops()) {
            if (other.side() == from.side() || other.isDead()) {
                continue;
            }
            double distance = Math.abs(other.x() - from.x());
            if (distance <= range && distance < bestDistance) {
                best = other;
                bestDistance = distance;
            }
        }
        return best;
    }

    private static Tower nearestEnemyBuilding(MatchState s, Troop from, double range) {
        Tower best = null;
        double bestDistance = Double.MAX_VALUE;
        for (Tower building : s.towers()) {
            if (building.side() == from.side() || building.isDead()) {
                continue;
            }
            if (from.movement() == MovementType.AIR && building.isWall()) {
                continue;
            }
            double distance = Math.abs(building.x() - from.x());
            if (distance <= range && distance < bestDistance) {
                best = building;
                bestDistance = distance;
            }
        }
        return best;
    }

    private static boolean canBeHit(TargetKind targets, MovementType movement) {
        return switch (targets) {
            case BOTH -> true;
            case GROUND -> movement != MovementType.AIR;
            case AIR -> movement == MovementType.AIR;
            case NONE -> false;
        };
    }

    static boolean inRange(double fromX, double toX, double range) {
        return Math.abs(fromX - toX) <= range;
    }
}
