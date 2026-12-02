package com.rivalkeeps.client.screens;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import com.rivalkeeps.client.Catalog;
import com.rivalkeeps.client.render.Icons;
import com.rivalkeeps.client.render.ScreenLayout;
import com.rivalkeeps.client.render.SpriteDraw;
import com.rivalkeeps.client.render.Theme;
import com.rivalkeeps.shared.PowerType;
import com.rivalkeeps.shared.TowerType;
import com.rivalkeeps.shared.TroopType;
import com.rivalkeeps.shared.UpgradeType;

/**
 * Draws the shop: the gold purse, the four tabs, and one tile per item with its picture, price, hotkey,
 * level or cooldown. A tile you cannot use is dark, so what you can buy right now stands out without
 * reading a number. A wrapped panel above the shop explains the item under the mouse. ShopBar holds the rules and
 * this class only reads them. Swing thread only.
 */
final class ShopPainter {

    private static final String[] TAB_NAMES = {"Troops", "Towers", "Upgrades", "Powers"};

    private final ShopBar shop;
    private final Icons icons = new Icons(Theme.art());
    private double shownGold;

    ShopPainter(ShopBar shop) {
        this.shop = shop;
    }

    void draw(Graphics2D g, long nowMs) {
        Rectangle box = ScreenLayout.SHOP;
        Theme.panel(g, Theme.Panel.WOOD, box.x - 4, box.y - 4, box.width + 10, box.height + 14, 0.5);
        drawPurse(g, box);
        for (int i = 0; i < TAB_NAMES.length; i++) {
            Rectangle r = ShopBar.tabBounds(i);
            boolean open = shop.tab().ordinal() == i;
            Theme.panel(g, open ? Theme.Panel.BUTTON_DOWN : Theme.Panel.BUTTON, r.x, r.y, r.width, r.height, 0.3);
            Theme.centered(g, TAB_NAMES[i], r.x + r.width / 2, r.y + (open ? 24 : 21), Theme.font(16),
                    open ? Theme.GOLD : Theme.TEXT);
        }
        List<Enum<?>> items = shop.itemsOfTab();
        for (int i = 0; i < items.size(); i++) {
            drawItem(g, ShopBar.itemBounds(i), items.get(i), i == shop.hovered(), nowMs);
        }
        if (shop.hovered() >= 0 && shop.hovered() < items.size()) {
            drawTooltip(g, describe(items.get(shop.hovered())), box);
        } else {
            Theme.text(g, fit(g, hint(), box.width - 60), box.x + 30, box.y + 228, Theme.font(13), Theme.TEXT);
        }
    }

    /** A big wrapped panel above the shop, so a description is readable and never cut with "...". */
    private void drawTooltip(Graphics2D g, String text, Rectangle box) {
        Font font = Theme.font(16);
        List<String> lines = wrap(g.getFontMetrics(font), text, box.width - 40);
        int h = lines.size() * 22 + 20;
        int y = box.y - h - 6;
        Theme.panel(g, Theme.Panel.PAPER, box.x + 6, y, box.width - 12, h, 0.4);
        for (int i = 0; i < lines.size(); i++) {
            Theme.text(g, lines.get(i), box.x + 22, y + 28 + i * 22, font, Theme.INK);
        }
    }

    /** Breaks text at spaces so no line is wider than width. A single longer word gets its own line. */
    static List<String> wrap(FontMetrics fm, String text, int width) {
        List<String> lines = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        for (String word : text.split(" ")) {
            if (line.length() > 0 && fm.stringWidth(line + " " + word) > width) {
                lines.add(line.toString());
                line.setLength(0);
            }
            line.append(line.length() > 0 ? " " : "").append(word);
        }
        lines.add(line.toString());
        return lines;
    }

    /** The gold counter rolls toward the real amount, so income and spending are seen, not just read. */
    private void drawPurse(Graphics2D g, Rectangle box) {
        long gold = shop.gold();
        shownGold += (gold - shownGold) * 0.25;
        if (Math.abs(gold - shownGold) < 1) {
            shownGold = gold;
        }
        Optional<BufferedImage> coin = icons.coin();
        if (coin.isPresent()) {
            SpriteDraw.fit(g, coin.get(), box.x + 26, box.y + 12, 32);
        }
        Theme.text(g, String.format("%,d", Math.round(shownGold)), box.x + 64, box.y + 38, Theme.font(26), Theme.GOLD);
        int cap = (int) Catalog.CONFIG.setting("troop_cap");
        int alive = shop.troopsAlive();
        Theme.rightAligned(g, "Troops " + alive + " / " + cap, box.x + box.width - 30, box.y + 36, Theme.font(15),
                alive >= cap ? Theme.DANGER : Theme.TEXT_DIM);
    }

