package com.rivalkeeps.client.screens;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Rectangle;

import com.rivalkeeps.client.Catalog;
import com.rivalkeeps.client.audio.Sound;
import com.rivalkeeps.client.render.FloatingText;
import com.rivalkeeps.client.render.Particles;
import com.rivalkeeps.client.render.ScreenLayout;
import com.rivalkeeps.client.render.Theme;
import com.rivalkeeps.shared.Message;
import com.rivalkeeps.shared.MessageType;
import com.rivalkeeps.shared.PowerType;
import com.rivalkeeps.shared.Snapshot;

/**
 * The arrow minigame box (spec 3.6). It shows the sequence, lights each right key at once, and sends the
 * answer when the sequence is complete or on the first wrong key. The server decides the real result; this
 * box only shows what was typed and what the server said. The rules live here; KeyTiles draws the keys and
 * their animations. Every right key plays the next note of a rising scale and the timer ticks faster as it
 * runs out, so the box sounds as urgent as it is. Swing thread only.
 */
public final class MinigamePanel {

    private static final Color COIN = new Color(0xFFD23F);
    private static final Color SHIELD = new Color(0x4FA3E0);
    private static final Color HOUR = new Color(0xC47CE8);
    private static final long BUMP_MS = 320;

    private final KeyTiles tiles = new KeyTiles();
    private final Particles particles = new Particles();
    private final FloatingText texts = new FloatingText();
    private long seqId = -1;
    private String arrows = "";
    private final StringBuilder typed = new StringBuilder();
    private boolean waiting;
    private boolean paused;
    private boolean over;
    private int streak;
    private String result = "Type the arrows in order to earn gold.";
    private Color resultColor = Theme.TEXT_DIM;
    private long limitMs = 1;
    private long deadlineMs;
    private long streakBumpMs;
    private long flashRedMs;
    private long lastTickMs;
    private long lastDrawMs;

    /**
     * A new sequence from the server, with its time limit. The countdown starts when the box receives it. The
     * server's own clock decides the real deadline; this bar is only a picture of it.
     */
    public void onSequence(long id, String keys, long limit, long nowMs) {
        paused = false;
        seqId = id;
        arrows = keys;
        typed.setLength(0);
        waiting = false;
        limitMs = Math.max(1, limit);
        deadlineMs = nowMs + limitMs;
        tiles.start(keys, nowMs);
    }

    /** The match is paused or over. The sequence on screen is void; a new one comes if the match resumes. */
    public void pause() {
        paused = true;
    }

    /** The match has ended. The keys stop for good. */
    public void finish() {
        paused = true;
        over = true;
    }

    /** The server's verdict on the last sequence. reason says why a streak ended: OK, WRONG, FAST or TIMEOUT. */
    public void onResult(boolean ok, int newStreak, long gold, String reason, long nowMs) {
        boolean grew = newStreak > streak;
        streak = newStreak;
        Rectangle box = ScreenLayout.MINIGAME;
        if (ok) {
            result = "+" + gold + " gold";
            resultColor = Theme.GOLD;
            texts.add("+" + gold, box.x + box.width / 2.0, box.y + 96, Theme.GOLD, 30, nowMs);
            particles.burst(box.x + box.width / 2.0, box.y + 96, 18, COIN, 240, 0.8, 520);
            Sound.play("seq_done");
        } else {
            result = switch (reason) {
                case "TIMEOUT" -> "Too slow! Streak broken.";
                case "FAST" -> "Too fast to be real. Streak broken.";
                default -> newStreak > 0 ? "Missed, but the Shield held." : "Missed! Streak broken.";
            };
            resultColor = Theme.DANGER;
            flashRedMs = nowMs;
            if (reason.equals("TIMEOUT")) {
                // A wrong key already made its sound when it was pressed. A timeout has made none yet.
                Sound.play("seq_timeout");
            }
        }
        if (grew) {
            streakBumpMs = nowMs;
            if (newStreak % 5 == 0) {
                Sound.play("streak_up");
            }
        }
    }

    /**
     * One arrow key (U, D, L or R). Returns the SEQ_SUBMIT to send, or null when nothing is due yet.
     * A wrong key sends what was typed plus that key, so the server sees the miss.
     */
    public Message press(char arrow, long nowMs) {
        if (seqId < 0 || waiting || paused) {
            return null;
        }
        int next = typed.length();
        if (arrow != arrows.charAt(next)) {
            waiting = true;
            tiles.wrong(next, nowMs);
            Sound.play("key_wrong");
            return submit(typed + String.valueOf(arrow));
        }
        typed.append(arrow);
        tiles.right(next, nowMs);
        particles.burst(tiles.centreX(next), tiles.centreY(), 6, COIN, 150, 0.4, 500);
        // A rising scale: each right key is one note higher, so a clean run sounds like a climb.
        Sound.play("key_" + Math.min(8, next + 1));
        if (typed.length() == arrows.length()) {
            waiting = true;
            tiles.complete(nowMs);
            return submit(typed.toString());
        }
        return null;
    }

    public int streak() {
        return streak;
    }

