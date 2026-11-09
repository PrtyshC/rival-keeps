package com.rivalkeeps.client.screens;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.ActionEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;

import javax.swing.AbstractAction;
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.KeyStroke;
import javax.swing.Timer;

import com.rivalkeeps.client.Catalog;
import com.rivalkeeps.client.ClientMain;
import com.rivalkeeps.client.net.ServerConnection;
import com.rivalkeeps.client.render.ArtMap;
import com.rivalkeeps.client.render.AssetLoader;
import com.rivalkeeps.client.render.Background;
import com.rivalkeeps.client.render.BuildingPainter;
import com.rivalkeeps.client.render.Camera;
import com.rivalkeeps.client.render.Frame;
import com.rivalkeeps.client.render.Hud;
import com.rivalkeeps.client.render.ScreenLayout;
import com.rivalkeeps.client.render.SnapshotInterpolator;
import com.rivalkeeps.client.render.Sprites;
import com.rivalkeeps.client.render.TroopPainter;
import com.rivalkeeps.shared.Arena;
import com.rivalkeeps.shared.EntityKind;
import com.rivalkeeps.shared.EntityView;
import com.rivalkeeps.shared.Message;
import com.rivalkeeps.shared.MessageType;
import com.rivalkeeps.shared.Side;
import com.rivalkeeps.shared.TroopType;

/**
 * The battle screen. It draws the newest server snapshot, interpolated, and sends the player's requests
 * (shop buttons, keys 1 to 8, tower slot clicks). Server messages that are not snapshots (countdown, end,
 * errors) are polled from the connection on the Swing timer. Everything here runs on the EDT.
 */
public final class GamePanel extends JPanel {

    private static final long FRAME_MS = 16;
    private static final long ERROR_SHOW_MS = 2000;

    private final ServerConnection server;
    private final SnapshotInterpolator interpolator =
            new SnapshotInterpolator((long) Catalog.CONFIG.setting("tick_ms"));
    private final Sprites sprites = new Sprites(ArtMap.ROOT, new AssetLoader());
    private final BufferedImage background;
    private final BuildingPainter buildings = new BuildingPainter(sprites);
    private final TroopPainter troops = new TroopPainter(sprites);
    private final Hud hud = new Hud();
    private final ShopBar shop = new ShopBar();
    private final Camera camera = new Camera(ScreenLayout.BATTLE.x, ScreenLayout.BATTLE.width);
    private final Timer frameTimer;

    private ServerConnection.Received lastSeen;
    private Frame frame;
    private Side mySide;
    private long matchId = -1;
    private String countdownText;
    private String endText;
    private String errorText;
    private long errorUntilMs;

