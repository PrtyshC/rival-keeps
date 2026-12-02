package com.rivalkeeps.client.screens;

import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.List;

import com.rivalkeeps.client.ClientMain;
import com.rivalkeeps.client.audio.Sound;
import com.rivalkeeps.client.render.Theme;
import com.rivalkeeps.client.ui.VolumeRows;

/**
 * The boxes that open over the battle: the Esc menu (sound and music volume, surrender) and the yes-or-no
 * questions (Meteor, sell a building, surrender). They are drawn inside the game panel in the same paper
 * and ribbon as everything else, and the match keeps running behind them, because the server does not stop
 * for a menu. While one is open it takes every click and key. Swing thread only.
 */
final class GameMenu {

    private record Button(Rectangle bounds, String label, boolean red, Runnable action) {
    }

    private static final int W = 440;
    private static final int CX = ClientMain.WIDTH / 2;

    private final List<Button> buttons = new ArrayList<>();
    private boolean open;
    private String title = "";
    private String question;
    private Runnable onYes;
    private Runnable onSurrender = () -> { };
    private Runnable onGlossary = () -> { };
    private int top;
    private int height;

    /** What "Surrender" in the menu does once the player has confirmed it. */
    void onSurrender(Runnable action) {
        onSurrender = action;
    }

    /** What "Glossary" in the menu does. The match is not paused: the server keeps simulating behind it. */
    void onGlossary(Runnable action) {
        onGlossary = action;
    }

    boolean isOpen() {
        return open;
    }

    /** Opens the Esc menu, or closes whatever box is open. */
    void toggle() {
        if (open) {
            close();
        } else {
            showMenu();
        }
    }

    void close() {
        open = false;
        Sound.play("click");
    }

    /** Asks a yes-or-no question. onYes runs only if the player says yes. */
    void ask(String heading, String text, Runnable yes) {
        open = true;
        title = heading;
        question = text;
        onYes = yes;
        height = 190;
        top = (ClientMain.HEIGHT - height) / 2;
        buttons.clear();
        buttons.add(new Button(new Rectangle(CX - 170, top + 118, 150, 46), "Yes", true, this::answerYes));
        buttons.add(new Button(new Rectangle(CX + 20, top + 118, 150, 46), "No", false, this::close));
        Sound.play("challenge");
    }

    private void showMenu() {
        open = true;
        title = "Menu";
        question = null;
        height = 386;
        top = (ClientMain.HEIGHT - height) / 2;
        buttons.clear();
        volumeRow(top + 70, false);
        volumeRow(top + 130, true);
        buttons.add(new Button(new Rectangle(CX - 170, top + 200, 340, 46), "Back to the battle", false,
                this::close));
        buttons.add(new Button(new Rectangle(CX - 170, top + 256, 340, 46), "Glossary", false,
                () -> onGlossary.run()));
        buttons.add(new Button(new Rectangle(CX - 170, top + 312, 340, 46), "Surrender", true,
                () -> ask("Surrender", "Give up this match? The other lord wins.", onSurrender)));
        Sound.play("click");
    }

    private void volumeRow(int y, boolean music) {
        buttons.add(new Button(new Rectangle(CX + 10, y, 46, 42), "-", false, () -> VolumeRows.change(music, -1)));
        buttons.add(new Button(new Rectangle(CX + 140, y, 46, 42), "+", false, () -> VolumeRows.change(music, 1)));
    }

    private void answerYes() {
        Runnable action = onYes;
        open = false;
        if (action != null) {
            action.run();
        }
    }

    /** A click while a box is open. Clicks outside the buttons do nothing, so a stray click cannot surrender. */
    void click(int x, int y) {
        for (Button button : List.copyOf(buttons)) {
            if (button.bounds().contains(x, y)) {
                button.action().run();
                return;
            }
        }
    }

    /** Enter answers yes to a question. In the menu it does nothing, so Enter can never surrender by itself. */
    void enter() {
        if (open && question != null) {
            answerYes();
        }
    }

    void draw(Graphics2D g) {
        if (!open) {
            return;
        }
        g.setColor(Theme.SHADE);
        g.fillRect(0, 0, ClientMain.WIDTH, ClientMain.HEIGHT);
        Theme.panel(g, Theme.Panel.PAPER, CX - W / 2, top, W, height, 0.6);
        Theme.ribbon(g, Theme.Ribbon.BLUE, CX - W / 2 - 24, top - 26, W + 48, 70);
        Theme.centered(g, title, CX, top + 20, Theme.font(28), Theme.TEXT);
        if (question != null) {
            g.setFont(Theme.font(17));
            g.setColor(Theme.INK);
            g.drawString(question, CX - g.getFontMetrics().stringWidth(question) / 2, top + 88);
        } else {
            drawVolume(g, "Sound", Sound.effectsLevel(), top + 70);
            drawVolume(g, "Music", Sound.musicLevel(), top + 130);
        }
        for (Button button : buttons) {
            Rectangle r = button.bounds();
            Theme.panel(g, button.red() ? Theme.Panel.BUTTON_RED : Theme.Panel.BUTTON, r.x, r.y, r.width, r.height,
                    0.35);
            Theme.centered(g, button.label(), r.x + r.width / 2, r.y + r.height / 2 + 4, Theme.font(20), Theme.TEXT);
        }
    }

    private static void drawVolume(Graphics2D g, String label, int level, int y) {
        g.setFont(Theme.font(20));
        g.setColor(Theme.INK);
        g.drawString(label, CX - 180, y + 29);
        Theme.centered(g, VolumeRows.levelText(level), CX + 98, y + 29, Theme.font(22), Theme.GOLD);
    }
}
