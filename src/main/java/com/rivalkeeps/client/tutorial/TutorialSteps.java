package com.rivalkeeps.client.tutorial;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

import com.rivalkeeps.client.tutorial.TutorialStep.Kind;
import com.rivalkeeps.client.tutorial.TutorialStep.Progress;
import com.rivalkeeps.client.tutorial.TutorialStep.Spot;
import com.rivalkeeps.shared.EntityKind;
import com.rivalkeeps.shared.GameConfig;
import com.rivalkeeps.shared.MessageType;
import com.rivalkeeps.shared.PowerType;
import com.rivalkeeps.shared.Side;
import com.rivalkeeps.shared.Snapshot;
import com.rivalkeeps.shared.TroopType;

/**
 * The words and the order of the tutorial. Every number in a text is read from the config, so a rebalance in
 * the seed changes the lesson too. Each text is at most three short sentences. No Swing; any thread.
 */
final class TutorialSteps {

    private static final Set<MessageType> BASE = EnumSet.of(MessageType.SEQ_SUBMIT, MessageType.CLAIM_ITEM);

    private TutorialSteps() {
    }

    /** The words the Basic tutorial uses in place of the full lesson's, at most two short sentences each. */
    private static final Map<String, String> BASIC_TEXT = Map.of(
            "welcome", "Welcome to Rival Keeps! Destroy the enemy castle before they destroy yours.",
            "castles", "The blue castle on the left is yours, the red one on the right is the enemy's. "
                    + "The bars at the top show how healthy each castle is; the first to fall loses.",
            "arrows", "Arrows appear in this box. Press the same arrow keys in the same order to earn gold.",
            "streak", "Several right sequences in a row make a streak that pays more gold; a wrong key resets it.",
            "troops", "Troops walk toward the enemy castle and fight by themselves. "
                    + "Gold buys them in the Troops tab.",
            "towers", "Towers defend your half of the road and shoot enemies in range. "
                    + "Pick one in the Towers tab, then click a glowing slot.");
    private static final List<String> BASIC_IDS = List.of("welcome", "castles", "arrows", "type", "streak",
            "troops", "buy-troop", "towers", "build-tower", "loop", "free");

    static List<TutorialStep> build(GameConfig c) {
        return build(c, TutorialMode.ADVANCED);
    }

    /** Basic reuses the full lesson's definitions: it keeps some steps, swaps some texts, and drops selling. */
    static List<TutorialStep> build(GameConfig c, TutorialMode mode) {
        List<TutorialStep> all = full(c);
        if (mode == TutorialMode.ADVANCED) {
            return all;
        }
        List<TutorialStep> basic = new ArrayList<>();
        for (String id : BASIC_IDS) {
            TutorialStep s = all.stream().filter(step -> step.id().equals(id)).findFirst().orElseThrow();
            Set<MessageType> allowed = EnumSet.noneOf(MessageType.class);
            allowed.addAll(s.allowed());
            allowed.remove(MessageType.SELL_TOWER);
            Spot spot = id.equals("castles") ? Spot.CASTLES_HUD : s.spot();
            basic.add(new TutorialStep(id, s.kind(), spot, BASIC_TEXT.getOrDefault(id, s.text()), allowed,
                    s.onlyPower(), s.minGold(), s.done()));
        }
        return List.copyOf(basic);
    }

