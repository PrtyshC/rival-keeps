package com.rivalkeeps.client.tutorial;

import java.util.HashMap;
import java.util.Map;

import com.rivalkeeps.shared.GameConfig;
import com.rivalkeeps.shared.Snapshot;

/**
 * Builds the two game-number sets the tutorial plays on. Both are copies of the shared config with some
 * settings swapped for their tutorial_* partners from the seed, so the shared config is never touched and a
 * normal match never sees a tutorial number. Pure data work; any thread.
 */
final class TutorialConfig {

    private static final String[] AI_NUMBERS = {"decision_ms", "key_delay_ms", "mistake_percent", "troop_percent",
            "tower_percent", "power_percent"};

    private TutorialConfig() {
    }

    /** The lessons: gold to spend, a castle too big to fall by accident, no overtime, no AFK, slow timers. */
    static GameConfig lesson(GameConfig base) {
        Map<String, String> swaps = common();
        swaps.put("start_gold", "tutorial_start_gold");
        swaps.put("castle_hp", "tutorial_lesson_castle_hp");
        swaps.put("overtime_start_ms", "tutorial_lesson_overtime_ms");
        return derive(base, swaps);
    }

    /** Free play: a normal castle, a small purse, and the Easy numbers replaced by gentler ones. */
    static GameConfig freePlay(GameConfig base) {
        Map<String, String> swaps = common();
        swaps.put("start_gold", "tutorial_free_start_gold");
        for (String name : AI_NUMBERS) {
            swaps.put("ai_easy_" + name, "tutorial_ai_" + name);
        }
        return derive(base, swaps);
    }

    private static Map<String, String> common() {
        Map<String, String> swaps = new HashMap<>();
        swaps.put("afk_ms", "tutorial_afk_ms");
        swaps.put("sequence_ms_per_key", "tutorial_sequence_ms_per_key");
        swaps.put("sequence_min_ms", "tutorial_sequence_min_ms");
        return swaps;
    }

    /** The same snapshot with both castles' HP multiplied by factor, so a lesson castle reads as a real one. */
    static Snapshot scaleCastles(Snapshot s, double factor) {
        return new Snapshot(s.tick(), s.elapsedMs(), s.overtime(), s.myGold(), s.myStreak(),
                scaled(s.castleAHp(), factor), scaled(s.castleAMax(), factor), scaled(s.castleBHp(), factor),
                scaled(s.castleBMax(), factor), s.entities(), s.cooldowns(), s.upgradesA(), s.upgradesB(),
                s.queueA(), s.queueB(), s.activePowers(), s.goldenHourLeftMs());
    }

    /** A living castle never rounds down to 0, which would look like a dead one. */
    private static int scaled(int hp, double factor) {
        return hp > 0 ? Math.max(1, (int) Math.round(hp * factor)) : 0;
    }

    /** A new config whose setting for each key is the base value of the key it maps to. */
    private static GameConfig derive(GameConfig base, Map<String, String> swaps) {
        Map<String, Double> settings = new HashMap<>(base.settings());
        swaps.forEach((target, source) -> settings.put(target, base.setting(source)));
        return new GameConfig(base.troops(), base.towers(), base.upgrades(), base.powers(), settings,
                base.drops());
    }
}
