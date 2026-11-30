package com.rivalkeeps.client.tutorial;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Component;
import java.awt.Rectangle;
import java.awt.event.KeyEvent;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import javax.swing.SwingUtilities;

import org.junit.jupiter.api.Test;

import com.rivalkeeps.client.tutorial.TutorialStep.Kind;
import com.rivalkeeps.server.db.SeedConfig;

/** The overlay on the battle screen: where the box goes, which clicks it keeps, and which keys it eats. */
class TutorialOverlayTest {

    private static void onEdt(Runnable action) throws Exception {
        SwingUtilities.invokeAndWait(action);
    }

    private static KeyEvent press(Component source, int code) {
        return new KeyEvent(source, KeyEvent.KEY_PRESSED, 0, 0, code, KeyEvent.CHAR_UNDEFINED);
    }

    @Test
    void theBoxStaysOnScreenAndClearOfTheSpotlightForEveryStep() throws Exception {
        TutorialOverlay overlay = new TutorialOverlay(() -> { }, () -> { }, () -> { });
        for (TutorialStep step : TutorialSteps.build(SeedConfig.get())) {
            if (step.kind() == Kind.FREE) {
                continue;
            }
            for (int open = -1; open < 4; open++) {
            List<Rectangle> lit = TutorialSpots.of(step.spot(), open);
            onEdt(() -> {
                if (step.kind() == Kind.EXPLAIN) {
                    overlay.explain("Step", step.text(), lit, true);
                } else {
                    overlay.action("Step", step.text(), lit);
                    overlay.hint("You need 300 gold for this. Keep typing arrows to earn it.");
                }
            });
            Rectangle box = overlay.box();
            assertTrue(new Rectangle(0, 0, 1280, 720).contains(box), step.id() + " leaves the window: " + box);
            for (Rectangle r : lit) {
                assertFalse(box.intersects(r), step.id() + " covers its own spotlight");
            }
            assertTrue(lit.stream().allMatch(r -> new Rectangle(0, 0, 1280, 720).contains(r)),
                    step.id() + " spotlight is off screen");
            }
        }
    }

    @Test
    void anExplainStepOwnsEveryClickAndKeyButADoStepOnlyOwnsItsBox() throws Exception {
        AtomicInteger next = new AtomicInteger();
        TutorialOverlay overlay = new TutorialOverlay(next::incrementAndGet, () -> { }, () -> { });
        onEdt(() -> overlay.explain("Step", "Read this.", TutorialSpots.of(TutorialStep.Spot.SHOP), false));
        assertTrue(overlay.contains(10, 700), "a click anywhere is the overlay's");
        KeyEvent up = press(overlay, KeyEvent.VK_UP);
        overlay.getKeyListeners()[0].keyPressed(up);
        assertTrue(up.isConsumed(), "arrows must not reach the game");
        KeyEvent enter = press(overlay, KeyEvent.VK_ENTER);
        overlay.getKeyListeners()[0].keyPressed(enter);
        assertTrue(enter.isConsumed());
        assertTrue(next.get() == 1, "Enter moves to the next step");

        onEdt(() -> overlay.action("Step", "Do this.", TutorialSpots.of(TutorialStep.Spot.SHOP)));
        assertFalse(overlay.contains(10, 700), "clicks fall through to the game");
        assertTrue(overlay.contains(overlay.box().x + 5, overlay.box().y + 5), "but not through the box");
        KeyEvent key = press(overlay, KeyEvent.VK_UP);
        overlay.getKeyListeners()[0].keyPressed(key);
        assertFalse(key.isConsumed(), "keys reach the game while the learner is doing something");
        onEdt(overlay::free);
        assertFalse(overlay.contains(overlay.box().x + 5, overlay.box().y + 5));
    }

    @Test
    void clicksReachTheGameInADoStepAndTheOverlayInAnExplainStep() throws Exception {
        TutorialPanel[] holder = new TutorialPanel[1];
        onEdt(() -> {
            holder[0] = new TutorialPanel(SeedConfig.get(), leave -> { });
            holder[0].setSize(1280, 720);
            holder[0].doLayout();
            holder[0].overlay().explain("Step", "Read.", List.of(), false);
        });
        TutorialPanel panel = holder[0];
        try {
            onEdt(() -> assertSame(panel.overlay(), panel.findComponentAt(900, 600)));
            onEdt(() -> panel.overlay().action("Step", "Do.", TutorialSpots.of(TutorialStep.Spot.SHOP)));
            onEdt(() -> assertSame(panel.game(), panel.findComponentAt(900, 600)));
        } finally {
            onEdt(panel::stop);
        }
    }

    @Test
    void aTabStepLightsTheTabUntilItIsOpenAndThenItsCards() {
        Rectangle tab = TutorialSpots.of(TutorialStep.Spot.TAB_UPGRADES, 0).get(0);
        Rectangle cards = TutorialSpots.of(TutorialStep.Spot.TAB_UPGRADES, 2).get(0);
        assertTrue(tab.contains(com.rivalkeeps.client.screens.ShopBar.tabBounds(2)), "the exact tab");
        assertFalse(tab.intersects(com.rivalkeeps.client.screens.ShopBar.tabBounds(1)));
        assertTrue(cards.contains(com.rivalkeeps.client.screens.ShopBar.itemBounds(0)), "the cards");
        assertFalse(cards.intersects(com.rivalkeeps.client.screens.ShopBar.tabBounds(2)));
        assertTrue(TutorialSpots.of(TutorialStep.Spot.TAB_TOWERS_SLOTS, 1).size() == 2, "cards and slots");
    }

    @Test
    void theDoTextsNameTheClicksInOrder() {
        for (TutorialStep step : TutorialSteps.build(SeedConfig.get())) {
            if (step.id().equals("buy-upgrade")) {
                assertTrue(step.text().contains("1. Click Upgrades. 2. Click any upgrade card."));
            }
            if (step.id().equals("build-tower") || step.id().equals("buy-troop") || step.id().equals("use-power")) {
                assertTrue(step.text().contains("1. Click ") && step.text().contains("2. "), step.id());
            }
        }
    }
}
