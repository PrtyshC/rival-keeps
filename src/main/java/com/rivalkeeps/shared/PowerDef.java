package com.rivalkeeps.shared;

/**
 * One power (spec 3.11). Durations are 0 for instant powers, and cooldowns are 0 for METEOR,
 * which is bought once per match. value means the effect size; its unit is in the description.
 */
public record PowerDef(
        PowerType id,
        String name,
        int cost,
        long cooldownMs,
        long durationMs,
        double value,
        String description) {
}
