package com.rivalkeeps.client.render;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.rivalkeeps.shared.EntityAction;
import com.rivalkeeps.shared.EntityKind;
import com.rivalkeeps.shared.EntityView;
import com.rivalkeeps.shared.Side;
import com.rivalkeeps.shared.Snapshot;

/** The client-only effects (spec Phase 12): the particle pool, projectiles, shake, panels and icons. */
class EffectsTest {

    @TempDir
    Path noArt;

    @Test
    void theParticlePoolNeverGrowsPastItsSize() {
        Particles particles = new Particles();
        particles.burst(100, 100, 250, Color.WHITE, 100, 1.0, 0);
        assertEquals(250, particles.alive());
        particles.burst(100, 100, 250, Color.WHITE, 100, 1.0, 0);
        assertEquals(300, particles.alive(), "the pool holds 300; the rest are dropped");
    }

    @Test
    void deadParticlesFreeTheirSlotsForNewOnes() {
        Particles particles = new Particles();
        particles.burst(0, 0, 300, Color.WHITE, 100, 0.5, 0);
        particles.update(0.6);
        assertEquals(0, particles.alive());
        particles.burst(0, 0, 40, Color.WHITE, 100, 0.5, 0);
        assertEquals(40, particles.alive());
    }

    @Test
    void aShotFliesForItsFlightTimeAndThenLands() {
        Projectiles shots = new Projectiles(new Sprites(noArt, new AssetLoader()));
        shots.fire(Projectiles.Style.ARROW, 100, 200, 300, 220, 1000);
        assertTrue(shots.land(1100).isEmpty(), "still in the air after 100 ms");
        assertEquals(1, shots.inFlight());
        List<Projectiles.Landed> landed = shots.land(1300);
        assertEquals(1, landed.size());
        assertEquals(300, landed.get(0).x());
        assertEquals(0, shots.inFlight());
    }

    @Test
    void eachShooterGetsItsOwnKindOfShot() {
        assertEquals(Projectiles.Style.BOLT, Projectiles.Style.of("BALLISTA"));
        assertEquals(Projectiles.Style.FIRE, Projectiles.Style.of("FIRE_POT"));
        assertEquals(Projectiles.Style.ARROW, Projectiles.Style.of("ARCHER"));
        assertEquals(Projectiles.Style.ARROW, Projectiles.Style.of("ARROW_TOWER"));
    }

    @Test
    void aShakeDiesAwayAndAWeakerOneDoesNotReplaceAStrongerOne() {
        ScreenFx screen = new ScreenFx();
        assertEquals(0, screen.offsetX(5000));
        screen.shake(20, 1000);
        screen.shake(3, 1010);
        int strongest = 0;
        for (long t = 1010; t < 1100; t++) {
            strongest = Math.max(strongest, Math.abs(screen.offsetX(t)));
        }
        assertTrue(strongest > 10, "the strong shake is still running, was " + strongest);
        assertEquals(0, screen.offsetX(1500));
        assertEquals(0, screen.offsetY(1500));
    }

    @Test
    void aPanelSheetIsCutIntoNinePiecesAndStretchedToAnySize() {
        // Three 10 px pieces per row and column, with 5 px gaps, like the pack's sheets.
        BufferedImage sheet = new BufferedImage(40, 40, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = sheet.createGraphics();
        g.setColor(Color.RED);
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 3; col++) {
                g.fillRect(col * 15, row * 15, 10, 10);
            }
        }
        g.dispose();
        BufferedImage panel = NineSlice.of(sheet).render(200, 90, 1.0);
        assertEquals(200, panel.getWidth());
        assertEquals(90, panel.getHeight());
        for (int[] at : new int[][] {{0, 0}, {199, 89}, {100, 45}, {100, 0}, {0, 45}}) {
            assertEquals(Color.RED.getRGB(), panel.getRGB(at[0], at[1]), "filled at " + at[0] + "," + at[1]);
        }
        assertThrows(IllegalArgumentException.class,
                () -> NineSlice.of(new BufferedImage(8, 8, BufferedImage.TYPE_INT_ARGB)));
    }

    @Test
    void anIconIsTrimmedToItsVisiblePixels() {
        BufferedImage img = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setColor(Color.BLUE);
        g.fillRect(20, 10, 8, 30);
        g.dispose();
        BufferedImage trimmed = Icons.trim(img);
        assertEquals(8, trimmed.getWidth());
        assertEquals(30, trimmed.getHeight());
    }

    @Test
    void aCastleBelowThirtyPercentTurnsTheDangerWarningOn() {
        BattleFx fx = new BattleFx(new Sprites(noArt, new AssetLoader()), new Camera(0, 1280));
        fx.onSnapshot(snapshot(3000, List.of()), Side.A, 0);
        assertFalse(fx.screen().inDanger());
        fx.onSnapshot(snapshot(800, List.of()), Side.A, 50);
        assertTrue(fx.screen().inDanger());
        fx.onSnapshot(snapshot(800, List.of()), Side.B, 100);
        assertFalse(fx.screen().inDanger(), "side B's own castle is still whole");
    }

    @Test
    void aGoldDropEventBecomesFloatingText() {
        BattleFx fx = new BattleFx(new Sprites(noArt, new AssetLoader()), new Camera(0, 1280));
        fx.onEvent(List.of("DROP", "500", "28"), Side.A, 0);
        fx.onEvent(List.of("SHOT", "150", "400", "ARROW_TOWER", "0"), Side.A, 0);
        fx.onEvent(List.of("SOMETHING_NEW", "1"), Side.A, 0);
        assertEquals(1, fx.texts().count(), "an unknown event is ignored, not an error");
    }

    @Test
    void effectsDrawWithoutTheArtPack() {
        BattleFx fx = new BattleFx(new Sprites(noArt, new AssetLoader()), new Camera(0, 1280));
        EntityView troop = new EntityView(7, EntityKind.TROOP, "FOOTMAN", Side.B, 500, 100, 200, EntityAction.WALK);
        fx.onSnapshot(snapshot(3000, List.of(troop)), Side.A, 0);
        fx.onSnapshot(snapshot(2900, List.of()), Side.A, 50);
        for (String[] event : new String[][] {{"EXPLODE", "500"}, {"LIGHTNING", "400"}, {"SABOTAGE", "650"},
            {"BONUS", "GOLD", "25"}, {"POWER_USED", "A", "VOLLEY"}, {"POWER_USED", "B", "TAR"},
            {"POWER_USED", "A", "REPAIR"}, {"POWER_USED", "B", "RALLY"}}) {
            fx.onEvent(List.of(event), Side.A, 60);
        }
        BufferedImage img = new BufferedImage(1280, 720, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        fx.update(100);
        fx.drawUnder(g, 100);
        fx.drawOver(g, 100);
        fx.screen().draw(g, 100);
        g.dispose();
    }

    private static Snapshot snapshot(int castleA, List<EntityView> entities) {
        return new Snapshot(1, 1000, false, 0, 0, castleA, 3000, 3000, 3000, entities, Map.of(), Map.of(),
                Map.of(), 0, 0, Map.of(), 0L);
    }
}
