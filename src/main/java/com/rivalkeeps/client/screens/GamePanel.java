package com.rivalkeeps.client.screens;

import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.ActionEvent;
import java.awt.image.BufferedImage;
import java.util.Random;

import javax.swing.AbstractAction;
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.KeyStroke;
import javax.swing.Timer;

import com.rivalkeeps.client.ClientMain;
import com.rivalkeeps.client.render.ArtMap;
import com.rivalkeeps.client.render.AssetLoader;
import com.rivalkeeps.client.render.Background;
import com.rivalkeeps.client.render.BuildingPainter;
import com.rivalkeeps.client.render.Hud;
import com.rivalkeeps.client.render.Sprites;
import com.rivalkeeps.client.render.TickClock;
import com.rivalkeeps.client.render.TroopPainter;
import com.rivalkeeps.server.sim.ActionResult;
import com.rivalkeeps.server.sim.Arena;
import com.rivalkeeps.server.sim.MatchState;
import com.rivalkeeps.server.sim.Simulation;
import com.rivalkeeps.shared.GameConfig;
import com.rivalkeeps.shared.Side;
import com.rivalkeeps.shared.TowerType;
import com.rivalkeeps.shared.TroopType;

/**
 * The battle screen. In Phase 3 it runs the simulation itself, for local viewing only; Phase 4 swaps
 * this for snapshots from the server. Runs on the Event Dispatch Thread: the Swing timer fires the
 * frame, and paintComponent draws it. The T and Y keys are temporary debug buttons.
 */
public final class GamePanel extends JPanel {

    private static final long TICK_MS = 50;
    private static final long FRAME_MS = 16;
    private static final long DEBUG_START_GOLD = 5000;
    private static final long SEED = 2026L;

    private final MatchState state;
    private final TickClock clock = new TickClock(TICK_MS);
    private final Random debugRandom = new Random(SEED);
    private final Sprites sprites = new Sprites(ArtMap.ROOT, new AssetLoader());
    private final BufferedImage background;
    private final BuildingPainter buildings = new BuildingPainter(sprites);
    private final TroopPainter troops = new TroopPainter(sprites);
    private final Hud hud = new Hud();
    private final Timer frameTimer;

    public GamePanel() {
        state = new MatchState(GameConfig.defaults(), SEED, DEBUG_START_GOLD);
        background = Background.build(ClientMain.WIDTH, ClientMain.HEIGHT,
                sprites.image(ArtMap.TILESET).map(ArtMap::grassTile));
        setPreferredSize(new Dimension(ClientMain.WIDTH, ClientMain.HEIGHT));
        setFocusable(true);
        bindDebugKey("T", this::spawnRandomTroops);
        bindDebugKey("Y", this::buildRandomTowers);
        frameTimer = new Timer((int) FRAME_MS, e -> onFrame());
    }

    /** Starts the frame timer. Called once after the window is shown. */
    public void start() {
        frameTimer.start();
        requestFocusInWindow();
    }

    private void onFrame() {
        int steps = clock.stepsDue(System.nanoTime());
        for (int i = 0; i < steps && !state.isEnded(); i++) {
            Simulation.step(state, TICK_MS);
        }
        repaint();
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        super.paintComponent(graphics);
        Graphics2D g = (Graphics2D) graphics.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.drawImage(background, 0, 0, null);
        buildings.draw(g, state);
        troops.draw(g, state);
        hud.draw(g, state);
        g.dispose();
    }

    private void bindDebugKey(String key, Runnable action) {
        getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(KeyStroke.getKeyStroke(key), key);
        getActionMap().put(key, new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                action.run();
            }
        });
    }

    private void spawnRandomTroops() {
        TroopType[] types = TroopType.values();
        for (Side side : Side.values()) {
            state.buyTroop(side, types[debugRandom.nextInt(types.length)]);
        }
    }

    private void buildRandomTowers() {
        TowerType[] types = TowerType.values();
        for (Side side : Side.values()) {
            for (int slot = 0; slot < Arena.slotCount(); slot++) {
                if (state.buildTower(side, slot, types[debugRandom.nextInt(types.length)]) == ActionResult.OK) {
                    break;
                }
            }
        }
    }
}
