package com.rivalkeeps.server.sim;

import java.util.ArrayList;
import java.util.List;

import com.rivalkeeps.shared.Arena;
import com.rivalkeeps.shared.DropKind;
import com.rivalkeeps.shared.Message;
import com.rivalkeeps.shared.MessageType;
import com.rivalkeeps.shared.PowerType;
import com.rivalkeeps.shared.Side;

/**
 * Chests, relics and crates on one half of the lane (spec 3.6). A drop creates one; a click claims it.
 * An item is removed when it is claimed or runs out of time, so it can pay only once. Match thread only.
 */
final class ClaimableItems {

    private record Item(long id, Side owner, DropKind kind, double x, long expiresAtMs) {
    }

    private static final double EDGE_MARGIN = 60;
    private static final double HALF_SPAN = 380;

    private final List<Item> items = new ArrayList<>();

    /** Places an item at a random spot on the owner's half and tells the owner where it is. */
    void spawn(MatchState s, Side owner, DropKind kind) {
        double offset = EDGE_MARGIN + s.rng().nextDouble() * HALF_SPAN;
        double x = owner == Side.A ? offset : Arena.LENGTH - offset;
        long lifetime = (long) s.config().setting("item_lifetime_ms");
        Item item = new Item(s.nextId(), owner, kind, x, s.elapsedMs() + lifetime);
        items.add(item);
        s.tell(owner, Message.of(MessageType.ITEM_SPAWN, Long.toString(item.id()), kind.name(),
                Long.toString(Math.round(x)), Long.toString(lifetime)));
    }

    /** Tells a player who has just reconnected about every item of theirs that is still on the lane. */
    void resend(MatchState s, Side owner) {
        for (Item item : items) {
            if (item.owner() == owner && s.elapsedMs() < item.expiresAtMs()) {
                s.tell(owner, Message.of(MessageType.ITEM_SPAWN, Long.toString(item.id()), item.kind().name(),
                        Long.toString(Math.round(item.x())), Long.toString(item.expiresAtMs() - s.elapsedMs())));
            }
        }
    }

    /** Removes items whose time is up. Runs once per tick. */
    void expire(MatchState s) {
        items.removeIf(item -> {
            if (s.elapsedMs() < item.expiresAtMs()) {
                return false;
            }
            s.tell(item.owner(), Message.of(MessageType.ITEM_GONE, Long.toString(item.id()), "EXPIRED"));
            return true;
        });
    }

    /** Claims one of this side's items and applies its effect. A late or foreign click is refused. */
    ActionResult claim(MatchState s, Side side, long id) {
        Item item = find(side, id);
        if (item == null) {
            return ActionResult.NO_SUCH_ITEM;
        }
        items.remove(item);
        if (s.elapsedMs() >= item.expiresAtMs()) {
            s.tell(side, Message.of(MessageType.ITEM_GONE, Long.toString(id), "EXPIRED"));
            return ActionResult.ITEM_EXPIRED;
        }
        s.tell(side, Message.of(MessageType.ITEM_GONE, Long.toString(id), "CLAIMED"));
        switch (item.kind()) {
            case CHEST -> Economy.addGold(s, side, (long) s.config().setting("chest_gold"));
            case RELIC -> s.side(side).startGoldenHour((long) s.config().setting("golden_hour_ms"));
            case CRATE -> sabotage(s, side);
            case POWER_RALLY -> usePower(s, side, PowerType.RALLY);
            case POWER_VOLLEY -> usePower(s, side, PowerType.VOLLEY);
            case POWER_REPAIR -> usePower(s, side, PowerType.REPAIR);
            case POWER_TAR -> usePower(s, side, PowerType.TAR);
            case POWER_STREAK_SHIELD -> usePower(s, side, PowerType.STREAK_SHIELD);
            default -> throw new IllegalStateException("not a claimable kind: " + item.kind());
        }
        return ActionResult.OK;
    }

    /** A popup power is free: it skips the cost and cooldown that Actions checks for a shop purchase. */
    private static void usePower(MatchState s, Side side, PowerType type) {
        Power.of(type).activate(s, side);
        s.show("POWER_USED", side, type);
    }

    /** Sabotage Crate: one random enemy tower loses a share of its max HP. Nothing happens if it has none. */
    private static void sabotage(MatchState s, Side side) {
        List<Tower> enemyTowers = new ArrayList<>();
        for (Tower tower : s.towers()) {
            if (tower.side() != side && !tower.isDead()) {
                enemyTowers.add(tower);
            }
        }
        if (enemyTowers.isEmpty()) {
            return;
        }
        Tower target = enemyTowers.get(s.rng().nextInt(enemyTowers.size()));
        s.show("SABOTAGE", target.x());
        Combat.hit(s, target, (int) (target.maxHp() * s.config().setting("sabotage_percent") / 100), side);
    }

    private Item find(Side side, long id) {
        for (Item item : items) {
            if (item.id() == id && item.owner() == side) {
                return item;
            }
        }
        return null;
    }
}