    private static List<TutorialStep> full(GameConfig c) {
        List<TutorialStep> steps = new ArrayList<>();
        long goal = (long) c.setting("tutorial_sequences_goal");
        long watchMs = (long) c.setting("tutorial_watch_ms");
        String militia = c.troops().get(TroopType.MILITIA).name();
        long militiaCost = c.troops().get(TroopType.MILITIA).cost();
        String knight = c.troops().get(TroopType.KNIGHT).name();
        long knightCost = c.troops().get(TroopType.KNIGHT).cost();
        long cheapestTroop = c.troops().values().stream().mapToLong(t -> t.cost()).min().orElse(0);
        long cheapestTower = c.towers().values().stream().mapToLong(t -> t.cost()).min().orElse(0);
        long cheapestUpgrade = c.upgrades().values().stream().mapToLong(u -> u.costs().get(0)).min().orElse(0);
        long shieldCost = c.powers().get(PowerType.STREAK_SHIELD).cost();

        explain(steps, "welcome", Spot.NONE,
                "Welcome to Rival Keeps! Destroy the enemy castle before they destroy yours. "
                        + "This short lesson shows you how.");
        explain(steps, "castles", Spot.CASTLES,
                "The blue castle on the left is yours. The red castle on the right belongs to the enemy lord. "
                        + "The first castle to fall loses the match.");
        explain(steps, "hud", Spot.HUD,
                "The bars at the top show how healthy each castle is. The clock in the middle shows how long "
                        + "the match has run. Your gold is in the shop box, bottom right.");
        explain(steps, "gold", Spot.GOLD,
                "Gold buys troops, towers, upgrades and powers. You earn gold by typing arrows. "
                        + "In this lesson you start with " + (long) c.setting("tutorial_start_gold") + " gold.");
        explain(steps, "arrows", Spot.MINIGAME,
                "Arrows appear in this box. Press the same arrow keys on your keyboard, in the same order. "
                        + "Each finished sequence pays gold.");
        action(steps, "type", Spot.MINIGAME,
                "Your turn! Type the arrows and finish " + goal + " sequences.", BASE, 0, null,
                p -> p.sequences() >= goal);
        explain(steps, "streak", Spot.MINIGAME,
                "Each right sequence grows your streak, and a longer streak pays more gold, up to x"
                        + (long) c.setting("streak_multiplier_cap") + ". A wrong key, or running out of time, "
                        + "sets the streak back to zero. Accuracy matters more than speed.");
        explain(steps, "shop", Spot.SHOP_TABS,
                "This is the shop. Its four tabs are Troops, Towers, Upgrades and Powers. "
                        + "Click a tab to open it.");
        explain(steps, "troops", Spot.TAB_TROOPS,
                "Troops walk toward the enemy castle and fight by themselves. The " + militia + " costs only "
                        + militiaCost + " gold. The " + knight + " costs " + knightCost + " but is far stronger.");
        action(steps, "buy-troop", Spot.TAB_TROOPS,
                "Buy a troop. 1. Click Troops. 2. Click any troop card, or press its number key.", with(BASE, MessageType.BUY_TROOP),
                cheapestTroop, null, p -> troops(p.now()) > troops(p.start()));
        action(steps, "watch", Spot.MY_HALF,
                "Watch your troop leave the gate and march toward the enemy castle. "
                        + "Keep typing arrows while you wait.", BASE, 0, null,
                p -> p.now().elapsedMs() - p.start().elapsedMs() >= watchMs);
        explain(steps, "hotkeys", Spot.SHOP_ITEMS,
                "Troops fight on their own, so you never steer them. Keys 1 to 8 buy the troops in this row, "
                        + "so you can keep your eyes on the arrows.");
        explain(steps, "towers", Spot.TAB_TOWERS_SLOTS,
                "Towers defend your half of the road. Most shoot enemies in range, and a few spawn troops or "
                        + "block the way. Pick one in the Towers tab, then click a glowing slot.");
        action(steps, "build-tower", Spot.TAB_TOWERS_SLOTS,
                "Build a tower. 1. Click Towers. 2. Click any tower card. 3. Click a glowing slot.",
                with(BASE, MessageType.BUILD_TOWER, MessageType.SELL_TOWER), cheapestTower, null,
                p -> buildings(p.now()) > buildings(p.start()));
        explain(steps, "sell", Spot.MY_SLOTS,
                "To sell a tower, click it and answer yes. You get " + (long) c.setting("sell_refund_percent")
                        + " percent of its price back. That frees the slot for something better.");
        explain(steps, "upgrades", Spot.TAB_UPGRADES,
                "Upgrades make you stronger for the rest of the match. Farms give passive gold, and the "
                        + "Blacksmith makes your troops hit harder. Open the Upgrades tab to see them all.");
        action(steps, "buy-upgrade", Spot.TAB_UPGRADES,
                "Buy an upgrade. 1. Click Upgrades. 2. Click any upgrade card.", with(BASE, MessageType.BUY_UPGRADE), cheapestUpgrade,
                null, p -> levels(p.now()) > levels(p.start()));
        explain(steps, "powers", Spot.TAB_POWERS,
                "Powers are special moves you can use again once their cooldown ends. Press Z, X, C, V or B, "
                        + "or click them in the Powers tab. Streak Shield (B) keeps your streak after a wrong key.");
        action(steps, "use-power", Spot.TAB_POWERS,
                "Use the Streak Shield. 1. Click Powers. 2. Click Streak Shield, or press B.",
                with(BASE, MessageType.USE_POWER), shieldCost, PowerType.STREAK_SHIELD,
                p -> shieldUsed(p.now()));
        explain(steps, "meteor", Spot.SHOP,
                "The Meteor costs " + c.powers().get(PowerType.METEOR).cost() + " gold and can be used once per "
                        + "match. Press M and confirm, and after a short fall it destroys the enemy castle. "
                        + "You will not need it today.");
        explain(steps, "drops", Spot.MY_HALF,
                "A right sequence can drop an item on your half of the road. Click it within "
                        + (long) c.setting("item_lifetime_ms") / 1000 + " seconds. A chest gives "
                        + (long) c.setting("chest_gold") + " gold, a relic multiplies the gold your arrows pay by "
                        + (long) c.setting("golden_hour_multiplier") + " for "
                        + (long) c.setting("golden_hour_ms") / 1000 + " seconds, and a crate damages one enemy tower.");
        explain(steps, "overtime", Spot.CLOCK,
                "After " + (long) c.setting("overtime_start_ms") / 60_000 + " minutes the match goes into "
                        + "overtime. From then on all gold you earn is multiplied by "
                        + (long) c.setting("overtime_multiplier") + ".");
        explain(steps, "menu", Spot.NONE,
                "Press Esc to open the menu. It has the sound controls and Surrender, which gives up the match "
                        + "after you confirm. In this lesson you can also use Skip tutorial at any time.");
        explain(steps, "loop", Spot.NONE,
                "The whole game in one line: type arrows, earn gold, buy troops and towers, destroy the "
                        + "enemy castle. Now play a real match against a gentle computer lord.");
        steps.add(new TutorialStep("free", Kind.FREE, Spot.NONE, "", Set.of(), null, 0, p -> false));
        return List.copyOf(steps);
    }

