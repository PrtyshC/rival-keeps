package com.rivalkeeps.client;

import java.awt.Component;
import java.awt.Container;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

import javax.imageio.ImageIO;
import javax.swing.SwingUtilities;

import com.rivalkeeps.client.net.ServerConnection;
import com.rivalkeeps.server.Server;
import com.rivalkeeps.server.db.Storage;
import com.rivalkeeps.shared.GameConfig;
import com.rivalkeeps.shared.Message;
import com.rivalkeeps.shared.MessageCodec;
import com.rivalkeeps.shared.MessageType;
import com.rivalkeeps.shared.Protocol;

/**
 * A developer tool, not a test: it runs the real client screens against a real server in this process,
 * plays a short match against the AI lord, and saves pictures of the login, lobby and battle screens. It
 * needs no window, so the look of the game can be checked from the command line.
 *
 * Run: java -cp target/classes;target/test-classes;sqlite-jdbc.jar com.rivalkeeps.client.Preview outDir
 */
public final class Preview {

    private Preview() {
    }

    public static void main(String[] args) throws Exception {
        Path out = Path.of(args.length > 0 ? args[0] : "target/preview");
        Files.createDirectories(out);
        Path db = Files.createTempFile("preview", ".db");
        Storage storage = Storage.open(db);
        GameConfig seed = storage.config();
        Map<String, Double> settings = new HashMap<>(seed.settings());
        settings.put("start_gold", 6000.0);
        settings.put("ai_wait_ms", 500.0);
        settings.put("overtime_start_ms", 14_000.0);
        Server server = new Server(0, new GameConfig(seed.troops(), seed.towers(), seed.upgrades(),
                seed.powers(), settings, seed.drops()), storage);
        server.start();

        ServerConnection link = new ServerConnection();
        link.connect("localhost", server.port());
        link.send(Message.of(MessageType.HELLO, Integer.toString(Protocol.VERSION)));
        ScreenRouter[] holder = new ScreenRouter[1];
        SwingUtilities.invokeAndWait(() -> {
            holder[0] = new ScreenRouter(link);
            holder[0].setSize(ClientMain.WIDTH, ClientMain.HEIGHT);
            holder[0].start();
        });
        ScreenRouter screens = holder[0];
        shot(screens, out, "1-login");
        link.send(Message.of(MessageType.REGISTER, "Pratyush", MessageCodec.encodeText("secret-pass")));
        Thread.sleep(1500);
        link.send(Message.of(MessageType.GET_LEADERBOARD));
        Thread.sleep(300);
        shot(screens, out, "2-lobby");
        link.send(Message.of(MessageType.QUEUE_JOIN));
        Thread.sleep(2500);
        shot(screens, out, "3-countdown");
        Thread.sleep(3200);
        for (String troop : new String[] {"MILITIA", "SCOUT", "FOOTMAN", "ARCHER", "KNIGHT", "GRIFFIN", "RAM",
            "SAPPER", "ARCHER", "MILITIA"}) {
            link.send(Message.of(MessageType.BUY_TROOP, troop));
        }
        String[] towers = {"ARROW_TOWER", "FIRE_POT", "CAULDRON", "WALL"};
        for (int slot = 0; slot < towers.length; slot++) {
            link.send(Message.of(MessageType.BUILD_TOWER, Integer.toString(slot), towers[slot]));
        }
        link.send(Message.of(MessageType.BUY_UPGRADE, "FARMS"));
        link.send(Message.of(MessageType.BUY_UPGRADE, "ARMORY"));
        Thread.sleep(5000);
        link.send(Message.of(MessageType.USE_POWER, "TAR"));
        link.send(Message.of(MessageType.USE_POWER, "VOLLEY"));
        Thread.sleep(350);
        shot(screens, out, "4-battle");
        Thread.sleep(9000);
        shot(screens, out, "5-overtime");
        Thread.sleep(12_000);
        shot(screens, out, "6-later");
        link.send(Message.of(MessageType.SURRENDER));
        Thread.sleep(1200);
        shot(screens, out, "7-end");
        server.stop();
        storage.close();
        System.exit(0);
    }

    private static void shot(ScreenRouter screens, Path out, String name) throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            layout(screens);
            BufferedImage img = new BufferedImage(ClientMain.WIDTH, ClientMain.HEIGHT, BufferedImage.TYPE_INT_RGB);
            Graphics2D g = img.createGraphics();
            screens.printAll(g);
            g.dispose();
            try {
                ImageIO.write(img, "png", new File(out.toFile(), name + ".png"));
            } catch (java.io.IOException e) {
                throw new IllegalStateException(e);
            }
        });
    }

    /** Lays out every nested container. With no window on screen, Swing does not do this by itself. */
    private static void layout(Container container) {
        container.doLayout();
        for (Component child : container.getComponents()) {
            if (child instanceof Container nested) {
                layout(nested);
            }
        }
    }
}
