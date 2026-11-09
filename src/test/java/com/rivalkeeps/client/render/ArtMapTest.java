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
    void everyTroopExceptTheRamHasASprite() {
        for (TroopType type : TroopType.values()) {
            assertEquals(type != TroopType.RAM, ArtMap.unit(type).isPresent(), type.name());
        }
    }

    @Test
    void sideAUsesBlueFolders() {
        ArtMap.UnitArt footman = ArtMap.unit(TroopType.FOOTMAN).orElseThrow();
        assertEquals("Units/Blue Units/Lancer/Lancer_Run.png", ArtMap.unitPath(Side.A, footman, true));
        assertEquals("Units/Red Units/Lancer/Lancer_Right_Attack.png", ArtMap.unitPath(Side.B, footman, false));
    }

    @Test
    void mappedFilesExistInTheDownloadedPack() {
        Assumptions.assumeTrue(Files.isDirectory(ArtMap.ROOT), "Tiny Swords pack not downloaded");
        for (TroopType type : TroopType.values()) {
            ArtMap.unit(type).ifPresent(art -> {
                for (Side side : Side.values()) {
                    for (boolean walking : new boolean[] {true, false}) {
                        String path = ArtMap.unitPath(side, art, walking);
                        assertTrue(Files.isRegularFile(ArtMap.ROOT.resolve(path)), path);
                    }
                }
            });
        }
        assertTrue(Files.isRegularFile(ArtMap.ROOT.resolve(ArtMap.buildingPath(Side.A, "Castle.png"))));
        assertTrue(Files.isRegularFile(ArtMap.ROOT.resolve(ArtMap.DUST)));
        assertTrue(Files.isRegularFile(ArtMap.ROOT.resolve(ArtMap.TILESET)));
    }
}
