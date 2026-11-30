package com.rivalkeeps.client.tutorial;

import java.awt.EventQueue;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import javax.imageio.ImageIO;

import com.rivalkeeps.client.screens.LobbyPanel;
import com.rivalkeeps.shared.Message;
import com.rivalkeeps.shared.MessageType;

/**
 * A developer tool, not a test: it plays the whole tutorial with a scripted player on an off-screen panel and
 * saves one 1280 x 720 picture per step, plus the lobby, the skip card, the end card and a montage. It needs
 * no window, so the look of every step can be checked from the command line.
 *
 * Run: java -Djava.awt.headless=true -cp target/classes;target/test-classes;sqlite-jdbc.jar
 *      com.rivalkeeps.client.tutorial.TutorialShots outDir basic|advanced
 */
public final class TutorialShots {

    private static TutorialPanel panel;
    private static final TutorialTestSupport PLAYER = new TutorialTestSupport();
    private static final List<BufferedImage> ALL = new ArrayList<>();

    private TutorialShots() {
    }

    public static void main(String[] args) throws Exception {
        TutorialMode mode = TutorialMode.valueOf(args[1].toUpperCase());
        Path out = Path.of(args[0]).resolve(args[1].toLowerCase());
        Files.createDirectories(out);
        on(() -> {
            panel = new TutorialPanel(TutorialTestSupport.quickConfig(2500), mode, leave -> { }, () -> { });
            panel.setSize(1280, 720);
            panel.doLayout();
            panel.tap(m -> PLAYER.onMessage(panel.session(), m));
            panel.start();
        });
        int last = -1;
        boolean shot = false;
        long since = System.currentTimeMillis();
        while (!on(() -> panel.session().script().isFreePlay())) {
            int index = on(() -> panel.session().script().index());
            if (index != last) {
                last = index;
                since = System.currentTimeMillis();
                shot = false;
            }
            if (!shot && System.currentTimeMillis() - since > 700) {
                String id = on(() -> panel.session().script().current().id());
                shoot(out, String.format("%02d-%s", index + 1, id));
                shot = true;
            }
            if (shot) {
                on(() -> {
                    if (panel.session().script().current().kind() == TutorialStep.Kind.EXPLAIN) {
                        panel.next();
                    } else {
                        PLAYER.act(panel.session());
                    }
                });
            }
            Thread.sleep(15);
        }
        Thread.sleep(6500);
        shoot(out, "30-free-play");
        on(() -> panel.overlay().ask("Skip the tutorial?", "You will go back to the lobby. You can come back to it any time.",
                "Skip tutorial", () -> { }, "Keep learning", () -> { }));
        Thread.sleep(300);
        shoot(out, "31-skip-card");
        on(() -> panel.overlay().closeAsk());
        panel.session().link().send(Message.of(MessageType.SURRENDER));
        Thread.sleep(5000);
        shoot(out, "32-good-try");
        on(() -> panel.overlay().askThree("You are ready!", "You know the basics. Learn the rest in the Advanced "
                + "tutorial, play the computer, or go back to the lobby.", "Advanced tutorial", () -> { },
                "Play vs AI (Easy)", () -> { }, "Back to lobby", () -> { }));
        Thread.sleep(300);
        shoot(out, "33-basic-win-card");
        on(() -> panel.stop());
        lobby(out, false);
        lobby(out, true);
        montage(out);
        System.exit(0);
    }

    private static void shoot(Path out, String name) throws Exception {
        BufferedImage img = new BufferedImage(1280, 720, BufferedImage.TYPE_INT_RGB);
        on(() -> {
            Graphics2D g = img.createGraphics();
            panel.paint(g);
            g.dispose();
        });
        ImageIO.write(img, "png", out.resolve(name + ".png").toFile());
        ALL.add(img);
        System.out.println("saved " + name);
    }

    private static void lobby(Path out, boolean banner) throws Exception {
        BufferedImage img = new BufferedImage(1280, 720, BufferedImage.TYPE_INT_RGB);
        on(() -> {
            LobbyPanel lobby = new LobbyPanel(m -> { }, () -> { }, () -> { });
            lobby.showLoggedIn("Tester", 1000);
            if (banner) {
                lobby.onMessage(Message.of(MessageType.CHALLENGE_IN, "5", "Rival"));
            }
            lobby.setSize(1280, 720);
            layoutAll(lobby);
            Graphics2D g = img.createGraphics();
            lobby.print(g);
            g.dispose();
        });
        ImageIO.write(img, "png", out.resolve(banner ? "00-lobby-banner.png" : "00-lobby.png").toFile());
    }

    /** Off-screen components have no window, so validate() does nothing; lay each container out by hand. */
    private static void layoutAll(java.awt.Component c) {
        if (c instanceof java.awt.Container box) {
            box.doLayout();
            for (java.awt.Component child : box.getComponents()) {
                layoutAll(child);
            }
        }
    }

    private static void montage(Path out) throws Exception {
        int cols = 4;
        int w = 480;
        int h = 270;
        int rows = (ALL.size() + cols - 1) / cols;
        BufferedImage sheet = new BufferedImage(cols * w, rows * h, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = sheet.createGraphics();
        g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION,
                java.awt.RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        for (int i = 0; i < ALL.size(); i++) {
            g.drawImage(ALL.get(i), (i % cols) * w, (i / cols) * h, w, h, null);
        }
        g.dispose();
        ImageIO.write(sheet, "png", out.resolve("all.png").toFile());
    }

    private static <T> T on(java.util.concurrent.Callable<T> job) throws Exception {
        Object[] box = new Object[2];
        EventQueue.invokeAndWait(() -> {
            try {
                box[0] = job.call();
            } catch (Exception e) {
                box[1] = e;
            }
        });
        if (box[1] != null) {
            throw (Exception) box[1];
        }
        @SuppressWarnings("unchecked")
        T result = (T) box[0];
        return result;
    }

    private static void on(Runnable job) throws Exception {
        on(() -> {
            job.run();
            return null;
        });
    }
}
