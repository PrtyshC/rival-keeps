package com.rivalkeeps.client.tutorial;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.rivalkeeps.client.tutorial.TutorialStep.Kind;
import com.rivalkeeps.server.db.SeedConfig;
import com.rivalkeeps.shared.EntityAction;
import com.rivalkeeps.shared.EntityKind;
import com.rivalkeeps.shared.EntityView;
import com.rivalkeeps.shared.GameConfig;
import com.rivalkeeps.shared.Message;
import com.rivalkeeps.shared.MessageType;
import com.rivalkeeps.shared.PowerType;
import com.rivalkeeps.shared.Side;
import com.rivalkeeps.shared.Snapshot;
import com.rivalkeeps.shared.UpgradeType;

/** The script and its texts, walked with made-up snapshots. No match, no threads, no Swing. */
class TutorialScriptTest {

    private final GameConfig config = SeedConfig.get();

    private static Snapshot snap(long elapsed, long gold, List<EntityView> entities,
            Map<UpgradeType, Integer> upgrades, Map<PowerType, Long> cooldowns) {
        return new Snapshot(1, elapsed, false, gold, 0, 3000, 3000, 3000, 3000, entities, cooldowns, upgrades,
                Map.of(), 0, 0, Map.of(), 0);
    }

    private static EntityView mine(EntityKind kind, long id) {
        return new EntityView(id, kind, kind == EntityKind.TROOP ? "MILITIA" : "ARROW_TOWER", Side.A, 150, 10, 10,
                EntityAction.IDLE);
    }

    private static Message answer(boolean ok) {
        return Message.of(MessageType.SEQ_RESULT, ok ? "1" : "0", "1", "15", "OK");
    }

    private void skipTo(TutorialScript script, String id) {
        while (!script.current().id().equals(id)) {
            assertTrue(script.next());
        }
    }

    @Test
    void theOrderStartsWithTheWelcomeAndEndsInFreePlay() {
        List<TutorialStep> steps = TutorialSteps.build(config);
        assertEquals("welcome", steps.get(0).id());
        assertEquals(Kind.FREE, steps.get(steps.size() - 1).kind());
        List<String> ids = steps.stream().map(TutorialStep::id).toList();
        List<String> wanted = List.of("castles", "hud", "gold", "arrows", "type", "streak", "shop", "troops",
                "buy-troop", "watch", "hotkeys", "towers", "build-tower", "sell", "upgrades", "buy-upgrade",
                "powers", "use-power", "meteor", "drops", "overtime", "menu", "loop", "free");
        assertTrue(ids.containsAll(wanted), ids.toString());
        assertTrue(ids.indexOf("type") < ids.indexOf("buy-troop"));
        assertTrue(ids.indexOf("buy-troop") < ids.indexOf("build-tower"));
        assertTrue(ids.indexOf("build-tower") < ids.indexOf("buy-upgrade"));
        assertTrue(ids.indexOf("buy-upgrade") < ids.indexOf("use-power"));
        assertTrue(ids.indexOf("use-power") < ids.indexOf("meteor"));
    }

    @Test
    void everyTextIsShortAndTheNumbersComeFromTheConfig() {
        for (TutorialStep step : TutorialSteps.build(config)) {
            // "1. Click Troops." numbers a click, it does not start a sentence.
            long sentences = step.text().replaceAll("[0-9][.]", "").chars()
                    .filter(c -> c == '.' || c == '!' || c == '?').count();
            assertTrue(sentences <= (step.kind() == Kind.DO ? 5 : 3), step.id() + " has " + sentences + " sentences");
            assertTrue(step.text().length() <= 260, step.id() + " is too long");
        }
        Map<String, Double> settings = new HashMap<>(config.settings());
        settings.put("tutorial_start_gold", 777.0);
        settings.put("chest_gold", 321.0);
        GameConfig changed = new GameConfig(config.troops(), config.towers(), config.upgrades(), config.powers(),
                settings, config.drops());
        String all = TutorialSteps.build(changed).stream().map(TutorialStep::text).reduce("", String::concat);
        assertTrue(all.contains("777") && all.contains("321"));
        assertFalse(TutorialSteps.build(config).stream().map(TutorialStep::text).reduce("", String::concat)
                .contains("777"));
    }