    private static void explain(List<TutorialStep> steps, String id, Spot spot, String text) {
        steps.add(new TutorialStep(id, Kind.EXPLAIN, spot, text, Set.of(), null, 0, p -> false));
    }

    private static void action(List<TutorialStep> steps, String id, Spot spot, String text, Set<MessageType> allowed,
            long minGold, PowerType onlyPower, Predicate<Progress> done) {
        steps.add(new TutorialStep(id, Kind.DO, spot, text, allowed, onlyPower, minGold, done));
    }

    private static Set<MessageType> with(Set<MessageType> base, MessageType... more) {
        Set<MessageType> all = EnumSet.copyOf(base);
        all.addAll(List.of(more));
        return all;
    }

    private static long troops(Snapshot s) {
        return s == null ? 0 : s.entities().stream()
                .filter(e -> e.kind() == EntityKind.TROOP && e.side() == Side.A).count();
    }

    private static long buildings(Snapshot s) {
        return s == null ? 0 : s.entities().stream()
                .filter(e -> e.kind() == EntityKind.BUILDING && e.side() == Side.A).count();
    }

    private static long levels(Snapshot s) {
        return s == null ? 0 : s.upgradesA().values().stream().mapToLong(Integer::longValue).sum();
    }

    private static boolean shieldUsed(Snapshot s) {
        return s != null && (s.activePowers().containsKey(PowerType.STREAK_SHIELD)
                || s.cooldowns().getOrDefault(PowerType.STREAK_SHIELD, 0L) > 0);
    }
}
