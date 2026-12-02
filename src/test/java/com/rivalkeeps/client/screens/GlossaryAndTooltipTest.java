package com.rivalkeeps.client.screens;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Font;
import java.awt.image.BufferedImage;

import org.junit.jupiter.api.Test;

import com.rivalkeeps.client.render.Hud;
import com.rivalkeeps.client.ui.VolumeRows;
import com.rivalkeeps.shared.Side;

class GlossaryAndTooltipTest {

    @Test
    void glossaryHasFiveNonEmptyTabs() {
        var sections = GlossaryDialog.sections();
        assertEquals(java.util.List.of("Troops", "Towers", "Upgrades", "Items/Drops", "Powers"),
                java.util.List.copyOf(sections.keySet()));
        sections.values().forEach(text -> assertFalse(text.isBlank()));
    }

    @Test
    void wrapKeepsEveryWordAndRespectsWidth() {
        var fm = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB).createGraphics()
                .getFontMetrics(new Font(Font.SANS_SERIF, Font.PLAIN, 16));
        String text = "one two three four five six seven eight nine ten eleven twelve";
        var lines = ShopPainter.wrap(fm, text, 120);
        assertTrue(lines.size() > 1);
        assertEquals(text, String.join(" ", lines));
        lines.forEach(l -> assertTrue(fm.stringWidth(l) <= 120));
    }

    @Test
    void sideAndVolumeText() {
        assertEquals("You are BLUE (left)", Hud.sideText(Side.A));
        assertEquals("You are RED (right)", Hud.sideText(Side.B));
        assertEquals("off", VolumeRows.levelText(0));
        assertEquals("7", VolumeRows.levelText(7));
    }
}