    public GamePanel(ServerConnection server) {
        this.server = server;
        this.background = Background.build(ClientMain.WIDTH, ClientMain.HEIGHT,
                sprites.image(ArtMap.TILESET).map(ArtMap::grassTile));
        setPreferredSize(new Dimension(ClientMain.WIDTH, ClientMain.HEIGHT));
        setFocusable(true);
        addMouseListener(new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent e) {
                onClick(e.getX(), e.getY());
            }
        });
        for (int n = 1; n <= TroopType.values().length; n++) {
            bindHotkey(Integer.toString(n), n);
        }
        frameTimer = new Timer((int) FRAME_MS, e -> onFrame());
    }

    /** Starts the frame timer. Called once after the window is shown. */
    public void start() {
        frameTimer.start();
        requestFocusInWindow();
    }

    private void onFrame() {
        pollServerMessages();
        ServerConnection.Received received = server.latest();
        if (received != null && received != lastSeen) {
            lastSeen = received;
            countdownText = null;
            interpolator.accept(received);
        }
        frame = interpolator.frameAt(System.nanoTime());
        repaint();
    }

    private void pollServerMessages() {
        for (Message message = server.nextEvent(); message != null; message = server.nextEvent()) {
            handle(message);
        }
    }

    private void handle(Message message) {
        switch (message.type()) {
            case MATCH_START -> {
                matchId = Long.parseLong(message.fields().get(0));
                mySide = Side.valueOf(message.fields().get(1));
                server.send(Message.of(MessageType.READY, Long.toString(matchId)));
            }
            case COUNTDOWN -> countdownText = message.fields().get(0);
            case MATCH_END -> endText = endText(message);
            case ERROR -> showError(message);
            default -> {
            }
        }
    }

    private String endText(Message message) {
        String winner = message.fields().get(0);
        String reason = message.fields().get(1).toLowerCase().replace('_', ' ');
        String result;
        if (winner.equals("DRAW")) {
            result = "Draw";
        } else {
            result = winner.equals(String.valueOf(mySide)) ? "You win" : "You lose";
        }
        return result + " (" + reason + ")";
    }

    private void showError(Message message) {
        if (message.fields().get(0).equals("DISCONNECTED")) {
            endText = "Connection lost";
            return;
        }
        String text = message.fields().size() > 1 ? message.fields().get(1) : message.fields().get(0);
        errorText = text;
        errorUntilMs = System.currentTimeMillis() + ERROR_SHOW_MS;
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        super.paintComponent(graphics);
        Graphics2D g = (Graphics2D) graphics.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        if (frame == null) {
            drawWaiting(g);
        } else {
            g.drawImage(background, 0, 0, null);
            buildings.draw(g, frame);
            troops.draw(g, frame);
            hud.draw(g, frame, mySide, banner());
            shop.draw(g, frame.snapshot().myGold());
            drawError(g);
        }
        g.dispose();
    }

    private Hud.Banner banner() {
        if (endText != null) {
            return new Hud.Banner(endText, true);
        }
        return countdownText == null ? null : new Hud.Banner(countdownText, false);
    }

    private void drawWaiting(Graphics2D g) {
        g.setColor(Color.BLACK);
        g.fillRect(0, 0, getWidth(), getHeight());
        g.setColor(Color.WHITE);
        String text = mySide == null ? "Waiting for an opponent..." : "Loading the battle...";
        g.drawString(text, ClientMain.WIDTH / 2 - 80, ClientMain.HEIGHT / 2);
    }

    private void drawError(Graphics2D g) {
        if (errorText != null && System.currentTimeMillis() < errorUntilMs) {
            g.setColor(new Color(0xE53935));
            g.drawString(errorText, ScreenLayout.BATTLE.x + 16,
                    ScreenLayout.BATTLE.y + ScreenLayout.BATTLE.height - 12);
        }
    }

    private void onClick(int x, int y) {
        if (frame == null) {
            return;
        }
        long gold = frame.snapshot().myGold();
        if (ScreenLayout.SHOP.contains(x, y)) {
            send(shop.click(x, y, gold));
        } else if (ScreenLayout.BATTLE.contains(x, y) && mySide != null && shop.selectedTower() != null) {
            int slot = emptySlotAt(x, y);
            if (slot >= 0) {
                server.send(ShopBar.buildMessage(slot, shop.selectedTower()));
            }
        }
        repaint();
    }

    /** The empty slot of this player under the click, or -1. */
    private int emptySlotAt(int x, int y) {
        for (int slot = 0; slot < Arena.slotCount(); slot++) {
            int cx = (int) Math.round(camera.screenX(Arena.slotX(mySide, slot)));
            boolean inside = Math.abs(x - cx) <= BuildingPainter.BUILDING_W / 2
                    && y >= ScreenLayout.LANE_Y - BuildingPainter.BUILDING_H && y <= ScreenLayout.LANE_Y;
            if (inside && !occupied(slot)) {
                return slot;
            }
        }
        return -1;
    }

    private boolean occupied(int slot) {
        for (EntityView entity : frame.snapshot().entities()) {
            if (entity.kind() == EntityKind.BUILDING && entity.side() == mySide
                    && Arena.slotAt(mySide, entity.x()) == slot) {
                return true;
            }
        }
        return false;
    }

    private void send(Message message) {
        if (message != null) {
            server.send(message);
        }
    }

    private void bindHotkey(String key, int number) {
        getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(KeyStroke.getKeyStroke(key), key);
        getActionMap().put(key, new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                if (frame != null) {
                    send(shop.troopHotkey(number, frame.snapshot().myGold()));
                }
            }
        });
    }
}
