package com.rivalkeeps.client.screens;

import java.awt.Color;
import java.awt.Graphics2D;
import java.util.ArrayList;
import java.util.List;

import com.rivalkeeps.client.audio.Sound;
import com.rivalkeeps.client.render.BattleFx;
import com.rivalkeeps.client.render.Camera;
import com.rivalkeeps.client.render.EndCard;
import com.rivalkeeps.client.render.Hud;
import com.rivalkeeps.client.render.ItemIcons;
import com.rivalkeeps.client.render.MeteorOverlay;
import com.rivalkeeps.client.render.ScreenLayout;
import com.rivalkeeps.client.render.Theme;
import com.rivalkeeps.shared.DropKind;
import com.rivalkeeps.shared.Message;
import com.rivalkeeps.shared.Side;
import com.rivalkeeps.shared.Snapshot;

/**
 * The battle screen's game state, apart from drawing and input: the minigame, the clickable items, the
 * meteor, the effects, the countdown, the overtime flash, the pause banner, and the end card with its
 * stats. It also decides which music plays and when the big one-off sounds fire. GamePanel feeds it the
 * server messages and snapshots. Swing thread only.
 */
public final class BattleState {

    private static final long OVERTIME_FLASH_MS = 3000;
    private static final long HEARTBEAT_MS = 850;

    private final Camera camera;
    private final MinigamePanel minigame = new MinigamePanel();
    private final ItemIcons items;
    private final MeteorOverlay meteor = new MeteorOverlay();
    private final BattleFx fx;
    private String countdownText;
    private String endHeadline;
    private Theme.Ribbon endRibbon = Theme.Ribbon.BLACK;
    private List<String> endLines = List.of();
    private long endedAtMs;
    private long overtimeUntilMs;
    private boolean wasOvertime;
    private boolean running;
    private int bestStreak;
    private long minigameGold;
    private long elapsedMs;
    private boolean reconnecting;
    private long pausedUntilMs;
    private long lastHeartbeatMs;
    private String opponent = "";
    private int myWinsBefore = -1;
    private int theirWinsBefore;

    public BattleState(Camera camera) {
        this.camera = camera;
        this.items = new ItemIcons(camera);
        this.fx = new BattleFx(Theme.art(), camera);
    }

    /** The opponent's name, from MATCH_START. The end card uses it for the head-to-head line. */
    public void opponent(String name) {
        opponent = name;
    }

    public String opponent() {
        return opponent;
    }

    /** Handles one server message that the battle screen uses. Other messages are ignored here. */
    public void handle(Message m, Side mySide, long nowMs) {
        List<String> f = m.fields();
        switch (m.type()) {
            case COUNTDOWN -> {
                countdownText = f.get(0);
                Sound.play("countdown");
            }
            case SEQ_NEW -> minigame.onSequence(Long.parseLong(f.get(0)), f.get(1), Long.parseLong(f.get(2)), nowMs);
            case SEQ_RESULT -> {
                long gold = Long.parseLong(f.get(2));
                minigame.onResult("1".equals(f.get(0)), Integer.parseInt(f.get(1)), gold, f.get(3), nowMs);
                minigameGold += gold;
            }
            case ITEM_SPAWN -> items.spawn(Long.parseLong(f.get(0)), DropKind.valueOf(f.get(1)),
                    Double.parseDouble(f.get(2)), Long.parseLong(f.get(3)), nowMs);
            case ITEM_GONE -> itemGone(Long.parseLong(f.get(0)), f.get(1), mySide, nowMs);
            case EVENT -> event(f, mySide, nowMs);
            case MATCH_END -> endMatch(f, mySide, nowMs);
            case PAUSED -> {
                // The tutorial pauses between lessons. Only the arrow box needs to know, so no banner.
                if (f.get(0).equals("LESSON")) {
                    minigame.pause();
                    return;
                }
                // Fields: reason, ms left before the absent player forfeits. Sent again every second.
                if (pausedUntilMs == 0) {
                    Sound.play("pause");
                }
                pausedUntilMs = nowMs + Long.parseLong(f.get(1));
                minigame.pause();
            }
            case RESUMED -> {
                pausedUntilMs = 0;
                Sound.play("resume");
            }
            case STATS -> {
                if (f.get(0).equals(opponent)) {
                    myWinsBefore = Integer.parseInt(f.get(7));
                    theirWinsBefore = Integer.parseInt(f.get(8));
                }
            }
            default -> {
            }
        }
    }

