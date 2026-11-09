package com.rivalkeeps.shared;

import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The balance numbers from spec section 3, as typed records, a drop table, and a settings map.
 *
 * Phase 1 builds them in code through defaults(). Phase 7 replaces defaults() with values loaded from
 * the database seed (section 9), so tuning becomes a data change.
 *
 * Scalar settings live in a map keyed by name. A missing key throws, so a typo cannot silently become zero.
 * The drop table must cover every roll from 1 to 100 exactly once; the constructor checks this.
 */
public record GameConfig(
        Map<TroopType, TroopDef> troops,
        Map<TowerType, TowerDef> towers,
        Map<UpgradeType, UpgradeDef> upgrades,
        Map<PowerType, PowerDef> powers,
        Map<String, Double> settings,
        List<DropEntry> drops) {

    public GameConfig {
        troops = Map.copyOf(troops);
        towers = Map.copyOf(towers);
        upgrades = Map.copyOf(upgrades);
        powers = Map.copyOf(powers);
        settings = Map.copyOf(settings);
        drops = List.copyOf(drops);
        checkDropCoverage(drops);
    }

    public double setting(String key) {
        Double value = settings.get(key);
        if (value == null) {
            throw new IllegalArgumentException("missing setting: " + key);
        }
        return value;
    }

    /** Temporary: the section 3 numbers. Replaced by database values in Phase 7. */
    public static GameConfig defaults() {
        return new GameConfig(troopDefaults(), towerDefaults(), upgradeDefaults(), powerDefaults(),
                settingDefaults(), dropDefaults());
    }

    private static void checkDropCoverage(List<DropEntry> drops) {
        int next = 1;
        for (DropEntry d : drops.stream().sorted(Comparator.comparingInt(DropEntry::rollMin)).toList()) {
            DefChecks.require(d.rollMin() == next, "drop table has a gap or overlap at roll " + next);
            next = d.rollMax() + 1;
        }
        DefChecks.require(next == 101, "drop table must end at roll 100");
    }

    private static Map<TroopType, TroopDef> troopDefaults() {
        Map<TroopType, TroopDef> t = new EnumMap<>(TroopType.class);
        t.put(TroopType.MILITIA, new TroopDef(TroopType.MILITIA, "Peasant Militia", 50, 60, 8, 25, 45, 1000, 400, false, MovementType.GROUND, false, "Cheap swarm"));
        t.put(TroopType.SCOUT, new TroopDef(TroopType.SCOUT, "Scout", 70, 45, 6, 20, 95, 800, 300, false, MovementType.GROUND, false, "Fast; runs past the front line"));
        t.put(TroopType.FOOTMAN, new TroopDef(TroopType.FOOTMAN, "Footman", 120, 200, 16, 25, 32, 1000, 800, false, MovementType.GROUND, false, "Solid frontline"));
        t.put(TroopType.ARCHER, new TroopDef(TroopType.ARCHER, "Archer", 150, 80, 14, 150, 32, 1200, 800, false, MovementType.GROUND, false, "Ranged; can hit Griffins"));
        t.put(TroopType.KNIGHT, new TroopDef(TroopType.KNIGHT, "Knight", 320, 360, 30, 30, 60, 1000, 1500, true, MovementType.GROUND, false, "Armored; charge doubles first hit"));
        t.put(TroopType.GRIFFIN, new TroopDef(TroopType.GRIFFIN, "Griffin Rider", 220, 120, 18, 30, 55, 1000, 1200, false, MovementType.AIR, false, "Flies over walls"));
        t.put(TroopType.RAM, new TroopDef(TroopType.RAM, "Battering Ram", 260, 300, 70, 25, 25, 1500, 2000, false, MovementType.SIEGE, false, "Hits buildings only"));
        t.put(TroopType.SAPPER, new TroopDef(TroopType.SAPPER, "Sapper", 400, 120, 450, 25, 38, 0, 2000, false, MovementType.GROUND, true, "Walks past troops; explodes once"));
        return t;
    }

    private static Map<TowerType, TowerDef> towerDefaults() {
        Map<TowerType, TowerDef> t = new EnumMap<>(TowerType.class);
        t.put(TowerType.ARROW_TOWER, new TowerDef(TowerType.ARROW_TOWER, "Archer Tower", 150, 450, 12, 170, 1000, 0, TargetKind.BOTH, TowerEffect.NONE, 0, "Hits the enemy troop nearest your castle"));
        t.put(TowerType.BALLISTA, new TowerDef(TowerType.BALLISTA, "Ballista", 300, 550, 50, 230, 2500, 0, TargetKind.GROUND, TowerEffect.NONE, 0, "Double damage vs Armored and Siege"));
        t.put(TowerType.FIRE_POT, new TowerDef(TowerType.FIRE_POT, "Fire Pot", 350, 500, 22, 130, 2000, 45, TargetKind.GROUND, TowerEffect.NONE, 0, "Splash on ground troops"));
        t.put(TowerType.BOLAS, new TowerDef(TowerType.BOLAS, "Bolas Tower", 200, 400, 8, 150, 1500, 0, TargetKind.GROUND, TowerEffect.SLOW, 0, "Slows target 50% for 3 s"));
        t.put(TowerType.WINDLASS, new TowerDef(TowerType.WINDLASS, "Windlass", 200, 400, 30, 200, 1500, 0, TargetKind.AIR, TowerEffect.NONE, 0, "Air only"));
        t.put(TowerType.CAULDRON, new TowerDef(TowerType.CAULDRON, "Cauldron", 260, 450, 0, 120, 3000, 0, TargetKind.GROUND, TowerEffect.POISON, 0, "6 damage per second for 4 s"));
        t.put(TowerType.BARRACKS, new TowerDef(TowerType.BARRACKS, "Barracks", 240, 500, 0, 0, 0, 0, TargetKind.NONE, TowerEffect.SPAWN_MILITIA, 12000, "Spawns a free militia every 12 s; max 3 alive"));
        t.put(TowerType.WALL, new TowerDef(TowerType.WALL, "Stone Wall", 100, 1000, 0, 0, 0, 0, TargetKind.NONE, TowerEffect.BLOCK, 0, "Blocks ground troops; air flies over"));
        return t;
    }

    private static Map<UpgradeType, UpgradeDef> upgradeDefaults() {
        Map<UpgradeType, UpgradeDef> u = new EnumMap<>(UpgradeType.class);
        u.put(UpgradeType.FARMS, new UpgradeDef(UpgradeType.FARMS, "Farms", 3, List.of(300, 600, 1200), 0, "Passive gold; see farms_income settings"));
        u.put(UpgradeType.MASONRY, new UpgradeDef(UpgradeType.MASONRY, "Masonry", 3, List.of(250, 500, 900), 0.20, "Tower and wall max HP +20% per level"));
        u.put(UpgradeType.BLACKSMITH, new UpgradeDef(UpgradeType.BLACKSMITH, "Blacksmith", 3, List.of(250, 500, 900), 0.15, "Troop damage +15% per level"));
        u.put(UpgradeType.ARMORY, new UpgradeDef(UpgradeType.ARMORY, "Armory", 3, List.of(250, 500, 900), 0.15, "Troop max HP +15% per level (new troops only)"));
        u.put(UpgradeType.FLETCHING, new UpgradeDef(UpgradeType.FLETCHING, "Fletching", 2, List.of(300, 700), 0.10, "Range +10% per level for ranged units and towers"));
        u.put(UpgradeType.DRILL_YARD, new UpgradeDef(UpgradeType.DRILL_YARD, "Drill Yard", 2, List.of(300, 700), -0.20, "Spawn gaps -20% per level"));
        u.put(UpgradeType.CASTLE_WALLS, new UpgradeDef(UpgradeType.CASTLE_WALLS, "Castle Walls", 2, List.of(400, 800), 500, "Castle max HP +500 and heals 500 per level"));
        return u;
    }

    private static Map<PowerType, PowerDef> powerDefaults() {
        Map<PowerType, PowerDef> p = new EnumMap<>(PowerType.class);
        p.put(PowerType.RALLY, new PowerDef(PowerType.RALLY, "Rally Horn", 200, 45000, 10000, false, 0.30, "Troops +30% speed and damage"));
        p.put(PowerType.VOLLEY, new PowerDef(PowerType.VOLLEY, "Arrow Volley", 250, 40000, 0, false, 70, "70 damage to every enemy troop on your half"));
        p.put(PowerType.REPAIR, new PowerDef(PowerType.REPAIR, "Repair Crews", 300, 60000, 0, false, 0.40, "Heals your towers and walls 40% of max HP"));
        p.put(PowerType.TAR, new PowerDef(PowerType.TAR, "Tar Pit", 200, 45000, 8000, false, 0.50, "Enemy troops on your half 50% slower"));
        p.put(PowerType.STREAK_SHIELD, new PowerDef(PowerType.STREAK_SHIELD, "Streak Shield", 300, 120000, 30000, false, 0, "A wrong key does not break your streak"));
        p.put(PowerType.METEOR, new PowerDef(PowerType.METEOR, "Meteor", 10000, 0, 5000, true, 0, "Destroys the enemy castle; once per match"));
        return p;
    }

    private static List<DropEntry> dropDefaults() {
        return List.of(
                new DropEntry(1, 45, DropKind.NOTHING, 0),
                new DropEntry(46, 65, DropKind.GOLD, 25),
                new DropEntry(66, 75, DropKind.GOLD, 100),
                new DropEntry(76, 82, DropKind.CHEST, 150),
                new DropEntry(83, 88, DropKind.RELIC, 0),
                new DropEntry(89, 93, DropKind.MILITIA, 0),
                new DropEntry(94, 97, DropKind.BOLT, 40),
                new DropEntry(98, 100, DropKind.CRATE, 0));
    }

    private static Map<String, Double> settingDefaults() {
        Map<String, Double> s = new HashMap<>();
        s.put("castle_hp", 3000.0);
        s.put("start_gold", 0.0); // players start with nothing; the minigame is the first income
        s.put("tick_ms", 50.0);
        s.put("countdown_ms", 3000.0);
        s.put("overtime_start_ms", 360000.0);
        s.put("overtime_multiplier", 2.0);
        s.put("afk_ms", 90000.0);
        s.put("reconnect_ms", 60000.0);
        s.put("challenge_expiry_ms", 30000.0);
        s.put("troop_cap", 40.0);
        s.put("queue_max", 10.0);
        s.put("barracks_max_alive", 3.0);
        s.put("match_rating_window", 200.0);
        s.put("rating_window_widen", 50.0);
        s.put("rating_widen_every_ms", 10000.0);
        s.put("ai_wait_ms", 15000.0);
        s.put("elo_k", 32.0);
        s.put("start_rating", 1000.0);
        s.put("sequence_length_start", 3.0);
        s.put("sequence_length_cap", 8.0);
        s.put("minigame_base_gold", 5.0);
        s.put("streak_multiplier_step", 0.2);
        s.put("streak_multiplier_cap", 3.0);
        s.put("min_ms_per_key", 60.0);
        s.put("farms_income_l1", 4.0);
        s.put("farms_income_l2", 8.0);
        s.put("farms_income_l3", 14.0);
        s.put("sell_refund_percent", 50.0);
        s.put("troop_kill_drop_chance", 35.0);
        s.put("troop_kill_drop_percent", 40.0);
        s.put("tower_kill_drop_chance", 60.0);
        s.put("tower_kill_drop_percent", 50.0);
        s.put("slow_duration_ms", 3000.0);
        s.put("slow_percent", 50.0);
        s.put("poison_duration_ms", 4000.0);
        s.put("poison_damage_per_second", 6.0);
        s.put("item_lifetime_ms", 10000.0);
        s.put("chest_gold", 150.0);
        s.put("golden_hour_ms", 15000.0);
        s.put("golden_hour_multiplier", 2.0);
        s.put("sabotage_percent", 25.0);
        s.put("queue_tick_ms", 1000.0);
        s.put("stats_log_ms", 10000.0);
        s.put("ai_decision_ms", 500.0);
        s.put("ai_key_delay_ms", 150.0);
        s.put("ai_mistake_percent", 10.0);
        s.put("ai_troop_percent", 50.0); // chance per decision round to try a troop
        s.put("ai_tower_percent", 20.0);
        s.put("ai_power_percent", 10.0);
        return s;
    }
}
