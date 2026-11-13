package com.rivalkeeps.client.render;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.rivalkeeps.shared.EntityAction;
import com.rivalkeeps.shared.EntityKind;
import com.rivalkeeps.shared.EntityView;
import com.rivalkeeps.shared.Side;
import com.rivalkeeps.shared.Snapshot;
import com.rivalkeeps.shared.TowerType;
import com.rivalkeeps.shared.TroopType;

/**
 * Headless smoke tests: paint a hand-built frame with troops, towers and a barracks. They open no window
 * and fail only if a painter throws. The art test is skipped when the packs are not downloaded.
 */
class BattlePaintersTest {

    @TempDir
    Path noArt;

    @Test
    void paintsWithShapesWhenNoArtIsPresent() {
        paintSampleFrame(new Sprites(noArt, new AssetLoader()));
    }

    @Test
    void paintsWithTinySwordsSpritesWhenPresent() {
        Assumptions.assumeTrue(Files.isDirectory(ArtMap.ROOT), "Tiny Swords pack not downloaded");
        paintSampleFrame(new Sprites(ArtMap.ROOT, new AssetLoader()));
    }

    private static void paintSampleFrame(Sprites sprites) {
        List<EntityView> entities = List.of(
                new EntityView(1, EntityKind.TROOP, TroopType.FOOTMAN.name(), Side.A, 300, 150, 200,
                        EntityAction.WALK),
                new EntityView(2, EntityKind.TROOP, TroopType.KNIGHT.name(), Side.B, 700, 360, 360,
                        EntityAction.ATTACK),
                new EntityView(3, EntityKind.TROOP, TroopType.GRIFFIN.name(), Side.B, 620, 120, 120,
                        EntityAction.WALK),
                new EntityView(4, EntityKind.TROOP, TroopType.RAM.name(), Side.A, 200, 300, 300,
                        EntityAction.WALK),
                new EntityView(5, EntityKind.BUILDING, TowerType.ARROW_TOWER.name(), Side.A, 150, 450, 450,
                        EntityAction.IDLE),
                new EntityView(6, EntityKind.BUILDING, TowerType.WALL.name(), Side.B, 550, 1000, 1000,
                        EntityAction.IDLE),
                new EntityView(7, EntityKind.BUILDING, TowerType.BARRACKS.name(), Side.B, 850, 500, 500,
                        EntityAction.IDLE));
        Snapshot snapshot = new Snapshot(100, 5_000, false, 300, 0, 2500, 3000, 3000, 3000, entities,
                Map.of(), Map.of(), Map.of(), 2, 1, Map.of(), 0L);
        Frame frame = new Frame(snapshot, Map.of(1L, 301.5, 2L, 699.0));

        BufferedImage img = new BufferedImage(1280, 720, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        new BuildingPainter(sprites).draw(g, frame, Side.A, 1234);
        new TroopPainter(sprites).draw(g, frame, 1234);
        new Hud().draw(g, frame, Side.A, "Rival", new Hud.Banner("3", false), 1234);
        g.dispose();
    }
}
