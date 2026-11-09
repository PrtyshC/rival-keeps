package com.rivalkeeps.server.sim;

import com.rivalkeeps.shared.Side;

/**
 * Anything on the lane with a position and hit points: troops, towers and walls, and castles.
 * The match thread is the only user, so there are no locks. Positions are world units.
 */
public abstract class Entity {

    private final long id;
    private final Side side;
    private double x;
    private int hp;
    private int maxHp;

    protected Entity(long id, Side side, double x, int maxHp) {
        this.id = id;
        this.side = side;
        this.x = x;
        this.maxHp = maxHp;
        this.hp = maxHp;
    }

    public long id() {
        return id;
    }

    public Side side() {
        return side;
    }

    public double x() {
        return x;
    }

    public int hp() {
        return hp;
    }

    public int maxHp() {
        return maxHp;
    }

    public boolean isDead() {
        return hp <= 0;
    }

    void moveTo(double newX) {
        x = newX;
    }

    /** Takes damage. Returns true only on the hit that kills, so a kill reward is paid once. */
    boolean damage(int amount) {
        if (hp <= 0 || amount <= 0) {
            return false;
        }
        hp = Math.max(0, hp - amount);
        return hp == 0;
    }

    void heal(int amount) {
        hp = Math.min(maxHp, hp + Math.max(0, amount));
    }

    /** Raises max HP and adds the same amount to current HP, so the new part is healed too. */
    void raiseMaxHp(int amount) {
        maxHp += amount;
        hp += amount;
    }
}