    private void drawItem(Graphics2D g, Rectangle r, Enum<?> item, boolean hovered, long nowMs) {
        long cost = shop.costOf(item);
        long cooldown = item instanceof PowerType p ? shop.cooldownLeft(p) : 0;
        boolean usable = shop.affordable(item) && cooldown <= 0;
        Theme.panel(g, usable ? Theme.Panel.PAPER : Theme.Panel.DARK, r.x, r.y, r.width, r.height, 0.3);
        Color ink = usable ? Theme.INK : Theme.TEXT_DIM;
        Optional<BufferedImage> icon = icons.of(item);
        if (icon.isPresent()) {
            SpriteDraw.fit(g, icon.get(), r.x + 13, r.y + 9, 45);
        }
        g.setFont(Theme.font(12));
        g.setColor(ink);
        String name = ShopLabels.of(item);
        g.drawString(name, r.x + (r.width - g.getFontMetrics().stringWidth(name)) / 2, r.y + 70);
        String price = cost < 0 ? "MAX" : Long.toString(cost);
        g.setFont(Theme.font(14));
        g.setColor(cost < 0 ? Theme.GOOD : shop.affordable(item) ? ink : Theme.DANGER);
        g.drawString(price, r.x + (r.width - g.getFontMetrics().stringWidth(price)) / 2, r.y + 87);
        g.setFont(Theme.font(11));
        g.setColor(ink);
        String note = note(item, cooldown);
        g.drawString(note, r.x + (r.width - g.getFontMetrics().stringWidth(note)) / 2, r.y + 101);
        if (cooldown > 0) {
            // The shade drains from the top as the power comes back.
            long total = Catalog.CONFIG.powers().get((PowerType) item).cooldownMs();
            int covered = (int) ((r.height - 8) * Math.min(1.0, cooldown / (double) Math.max(1, total)));
            g.setColor(new Color(20, 14, 24, 150));
            g.fillRect(r.x + 4, r.y + r.height - 4 - covered, r.width - 8, covered);
            Theme.centered(g, (cooldown + 999) / 1000 + "s", r.x + r.width / 2, r.y + 44, Theme.font(22), Theme.TEXT);
        }
        if (item == shop.selectedTower()) {
            int alpha = 170 + (int) (80 * Math.sin(nowMs / 150.0));
            outline(g, r, new Color(255, 210, 63, alpha), 4f);
        } else if (hovered) {
            outline(g, r, new Color(255, 255, 255, 150), 2f);
        }
    }

    private static void outline(Graphics2D g, Rectangle r, Color color, float width) {
        g.setColor(color);
        g.setStroke(new BasicStroke(width));
        g.drawRoundRect(r.x + 1, r.y + 1, r.width - 2, r.height - 2, 12, 12);
        g.setStroke(new BasicStroke(1f));
    }

    /** The small line under the price: the hotkey, the upgrade level, or whether a power is ready. */
    private String note(Enum<?> item, long cooldown) {
        if (item instanceof UpgradeType type) {
            return "Lv " + shop.upgradeLevel(type) + " / " + Catalog.CONFIG.upgrades().get(type).maxLevel();
        }
        if (item instanceof TowerType type) {
            return type == shop.selectedTower() ? "pick a slot" : "";
        }
        String key = ShopBar.hotkeyOf(item);
        return cooldown > 0 ? "cooling" : "key " + key;
    }

    /** One line about an item, from the names and descriptions the database holds. */
    static String describe(Enum<?> item) {
        if (item instanceof TroopType type) {
            var def = Catalog.CONFIG.troops().get(type);
            return def.name() + ": " + def.hp() + " HP, " + def.damage() + " damage. " + def.special();
        }
        if (item instanceof TowerType type) {
            var def = Catalog.CONFIG.towers().get(type);
            return def.name() + ": " + def.hp() + " HP. " + def.special();
        }
        if (item instanceof UpgradeType type) {
            var def = Catalog.CONFIG.upgrades().get(type);
            return def.name() + ": " + def.description();
        }
        var def = Catalog.CONFIG.powers().get((PowerType) item);
        return def.name() + ": " + def.description();
    }

    private String hint() {
        return switch (shop.tab()) {
            case TROOPS -> "Click or press 1-8. Troops leave the gate one at a time.";
            case TOWERS -> shop.selectedTower() == null ? "Click a tower, then an empty slot on your side."
                    : "Now click a glowing slot. Click the tower again to cancel. Click a built tower to sell it.";
            case UPGRADES -> "Upgrades last the whole match. Your rival can see which ones you have.";
            case POWERS -> "Click or press M. The Meteor asks first. Other powers pop up on your lane.";
        };
    }

    /** Shortens a line with "..." so it never runs off the panel. */
    private static String fit(Graphics2D g, String text, int width) {
        FontMetrics fm = g.getFontMetrics(Theme.font(13));
        if (fm.stringWidth(text) <= width) {
            return text;
        }
        String cut = text;
        while (cut.length() > 1 && fm.stringWidth(cut + "...") > width) {
            cut = cut.substring(0, cut.length() - 1);
        }
        return cut + "...";
    }
}
