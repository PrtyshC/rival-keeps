package com.rivalkeeps.client.screens;

import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.util.List;

import com.rivalkeeps.client.Catalog;
import com.rivalkeeps.client.render.ScreenLayout;
import com.rivalkeeps.shared.PowerType;
import com.rivalkeeps.shared.Message;
import com.rivalkeeps.shared.MessageType;
import com.rivalkeeps.shared.Side;
import com.rivalkeeps.shared.Snapshot;
import com.rivalkeeps.shared.TowerType;
import com.rivalkeeps.shared.TroopType;
import com.rivalkeeps.shared.UpgradeType;

/**
 * The shop in the bottom-right box, with four tabs: Troops, Towers, Upgrades and Powers (spec 3.4).
 * Clicks and keys turn into protocol messages. Buttons you cannot afford are greyed out and do nothing.
 * The server still checks everything; the greying is only a convenience. Swing thread only.
 */
public final class ShopBar {

    /** What a click means: a message to send (or null for nothing), and whether to ask first (Meteor). */
    public record Click(Message message, boolean confirm) {
    }

    private enum Tab { TROOPS, TOWERS, UPGRADES, POWERS }

    private static final String POWER_KEYS = "ZXCVB";
    private static final PowerType[] HOTKEY_POWERS = {
            PowerType.RALLY, PowerType.VOLLEY, PowerType.REPAIR, PowerType.TAR, PowerType.STREAK_SHIELD};
    private static final int BUTTON_W = 66;
    private static final int BUTTON_H = 46;
    private static final int STEP_X = 72;
    private static final int ITEMS_Y = 74;
    private static final Font LABEL = new Font(Font.SANS_SERIF, Font.BOLD, 11);
    private static final Font SMALL = new Font(Font.SANS_SERIF, Font.PLAIN, 11);
    private static final Font TITLE = new Font(Font.SANS_SERIF, Font.BOLD, 18);
    private static final Color PANEL = new Color(0x1E2430);
    private static final Color BUTTON = new Color(0x2F3A4F);
    private static final Color BUTTON_OFF = new Color(0x242A36);
    private static final Color SELECTED = new Color(0xE8B33A);
    private static final Color TEXT = new Color(0xF2EBD9);
    private static final Color TEXT_OFF = new Color(0x6E7686);
    private static final Color COOLDOWN = new Color(0x5B6B8C);

    private Tab tab = Tab.TROOPS;
    private TowerType selectedTower;
    private Snapshot snapshot;
    private Side mySide = Side.A;

    public TowerType selectedTower() {
        return selectedTower;
    }

    /** Called every frame with the newest snapshot, so prices, levels and cooldowns are current. */
    public void update(Snapshot latest, Side me) {
        snapshot = latest;
        mySide = me;
    }

    public void draw(Graphics2D g) {
        Rectangle box = ScreenLayout.SHOP;
        g.setColor(PANEL);
        g.fillRect(box.x, box.y, box.width, box.height);
        g.setFont(TITLE);
        g.setColor(TEXT);
        g.drawString("SHOP  (gold " + gold() + ")", box.x + 16, box.y + 30);
        for (Tab t : Tab.values()) {
            Rectangle r = tabBounds(t);
            g.setColor(t == tab ? SELECTED : BUTTON);
            g.fillRect(r.x, r.y, r.width, r.height);
            g.setFont(LABEL);
            g.setColor(t == tab ? PANEL : TEXT);
            g.drawString(t.name().charAt(0) + t.name().substring(1).toLowerCase(), r.x + 8, r.y + 15);
        }
        List<Enum<?>> items = itemsOfTab();
        for (int i = 0; i < items.size(); i++) {
            drawItem(g, itemBounds(i), items.get(i));
        }
        g.setFont(SMALL);
        g.setColor(TEXT);
        g.drawString(hint(), box.x + 16, box.y + 230);
    }

    private void drawItem(Graphics2D g, Rectangle r, Enum<?> item) {
        boolean affordable = affordable(item);
        boolean selected = item == selectedTower;
        g.setColor(affordable ? BUTTON : BUTTON_OFF);
        g.fillRect(r.x, r.y, r.width, r.height);
        if (selected) {
            g.setColor(SELECTED);
            g.drawRect(r.x, r.y, r.width - 1, r.height - 1);
            g.drawRect(r.x + 1, r.y + 1, r.width - 3, r.height - 3);
        }
        g.setFont(LABEL);
        g.setColor(affordable ? TEXT : TEXT_OFF);
        g.drawString(ShopLabels.of(item), r.x + 5, r.y + 15);
        g.setFont(SMALL);
        g.drawString(line2(item), r.x + 5, r.y + 29);
        g.drawString(line3(item), r.x + 5, r.y + 42);
        if (item instanceof PowerType p) {
            drawCooldownBar(g, r, p);
        }
    }

    private void drawCooldownBar(Graphics2D g, Rectangle r, PowerType p) {
        long left = cooldownLeft(p);
        long total = Catalog.CONFIG.powers().get(p).cooldownMs();
        if (left <= 0 || total <= 0) {
            return;
        }
        g.setColor(COOLDOWN);
        g.fillRect(r.x, r.y + r.height + 3, (int) (r.width * left / (double) total), 4);
    }

