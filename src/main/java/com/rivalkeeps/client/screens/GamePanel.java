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

import java.util.logging.Logger;

import javax.swing.AbstractAction;
import javax.swing.JComponent;
import javax.swing.JOptionPane;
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
import com.rivalkeeps.shared.PowerType;
import com.rivalkeeps.shared.Side;
import com.rivalkeeps.shared.TroopType;

/**
 * The battle screen. It draws the newest server snapshot, interpolated, and sends the player's requests:
 * shop clicks and keys, tower builds and sells, item claims, the minigame's arrows, meteor, and surrender.
 * Game state beyond the snapshot (minigame, items, meteor, end card) lives in BattleState. Everything here
 * runs on the EDT.
 */
public final class GamePanel extends JPanel {

    private static final Logger LOG = Logger.getLogger(GamePanel.class.getName());

    private static final long FRAME_MS = 16;
    private static final long ERROR_SHOW_MS = 2000;
    private static final String[][] ARROW_KEYS = {{"UP", "U"}, {"DOWN", "D"}, {"LEFT", "L"}, {"RIGHT", "R"}};
    private static final String POWER_KEYS = "ZXCVB";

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
    private final BattleState battle = new BattleState(camera);
    private final Timer frameTimer;

    private ServerConnection.Received lastSeen;
    private Frame frame;
    private Side mySide;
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
        bindKeys();
        frameTimer = new Timer((int) FRAME_MS, e -> onFrame());
    }

    /** Starts the frame timer. Called once after the window is shown. */
    public void start() {
        frameTimer.start();
        requestFocusInWindow();
    }

    /** Stops the frame timer. ScreenRouter calls this when the match screen is put away. */
    public void stop() {
        frameTimer.stop();
    }

    private void onFrame() {
        long now = System.currentTimeMillis();
        ServerConnection.Received received = server.latest();
        if (received != null && received != lastSeen) {
            lastSeen = received;
            interpolator.accept(received);
            battle.onSnapshot(received.snapshot(), now);
        }
        frame = interpolator.frameAt(System.nanoTime());
        if (frame != null && mySide != null) {
            shop.update(frame.snapshot(), mySide);
        }
        repaint();
    }

    /** Handles one battle message from the server. ScreenRouter calls this on the EDT, in arrival order. */
    public void onMessage(Message message) {
        long now = System.currentTimeMillis();
        switch (message.type()) {
            case MATCH_START -> {
                mySide = Side.valueOf(message.fields().get(1));
                battle.opponent(message.fields().get(2));
                server.send(Message.of(MessageType.READY, message.fields().get(0)));
                // The record against this opponent, for the end card.
                server.send(Message.of(MessageType.GET_STATS, message.fields().get(2)));
            }
            case ERROR -> showError(message);
            case MATCH_END -> {
                LOG.info("match over: " + String.join(" ", message.fields()));
                battle.handle(message, mySide, now);
            }
            default -> battle.handle(message, mySide, now);
        }
    }

    private void showError(Message message) {
        LOG.warning("server error: " + String.join(" ", message.fields()));
        if (message.fields().get(0).equals("DISCONNECTED")) {
            battle.connectionLost();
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
            long now = System.currentTimeMillis();
            g.drawImage(background, 0, 0, null);
            buildings.draw(g, frame);
            troops.draw(g, frame);
            battle.drawBattle(g, camera, now);
            hud.draw(g, frame, mySide, battle.banner(now));
            battle.drawMinigame(g, frame.snapshot(), now);
            shop.draw(g);
            battle.drawEnd(g);
            drawError(g);
        }
        g.dispose();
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
        if (frame == null || battle.isEnded()) {
            return;
        }
        long now = System.currentTimeMillis();
        long itemId = battle.claimAt(x, y, now);
        if (itemId >= 0) {
            send(Message.of(MessageType.CLAIM_ITEM, Long.toString(itemId)));
        } else if (ScreenLayout.SHOP.contains(x, y)) {
            ShopBar.Click click = shop.click(x, y);
            if (click.message() != null && (!click.confirm() || confirmMeteor())) {
                send(click.message());
            }
        } else if (ScreenLayout.BATTLE.contains(x, y) && mySide != null) {
            battleClick(x, y);
        }
        repaint();
    }

    /** Clicking one of your slots sells a building there, or builds the selected tower in an empty one. */
    private void battleClick(int x, int y) {
        int slot = slotUnder(x, y);
        if (slot < 0) {
            return;
        }
        if (occupied(slot)) {
            if (confirm("Sell this building for half its cost?", "Sell building")) {
                send(ShopBar.sellMessage(slot));
            }
        } else if (shop.selectedTower() != null) {
            send(ShopBar.buildMessage(slot, shop.selectedTower()));
        }
    }

    /** The slot of this player under the click, empty or not, or -1. */
    private int slotUnder(int x, int y) {
        for (int slot = 0; slot < Arena.slotCount(); slot++) {
            int cx = (int) Math.round(camera.screenX(Arena.slotX(mySide, slot)));
            boolean inside = Math.abs(x - cx) <= BuildingPainter.BUILDING_W / 2
                    && y >= ScreenLayout.LANE_Y - BuildingPainter.BUILDING_H && y <= ScreenLayout.LANE_Y;
            if (inside) {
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

    private boolean confirmMeteor() {
        return confirm("Spend " + ShopBar.meteorCost() + " gold on a Meteor? It destroys the enemy castle in 5 s.",
                "Meteor");
    }

    private boolean confirm(String text, String title) {
        return JOptionPane.showConfirmDialog(this, text, title, JOptionPane.YES_NO_OPTION)
                == JOptionPane.YES_OPTION;
    }

    private void send(Message message) {
        if (message != null) {
            server.send(message);
        }
        repaint();
    }

    private void bindKeys() {
        for (String[] arrow : ARROW_KEYS) {
            char code = arrow[1].charAt(0);
            bind(arrow[0], () -> send(battle.arrow(code, System.currentTimeMillis())));
        }
        for (int n = 1; n <= TroopType.values().length; n++) {
            int number = n;
            bind(Integer.toString(n), () -> send(shop.troopHotkey(number)));
        }
        for (char key : POWER_KEYS.toCharArray()) {
            bind(Character.toString(key), () -> send(shop.powerHotkey(key)));
        }
        bind("M", () -> {
            if (shop.canAffordMeteor() && confirmMeteor()) {
                send(ShopBar.usePower(PowerType.METEOR));
            }
        });
        bind("ESCAPE", () -> {
            if (mySide != null && confirm("Surrender this match? The other lord wins.", "Surrender")) {
                send(Message.of(MessageType.SURRENDER));
            }
        });
    }

    /** Binds a key to an action. Keys do nothing before the match starts or after it ends. */
    private void bind(String key, Runnable action) {
        getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(KeyStroke.getKeyStroke(key), key);
        getActionMap().put(key, new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                if (frame != null && !battle.isEnded()) {
                    action.run();
                }
            }
        });
    }
}
