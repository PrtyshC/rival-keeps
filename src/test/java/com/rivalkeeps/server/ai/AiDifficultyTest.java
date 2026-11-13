package com.rivalkeeps.server.ai;

import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.rivalkeeps.server.db.SeedConfig;
import com.rivalkeeps.shared.AiLevel;
import com.rivalkeeps.shared.GameConfig;

/** The difficulty numbers come from the seed, exist for every level, and get harder in the right direction. */
class AiDifficultyTest {

    private static final GameConfig CONFIG = SeedConfig.get();
    private static final String[] NUMBERS = {
        "decision_ms", "key_delay_ms", "mistake_percent", "troop_percent", "tower_percent", "power_percent"};

    private static double value(AiLevel level, String name) {
        return CONFIG.setting(level.setting(name));
    }

    @Test
    void everyLevelHasEveryNumberInTheSeed() {
        for (AiLevel level : AiLevel.values()) {
            for (String name : NUMBERS) {
                assertTrue(CONFIG.settings().containsKey(level.setting(name)), level.setting(name));
            }
        }
    }

    @Test
    void percentagesAreZeroToOneHundred() {
        for (AiLevel level : AiLevel.values()) {
            for (String name : NUMBERS) {
                if (name.endsWith("percent")) {
                    double v = value(level, name);
                    assertTrue(v >= 0 && v <= 100, level.setting(name) + " = " + v);
                }
            }
        }
    }

    @Test
    void harderLevelsReactFasterTypeFasterAndMakeFewerMistakes() {
        AiLevel[] levels = AiLevel.values();
        for (int i = 1; i < levels.length; i++) {
            AiLevel easier = levels[i - 1];
            AiLevel harder = levels[i];
            assertTrue(value(harder, "decision_ms") < value(easier, "decision_ms"), harder + " reacts faster");
            assertTrue(value(harder, "key_delay_ms") < value(easier, "key_delay_ms"), harder + " types faster");
            assertTrue(value(harder, "mistake_percent") < value(easier, "mistake_percent"),
                    harder + " makes fewer mistakes");
        }
    }

    @Test
    void harderLevelsSpendMoreOften() {
        AiLevel[] levels = AiLevel.values();
        for (int i = 1; i < levels.length; i++) {
            AiLevel easier = levels[i - 1];
            AiLevel harder = levels[i];
            assertTrue(value(harder, "troop_percent") > value(easier, "troop_percent"), harder + " buys more troops");
            assertTrue(value(harder, "tower_percent") > value(easier, "tower_percent"), harder + " builds more");
            assertTrue(value(harder, "power_percent") > value(easier, "power_percent"), harder + " uses more powers");
        }
    }

    /** Troop purchases per millisecond: a higher chance per round, and rounds that come more often. */
    private static double purchaseRate(AiLevel level) {
        return value(level, "troop_percent") / value(level, "decision_ms");
    }

    /** Characters typed per millisecond. */
    private static double typingRate(AiLevel level) {
        return 1.0 / value(level, "key_delay_ms");
    }

    @Test
    void eachStepUpIsTenToFifteenPercentStronger() {
        AiLevel[] levels = AiLevel.values();
        for (int i = 1; i < levels.length; i++) {
            AiLevel easier = levels[i - 1];
            AiLevel harder = levels[i];
            double buying = purchaseRate(harder) / purchaseRate(easier);
            double typing = typingRate(harder) / typingRate(easier);
            assertTrue(buying >= 1.10 && buying <= 1.15, harder + " buys " + buying + "x " + easier);
            assertTrue(typing >= 1.10 && typing <= 1.15, harder + " types " + typing + "x " + easier);
        }
    }
}
