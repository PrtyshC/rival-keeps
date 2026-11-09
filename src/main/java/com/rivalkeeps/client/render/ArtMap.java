package com.rivalkeeps.client.render;

import java.awt.image.BufferedImage;
import java.nio.file.Path;
import java.util.Optional;

import com.rivalkeeps.shared.Side;
import com.rivalkeeps.shared.TroopType;

/**
 * Which Tiny Swords file each game object uses (plan 4.1). Paths are relative to ROOT and use the real
 * names from the downloaded pack. Griffin Riders and Battering Rams have no sprite in this pack, so they
 * are drawn with code (Griffin borrows the Archer body and adds wings; Ram has no sprite at all).
 */
public final class ArtMap {

    public static final Path ROOT = Path.of("assets", "third_party", "tiny_swords");
    public static final String TILESET = "Terrain/Tileset/Tilemap_color1.png";
    public static final String DUST = "Particle FX/Dust_01.png";

    /** The grass tile in the top-left block of the tileset: column 1, row 1, 64 px tiles. */
    private static final int GRASS_X = 64;
    private static final int GRASS_Y = 64;
    private static final int TILE = 64;

    /** One troop's art: the folder under Units, a walk strip, an attack strip, and walk frames per second. */
    public record UnitArt(String folder, String walkFile, String attackFile, int fps) {
    }

    private ArtMap() {
    }

    public static Optional<UnitArt> unit(TroopType type) {
        return switch (type) {
            case MILITIA -> Optional.of(new UnitArt("Pawn", "Pawn_Run.png", "Pawn_Interact Knife.png", 10));
            case SCOUT -> Optional.of(new UnitArt("Pawn", "Pawn_Run.png", "Pawn_Interact Knife.png", 15));
            case FOOTMAN -> Optional.of(new UnitArt("Warrior", "Warrior_Run.png", "Warrior_Attack1.png", 10));
            case ARCHER, GRIFFIN -> Optional.of(new UnitArt("Archer", "Archer_Run.png", "Archer_Shoot.png", 10));
            case KNIGHT -> Optional.of(new UnitArt("Lancer", "Lancer_Run.png", "Lancer_Right_Attack.png", 10));
            case SAPPER -> Optional.of(new UnitArt("Pawn", "Pawn_Run.png", "Pawn_Interact Axe.png", 10));
            case RAM -> Optional.empty();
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

    /** The grass tile, cut from the tileset sheet. */
    public static BufferedImage grassTile(BufferedImage sheet) {
        return sheet.getSubimage(GRASS_X, GRASS_Y, TILE, TILE);
    }

    private static String colour(Side side) {
        return side == Side.A ? "Blue" : "Red";
    }
}