    /**
     * Handles a click inside the shop. The result says what to send. A tower click only selects it, and a
     * Meteor click asks the player to confirm first.
     */
    public Click click(int x, int y) {
        for (Tab t : Tab.values()) {
            if (tabBounds(t).contains(x, y)) {
                tab = t;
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
        TroopType type = types[number - 1];
        return affordable(type) ? buy(type) : null;
    }

    /** Keys Z, X, C, V and B use Rally, Volley, Repair, Tar Pit and Streak Shield. */
    public Message powerHotkey(char key) {
        int index = POWER_KEYS.indexOf(Character.toUpperCase(key));
        if (index < 0) {
            return null;
        }
        PowerType type = HOTKEY_POWERS[index];
        return affordable(type) && cooldownLeft(type) <= 0 ? usePower(type) : null;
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
            return new Click(affordable(type) ? buy(type) : null, false);
        }
        if (item instanceof TowerType type) {
            selectedTower = selectedTower == type ? null : type;
            return new Click(null, false);
        }
        if (item instanceof UpgradeType type) {
            return new Click(affordable(type) ? Message.of(MessageType.BUY_UPGRADE, type.name()) : null, false);
        }
        PowerType power = (PowerType) item;
        boolean ready = affordable(power) && cooldownLeft(power) <= 0;
        return new Click(ready ? usePower(power) : null, power == PowerType.METEOR);
    }

    private static Message buy(TroopType type) {
        return Message.of(MessageType.BUY_TROOP, type.name());
    }

    private List<Enum<?>> itemsOfTab() {
        return switch (tab) {
            case TROOPS -> List.<Enum<?>>of(TroopType.values());
            case TOWERS -> List.<Enum<?>>of(TowerType.values());
            case UPGRADES -> List.<Enum<?>>of(UpgradeType.values());
            case POWERS -> List.<Enum<?>>of(PowerType.values());
        };
    }

    private long gold() {
        return snapshot == null ? 0 : snapshot.myGold();
    }

    private long cooldownLeft(PowerType p) {
        return snapshot == null ? 0 : snapshot.cooldowns().getOrDefault(p, 0L);
    }

    /** This player's current level of an upgrade. */
    private int upgradeLevel(UpgradeType type) {
        if (snapshot == null) {
            return 0;
        }
        var levels = mySide == Side.A ? snapshot.upgradesA() : snapshot.upgradesB();
        return levels.getOrDefault(type, 0);
    }

    private boolean affordable(Enum<?> item) {
        if (item instanceof TroopType type) {
            return Catalog.CONFIG.troops().get(type).cost() <= gold();
        }
        if (item instanceof TowerType type) {
            return Catalog.CONFIG.towers().get(type).cost() <= gold();
        }
        if (item instanceof UpgradeType type) {
            var def = Catalog.CONFIG.upgrades().get(type);
            int level = upgradeLevel(type);
            return level < def.maxLevel() && def.costs().get(level) <= gold();
        }
        var power = Catalog.CONFIG.powers().get((PowerType) item);
        return power.cost() <= gold();
    }

    private static Rectangle tabBounds(Tab t) {
        Rectangle box = ScreenLayout.SHOP;
        return new Rectangle(box.x + 16 + t.ordinal() * 116, box.y + 38, 110, 22);
    }

    private static Rectangle itemBounds(int index) {
        Rectangle box = ScreenLayout.SHOP;
        return new Rectangle(box.x + 16 + index * STEP_X, box.y + ITEMS_Y, BUTTON_W, BUTTON_H);
    }

    private String line2(Enum<?> item) {
        if (item instanceof TroopType type) {
            return Long.toString(Catalog.CONFIG.troops().get(type).cost());
        }
        if (item instanceof TowerType type) {
            return Long.toString(Catalog.CONFIG.towers().get(type).cost());
        }
        if (item instanceof UpgradeType type) {
            var def = Catalog.CONFIG.upgrades().get(type);
            int level = upgradeLevel(type);
            return level >= def.maxLevel() ? "MAX" : Integer.toString(def.costs().get(level));
        }
        PowerType power = (PowerType) item;
        return Long.toString(Catalog.CONFIG.powers().get(power).cost());
    }

    private String line3(Enum<?> item) {
        if (item instanceof UpgradeType type) {
            return "Lv " + upgradeLevel(type) + "/" + Catalog.CONFIG.upgrades().get(type).maxLevel();
        }
        if (item instanceof PowerType power) {
            long left = cooldownLeft(power);
            return left > 0 ? Math.round(left / 1000.0) + " s" : "ready";
        }
        return "";
    }

    private String hint() {
        return switch (tab) {
            case TROOPS -> "Click or press 1-8. Troops leave the gate one at a time.";
            case TOWERS -> "Click a tower, then an empty slot on your side. Click it again to cancel.";
            case UPGRADES -> "Click to buy the next level. Lv shows your current level.";
            case POWERS -> "Press Z X C V B, or click. Meteor (M) asks first. Bars show cooldowns.";
        };
    }
}