    /** The gold multiplier the current streak earns (spec 3.6). */
    static double multiplier(int streak) {
        return Math.min(1.0 + Catalog.CONFIG.setting("streak_multiplier_step") * streak,
                Catalog.CONFIG.setting("streak_multiplier_cap"));
    }

    /** Draws the box: the streak, the keys, the timer, the last result, and the Shield and Golden Hour bars. */
    public void draw(Graphics2D g, Snapshot s, long nowMs) {
        Rectangle box = ScreenLayout.MINIGAME;
        Theme.panel(g, Theme.Panel.WOOD, box.x - 6, box.y - 4, box.width + 10, box.height + 14, 0.5);
        if (s != null && s.goldenHourLeftMs() > 0) {
            int alpha = 40 + (int) (25 * Math.sin(nowMs / 200.0));
            g.setColor(new Color(255, 210, 63, alpha));
            g.fillRect(box.x + 14, box.y + 12, box.width - 28, box.height - 24);
        }
        drawStreak(g, box, nowMs);
        tiles.draw(g, typed.length(), waiting || paused, nowMs);
        drawTimer(g, box, nowMs);
        Theme.text(g, over ? "The match is over." : paused ? "Paused. A new sequence comes when the match resumes." : result, box.x + 34,
                box.y + 190, Theme.font(16), paused ? Theme.TEXT_DIM : resultColor);
        if (s != null) {
            long shieldTotal = Catalog.CONFIG.powers().get(PowerType.STREAK_SHIELD).durationMs();
            bar(g, box, 200, "Streak Shield", s.activePowers().getOrDefault(PowerType.STREAK_SHIELD, 0L),
                    shieldTotal, SHIELD);
            bar(g, box, 222, "Golden Hour x2", s.goldenHourLeftMs(),
                    (long) Catalog.CONFIG.setting("golden_hour_ms"), HOUR);
        }
        long age = nowMs - flashRedMs;
        if (age < 300) {
            g.setColor(new Color(240, 60, 60, (int) (90 * (1 - age / 300.0))));
            g.fillRect(box.x + 14, box.y + 12, box.width - 28, box.height - 24);
        }
        particles.update(lastDrawMs == 0 ? 0 : Math.min(0.1, (nowMs - lastDrawMs) / 1000.0));
        lastDrawMs = nowMs;
        particles.draw(g);
        texts.draw(g, nowMs);
    }

    /** The streak on a ribbon, with the multiplier it earns. The number jumps when the streak grows. */
    private void drawStreak(Graphics2D g, Rectangle box, long nowMs) {
        Theme.ribbon(g, streak >= 5 ? Theme.Ribbon.RED : Theme.Ribbon.BLUE, box.x + 20, box.y + 10, 230, 46);
        long sinceBump = nowMs - streakBumpMs;
        int size = sinceBump < BUMP_MS ? 20 + (int) (10 * (1 - sinceBump / (double) BUMP_MS)) : 20;
        Theme.centered(g, "STREAK " + streak, box.x + 135, box.y + 39, Theme.font(size), Theme.TEXT);
        Theme.text(g, String.format("gold x%.1f", multiplier(streak)), box.x + 262, box.y + 40, Theme.font(18),
                streak > 0 ? Theme.GOLD : Theme.TEXT_DIM);
        Theme.rightAligned(g, "Arrow keys", box.x + box.width - 30, box.y + 40, Theme.font(14), Theme.TEXT_DIM);
    }

    /**
     * The time left before the streak breaks: a bar that empties, turning red in the last third. In that
     * last third it also ticks, faster and faster. Hidden while an answer is out, because the sequence is
     * already settled on the player's side.
     */
    private void drawTimer(Graphics2D g, Rectangle box, long nowMs) {
        if (seqId < 0 || waiting || paused) {
            return;
        }
        long left = Math.max(0, deadlineMs - nowMs);
        double fraction = Math.min(1.0, left / (double) limitMs);
        boolean urgent = fraction < 1.0 / 3;
        int x = box.x + 34;
        int y = box.y + 150;
        int shake = urgent ? (int) (2 * Math.sin(nowMs / 25.0)) : 0;
        Theme.bar(g, x + shake, y, box.width - 68, 12, fraction, urgent ? Theme.DANGER : Theme.GOLD);
        if (urgent && nowMs - lastTickMs > (fraction < 0.15 ? 170 : 340)) {
            lastTickMs = nowMs;
            Sound.play("tick");
        }
    }

    private static void bar(Graphics2D g, Rectangle box, int y, String label, long left, long total, Color fill) {
        if (left <= 0 || total <= 0) {
            return;
        }
        int width = 190;
        int x = box.x + box.width - width - 34;
        Theme.bar(g, x, box.y + y, width, 9, left / (double) total, fill);
        Theme.rightAligned(g, label + " " + (left + 999) / 1000 + " s", x - 10, box.y + y + 10, Theme.font(13),
                Theme.TEXT);
    }

    private Message submit(String keys) {
        return Message.of(MessageType.SEQ_SUBMIT, Long.toString(seqId), keys);
    }
}
