package com.rivalkeeps.client.screens;

import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Rectangle;

import com.rivalkeeps.client.Catalog;
import com.rivalkeeps.client.render.ScreenLayout;
import com.rivalkeeps.shared.Message;
import com.rivalkeeps.shared.MessageType;
import com.rivalkeeps.shared.PowerType;
import com.rivalkeeps.shared.Snapshot;

/**
 * The arrow minigame box (spec 3.6). It shows the sequence, lights each right key gold at once, and sends
 * the answer when the sequence is complete or on the first wrong key. The server decides the real result;
 * this box only shows what was typed and what the server said. Swing thread only.
 */
public final class MinigamePanel {

    private static final long FLASH_MS = 400;
    private static final int ARROW_BOX = 52;
    private static final int ARROW_GAP = 10;
    private static final Font BIG = new Font(Font.SANS_SERIF, Font.BOLD, 18);
    private static final Font ARROW = new Font(Font.DIALOG, Font.BOLD, 30);
    private static final Font SMALL = new Font(Font.SANS_SERIF, Font.PLAIN, 13);
    private static final Color PANEL = new Color(0x1E2430);
    private static final Color PANEL_EDGE = new Color(0x3C4558);
    private static final Color TEXT = new Color(0xF2EBD9);
    private static final Color GOLD = new Color(0xE8B33A);
    private static final Color WRONG = new Color(0xE53935);
    private static final Color BOX = new Color(0x2F3A4F);
    private static final Color BAR_BACK = new Color(0x2A3140);
    private static final Color SHIELD = new Color(0x4FA3E0);
    private static final Color HOUR = new Color(0xC47CE8);

    private long seqId = -1;
    private String arrows = "";
    private final StringBuilder typed = new StringBuilder();
    private boolean waiting;
    private long wrongUntilMs;
    private int streak;
    private String result = "";
    private long limitMs = 1;
    private long deadlineMs;
    private boolean paused;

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
    }

    /** The match is paused. The sequence on screen is void; a new one comes when the match resumes. */
    public void pause() {
        paused = true;
    }

    /** The server's verdict on the last sequence. reason says why a streak ended: OK, WRONG, FAST or TIMEOUT. */
    public void onResult(boolean ok, int newStreak, long gold, String reason) {
        streak = newStreak;
        result = ok ? "+" + gold + " gold" : switch (reason) {
            case "TIMEOUT" -> "Too slow! Streak broken";
            case "FAST" -> "Too fast. Streak " + newStreak;
            default -> "Missed. Streak " + newStreak;
        };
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
            wrongUntilMs = nowMs + FLASH_MS;
            waiting = true;
            return submit(typed + String.valueOf(arrow));
        }
        typed.append(arrow);
        if (typed.length() == arrows.length()) {
            waiting = true;
            return submit(typed.toString());
        }
        return null;
    }

    public int streak() {
        return streak;
    }

    /** Draws the box: the sequence, the last result, the streak, and the Shield and Golden Hour bars. */
    public void draw(Graphics2D g, Snapshot s, long nowMs) {
        Rectangle box = ScreenLayout.MINIGAME;
        g.setColor(PANEL);
        g.fillRect(box.x, box.y, box.width, box.height);
        g.setColor(PANEL_EDGE);
        g.drawRect(box.x, box.y, box.width - 1, box.height - 1);
        g.setFont(BIG);
        g.setColor(TEXT);
        g.drawString("MINIGAME  (streak " + streak + ")", box.x + 16, box.y + 28);
        g.setFont(SMALL);
        g.drawString(status(), box.x + 16, box.y + 50);
        drawArrows(g, box, nowMs);
        drawTimer(g, box, nowMs);
        g.setFont(SMALL);
        g.setColor(GOLD);
        g.drawString(result, box.x + 16, box.y + 186);
        if (s != null) {
            drawBars(g, box, s);
        }
    }

    /**
     * The time left before the streak breaks: a bar that empties, turning red in the last third. Hidden while
     * an answer is out, because the sequence is already settled on the player's side.
     */
    private void drawTimer(Graphics2D g, Rectangle box, long nowMs) {
        if (seqId < 0 || waiting || paused) {
            return;
        }
        long left = Math.max(0, deadlineMs - nowMs);
        double fraction = Math.min(1.0, left / (double) limitMs);
        int width = box.width - 32;
        int x = box.x + 16;
        int y = box.y + 156;
        g.setFont(SMALL);
        g.setColor(fraction < 1.0 / 3 ? WRONG : TEXT);
        g.drawString("Streak breaks in " + String.format("%.1f", left / 1000.0) + " s", x, y - 4);
        g.setColor(BAR_BACK);
        g.fillRect(x, y, width, 10);
        g.setColor(fraction < 1.0 / 3 ? WRONG : GOLD);
        g.fillRect(x, y, (int) (width * fraction), 10);
    }

    private String status() {
        if (paused) {
            return "Paused. A new sequence comes when the match resumes.";
        }
        if (seqId < 0) {
            return "Starting...";
        }
        return waiting ? "Sent. Next sequence coming..." : "Type the arrows in order. Each right key pays now.";
    }

    private void drawArrows(Graphics2D g, Rectangle box, long nowMs) {
        int total = arrows.length();
        int x = box.x + 16;
        int y = box.y + 66;
        for (int i = 0; i < total; i++) {
            boolean done = i < typed.length();
            boolean wrong = wrongUntilMs > nowMs && i == typed.length();
            g.setColor(BOX);
            g.fillRect(x, y, ARROW_BOX, ARROW_BOX);
            g.setFont(ARROW);
            g.setColor(wrong ? WRONG : done ? GOLD : TEXT);
            String glyph = glyph(arrows.charAt(i));
            FontMetrics fm = g.getFontMetrics();
            g.drawString(glyph, x + (ARROW_BOX - fm.stringWidth(glyph)) / 2, y + ARROW_BOX - 14);
            x += ARROW_BOX + ARROW_GAP;
        }
    }

    private void drawBars(Graphics2D g, Rectangle box, Snapshot s) {
        long shieldLeft = s.activePowers().getOrDefault(PowerType.STREAK_SHIELD, 0L);
        long shieldTotal = (long) Catalog.CONFIG.powers().get(PowerType.STREAK_SHIELD).durationMs();
        bar(g, box, 200, "Streak Shield", shieldLeft, shieldTotal, SHIELD);
        long hourTotal = (long) Catalog.CONFIG.setting("golden_hour_ms");
        bar(g, box, 216, "Golden Hour x2", s.goldenHourLeftMs(), hourTotal, HOUR);
    }

    private static void bar(Graphics2D g, Rectangle box, int y, String label, long left, long total, Color fill) {
        if (left <= 0 || total <= 0) {
            return;
        }
        int width = 200;
        int x = box.x + box.width - width - 16;
        g.setColor(BAR_BACK);
        g.fillRect(x, box.y + y, width, 10);
        g.setColor(fill);
        g.fillRect(x, box.y + y, (int) (width * Math.min(1.0, left / (double) total)), 10);
        g.setColor(TEXT);
        g.drawString(label + "  " + Math.round(left / 1000.0) + " s", x, box.y + y - 3);
    }

    private static String glyph(char arrow) {
        return switch (arrow) {
            case 'U' -> "↑";
            case 'D' -> "↓";
            case 'L' -> "←";
            default -> "→";
        };
    }

    private Message submit(String keys) {
        return Message.of(MessageType.SEQ_SUBMIT, Long.toString(seqId), keys);
    }
}
