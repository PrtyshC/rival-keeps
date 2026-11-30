package com.rivalkeeps.client.screens;

import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.util.List;

import com.rivalkeeps.client.Catalog;
import com.rivalkeeps.client.audio.Sound;
import com.rivalkeeps.client.render.ScreenLayout;
import com.rivalkeeps.shared.EntityKind;
import com.rivalkeeps.shared.Message;
import com.rivalkeeps.shared.MessageType;
import com.rivalkeeps.shared.PowerType;
import com.rivalkeeps.shared.Side;
import com.rivalkeeps.shared.Snapshot;
import com.rivalkeeps.shared.TowerType;
import com.rivalkeeps.shared.TroopType;
import com.rivalkeeps.shared.UpgradeType;

/**
 * The shop in the bottom-right box, with four tabs: Troops, Towers, Upgrades and Powers (spec 3.4).
 * Clicks and keys turn into protocol messages. Buttons you cannot afford are greyed out and do nothing.
 * The server still checks everything; the greying is only a convenience. This class is the shop's rules;
 * ShopPainter draws it. Swing thread only.
 */
public final class ShopBar {

    /** What a click means: a message to send (or null for nothing), and whether to ask first (Meteor). */
    public record Click(Message message, boolean confirm) {
    }

    enum Tab { TROOPS, TOWERS, UPGRADES, POWERS }

    private static final String POWER_KEYS = "ZXCVB";
    private static final PowerType[] HOTKEY_POWERS = {
            PowerType.RALLY, PowerType.VOLLEY, PowerType.REPAIR, PowerType.TAR, PowerType.STREAK_SHIELD};

    private final ShopPainter painter = new ShopPainter(this);
    private Tab tab = Tab.TROOPS;
    private TowerType selectedTower;
    private Snapshot snapshot;
    private Side mySide = Side.A;
    private int hovered = -1;

    public TowerType selectedTower() {
        return selectedTower;
    }

    /** Drops the picked tower, after it has been placed. */
    public void clearSelection() {
        selectedTower = null;
    }

    /** Called every frame with the newest snapshot, so prices, levels and cooldowns are current. */
    public void update(Snapshot latest, Side me) {
        snapshot = latest;
        mySide = me;
    }

    public void draw(Graphics2D g, long nowMs) {
        painter.draw(g, nowMs);
    }

    /** The mouse moved. The item under it shows its description at the bottom of the shop. */
    public void hover(int x, int y) {
        hovered = -1;
        for (int i = 0; i < itemsOfTab().size(); i++) {
            if (itemBounds(i).contains(x, y)) {
                hovered = i;
            }
        }
    }

    /**
     * Handles a click inside the shop. The result says what to send. A tower click only selects it, and a
     * Meteor click asks the player to confirm first.
     */
    public Click click(int x, int y) {
        for (Tab t : Tab.values()) {
            if (tabBounds(t.ordinal()).contains(x, y)) {
                tab = t;
                hovered = -1;
                Sound.play("tab");
                return new Click(null, false);
            }
        }
        List<Enum<?>> items = itemsOfTab();
        for (int i = 0; i < items.size(); i++) {
            if (itemBounds(i).contains(x, y)) {
                return activate(items.get(i));
            }
        }
        return new Click(null, false);
    }

    /** Keys 1 to 8 buy the troop in that position of the troop row, whatever tab is open. */
    public Message troopHotkey(int number) {
        TroopType[] types = TroopType.values();
        if (number < 1 || number > types.length) {
            return null;
        }
        return heard(affordable(types[number - 1]) ? buy(types[number - 1]) : null, "recruit");
    }

    /** Keys Z, X, C, V and B use Rally, Volley, Repair, Tar Pit and Streak Shield. */
    public Message powerHotkey(char key) {
        int index = POWER_KEYS.indexOf(Character.toUpperCase(key));
        if (index < 0) {
            return null;
        }
        PowerType type = HOTKEY_POWERS[index];
        return heard(affordable(type) && cooldownLeft(type) <= 0 ? usePower(type) : null, "buy");
    }

    /** The hotkey shown on an item's button: 1 to 8 for troops, a letter for powers, or "". */
    static String hotkeyOf(Enum<?> item) {
        if (item instanceof TroopType type) {
            return Integer.toString(type.ordinal() + 1);
        }
        if (item instanceof PowerType type) {
            for (int i = 0; i < HOTKEY_POWERS.length; i++) {
                if (HOTKEY_POWERS[i] == type) {
                    return POWER_KEYS.substring(i, i + 1);
                }
            }
            return "M";
        }
        return "";
    }

