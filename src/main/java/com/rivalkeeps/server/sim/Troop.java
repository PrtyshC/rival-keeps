package com.rivalkeeps.server.sim;

import java.util.EnumMap;
import java.util.Map;

import com.rivalkeeps.shared.MovementType;
import com.rivalkeeps.shared.Side;
import com.rivalkeeps.shared.StatusEffectType;
import com.rivalkeeps.shared.TroopDef;
import com.rivalkeeps.shared.TroopType;

/**
 * One unit on the lane. It keeps its base stats in a TroopDef, plus its attack timer, its active
 * status effects, and whether its Knight charge is still unused.
 */
public final class Troop extends Entity {

    private final TroopDef def;
    private final boolean fromBarracks;
    private final Map<StatusEffectType, StatusEffect> effects = new EnumMap<>(StatusEffectType.class);
    private long attackCooldownMs;
    /** Time left in which a new stun is ignored; it starts when a stun ends. */
    private long stunImmuneMs;
    /** Only the Knight starts with a charge: its first hit deals double damage. */
    private boolean charged;

    Troop(long id, Side side, double x, TroopDef def, int maxHp, boolean fromBarracks) {
        super(id, side, x, maxHp);
        this.def = def;
        this.fromBarracks = fromBarracks;
        this.charged = def.id() == TroopType.KNIGHT;
    }

    public TroopDef def() {
        return def;
    }

    public MovementType movement() {
        return def.movement();
    }

    public boolean fromBarracks() {
        return fromBarracks;
    }

    public boolean hasEffect(StatusEffectType type) {
        return effects.containsKey(type);
    }

    void grantStunImmunity(long ms) {
        stunImmuneMs = ms;
    }

    void tickStunImmunity(long dt) {
        stunImmuneMs = Math.max(0, stunImmuneMs - dt);
    }

    void tickAttackCooldown(long dt) {
        attackCooldownMs -= dt;
    }

    boolean readyToAttack() {
        return attackCooldownMs <= 0;
    }

    void startAttackCooldown() {
        attackCooldownMs = def.attackMs();
    }

    /** Returns true once, on the first hit of a Knight. Every later call returns false. */
    boolean takeCharge() {
        boolean wasCharged = charged;
        charged = false;
        return wasCharged;
    }

    /** Applying an effect again refreshes its timer. A stun is ignored while stunned or immune, so no chain-stun. */
    void applyEffect(StatusEffectType type, Side source, long durationMs) {
        if (type == StatusEffectType.STUN && (stunImmuneMs > 0 || effects.containsKey(type))) {
            return;
        }
        effects.put(type, new StatusEffect(source, durationMs));
    }

    Map<StatusEffectType, StatusEffect> effects() {
        return effects;
    }
}
