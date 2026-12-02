package com.rivalkeeps.client.screens;

import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.event.ActionEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.util.logging.Logger;

import javax.swing.AbstractAction;
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.KeyStroke;
import javax.swing.Timer;

import com.rivalkeeps.client.ClientMain;
import com.rivalkeeps.client.audio.Sound;
import com.rivalkeeps.client.net.GameLink;
import com.rivalkeeps.client.net.ServerConnection;
import com.rivalkeeps.client.render.Background;
import com.rivalkeeps.client.render.BuildingPainter;
import com.rivalkeeps.client.render.Camera;
import com.rivalkeeps.client.render.Frame;
import com.rivalkeeps.client.render.Hud;
import com.rivalkeeps.client.render.ScreenLayout;
import com.rivalkeeps.client.render.SnapshotInterpolator;
import com.rivalkeeps.client.render.Sprites;
import com.rivalkeeps.client.render.Theme;
import com.rivalkeeps.client.render.TroopPainter;
import com.rivalkeeps.shared.Message;
import com.rivalkeeps.shared.MessageType;
import com.rivalkeeps.shared.PowerType;
import com.rivalkeeps.shared.Side;
import com.rivalkeeps.shared.TroopType;

/**
 * The battle screen. It draws the newest server snapshot, interpolated, and sends the player's requests:
 * shop clicks and keys, tower builds and sells, item claims, the minigame's arrows, meteor, and surrender.
 * Game state beyond the snapshot (minigame, items, meteor, effects, end card) lives in BattleState, and the
 * Esc menu and the yes-or-no boxes live in GameMenu. Everything here runs on the EDT.
 */
public final class GamePanel extends JPanel {

    private static final Logger LOG = Logger.getLogger(GamePanel.class.getName());

    private static final long FRAME_MS = 16;
    private static final long SIDE_BANNER_MS = 6000;
    private static final String[][] ARROW_KEYS = {{"UP", "U", "W"}, {"DOWN", "D", "S"}, {"LEFT", "L", "A"}, {"RIGHT", "R", "D"}};

    private final GameLink server;
    private final SnapshotInterpolator interpolator =
            new SnapshotInterpolator((long) com.rivalkeeps.client.Catalog.CONFIG.setting("tick_ms"));
    private final Sprites sprites = Theme.art();
    private final BufferedImage background;
    private final BuildingPainter buildings = new BuildingPainter(sprites);
    private final TroopPainter troops = new TroopPainter(sprites);
    private final Hud hud = new Hud();
    private final ShopBar shop = new ShopBar();
    private final Camera camera = new Camera(ScreenLayout.BATTLE.x, ScreenLayout.BATTLE.width);
    private final BattleState battle = new BattleState(camera);
    private final GameMenu menu = new GameMenu();
    private final GameNotices notices = new GameNotices();
    private final Timer frameTimer;

    private ServerConnection.Received lastSeen;
    private Frame frame;
    private Side mySide;
    private long sideBannerUntilMs;

    public GamePanel(GameLink server) {
        this.server = server;
        this.background = Background.build(ClientMain.WIDTH, ClientMain.HEIGHT, sprites);
        setPreferredSize(new Dimension(ClientMain.WIDTH, ClientMain.HEIGHT));
        setFocusable(true);
        MouseAdapter mouse = new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent e) {
                onClick(e.getX(), e.getY());
            }

