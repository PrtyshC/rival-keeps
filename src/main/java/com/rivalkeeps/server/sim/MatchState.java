package com.rivalkeeps.server.sim;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.SplittableRandom;

import com.rivalkeeps.shared.GameConfig;
import com.rivalkeeps.shared.Message;
import com.rivalkeeps.shared.MessageType;
import com.rivalkeeps.shared.PowerType;
import com.rivalkeeps.shared.Side;
import com.rivalkeeps.shared.TowerType;
import com.rivalkeeps.shared.TroopDef;
import com.rivalkeeps.shared.TroopType;
import com.rivalkeeps.shared.UpgradeType;

/**
 * All state of one match: castles, troops, buildings, both sides' gold and timers, the minigame, any meteor
 * in flight, and the clock. The public methods are the player actions. Each one checks its rules and
 * changes state in one step, so a purchase is atomic. Simulation.step advances the clock.
 *
 * Only the match's own thread may call into this object. Messages for players are queued as notices and
 * sent by Match after the lock is released.
 */
public final class MatchState {

    private final GameConfig config;
    private final long seed;
    private final SplittableRandom rng;
    private final SideState[] sides = new SideState[Side.values().length];
    private final SequenceService[] minigames = new SequenceService[Side.values().length];
    private final Castle[] castles = new Castle[Side.values().length];
    private final List<Troop> troops = new ArrayList<>();
    private final List<Tower> towers = new ArrayList<>();
    private final ClaimableItems items = new ClaimableItems();
    private final Outbox outbox = new Outbox();
    private long nextId = 1;
    private long tick;
    private long elapsedMs;
    private long wallNanos;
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
            minigames[side.ordinal()] = new SequenceService(side);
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

    public int streak(Side side) {
        return minigames[side.ordinal()].streak();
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

    /** Milliseconds left on each running power (Streak Shield, Rally, ...). */
    public Map<PowerType, Long> activePowers(Side side) {
        return side(side).activePowers();
    }

    public long goldenHourLeftMs(Side side) {
        return side(side).goldenHourLeftMs();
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

    public ActionResult submitSequence(Side side, long id, String typed, long receivedNanos) {
        return minigames[side.ordinal()].submit(this, id, typed, receivedNanos);
    }

    /** Called each tick: a sequence whose time is up breaks its side's streak. */
    public void expireSequences() {
        for (SequenceService minigame : minigames) {
            minigame.expireIfDue(this);
        }
    }

    public ActionResult claimItem(Side side, long id) {
        return Actions.claimItem(this, side, id);
    }

    public ActionResult surrender(Side side) {
        return Actions.surrender(this, side);
    }

    /**
     * Ends the match because a player is gone (AFK or disconnected) and the other side wins. A null loser
     * means both are gone, which is a draw.
     */
    public void forfeit(Side loser, EndReason reason) {
        endMatch(loser == null ? null : loser.opponent(), reason);
    }

    /** Gives one side a fresh sequence. Used after a pause, when the old one's clock has run on. */
    public void restartMinigame(Side side) {
        minigames[side.ordinal()].begin(this);
    }

    /** Re-sends what a reconnected client cannot see in a snapshot: its items, and a meteor in flight. */
    public void resync(Side side) {
        items.resend(this, side);
        if (meteor != null) {
            tell(side, Message.of(MessageType.EVENT, "METEOR_START", meteor.buyer().opponent().name(),
                    Long.toString(meteor.remainingMs())));
        }
    }

    // ---- match clock and outbox, used by Match ----

    /** The server's wall clock at the start of a tick. Sequence timing is measured against it. */
    public void observeWallClock(long nanos) {
        wallNanos = nanos;
    }

    /** Called once when the countdown ends. Each side gets its first sequence. */
    public void startMinigames() {
        for (SequenceService minigame : minigames) {
            minigame.begin(this);
        }
    }

    /** Hands over every queued notice and clears the queue. */
    public List<Notice> drainNotices() {
        return outbox.drain();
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

    long wallNanos() {
        return wallNanos;
    }

    void tell(Side to, Message message) {
        outbox.tell(to, message);
    }

    void tellBoth(Message message) {
        outbox.tellBoth(message);
    }

    /** A visual-only event for both players (spec 7.5). Damage is already applied; this is for the show. */
    void show(String type, Object... fields) {
        tellBoth(event(type, fields));
    }

    /** A visual-only event for one player, such as gold only they may know about. */
    void show(Side to, String type, Object... fields) {
        tell(to, event(type, fields));
    }

    private static Message event(String type, Object... fields) {
        String[] text = new String[fields.length + 1];
        text[0] = type;
        for (int i = 0; i < fields.length; i++) {
            text[i + 1] = fields[i] instanceof Double d ? Long.toString(Math.round(d)) : fields[i].toString();
        }
        return Message.of(MessageType.EVENT, text);
    }

    ClaimableItems items() {
        return items;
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
