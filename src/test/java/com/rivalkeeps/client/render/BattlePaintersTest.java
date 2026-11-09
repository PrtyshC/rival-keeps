package com.rivalkeeps.client.render;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;

import org.junit.jupiter.api.Test;

import com.rivalkeeps.server.sim.MatchState;
import com.rivalkeeps.server.sim.Simulation;
import com.rivalkeeps.shared.GameConfig;
import com.rivalkeeps.shared.Side;
import com.rivalkeeps.shared.TowerType;
import com.rivalkeeps.shared.TroopType;

/**
 * Headless smoke test: paints a real match with every troop kind and a few buildings. It opens no
 * window and only fails if a painter throws. How it looks is checked by eye when the app runs.
 */
class BattlePaintersTest {

    @Test
    void paintsTroopsAndBuildingsWithoutErrors() {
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
        new BuildingPainter().draw(g, state);
        new TroopPainter().draw(g, state);
        new Hud().draw(g, state);
        g.dispose();
    }
}
