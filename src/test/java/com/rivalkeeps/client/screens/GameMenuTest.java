package com.rivalkeeps.client.screens;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;

import org.junit.jupiter.api.Test;

import com.rivalkeeps.client.ClientMain;
import com.rivalkeeps.client.audio.Sound;

/** The Esc menu and the yes-or-no boxes: nothing drastic happens without a deliberate yes. */
class GameMenuTest {

    private static final int CX = ClientMain.WIDTH / 2;
    private static final int CY = ClientMain.HEIGHT / 2;

    @Test
    void yesRunsTheActionAndNoDoesNot() {
        GameMenu menu = new GameMenu();
        int[] ran = {0};
        menu.ask("Sell", "Sell this building?", () -> ran[0]++);
        assertTrue(menu.isOpen());
        menu.click(CX + 90, CY + 46);
        assertEquals(0, ran[0], "No closes the box without running anything");
        assertFalse(menu.isOpen());

        menu.ask("Sell", "Sell this building?", () -> ran[0]++);
        menu.click(CX - 90, CY + 46);
        assertEquals(1, ran[0]);
        assertFalse(menu.isOpen());
    }

    @Test
    void enterAnswersAQuestionButNeverSurrendersFromTheMenu() {
        GameMenu menu = new GameMenu();
        int[] surrendered = {0};
        menu.onSurrender(() -> surrendered[0]++);
        menu.toggle();
        menu.enter();
        assertEquals(0, surrendered[0], "Enter does nothing in the plain menu");

        // Surrender is the last button of the menu. It asks first; only the Yes after it surrenders.
        menu.click(CX, CY + 114);
        assertEquals(0, surrendered[0]);
        assertTrue(menu.isOpen(), "the question is now open");
        menu.enter();
        assertEquals(1, surrendered[0]);
    }

    @Test
    void aClickOutsideTheButtonsDoesNothingAndEscCloses() {
        GameMenu menu = new GameMenu();
        int[] ran = {0};
        menu.ask("Meteor", "Spend the gold?", () -> ran[0]++);
        menu.click(5, 5);
        assertTrue(menu.isOpen());
        menu.toggle();
        assertFalse(menu.isOpen());
        assertEquals(0, ran[0]);
    }

    @Test
    void theMenuDrawsAndVolumeStaysInRange() {
        GameMenu menu = new GameMenu();
        menu.toggle();
        BufferedImage img = new BufferedImage(1280, 720, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        menu.draw(g);
        g.dispose();
        int before = Sound.musicLevel();
        for (int i = 0; i < 30; i++) {
            menu.click(CX + 163, CY - 14);
        }
        assertEquals(10, Sound.musicLevel(), "the + button stops at 10");
        Sound.musicLevel(before);
    }
}
