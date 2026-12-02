package com.rivalkeeps.shared;

/** What a random drop roll (spec 3.6) produces. GOLD covers both the Coin Pouch and the Gold Vein. */
public enum DropKind {
    NOTHING, GOLD, CHEST, RELIC, MILITIA, BOLT, CRATE,
    /** Free powers that pop up on the lane and are claimed by a click (no cost, no cooldown). */
    POWER_RALLY, POWER_VOLLEY, POWER_REPAIR, POWER_TAR, POWER_STREAK_SHIELD
}
