package com.rivalkeeps.server.sim;

import com.rivalkeeps.shared.Side;

/**
 * Gold in and out of the match that is not a player's purchase: passive farm income, the minigame
 * payout formula, and kill rewards (spec 3.6 and 3.7). Overtime doubles every gold gain here.
 */
final class Economy {

    private Economy() {
    }

    static void payPassiveIncome(MatchState s, Side side, long dtMs) {
        long seconds = s.side(side).takeWholeSeconds(dtMs);
        if (seconds > 0) {
            addGold(s, side, seconds * Modifiers.farmsIncomePerSecond(s, side));
        }
    }

    /** Adds gold with the overtime multiplier applied. Every gold source goes through here. */
    static void addGold(MatchState s, Side side, long amount) {
        if (amount > 0) {
            s.side(side).addGold(amount * s.overtimeMultiplier());
        }
    }

    /** A killed troop or building can pay its killer. Castles pay nothing. */
    static void onKill(MatchState s, Entity killed, Side killer) {
        if (killed instanceof Troop troop) {
            rollKillReward(s, killer, troop, troop.def().cost(), "troop_kill_drop_chance", "troop_kill_drop_percent");
        } else if (killed instanceof Tower tower) {
            rollKillReward(s, killer, tower, tower.def().cost(), "tower_kill_drop_chance", "tower_kill_drop_percent");
        }
    }

    private static void rollKillReward(MatchState s, Side killer, Entity killed, int cost, String chanceKey,
            String percentKey) {
        if (s.rng().nextInt(100) < s.config().setting(chanceKey)) {
            long amount = (long) (cost * s.config().setting(percentKey) / 100);
            addGold(s, killer, amount);
            // Only the killer is told: gold is private, so the other player must not see the amount.
            s.show(killer, "DROP", killed.x(), amount * s.overtimeMultiplier());
        }
    }

    /** Minigame gold for one completed sequence: base x length x streak multiplier (spec 3.6). */
    static long sequenceGold(com.rivalkeeps.shared.GameConfig config, int length, int streak) {
        double multiplier = Math.min(1.0 + config.setting("streak_multiplier_step") * streak,
                config.setting("streak_multiplier_cap"));
        return Math.round(config.setting("minigame_base_gold") * length * multiplier);
    }

    /** Sequence length grows by 1 every two streak wins, from 3 up to 8. */
    static int sequenceLength(com.rivalkeeps.shared.GameConfig config, int streak) {
        return (int) Math.min(config.setting("sequence_length_start") + streak / 2,
                config.setting("sequence_length_cap"));
    }
}
