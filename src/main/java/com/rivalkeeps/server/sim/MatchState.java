package com.rivalkeeps.server.sim;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.SplittableRandom;

import com.rivalkeeps.shared.GameConfig;
import com.rivalkeeps.shared.PowerType;
import com.rivalkeeps.shared.Side;
import com.rivalkeeps.shared.TowerType;
import com.rivalkeeps.shared.TroopDef;
import com.rivalkeeps.shared.TroopType;
import com.rivalkeeps.shared.UpgradeType;

/**
 * All state of one match: castles, troops, buildings, both sides' gold and timers, any meteor in flight,
 * and the clock. The public methods are the player actions. Each one checks its rules and changes state
 * in one step, so a purchase is atomic. Simulation.step advances the clock.
 *
 * Only the match's own thread may call into this object. The server (Phase 4) makes sure of that.
 */
public final class MatchState {

    private final GameConfig config;
    private final long seed;
    private final SplittableRandom rng;
    private final SideState[] sides = new SideState[Side.values().length];
    private final Castle[] castles = new Castle[Side.values().length];
    private final List<Troop> troops = new ArrayList<>();
    private final List<Tower> towers = new ArrayList<>();
    private long nextId = 1;
    private long tick;
    private long elapsedMs;
    private boolean overtime;
    private MeteorFall meteor;
    private boolean ended;
    private Side winner;
    private EndReason endReason;

    public MatchState(GameConfig config, long seed, long startGold) {
        this.config = config;
        this.seed = seed;
        this.rng = new SplittableRandom(seed);
        for (Side side : Side.values()) {
            sides[side.ordinal()] = new SideState(startGold);
            castles[side.ordinal()] = new Castle(nextId++, side, (int) config.setting("castle_hp"));
        }
    }

    // ---- read-only view, for tests, the snapshot builder, and the demo ----

    public GameConfig config() {
        return config;
    }

    public long seed() {
        return seed;
    }

    public long tick() {
        return tick;
    }

    public long elapsedMs() {
        return elapsedMs;
    }

    public boolean isOvertime() {
        return overtime;
    }

    public boolean isEnded() {
        return ended;
    }

    /** The winning side, or null for a draw or while the match is still running. */
    public Side winner() {
        return winner;
    }

    public EndReason endReason() {
        return endReason;
    }

    public long gold(Side side) {
        return side(side).gold();
    }

    public int queueSize(Side side) {
        return side(side).queue().size();
    }

    public int upgradeLevel(Side side, UpgradeType type) {
        return side(side).upgradeLevel(type);
    }

    public long cooldownLeftMs(Side side, PowerType type) {
        return side(side).cooldownLeftMs(type);
    }

    public boolean isPowerActive(Side side, PowerType type) {
        return side(side).isActive(type);
    }

    public boolean meteorInFlight() {
        return meteor != null;
    }

    public Castle castle(Side side) {
        return castles[side.ordinal()];
    }

    public List<Troop> troops() {
        return Collections.unmodifiableList(troops);
    }

    public List<Tower> towers() {
        return Collections.unmodifiableList(towers);
    }

    // ---- player actions (spec 6.2). Each returns OK or the reason it was refused. ----

    public ActionResult buyTroop(Side side, TroopType type) {
        return Actions.buyTroop(this, side, type);
    }

    public ActionResult buildTower(Side side, int slot, TowerType type) {
        return Actions.buildTower(this, side, slot, type);
    }

    public ActionResult sellTower(Side side, int slot) {
        return Actions.sellTower(this, side, slot);
    }

    public ActionResult buyUpgrade(Side side, UpgradeType type) {
        return Actions.buyUpgrade(this, side, type);
    }

    public ActionResult usePower(Side side, PowerType type) {
        return Actions.usePower(this, side, type);
    }

    // ---- internal state changes, used by the rule classes in this package ----

    SideState side(Side side) {
        return sides[side.ordinal()];
    }

    SplittableRandom rng() {
        return rng;
    }

    long nextId() {
        return nextId++;
    }

    /** Creates a troop at x. Used by spawning, barracks, drops, and tests. */
    Troop placeTroop(Side side, TroopType type, double x, boolean fromBarracks) {
        TroopDef def = config.troops().get(type);
        int maxHp = Modifiers.troopMaxHp(this, side, def);
        Troop troop = new Troop(nextId(), side, x, def, maxHp, fromBarracks);
        troops.add(troop);
        return troop;
    }

    int aliveTroops(Side side) {
        return (int) troops.stream().filter(t -> t.side() == side && !t.isDead()).count();
    }

    int aliveFromBarracks(Side side) {
        return (int) troops.stream().filter(t -> t.side() == side && !t.isDead() && t.fromBarracks()).count();
    }

    boolean canSpawnTroop(Side side) {
        return aliveTroops(side) < (int) config.setting("troop_cap");
    }

    /** Takes out dead troops and destroyed buildings. Runs once at the end of each tick. */
    void removeDead() {
        troops.removeIf(t -> t.isDead());
        towers.removeIf(t -> t.isDead());
    }

    /** Starts a tick. The overtime flag is read before the clock moves, so a tick that starts at 6:00 is overtime. */
    void beginTick(long dtMs) {
        overtime = elapsedMs >= (long) config.setting("overtime_start_ms");
        elapsedMs += dtMs;
        tick++;
        for (Side side : Side.values()) {
            side(side).tickTimers(dtMs);
        }
    }

    long overtimeMultiplier() {
        return overtime ? (long) config.setting("overtime_multiplier") : 1;
    }

    void startTimer(Side side, PowerType type) {
        side(side).startTimer(type, config.powers().get(type).durationMs());
    }

    void startMeteor(Side buyer, long fallMs) {
        meteor = new MeteorFall(buyer, fallMs);
    }

    MeteorFall meteorFall() {
        return meteor;
    }

    void clearMeteor() {
        meteor = null;
    }

    /** Sets the result. The first call wins; later calls are ignored. */
    void endMatch(Side winningSide, EndReason reason) {
        if (ended) {
            return;
        }
        ended = true;
        winner = winningSide;
        endReason = reason;
    }

    void removeTower(Tower tower) {
        towers.remove(tower);
    }

    /** Places a building in a slot. Called by Actions after the checks pass. */
    Tower placeTower(Side side, int slot, TowerType type, int maxHp) {
        Tower tower = new Tower(nextId(), side, slot, config.towers().get(type), maxHp);
        towers.add(tower);
        return tower;
    }
}