    /** Called for every new snapshot. Feeds the end-card stats, the effects, and the overtime switch. */
    public void onSnapshot(Snapshot s, Side mySide, long nowMs) {
        elapsedMs = s.elapsedMs();
        bestStreak = Math.max(bestStreak, s.myStreak());
        if (!running) {
            running = true;
            Sound.play("countdown_go");
            Sound.music(s.overtime() ? "overtime" : "battle");
        }
        if (s.overtime() && !wasOvertime) {
            overtimeUntilMs = nowMs + OVERTIME_FLASH_MS;
            // Faster music and a horn: from here on every coin is doubled and the match must end soon.
            Sound.play("horn_overtime");
            Sound.music("overtime");
        }
        wasOvertime = s.overtime();
        countdownText = null;
        if (mySide != null) {
            fx.onSnapshot(s, mySide, nowMs);
        }
    }

    /** The connection dropped and is being re-made. A new battle screen replaces this one when it is back. */
    public void reconnecting() {
        reconnecting = true;
        minigame.pause();
    }

    /** The key for one arrow (U, D, L or R). Returns the SEQ_SUBMIT to send, or null. */
    public Message arrow(char arrow, long nowMs) {
        return minigame.press(arrow, nowMs);
    }

    /** The item under a click on the battle view, or -1. */
    public long claimAt(int x, int y, long nowMs) {
        return items.claimAt(x, y, nowMs);
    }

    public boolean isEnded() {
        return endHeadline != null;
    }

    /** True while the match stands still: paused for a dropped player, or this client is reconnecting. */
    public boolean isPaused() {
        return reconnecting || pausedUntilMs > 0;
    }

    /** The big text over the battle view: the countdown or the overtime flash. The end card has its own. */
    public Hud.Banner banner(long nowMs) {
        if (endHeadline != null) {
            return null;
        }
        if (reconnecting) {
            return new Hud.Banner("Reconnecting...", true);
        }
        if (pausedUntilMs > 0) {
            long seconds = Math.max(0, (pausedUntilMs - nowMs + 999) / 1000);
            return new Hud.Banner("Paused: a player dropped (" + seconds + " s)", true);
        }
        if (countdownText != null) {
            return new Hud.Banner(countdownText, false);
        }
        return nowMs < overtimeUntilMs ? new Hud.Banner("OVERTIME", false) : null;
    }

    /** Advances the effects and the low-castle heartbeat. Call once per frame, before drawing. */
    public void update(long nowMs) {
        fx.update(nowMs);
        if (fx.screen().inDanger() && endHeadline == null && nowMs - lastHeartbeatMs > HEARTBEAT_MS) {
            lastHeartbeatMs = nowMs;
            Sound.play("heartbeat");
        }
    }

    /** The sideways and up-down offset of a screen shake, for the battle layer. */
    public int shakeX(long nowMs) {
        return fx.screen().offsetX(nowMs);
    }

    public int shakeY(long nowMs) {
        return fx.screen().offsetY(nowMs);
    }

    /** Effects on the ground, drawn before the troops. */
    public void drawUnder(Graphics2D g, long nowMs) {
        fx.drawUnder(g, nowMs);
    }

    /** Effects in the air, the clickable items and the meteor, drawn after the troops. */
    public void drawOver(Graphics2D g, long nowMs) {
        fx.drawOver(g, nowMs);
        items.draw(g, nowMs);
        meteor.draw(g, camera, nowMs);
    }

    /** Flashes and the low-castle warning, drawn over the whole battle view without the shake. */
    public void drawScreen(Graphics2D g, long nowMs) {
        fx.screen().draw(g, nowMs);
    }

    public void drawMinigame(Graphics2D g, Snapshot s, long nowMs) {
        minigame.draw(g, s, nowMs);
    }