            @Override
            public void mouseMoved(MouseEvent e) {
                shop.hover(e.getX(), e.getY());
            }
        };
        addMouseListener(mouse);
        addMouseMotionListener(mouse);
        menu.onGlossary(() -> GlossaryDialog.show(this, true));
        menu.onSurrender(() -> send(Message.of(MessageType.SURRENDER)));
        bindKeys();
        frameTimer = new Timer((int) FRAME_MS, e -> onFrame());
    }

    /** Starts the frame timer. Called once after the window is shown. */
    public void start() {
        frameTimer.start();
        requestFocusInWindow();
    }

    /** The shop tab now open, 0 to 3 (troops, towers, upgrades, powers). The tutorial lights it. */
    public int shopTab() {
        return shop.tab().ordinal();
    }

    /** Stops the frame timer. ScreenRouter calls this when the match screen is put away. */
    public void stop() {
        frameTimer.stop();
    }

    private void onFrame() {
        long now = System.currentTimeMillis();
        ServerConnection.Received received = server.latest();
        if (received != null && received != lastSeen) {
            if (lastSeen == null) {
                notices.active(now);
            }
            lastSeen = received;
            interpolator.accept(received);
            battle.onSnapshot(received.snapshot(), mySide, now);
        }
        frame = interpolator.frameAt(System.nanoTime());
        if (frame != null && mySide != null) {
            shop.update(frame.snapshot(), mySide);
        }
        battle.update(now);
        repaint();
    }

    /** Handles one battle message from the server. ScreenRouter calls this on the EDT, in arrival order. */
    public void onMessage(Message message) {
        long now = System.currentTimeMillis();
        switch (message.type()) {
            case MATCH_START -> {
                mySide = Side.valueOf(message.fields().get(1));
                sideBannerUntilMs = now + SIDE_BANNER_MS;
                battle.opponent(message.fields().get(2));
                server.send(Message.of(MessageType.READY, message.fields().get(0)));
                // The record against this opponent, for the end card.
                server.send(Message.of(MessageType.GET_STATS, message.fields().get(2)));
            }
            case ERROR -> showError(message);
            case MATCH_END -> {
                LOG.info("match over: " + String.join(" ", message.fields()));
                if (menu.isOpen()) {
                    menu.close();
                }
                battle.handle(message, mySide, now);
            }
            case RESUMED -> {
                // Time spent paused is not time spent idle.
                notices.active(now);
                battle.handle(message, mySide, now);
            }
            default -> battle.handle(message, mySide, now);
        }
    }

    private void showError(Message message) {
        LOG.warning("server error: " + String.join(" ", message.fields()));
        if (message.fields().get(0).equals("RECONNECTING")) {
            battle.reconnecting();
            return;
        }
        notices.refuse(message.fields().size() > 1 ? message.fields().get(1) : message.fields().get(0),
                System.currentTimeMillis());
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        super.paintComponent(graphics);
        Graphics2D g = (Graphics2D) graphics.create();
        Theme.quality(g);
        long now = System.currentTimeMillis();
        if (frame == null) {
            GameNotices.drawWaiting(g, background, mySide != null);
        } else {
            // Only the battlefield shakes. The HUD, the minigame and the shop stay still, so they stay readable.
            int dx = battle.shakeX(now);
            int dy = battle.shakeY(now);
            g.setColor(Theme.INK);
            g.fillRect(0, 0, getWidth(), getHeight());
            g.setClip(ScreenLayout.BATTLE);
            g.translate(dx, dy);
            g.drawImage(background, 0, 0, null);
            buildings.draw(g, frame, shop.selectedTower() == null ? null : mySide, now);
            battle.drawUnder(g, now);
            troops.draw(g, frame, now);
            battle.drawOver(g, now);
            g.translate(-dx, -dy);
            g.setClip(null);
            battle.drawScreen(g, now);
            hud.draw(g, frame, mySide, battle.opponent(), battle.banner(now), now);
            if (now < sideBannerUntilMs) {
                hud.drawSideBanner(g, mySide);
            }
            battle.drawMinigame(g, frame.snapshot(), now);
            shop.draw(g, now);
            notices.draw(g, battle.isEnded() || battle.isPaused(), now);
            battle.drawEnd(g, now);
            menu.draw(g);
        }
        g.dispose();
    }

    private void onClick(int x, int y) {
        if (menu.isOpen()) {
            menu.click(x, y);
            repaint();
            return;
        }
        if (frame == null || battle.isEnded()) {
            return;
        }
        long now = System.currentTimeMillis();
        long itemId = battle.claimAt(x, y, now);
        if (itemId >= 0) {
            send(Message.of(MessageType.CLAIM_ITEM, Long.toString(itemId)));
        } else if (ScreenLayout.SHOP.contains(x, y)) {
            ShopBar.Click click = shop.click(x, y);
            if (click.message() != null && click.confirm()) {
                askMeteor();
            } else {
                send(click.message());
            }
        } else if (ScreenLayout.BATTLE.contains(x, y) && mySide != null) {
            battleClick(x, y);
        }
        repaint();
    }

    /** Clicking one of your slots sells a building there, or builds the selected tower in an empty one. */
    private void battleClick(int x, int y) {
        int slot = BuildingPainter.slotUnder(camera, mySide, x, y);
        if (slot < 0) {
            return;
        }
        if (BuildingPainter.occupiedSlots(frame.snapshot(), mySide).contains(slot)) {
            menu.ask("Sell", "Sell this building for half its cost?", () -> {
                send(ShopBar.sellMessage(slot));
                Sound.play("sell");
            });
        } else if (shop.selectedTower() != null) {
            send(ShopBar.buildMessage(slot, shop.selectedTower()));
            shop.clearSelection();
        }
    }

    private void askMeteor() {
        menu.ask("Meteor", "Spend " + String.format("%,d", ShopBar.meteorCost()) + " gold to end the match?",
                () -> send(ShopBar.usePower(PowerType.METEOR)));
    }

    private void send(Message message) {
        if (message != null) {
            server.send(message);
            notices.active(System.currentTimeMillis());
        }
        repaint();
    }

    private void bindKeys() {
        for (String[] arrow : ARROW_KEYS) {
            char code = arrow[1].charAt(0);
            // WASD does the same as the arrow keys, for players whose left hand rests there.
            bind(arrow[0], () -> send(battle.arrow(code, System.currentTimeMillis())));
            bind(arrow[2], () -> send(battle.arrow(code, System.currentTimeMillis())));
        }
        for (int n = 1; n <= TroopType.values().length; n++) {
            int number = n;
            bind(Integer.toString(n), () -> send(shop.troopHotkey(number)));
        }
        bind("M", () -> {
            if (shop.canAffordMeteor()) {
                askMeteor();
            } else {
                Sound.play("deny");
            }
        });
        bindAlways("ESCAPE", menu::toggle);
        bindAlways("ENTER", menu::enter);
    }

    /** Binds a game key. It does nothing before the match starts, after it ends, or while a box is open. */
    private void bind(String key, Runnable action) {
        bindAlways(key, () -> {
            if (!menu.isOpen()) {
                action.run();
            }
        });
    }

    /** Binds a key that also works while a box is open. Still nothing before the start or after the end. */
    private void bindAlways(String key, Runnable action) {
        getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(KeyStroke.getKeyStroke(key), key);
        getActionMap().put(key, new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                if (frame != null && !battle.isEnded()) {
                    action.run();
                    repaint();
                }
            }
        });
    }
}
