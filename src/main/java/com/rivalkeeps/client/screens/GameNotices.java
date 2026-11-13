package com.rivalkeeps.client.screens;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;

import com.rivalkeeps.client.Catalog;
import com.rivalkeeps.client.ClientMain;
import com.rivalkeeps.client.audio.Sound;
import com.rivalkeeps.client.render.ScreenLayout;
import com.rivalkeeps.client.render.Theme;

/**
 * The short messages the battle screen shows the player: the waiting screen before the first snapshot, the
 * server's refusals ("Not enough gold."), and the warning that a silent player is about to forfeit. Kept
 * apart from GamePanel so that class only wires input to output. Swing thread only.
 */
final class GameNotices {

    private static final long ERROR_SHOW_MS = 2000;
    /** The "are you still there?" warning starts this long before the server would forfeit an idle player. */
    private static final long AFK_WARNING_MS = 20_000;

    private String errorText;
    private long errorUntilMs;
    private long lastInputMs;
    private long lastAfkTickMs;

    /** The player did something, or the match (re)started, so the idle clock starts again. */
    void active(long nowMs) {
        lastInputMs = nowMs;
    }

    /** Shows a refusal from the server for a moment. "not enough gold" becomes "Not enough gold." */
    void refuse(String text, long nowMs) {
        errorText = sentence(text);
        errorUntilMs = nowMs + ERROR_SHOW_MS;
        Sound.play("deny");
    }

    static String sentence(String text) {
        return text.isEmpty() ? text : Character.toUpperCase(text.charAt(0)) + text.substring(1) + ".";
    }

    /** How long until the server forfeits this player for being silent, or -1 before the match runs. */
    long afkLeftMs(long nowMs) {
        return lastInputMs == 0 ? -1 : (long) Catalog.CONFIG.setting("afk_ms") - (nowMs - lastInputMs);
    }

    static void drawWaiting(Graphics2D g, BufferedImage background, boolean matched) {
        g.drawImage(background, 0, 0, null);
        g.setColor(Theme.SHADE);
        g.fillRect(0, 0, ClientMain.WIDTH, ClientMain.HEIGHT);
        int cx = ClientMain.WIDTH / 2;
        Theme.ribbon(g, Theme.Ribbon.BLUE, cx - 260, ClientMain.HEIGHT / 2 - 40, 520, 76);
        String text = matched ? "Loading the battle..." : "Waiting for an opponent...";
        Theme.centered(g, text, cx, ClientMain.HEIGHT / 2 + 8, Theme.font(26), Theme.TEXT);
    }

    /** Draws the refusal and, when quiet is false, the idle warning with a tick each second. */
    void draw(Graphics2D g, boolean quiet, long nowMs) {
        int cx = ScreenLayout.BATTLE.x + ScreenLayout.BATTLE.width / 2;
        if (errorText != null && nowMs < errorUntilMs) {
            Theme.centered(g, errorText, cx, ScreenLayout.BATTLE.y + ScreenLayout.BATTLE.height - 14,
                    Theme.font(20), Theme.DANGER);
        }
        long left = afkLeftMs(nowMs);
        if (quiet || left < 0 || left > AFK_WARNING_MS) {
            return;
        }
        long seconds = Math.max(0, (left + 999) / 1000);
        Theme.centered(g, "Still there? Do something, or you forfeit in " + seconds + " s", cx,
                ScreenLayout.BATTLE.y + 96, Theme.font(22), Theme.DANGER);
        if (nowMs - lastAfkTickMs >= 1000) {
            lastAfkTickMs = nowMs;
            Sound.play("tick");
        }
    }
}
