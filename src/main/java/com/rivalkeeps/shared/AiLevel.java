package com.rivalkeeps.shared;

import java.util.Locale;

/**
 * How hard the computer opponent plays. Shared, so the lobby offers exactly the levels the server accepts.
 * Each level's numbers live in the seed as ai_&lt;level&gt;_&lt;name&gt; settings, so balance is a data change.
 */
public enum AiLevel {
    EASY, MEDIUM, HARD, VERY_HARD;

    /** The settings key for one of this level's numbers, for example ai_easy_decision_ms. */
    public String setting(String name) {
        return "ai_" + name().toLowerCase(Locale.ROOT) + "_" + name;
    }

    /** The words shown in the lobby and on the opponent's name. */
    public String label() {
        return switch (this) {
            case EASY -> "Easy";
            case MEDIUM -> "Medium";
            case HARD -> "Hard";
            case VERY_HARD -> "Very hard";
        };
    }
}
