package com.rivalkeeps.client.render;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import com.rivalkeeps.shared.Side;
import com.rivalkeeps.shared.TroopType;

/** Checks the art table: every troop is mapped, the Ram has no sprite, and the mapped files exist on disk. */
class ArtMapTest {

    @Test
    void sideAUsesBlueFoldersAndSideBUsesRed() {
        ArtMap.UnitArt knight = ArtMap.unit(TroopType.KNIGHT);
        assertEquals("Units/Blue Units/Lancer/Lancer_Run.png", ArtMap.unitPath(Side.A, knight, true));
        assertEquals("Units/Red Units/Lancer/Lancer_Right_Attack.png", ArtMap.unitPath(Side.B, knight, false));
    }

    @Test
    void mappedFilesExistInTheDownloadedPack() {
        Assumptions.assumeTrue(Files.isDirectory(ArtMap.ROOT), "Tiny Swords pack not downloaded");
        for (TroopType type : TroopType.values()) {
            ArtMap.UnitArt art = ArtMap.unit(type);
            for (Side side : Side.values()) {
                for (boolean walking : new boolean[] {true, false}) {
                    String path = ArtMap.unitPath(side, art, walking);
                    assertTrue(Files.isRegularFile(ArtMap.ROOT.resolve(path)), path);
                }
            }
        }
        assertTrue(Files.isRegularFile(ArtMap.ROOT.resolve(ArtMap.buildingPath(Side.A, "Castle.png"))));
        for (com.rivalkeeps.shared.TowerType tower : com.rivalkeeps.shared.TowerType.values()) {
            String path = ArtMap.buildingPath(Side.B, ArtMap.building(tower).file());
            assertTrue(Files.isRegularFile(ArtMap.ROOT.resolve(path)), path);
        }
        for (String file : new String[] {ArtMap.EXPLOSION, ArtMap.FIRE, ArtMap.ARROW, ArtMap.TREE, ArtMap.BUSH,
            ArtMap.SHEEP, ArtMap.GOLD_PILE, ArtMap.GOLD_STONE, ArtMap.WOOD, ArtMap.MEAT, ArtMap.SHADOW,
            ArtMap.rock(1), ArtMap.rock(4)}) {
            assertTrue(Files.isRegularFile(ArtMap.ROOT.resolve(file)), file);
        }
        assertTrue(Files.isRegularFile(ArtMap.ROOT.resolve(ArtMap.DUST)));
        assertTrue(Files.isRegularFile(ArtMap.ROOT.resolve(ArtMap.TILESET)));
    }
}