    @Test
    void doStepsFinishOnTheirOwnConditionAndNotBefore() {
        TutorialScript script = new TutorialScript(config);
        script.observe(snap(0, 800, List.of(), Map.of(), Map.of()));
        skipTo(script, "type");
        script.observe(answer(true));
        script.observe(answer(false));
        script.observe(answer(true));
        assertFalse(script.update(), "two right answers are not three");
        script.observe(answer(true));
        assertTrue(script.update());
        assertEquals("streak", script.current().id());

        skipTo(script, "buy-troop");
        assertFalse(script.update());
        script.observe(snap(100, 700, List.of(mine(EntityKind.TROOP, 5)), Map.of(), Map.of()));
        assertTrue(script.update());
        assertEquals("watch", script.current().id());
        assertFalse(script.update());
        script.observe(snap(100 + (long) config.setting("tutorial_watch_ms"), 700, List.of(), Map.of(), Map.of()));
        assertTrue(script.update());

        skipTo(script, "build-tower");
        script.observe(snap(20_000, 700, List.of(mine(EntityKind.BUILDING, 6)), Map.of(), Map.of()));
        assertTrue(script.update());
        skipTo(script, "buy-upgrade");
        script.observe(snap(21_000, 700, List.of(), Map.of(UpgradeType.MASONRY, 1), Map.of()));
        assertTrue(script.update());
        skipTo(script, "use-power");
        script.observe(snap(22_000, 700, List.of(), Map.of(), Map.of(PowerType.STREAK_SHIELD, 90_000L)));
        assertTrue(script.update());
    }

    @Test
    void backOnlyWalksBetweenExplainSteps() {
        TutorialScript script = new TutorialScript(config);
        assertFalse(script.canBack());
        script.next();
        assertTrue(script.canBack());
        assertTrue(script.back());
        assertEquals("welcome", script.current().id());
        skipTo(script, "type");
        assertFalse(script.canBack(), "no way back from a doing step");
        script.next();
        assertFalse(script.canBack(), "and not back into one");
    }

    @Test
    void theFilterAllowsOnlyWhatTheStepTeaches() {
        TutorialScript script = new TutorialScript(config);
        assertFalse(script.filter().test(Message.of(MessageType.BUY_TROOP, "MILITIA")));
        skipTo(script, "type");
        assertTrue(script.filter().test(Message.of(MessageType.SEQ_SUBMIT, "7", "UDL")));
        assertFalse(script.filter().test(Message.of(MessageType.BUY_TROOP, "MILITIA")));
        skipTo(script, "buy-troop");
        assertTrue(script.filter().test(Message.of(MessageType.BUY_TROOP, "MILITIA")));
        assertFalse(script.filter().test(Message.of(MessageType.BUY_TROOP, "SAPPER")), "too dear for a lesson");
        assertFalse(script.filter().test(Message.of(MessageType.BUILD_TOWER, "0", "ARROW_TOWER")));
        skipTo(script, "use-power");
        assertTrue(script.filter().test(Message.of(MessageType.USE_POWER, "STREAK_SHIELD")));
        assertFalse(script.filter().test(Message.of(MessageType.USE_POWER, "METEOR")));
        assertFalse(script.filter().test(Message.of(MessageType.USE_POWER, "RALLY")));
        assertFalse(script.filter().test(Message.of(MessageType.USE_POWER, "nonsense")));
    }

    @Test
    void tipsPointAtTheRightProblem() {
        Snapshot broke = snap(0, 0, List.of(), Map.of(), Map.of());
        assertTrue(TutorialTips.pick(broke, config).contains("arrows"));
        Snapshot rich = snap(0, 500, List.of(), Map.of(), Map.of());
        assertTrue(TutorialTips.pick(rich, config).contains("tower"));
        EntityView enemy = new EntityView(9, EntityKind.TROOP, "MILITIA", Side.B, 300, 10, 10, EntityAction.WALK);
        Snapshot attacked = snap(0, 500, List.of(enemy), Map.of(), Map.of());
        assertTrue(TutorialTips.pick(attacked, config).contains("Enemy troops"));
        Snapshot hurt = new Snapshot(1, 0, false, 500, 0, 600, 3000, 3000, 3000, List.of(), Map.of(), Map.of(),
                Map.of(), 0, 0, Map.of(), 0);
        assertTrue(TutorialTips.pick(hurt, config).contains("danger"));
    }
}
