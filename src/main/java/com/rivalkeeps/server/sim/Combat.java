package com.rivalkeeps.server.sim;

import com.rivalkeeps.shared.Arena;

import java.util.Iterator;
import java.util.Map;

import com.rivalkeeps.shared.MovementType;
import com.rivalkeeps.shared.Side;
import com.rivalkeeps.shared.StatusEffectType;
import com.rivalkeeps.shared.TowerEffect;
import com.rivalkeeps.shared.TowerType;
import com.rivalkeeps.shared.TroopDef;
import com.rivalkeeps.shared.TroopType;

/**
 * Towers fire and barracks spawn; troops pick a target, attack or walk, and tick their status effects.
 * All damage goes through hit(), so the rule for dealing damage and paying a kill reward lives in one place.
 */
final class Combat {

    /** Status effects work in one-second pulses. Poison damage is paid once per pulse. */
    private static final long PULSE_MS = 1000;
    /** A troop with at least this range shoots, so its attacks are sent as SHOT events for the client to draw. */
    private static final int RANGED_FROM = 100;

    private Combat() {
    }

    static void towersAct(MatchState s, long dt) {
        for (Tower tower : s.towers()) {
            if (tower.isDead()) {
                continue;
            }
            tower.tickCooldowns(dt);
            if (tower.isBarracks()) {
                barracksSpawn(s, tower);
            } else if (tower.canAttack() && tower.readyToFire()) {
                fire(s, tower);
            }
        }
    }

    static void troopsAct(MatchState s, long dt) {
        for (Troop troop : s.troops()) {
            if (troop.isDead()) {
                continue;
            }
            tickEffects(s, troop, dt);
            if (troop.isDead()) {
                continue;
            }
            troop.tickAttackCooldown(dt);
            if (troop.hasEffect(StatusEffectType.STUN)) {
                continue;
            }
            Entity target = Targeting.troopTarget(s, troop);
            if (target != null) {
                if (troop.readyToAttack()) {
                    attack(s, troop, target);
                }
            } else if (!siegeBlocked(s, troop)) {
                walk(s, troop, dt);
            }
        }
    }

    /** Damage goes through here: it sets HP and pays the killer if the hit kills. */
    static void hit(MatchState s, Entity target, int damage, Side source) {
        if (target.isDead() || damage <= 0) {
            return;
        }
        if (target.damage(damage)) {
            Economy.onKill(s, target, source);
        }
    }

    private static void fire(MatchState s, Tower tower) {
        Troop target = Targeting.towerTarget(s, tower);
        if (target == null) {
            return;
        }
        int damage = tower.def().damage();
        if (tower.def().id() == TowerType.BALLISTA
                && (target.def().armored() || target.movement() == MovementType.SIEGE)) {
            damage *= 2;
        }
        s.show("SHOT", tower.x(), target.x(), tower.def().id(), target.movement() == MovementType.AIR ? 1 : 0);
        hit(s, target, damage, tower.side());
        if (tower.def().splashUnits() > 0) {
            splash(s, target, damage, tower.side(), tower.def().splashUnits());
        }
        if (!target.isDead()) {
            applyTowerEffect(s, tower.def().effect(), target, tower.side());
        }
        tower.startFireCooldown();
    }

    /** Fire Pot: other enemy ground troops within the radius take the same damage as the target. */
    private static void splash(MatchState s, Troop center, int damage, Side source, double radius) {
        for (Troop other : s.troops()) {
            if (other == center || other.side() == source || other.isDead()) {
                continue;
            }
            if (other.movement() != MovementType.AIR && Math.abs(other.x() - center.x()) <= radius) {
                hit(s, other, damage, source);
            }
        }
    }

    private static void applyTowerEffect(MatchState s, TowerEffect effect, Troop target, Side source) {
        switch (effect) {
            // Bolas cannot slow a flyer, so a Griffin is stunned instead.
            case SLOW -> {
                if (target.movement() == MovementType.AIR) {
                    target.applyEffect(StatusEffectType.STUN, source, (long) s.config().setting("stun_duration_ms"));
                } else {
                    target.applyEffect(StatusEffectType.SLOW, source, (long) s.config().setting("slow_duration_ms"));
                }
            }
            case POISON -> target.applyEffect(StatusEffectType.POISON, source,
                    (long) s.config().setting("poison_duration_ms"));
            default -> {
            }
        }
    }

    /** Barracks: a missed spawn (cap reached) is lost, not queued. The timer restarts either way. */
    private static void barracksSpawn(MatchState s, Tower barracks) {
        if (!barracks.readyToSpawn()) {
            return;
        }
        barracks.startSpawnCooldown();
        Side side = barracks.side();
        int maxAlive = (int) s.config().setting("barracks_max_alive");
        if (s.aliveFromBarracks(side) < maxAlive && s.canSpawnTroop(side)) {
            s.placeTroop(side, TroopType.MILITIA, Arena.spawnX(side), true);
        }
    }

    private static void attack(MatchState s, Troop troop, Entity target) {
        TroopDef def = troop.def();
        int damage = (int) Math.round(def.damage() * Modifiers.damageFactor(s, troop.side()));
        if (troop.takeCharge()) {
            damage *= 2;
        }
        if (def.rangeUnits() >= RANGED_FROM) {
            s.show("SHOT", troop.x(), target.x(), def.id(), 0);
        }
        hit(s, target, damage, troop.side());
        if (def.explodesOnce()) {
            s.show("EXPLODE", target.x());
            troop.damage(Integer.MAX_VALUE);
        } else {
            troop.startAttackCooldown();
        }
    }

    /** A siege unit stops when an enemy troop is in its range, and cannot hit that troop. */
    private static boolean siegeBlocked(MatchState s, Troop troop) {
        return troop.movement() == MovementType.SIEGE && Targeting.enemyTroopInRange(s, troop);
    }

    private static void walk(MatchState s, Troop troop, long dt) {
        double step = troop.def().speed() * Modifiers.speedFactor(s, troop) * dt / 1000.0;
        troop.moveTo(troop.x() + Arena.direction(troop.side()) * step);
    }

    private static void tickEffects(MatchState s, Troop troop, long dt) {
        troop.tickStunImmunity(dt);
        int poisonPerSecond = (int) s.config().setting("poison_damage_per_second");
        Iterator<Map.Entry<StatusEffectType, StatusEffect>> it = troop.effects().entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<StatusEffectType, StatusEffect> entry = it.next();
            StatusEffect effect = entry.getValue();
            int pulses = effect.advance(dt, PULSE_MS);
            if (entry.getKey() == StatusEffectType.POISON && pulses > 0) {
                if (troop.damage(pulses * poisonPerSecond)) {
                    Economy.onKill(s, troop, effect.source());
                }
            }
            if (effect.expired()) {
                if (entry.getKey() == StatusEffectType.STUN) {
                    troop.grantStunImmunity((long) s.config().setting("stun_immunity_ms"));
                }
                it.remove();
            }
            if (troop.isDead()) {
                return;
            }
        }
    }
}
