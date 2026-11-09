package com.rivalkeeps.shared;

import static com.rivalkeeps.shared.DefChecks.require;

/**
 * One power (spec 3.11).
 *
 * oncePerMatch marks METEOR. Such a power has no cooldown, and every other power has one. A duration
 * of 0 means the effect is instant; it ends as soon as it starts. The value's unit depends on the
 * power and is described in the description text until Phase 5 types it.
 */
public record PowerDef(
        PowerType id,
        String name,
        int cost,
        long cooldownMs,
        long durationMs,
        boolean oncePerMatch,
        double value,
        String description) {

    public PowerDef {
        require(cost > 0, id + ": cost must be positive");
        require(durationMs >= 0, id + ": duration must not be negative");
        require(oncePerMatch ? cooldownMs == 0 : cooldownMs > 0,
                id + ": a oncePerMatch power has no cooldown; every other power needs one");
    }
}
