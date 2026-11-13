package com.rivalkeeps.client.render;

import java.awt.image.BufferedImage;
import java.nio.file.Path;

import com.rivalkeeps.shared.Side;
import com.rivalkeeps.shared.TowerType;
import com.rivalkeeps.shared.TroopType;

/**
 * Which Tiny Swords file each game object uses (plan 4.1). Paths are relative to ROOT and use the real
 * names from the downloaded pack. Every troop and building comes from this one pack, so the battle has one
 * style. The pack has no griffin, ram or sapper, so those reuse a unit that reads the same way: the Griffin
 * Rider is an Archer with wings drawn behind it, the Ram is a Pawn carrying a log, and the Sapper is a Pawn
 * with a pickaxe.
 */
public final class ArtMap {

    public static final Path ROOT = Path.of("assets", "third_party", "tiny_swords");
    public static final String TILESET = "Terrain/Tileset/Tilemap_color1.png";
    public static final String SHADOW = "Terrain/Tileset/Shadow.png";
    public static final String DUST = "Particle FX/Dust_01.png";
    public static final String EXPLOSION = "Particle FX/Explosion_01.png";
    public static final String FIRE = "Particle FX/Fire_02.png";
    public static final String ARROW = "Units/Blue Units/Archer/Arrow.png";
    public static final String TREE = "Terrain/Resources/Wood/Trees/Tree1.png";
    public static final String BUSH = "Terrain/Decorations/Bushes/Bushe1.png";
    public static final String SHEEP = "Terrain/Resources/Meat/Sheep/Sheep_Idle.png";
    public static final String GOLD_PILE = "Terrain/Resources/Gold/Gold Resource/Gold_Resource.png";
    public static final String GOLD_STONE = "Terrain/Resources/Gold/Gold Stones/Gold Stone 3.png";
    public static final String WOOD = "Terrain/Resources/Wood/Wood Resource/Wood Resource.png";
    public static final String MEAT = "Terrain/Resources/Meat/Meat Resource/Meat Resource.png";
    /** A tree frame is 192 wide and 256 tall, unlike the square unit frames. */
    public static final int TREE_FRAME_W = 192;

    /** The grass tile in the top-left block of the tileset: column 1, row 1, 64 px tiles. */
    private static final int GRASS_X = 64;
    private static final int GRASS_Y = 64;
    private static final int TILE = 64;

    /**
     * One troop's art: the folder under Units, a walk strip, an attack strip, walk frames per second, how far
     * the feet are above the bottom of a frame (so the troop stands on the ground), and the draw scale.
     */
    public record UnitArt(String folder, String walkFile, String attackFile, int fps, int footFromBottom,
            double scale) {
    }

    /** One building's art: the file, how far its base is above the bottom of the image, and the draw scale. */
    public record BuildingArt(String file, int footFromBottom, double scale) {
    }

    private ArtMap() {
    }

    public static UnitArt unit(TroopType type) {
        return switch (type) {
            case MILITIA -> new UnitArt("Pawn", "Pawn_Run Knife.png", "Pawn_Interact Knife.png", 10, 56, 0.5);
            case SCOUT -> new UnitArt("Pawn", "Pawn_Run.png", "Pawn_Interact Knife.png", 16, 56, 0.44);
            case FOOTMAN -> new UnitArt("Warrior", "Warrior_Run.png", "Warrior_Attack1.png", 10, 55, 0.55);
            case ARCHER, GRIFFIN -> new UnitArt("Archer", "Archer_Run.png", "Archer_Shoot.png", 10, 56, 0.5);
            case KNIGHT -> new UnitArt("Lancer", "Lancer_Run.png", "Lancer_Right_Attack.png", 10, 122, 0.6);
            case RAM -> new UnitArt("Pawn", "Pawn_Run Wood.png", "Pawn_Interact Hammer.png", 8, 56, 0.68);
            case SAPPER -> new UnitArt("Pawn", "Pawn_Run Pickaxe.png", "Pawn_Interact Pickaxe.png", 10, 56, 0.5);
        };
    }

    /** The building sprite for a tower type. A Stone Wall has none: it is built from the pack's rocks. */
    public static BuildingArt building(TowerType type) {
        return switch (type) {
            case ARROW_TOWER, FIRE_POT -> new BuildingArt("Tower.png", 26, 0.5);
            case BALLISTA -> new BuildingArt("Archery.png", 16, 0.5);
            case BOLAS -> new BuildingArt("House2.png", 19, 0.55);
            case WINDLASS -> new BuildingArt("Monastery.png", 10, 0.42);
            case CAULDRON -> new BuildingArt("House1.png", 19, 0.55);
            case BARRACKS -> new BuildingArt("Barracks.png", 11, 0.5);
            case WALL -> new BuildingArt("Tower.png", 26, 0.5);
        };
    }

    /** Units come in one folder per colour: Blue Units for side A, Red Units for side B. */
    public static String unitPath(Side side, UnitArt art, boolean walking) {
        String file = walking ? art.walkFile() : art.attackFile();
        return "Units/" + colour(side) + " Units/" + art.folder() + "/" + file;
    }

    public static String buildingPath(Side side, String file) {
        return "Buildings/" + colour(side) + " Buildings/" + file;
    }

    public static String rock(int number) {
        return "Terrain/Decorations/Rocks/Rock" + number + ".png";
    }

    /** The grass tile, cut from the tileset sheet. */
    public static BufferedImage grassTile(BufferedImage sheet) {
        return sheet.getSubimage(GRASS_X, GRASS_Y, TILE, TILE);
    }

    private static String colour(Side side) {
        return side == Side.A ? "Blue" : "Red";
    }
}
