package com.rivalkeeps.client.render;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import com.rivalkeeps.shared.DropKind;
import com.rivalkeeps.shared.PowerType;
import com.rivalkeeps.shared.Side;
import com.rivalkeeps.shared.TowerType;
import com.rivalkeeps.shared.TroopType;
import com.rivalkeeps.shared.UpgradeType;

/**
 * A small picture for every troop, tower, upgrade, power and item (spec Phase 12, task 8). Each icon is
 * cut from the same Tiny Swords art the battle uses: a troop's icon is that troop's own sprite, a tower's
 * icon is its building. So the shop shows exactly what will appear on the field. Icons are trimmed to their
 * visible pixels once and then cached. EDT only.
 */
public final class Icons {

    private static final String UI_ICON = "UI Elements/UI Elements/Icons/Icon_";
    private static final String TOOL = "Terrain/Resources/Tools/Tool_01.png";

    private final Sprites sprites;
    private final Map<String, Optional<BufferedImage>> cache = new HashMap<>();

    public Icons(Sprites sprites) {
        this.sprites = sprites;
    }

    /** The icon for any shop item or drop, in the blue side's colours, or empty when the pack is missing. */
    public Optional<BufferedImage> of(Enum<?> item) {
        return cache.computeIfAbsent(item.getDeclaringClass().getSimpleName() + item.name(),
                key -> find(item).map(Icons::trim));
    }

    /** The gold coin shown next to every price. */
    public Optional<BufferedImage> coin() {
        return cache.computeIfAbsent("coin", key -> sprites.image(UI_ICON + "03.png").map(Icons::trim));
    }

    private Optional<BufferedImage> find(Enum<?> item) {
        if (item instanceof TroopType troop) {
            ArtMap.UnitArt art = ArtMap.unit(troop);
            return sprites.strip(ArtMap.unitPath(Side.A, art, true)).map(strip -> strip.frame(0));
        }
        if (item instanceof TowerType tower) {
            return tower == TowerType.WALL ? sprites.image(ArtMap.rock(4))
                    : sprites.image(ArtMap.buildingPath(Side.A, ArtMap.building(tower).file()));
        }
        if (item instanceof UpgradeType upgrade) {
            return sprites.image(switch (upgrade) {
                case FARMS -> ArtMap.MEAT;
                case MASONRY -> UI_ICON + "01.png";
                case BLACKSMITH -> UI_ICON + "05.png";
                case ARMORY -> UI_ICON + "06.png";
                case FLETCHING -> ArtMap.ARROW;
                case DRILL_YARD -> ArtMap.buildingPath(Side.A, "Barracks.png");
                case CASTLE_WALLS -> ArtMap.buildingPath(Side.A, "Castle.png");
            });
        }
        if (item instanceof PowerType power) {
            return switch (power) {
                case RALLY -> sprites.image(UI_ICON + "12.png");
                case VOLLEY -> sprites.image(ArtMap.ARROW);
                case REPAIR -> sprites.image(TOOL);
                case TAR -> Optional.of(tarPuddle());
                case STREAK_SHIELD -> sprites.image(UI_ICON + "06.png");
                case METEOR -> sprites.strip(ArtMap.EXPLOSION).map(strip -> strip.frame(2));
            };
        }
        if (item instanceof DropKind drop) {
            return switch (drop) {
                case POWER_RALLY -> find(PowerType.RALLY);
                case POWER_VOLLEY -> find(PowerType.VOLLEY);
                case POWER_REPAIR -> find(PowerType.REPAIR);
                case POWER_TAR -> find(PowerType.TAR);
                case POWER_STREAK_SHIELD -> find(PowerType.STREAK_SHIELD);
                case RELIC -> sprites.image(ArtMap.GOLD_STONE);
                case CRATE -> sprites.image(ArtMap.WOOD);
                case NOTHING, GOLD, CHEST, MILITIA, BOLT -> sprites.image(ArtMap.GOLD_PILE);
            };
        }
        return Optional.empty();
    }

    /** The pack has no tar, so this one icon is drawn here, in the pack's dark outline colour. */
    private static BufferedImage tarPuddle() {
        BufferedImage img = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setColor(Theme.INK);
        g.fillOval(4, 22, 56, 28);
        g.fillOval(14, 14, 26, 20);
        g.setColor(new Color(0x5B4A6B));
        g.fillOval(14, 27, 16, 6);
        g.fillOval(36, 34, 10, 4);
        g.dispose();
        return img;
    }

    /** Cuts away the empty border, so every icon fills its box whatever padding the source frame had. */
    static BufferedImage trim(BufferedImage img) {
        int left = img.getWidth();
        int top = img.getHeight();
        int right = -1;
        int bottom = -1;
        for (int y = 0; y < img.getHeight(); y++) {
            for (int x = 0; x < img.getWidth(); x++) {
                if ((img.getRGB(x, y) >>> 24) > 8) {
                    left = Math.min(left, x);
                    right = Math.max(right, x);
                    top = Math.min(top, y);
                    bottom = Math.max(bottom, y);
                }
            }
        }
        return right < 0 ? img : img.getSubimage(left, top, right - left + 1, bottom - top + 1);
    }
}
