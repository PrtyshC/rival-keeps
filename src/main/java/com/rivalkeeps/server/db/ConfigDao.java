package com.rivalkeeps.server.db;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.rivalkeeps.shared.DropEntry;
import com.rivalkeeps.shared.DropKind;
import com.rivalkeeps.shared.GameConfig;
import com.rivalkeeps.shared.MovementType;
import com.rivalkeeps.shared.PowerDef;
import com.rivalkeeps.shared.PowerType;
import com.rivalkeeps.shared.TargetKind;
import com.rivalkeeps.shared.TowerDef;
import com.rivalkeeps.shared.TowerEffect;
import com.rivalkeeps.shared.TowerType;
import com.rivalkeeps.shared.TroopDef;
import com.rivalkeeps.shared.TroopType;
import com.rivalkeeps.shared.UpgradeDef;
import com.rivalkeeps.shared.UpgradeType;

/**
 * Builds a GameConfig from the seed tables (spec 9.3). Runs once at start-up, so the match loop never
 * touches the database for numbers. Every query is a prepared statement with no user input in it.
 */
public final class ConfigDao {

    private final Connection connection;

    public ConfigDao(Connection connection) {
        this.connection = connection;
    }

    public GameConfig load() throws SQLException {
        return new GameConfig(troops(), towers(), upgrades(), powers(), settings(), drops());
    }

    private Map<TroopType, TroopDef> troops() throws SQLException {
        Map<TroopType, TroopDef> troops = new EnumMap<>(TroopType.class);
        try (PreparedStatement q = connection.prepareStatement("SELECT * FROM troop_defs");
             ResultSet r = q.executeQuery()) {
            while (r.next()) {
                TroopType id = TroopType.valueOf(r.getString("id"));
                troops.put(id, new TroopDef(id, r.getString("name"), r.getInt("cost"), r.getInt("hp"),
                        r.getInt("damage"), r.getInt("range_units"), r.getInt("speed"), r.getInt("attack_ms"),
                        r.getInt("spawn_gap_ms"), r.getInt("armored") == 1,
                        MovementType.valueOf(r.getString("movement")), r.getInt("explodes_once") == 1,
                        r.getString("description")));
            }
        }
        return troops;
    }

    private Map<TowerType, TowerDef> towers() throws SQLException {
        Map<TowerType, TowerDef> towers = new EnumMap<>(TowerType.class);
        try (PreparedStatement q = connection.prepareStatement("SELECT * FROM tower_defs");
             ResultSet r = q.executeQuery()) {
            while (r.next()) {
                TowerType id = TowerType.valueOf(r.getString("id"));
                towers.put(id, new TowerDef(id, r.getString("name"), r.getInt("cost"), r.getInt("hp"),
                        r.getInt("damage"), r.getInt("range_units"), r.getInt("fire_ms"),
                        r.getInt("splash_units"), TargetKind.valueOf(r.getString("targets")),
                        TowerEffect.valueOf(r.getString("effect")), r.getInt("spawn_every_ms"),
                        r.getString("description")));
            }
        }
        return towers;
    }

    private Map<UpgradeType, UpgradeDef> upgrades() throws SQLException {
        Map<UpgradeType, UpgradeDef> upgrades = new EnumMap<>(UpgradeType.class);
        try (PreparedStatement q = connection.prepareStatement("SELECT * FROM upgrade_defs");
             ResultSet r = q.executeQuery()) {
            while (r.next()) {
                UpgradeType id = UpgradeType.valueOf(r.getString("id"));
                List<Integer> costs = new ArrayList<>();
                for (String column : List.of("cost_l1", "cost_l2", "cost_l3")) {
                    int cost = r.getInt(column);
                    if (!r.wasNull()) {
                        costs.add(cost);
                    }
                }
                upgrades.put(id, new UpgradeDef(id, r.getString("name"), r.getInt("max_level"), costs,
                        r.getDouble("value_per_level"), r.getString("description")));
            }
        }
        return upgrades;
    }

    private Map<PowerType, PowerDef> powers() throws SQLException {
        Map<PowerType, PowerDef> powers = new EnumMap<>(PowerType.class);
        try (PreparedStatement q = connection.prepareStatement("SELECT * FROM power_defs");
             ResultSet r = q.executeQuery()) {
            while (r.next()) {
                PowerType id = PowerType.valueOf(r.getString("id"));
                powers.put(id, new PowerDef(id, r.getString("name"), r.getInt("cost"), r.getLong("cooldown_ms"),
                        r.getLong("duration_ms"), r.getInt("once_per_match") == 1, r.getDouble("value"),
                        r.getString("description")));
            }
        }
        return powers;
    }

    private Map<String, Double> settings() throws SQLException {
        Map<String, Double> settings = new HashMap<>();
        try (PreparedStatement q = connection.prepareStatement("SELECT key, value FROM game_settings");
             ResultSet r = q.executeQuery()) {
            while (r.next()) {
                settings.put(r.getString("key"), Double.parseDouble(r.getString("value")));
            }
        }
        return settings;
    }

    private List<DropEntry> drops() throws SQLException {
        List<DropEntry> drops = new ArrayList<>();
        try (PreparedStatement q = connection.prepareStatement(
                "SELECT roll_min, roll_max, kind, amount FROM drop_defs ORDER BY roll_min");
             ResultSet r = q.executeQuery()) {
            while (r.next()) {
                drops.add(new DropEntry(r.getInt("roll_min"), r.getInt("roll_max"),
                        DropKind.valueOf(r.getString("kind")), r.getInt("amount")));
            }
        }
        return drops;
    }
}