    public void drawEnd(Graphics2D g, long nowMs) {
        if (endHeadline != null) {
            EndCard.draw(g, endLines, endRibbon, nowMs - endedAtMs);
        }
    }

    /** A claimed item pays off with a word and a sound where it lay. An expired one just goes. */
    private void itemGone(long id, String reason, Side mySide, long nowMs) {
        DropKind kind = items.kindOf(id);
        items.gone(id);
        if (kind == null || !reason.equals("CLAIMED") || mySide == null) {
            return;
        }
        double x = camera.screenX(mySide == Side.A ? 250 : 750);
        String word = switch (kind) {
            case RELIC -> "GOLDEN HOUR!";
            case CRATE -> "SABOTAGE!";
            case POWER_RALLY, POWER_VOLLEY, POWER_REPAIR, POWER_TAR, POWER_STREAK_SHIELD -> "POWER!";
            case NOTHING, GOLD, CHEST, MILITIA, BOLT -> "CHEST!";
        };
        fx.texts().add(word, x, ScreenLayout.LANE_Y - 80, Theme.GOLD, 28, nowMs);
        Sound.play(kind == DropKind.RELIC ? "golden_hour" : "chest");
    }

    private void event(List<String> f, Side mySide, long nowMs) {
        switch (f.get(0)) {
            case "METEOR_START" -> {
                meteor.start(Side.valueOf(f.get(1)), Long.parseLong(f.get(2)), nowMs);
                Sound.play("meteor_warning");
            }
            case "METEOR_IMPACT" -> {
                if (meteor.isFalling()) {
                    fx.onEvent(List.of("EXPLODE", f.get(1).equals("A") ? "20" : "980"), mySide, nowMs);
                }
                meteor.impact();
                fx.screen().shake(24, nowMs);
                fx.screen().flash(new Color(255, 240, 200, 230), 900, nowMs);
                Sound.play("meteor_impact");
            }
            default -> fx.onEvent(f, mySide, nowMs);
        }
    }

    private void endMatch(List<String> f, Side mySide, long nowMs) {
        String winner = f.get(0);
        boolean won = winner.equals(mySide.name());
        boolean draw = winner.equals("DRAW");
        endHeadline = draw ? "Draw" : won ? "Victory!" : "Defeat";
        endRibbon = draw ? Theme.Ribbon.PURPLE : won ? Theme.Ribbon.YELLOW : Theme.Ribbon.BLACK;
        endedAtMs = nowMs;
        // A meteor still in the sky when the match ends some other way never lands.
        meteor.impact();
        minigame.finish();
        fx.screen().danger(false);
        Sound.musicOnce(won ? "victory" : "defeat");
        List<String> lines = new ArrayList<>(List.of(endHeadline,
                "Ended by: " + endReasonText(f.get(1)),
                "Rating: " + ratingChangeText(f.get(2)),
                "Match time: " + Hud.formatClock(elapsedMs),
                "Best streak: " + bestStreak,
                "Minigame gold: " + minigameGold));
        if (myWinsBefore >= 0) {
            // The record was read at match start, so this match is added here.
            int mine = myWinsBefore + (won ? 1 : 0);
            int theirs = theirWinsBefore + (!won && !draw ? 1 : 0);
            lines.add("Head-to-head: You " + mine + " - " + theirs + " " + opponent);
        }
        endLines = lines;
    }

    /** The server's end reason in plain words. */
    static String endReasonText(String reason) {
        return switch (reason) {
            case "CASTLE" -> "a castle fell";
            case "METEOR" -> "meteor strike";
            case "SURRENDER" -> "surrender";
            case "DISCONNECT" -> "a player left";
            case "AFK" -> "a player stopped playing";
            case "CANCELLED" -> "the match never started";
            default -> reason.toLowerCase().replace('_', ' ');
        };
    }

    /** "+16", "-16", or "unchanged" for an AI match, which does not move ratings. */
    private static String ratingChangeText(String change) {
        if (change.equals("0")) {
            return "unchanged";
        }
        return change.startsWith("-") ? change : "+" + change;
    }
}
