package com.rivalkeeps.client.render;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.rivalkeeps.server.sim.MatchState;
import com.rivalkeeps.server.sim.Simulation;
import com.rivalkeeps.shared.GameConfig;
import com.rivalkeeps.shared.Side;
import com.rivalkeeps.shared.TowerType;
import com.rivalkeeps.shared.TroopType;

/**
 * Headless smoke tests: paint a real match with every troop kind and a few buildings. They open no window
 * and fail only if a painter throws. The art test is skipped when the packs are not downloaded.
 */
class BattlePaintersTest {

    @TempDir
    Path noArt;

    @Test
    void paintsWithShapesWhenNoArtIsPresent() {
        paintSampleMatch(new Sprites(noArt, new AssetLoader()));
    }

    @Test
    void paintsWithTinySwordsSpritesWhenPresent() {
        Assumptions.assumeTrue(Files.isDirectory(ArtMap.ROOT), "Tiny Swords pack not downloaded");
        paintSampleMatch(new Sprites(ArtMap.ROOT, new AssetLoader()));
    }

    private static void paintSampleMatch(Sprites sprites) {
        MatchState state = new MatchState(GameConfig.defaults(), 7L, 5000);
        for (TroopType type : TroopType.values()) {
            state.buyTroop(Side.A, type);
            state.buyTroop(Side.B, type);
        }
        state.buildTower(Side.A, 0, TowerType.ARROW_TOWER);
        state.buildTower(Side.A, 1, TowerType.WALL);
        state.buildTower(Side.B, 0, TowerType.BARRACKS);
        for (int i = 0; i < 400; i++) {
            Simulation.step(state, 50);
        }
        BufferedImage img = new BufferedImage(1280, 720, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        new BuildingPainter(sprites).draw(g, state);
        TroopPainter troops = new TroopPainter(sprites);
        troops.draw(g, state);
        new Hud().draw(g, state);
        g.dispose();
    }
}