    /** The Meteor cost, for the confirmation text. */
    public static long meteorCost() {
        return Catalog.CONFIG.powers().get(PowerType.METEOR).cost();
    }

    public boolean canAffordMeteor() {
        return affordable(PowerType.METEOR);
    }

    /** The message that builds a tower in a slot. */
    public static Message buildMessage(int slot, TowerType type) {
        return Message.of(MessageType.BUILD_TOWER, Integer.toString(slot), type.name());
    }

    /** The message that sells the tower in a slot. */
    public static Message sellMessage(int slot) {
        return Message.of(MessageType.SELL_TOWER, Integer.toString(slot));
    }

    /** The message that uses a power. Meteor is the only one that asks first. */
    public static Message usePower(PowerType type) {
        return Message.of(MessageType.USE_POWER, type.name());
    }

    private Click activate(Enum<?> item) {
        if (item instanceof TroopType type) {
            return new Click(heard(affordable(type) ? buy(type) : null, "recruit"), false);
        }
        if (item instanceof TowerType type) {
            selectedTower = selectedTower == type ? null : type;
            Sound.play("click");
            return new Click(null, false);
        }
        if (item instanceof UpgradeType type) {
            Message upgrade = affordable(type) ? Message.of(MessageType.BUY_UPGRADE, type.name()) : null;
            return new Click(heard(upgrade, "upgrade"), false);
        }
        PowerType power = (PowerType) item;
        boolean ready = affordable(power) && cooldownLeft(power) <= 0;
        Message use = ready ? usePower(power) : null;
        // The Meteor's own sound comes with its warning, after the player has confirmed.
        return new Click(power == PowerType.METEOR ? use : heard(use, "buy"), power == PowerType.METEOR);
    }

    /** Plays the buy sound for a request that will be sent, or the "no" sound for one that will not. */
    private static Message heard(Message message, String sound) {
        Sound.play(message == null ? "deny" : sound);
        return message;
    }

    private static Message buy(TroopType type) {
        return Message.of(MessageType.BUY_TROOP, type.name());
    }

    // ---- what ShopPainter reads ----

    Tab tab() {
        return tab;
    }

    int hovered() {
        return hovered;
    }

    List<Enum<?>> itemsOfTab() {
        return switch (tab) {
            case TROOPS -> List.<Enum<?>>of(TroopType.values());
            case TOWERS -> List.<Enum<?>>of(TowerType.values());
            case UPGRADES -> List.<Enum<?>>of(UpgradeType.values());
            case POWERS -> List.<Enum<?>>of(PowerType.values());
        };
    }

    long gold() {
        return snapshot == null ? 0 : snapshot.myGold();
    }

    long cooldownLeft(PowerType p) {
        return snapshot == null ? 0 : snapshot.cooldowns().getOrDefault(p, 0L);
    }

    /** How many of this player's troops are alive, for the "12 / 40" count. */
    int troopsAlive() {
        if (snapshot == null) {
            return 0;
        }
        return (int) snapshot.entities().stream()
                .filter(e -> e.kind() == EntityKind.TROOP && e.side() == mySide).count();
    }

    /** This player's current level of an upgrade. */
    int upgradeLevel(UpgradeType type) {
        if (snapshot == null) {
            return 0;
        }
        var levels = mySide == Side.A ? snapshot.upgradesA() : snapshot.upgradesB();
        return levels.getOrDefault(type, 0);
    }

    /** The price shown on the button, or -1 for an upgrade that is already at its top level. */
    long costOf(Enum<?> item) {
        if (item instanceof TroopType type) {
            return Catalog.CONFIG.troops().get(type).cost();
        }
        if (item instanceof TowerType type) {
            return Catalog.CONFIG.towers().get(type).cost();
        }
        if (item instanceof UpgradeType type) {
            var def = Catalog.CONFIG.upgrades().get(type);
            int level = upgradeLevel(type);
            return level >= def.maxLevel() ? -1 : def.costs().get(level);
        }
        return Catalog.CONFIG.powers().get((PowerType) item).cost();
    }

    boolean affordable(Enum<?> item) {
        long cost = costOf(item);
        return cost >= 0 && cost <= gold();
    }

    public static Rectangle tabBounds(int index) {
        Rectangle box = ScreenLayout.SHOP;
        return new Rectangle(box.x + 22 + index * 150, box.y + 50, 142, 34);
    }

    public static Rectangle itemBounds(int index) {
        Rectangle box = ScreenLayout.SHOP;
        return new Rectangle(box.x + 20 + index * 75, box.y + 92, 71, 112);
    }
}
