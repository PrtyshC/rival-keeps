package com.rivalkeeps.client.screens;

import java.awt.Graphics2D;
import java.util.ArrayList;
import java.util.List;

import com.rivalkeeps.client.render.Camera;
import com.rivalkeeps.client.render.EndCard;
import com.rivalkeeps.client.render.Hud;
import com.rivalkeeps.client.render.ItemIcons;
import com.rivalkeeps.client.render.MeteorOverlay;
import com.rivalkeeps.shared.DropKind;
import com.rivalkeeps.shared.Message;
import com.rivalkeeps.shared.Side;
import com.rivalkeeps.shared.Snapshot;

/**
 * The battle screen's game state, apart from drawing and input: the minigame, the clickable items, the
 * meteor, the countdown, the overtime flash, and the end card with its basic stats. GamePanel feeds it the
 * server messages and snapshots. Swing thread only.
 */
public final class BattleState {

    private static final long OVERTIME_FLASH_MS = 3000;

    private final MinigamePanel minigame = new MinigamePanel();
    private final ItemIcons items;
    private final MeteorOverlay meteor = new MeteorOverlay();
    private String countdownText;
    private String endHeadline;
    private List<String> endLines = List.of();
    private long overtimeUntilMs;
    private boolean wasOvertime;
    private int bestStreak;
    private long minigameGold;
    private long elapsedMs;
    private boolean reconnecting;
    private long pausedUntilMs;
    private String opponent = "";
    private int myWinsBefore = -1;
    private int theirWinsBefore;

    public BattleState(Camera camera) {
        this.items = new ItemIcons(camera);
    }

    /** The opponent's name, from MATCH_START. The end card uses it for the head-to-head line. */
    public void opponent(String name) {
        opponent = name;
    }

    /** Handles one server message that the battle screen uses. Other messages are ignored here. */
    public void handle(Message m, Side mySide, long nowMs) {
        List<String> f = m.fields();
        switch (m.type()) {
            case COUNTDOWN -> countdownText = f.get(0);
            case SEQ_NEW -> minigame.onSequence(Long.parseLong(f.get(0)), f.get(1), Long.parseLong(f.get(2)), nowMs);
            case SEQ_RESULT -> {
                long gold = Long.parseLong(f.get(2));
                minigame.onResult("1".equals(f.get(0)), Integer.parseInt(f.get(1)), gold, f.get(3));
                minigameGold += gold;
            }
            case ITEM_SPAWN -> items.spawn(Long.parseLong(f.get(0)), DropKind.valueOf(f.get(1)),
                    Double.parseDouble(f.get(2)), Long.parseLong(f.get(3)), nowMs);
            case ITEM_GONE -> items.gone(Long.parseLong(f.get(0)));
            case EVENT -> event(f, nowMs);
            case MATCH_END -> endMatch(f, mySide);
            case PAUSED -> {
                // Fields: reason, ms left before the absent player forfeits. Sent again every second.
                pausedUntilMs = nowMs + Long.parseLong(f.get(1));
                minigame.pause();
            }
            case RESUMED -> pausedUntilMs = 0;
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

    /** Called for every new snapshot. Feeds the end-card stats and starts the overtime flash. */
    public void onSnapshot(Snapshot s, long nowMs) {
        elapsedMs = s.elapsedMs();
        bestStreak = Math.max(bestStreak, s.myStreak());
        if (s.overtime() && !wasOvertime) {
            overtimeUntilMs = nowMs + OVERTIME_FLASH_MS;
        }
        wasOvertime = s.overtime();
        countdownText = null;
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

    public void drawBattle(Graphics2D g, Camera camera, long nowMs) {
        items.draw(g, nowMs);
        meteor.draw(g, camera, nowMs);
    }

    public void drawMinigame(Graphics2D g, Snapshot s, long nowMs) {
        minigame.draw(g, s, nowMs);
    }

    public void drawEnd(Graphics2D g) {
        if (endHeadline != null) {
            EndCard.draw(g, endLines);
        }
    }

    private void event(List<String> f, long nowMs) {
        switch (f.get(0)) {
            case "METEOR_START" -> meteor.start(Side.valueOf(f.get(1)), Long.parseLong(f.get(2)), nowMs);
            case "METEOR_IMPACT" -> meteor.impact(nowMs);
            default -> {
            }
        }
    }

    private void endMatch(List<String> f, Side mySide) {
        String winner = f.get(0);
        String headline = winner.equals("DRAW") ? "Draw" : winner.equals(mySide.name()) ? "You win" : "You lose";
        endHeadline = headline;
        List<String> lines = new ArrayList<>(List.of(headline,
                "Ended by: " + f.get(1).toLowerCase().replace('_', ' '),
                "Rating: " + ratingChangeText(f.get(2)),
                "Match time: " + Hud.formatClock(elapsedMs),
                "Best streak: " + bestStreak,
                "Minigame gold: " + minigameGold));
        if (myWinsBefore >= 0) {
            // The record was read at match start, so this match is added here.
            int mine = myWinsBefore + (winner.equals(mySide.name()) ? 1 : 0);
            int theirs = theirWinsBefore + (winner.equals(mySide.opponent().name()) ? 1 : 0);
            lines.add("Head-to-head: You " + mine + " - " + theirs + " " + opponent);
        }
        endLines = lines;
    }

    /** "+16", "-16", or "unchanged" for an AI match, which does not move ratings. */
    private static String ratingChangeText(String change) {
        if (change.equals("0")) {
            return "unchanged";
        }
        return change.startsWith("-") ? change : "+" + change;
    }
}
