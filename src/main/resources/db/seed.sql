-- Rival Keeps game data (spec sections 3 and 9.3). Loaded at every start. INSERT OR IGNORE keeps any row
-- already in the file (so a value tuned in the database is never overwritten) and adds rows that are new.
-- Every game number lives here. Code reads them through ConfigDao and never hard-codes them.
-- Statements are split on ';' outside single quotes, so a description may contain ';'.

INSERT OR IGNORE INTO troop_defs VALUES ('MILITIA', 'Peasant Militia', 50, 60, 8, 25, 45, 1000, 400, 0, 'GROUND', 0, 'Cheap swarm');
INSERT OR IGNORE INTO troop_defs VALUES ('SCOUT', 'Scout', 70, 45, 6, 20, 95, 800, 300, 0, 'GROUND', 0, 'Fast; runs past the front line');
INSERT OR IGNORE INTO troop_defs VALUES ('FOOTMAN', 'Footman', 120, 200, 16, 25, 32, 1000, 800, 0, 'GROUND', 0, 'Solid frontline');
INSERT OR IGNORE INTO troop_defs VALUES ('ARCHER', 'Archer', 150, 80, 14, 150, 32, 1200, 800, 0, 'GROUND', 0, 'Ranged; can hit Griffins');
INSERT OR IGNORE INTO troop_defs VALUES ('KNIGHT', 'Knight', 320, 360, 30, 30, 60, 1000, 1500, 1, 'GROUND', 0, 'Armored; charge doubles first hit');
INSERT OR IGNORE INTO troop_defs VALUES ('GRIFFIN', 'Griffin Rider', 220, 120, 18, 30, 55, 1000, 1200, 0, 'AIR', 0, 'Flies over walls');
INSERT OR IGNORE INTO troop_defs VALUES ('RAM', 'Battering Ram', 260, 300, 70, 25, 25, 1500, 2000, 0, 'SIEGE', 0, 'Hits buildings only');
INSERT OR IGNORE INTO troop_defs VALUES ('SAPPER', 'Sapper', 400, 120, 450, 25, 38, 0, 2000, 0, 'GROUND', 1, 'Walks past troops; explodes once');

INSERT OR IGNORE INTO tower_defs VALUES ('ARROW_TOWER', 'Archer Tower', 150, 450, 12, 170, 1000, 0, 'BOTH', 'NONE', 0, 'Hits the enemy troop nearest your castle');
INSERT OR IGNORE INTO tower_defs VALUES ('BALLISTA', 'Ballista', 300, 550, 50, 230, 2500, 0, 'GROUND', 'NONE', 0, 'Double damage vs Armored and Siege');
INSERT OR IGNORE INTO tower_defs VALUES ('FIRE_POT', 'Fire Pot', 350, 500, 22, 130, 2000, 45, 'GROUND', 'NONE', 0, 'Splash on ground troops');
INSERT OR REPLACE INTO tower_defs VALUES ('BOLAS', 'Bolas Tower', 200, 400, 8, 150, 1500, 0, 'BOTH', 'SLOW', 0, 'Slows ground troops 50% for 3 s; stuns a Griffin for 1 s');
INSERT OR IGNORE INTO tower_defs VALUES ('WINDLASS', 'Windlass', 200, 400, 30, 200, 1500, 0, 'AIR', 'NONE', 0, 'Air only');
INSERT OR IGNORE INTO tower_defs VALUES ('CAULDRON', 'Cauldron', 260, 450, 0, 120, 3000, 0, 'GROUND', 'POISON', 0, '6 damage per second for 4 s');
INSERT OR IGNORE INTO tower_defs VALUES ('BARRACKS', 'Barracks', 240, 500, 0, 0, 0, 0, 'NONE', 'SPAWN_MILITIA', 12000, 'Spawns a free militia every 12 s; max 3 alive');
INSERT OR IGNORE INTO tower_defs VALUES ('WALL', 'Stone Wall', 100, 1000, 0, 0, 0, 0, 'NONE', 'BLOCK', 0, 'Blocks ground troops; air flies over');

INSERT OR IGNORE INTO upgrade_defs VALUES ('FARMS', 'Farms', 3, 300, 600, 1200, 0, 'Passive gold; see farms_income settings');
INSERT OR IGNORE INTO upgrade_defs VALUES ('MASONRY', 'Masonry', 3, 250, 500, 900, 0.20, 'Tower and wall max HP +20% per level');
INSERT OR IGNORE INTO upgrade_defs VALUES ('BLACKSMITH', 'Blacksmith', 3, 250, 500, 900, 0.15, 'Troop damage +15% per level');
INSERT OR IGNORE INTO upgrade_defs VALUES ('ARMORY', 'Armory', 3, 250, 500, 900, 0.15, 'Troop max HP +15% per level (new troops only)');
INSERT OR IGNORE INTO upgrade_defs VALUES ('FLETCHING', 'Fletching', 2, 300, 700, NULL, 0.10, 'Range +10% per level for ranged units and towers');
INSERT OR IGNORE INTO upgrade_defs VALUES ('DRILL_YARD', 'Drill Yard', 2, 300, 700, NULL, -0.20, 'Spawn gaps -20% per level');
INSERT OR IGNORE INTO upgrade_defs VALUES ('CASTLE_WALLS', 'Castle Walls', 2, 400, 800, NULL, 500, 'Castle max HP +500 and heals 500 per level');

INSERT OR IGNORE INTO power_defs VALUES ('RALLY', 'Rally Horn', 200, 45000, 10000, 0, 0.30, 'Troops +30% speed and damage');
INSERT OR IGNORE INTO power_defs VALUES ('VOLLEY', 'Arrow Volley', 250, 40000, 0, 0, 70, '70 damage to every enemy troop on your half');
INSERT OR IGNORE INTO power_defs VALUES ('REPAIR', 'Repair Crews', 300, 60000, 0, 0, 0.40, 'Heals your towers and walls 40% of max HP');
INSERT OR IGNORE INTO power_defs VALUES ('TAR', 'Tar Pit', 200, 45000, 8000, 0, 0.50, 'Enemy troops on your half 50% slower');
INSERT OR IGNORE INTO power_defs VALUES ('STREAK_SHIELD', 'Streak Shield', 300, 120000, 30000, 0, 0, 'A wrong key does not break your streak');
INSERT OR IGNORE INTO power_defs VALUES ('METEOR', 'Meteor', 10000, 0, 5000, 1, 0, 'Destroys the enemy castle; once per match');

-- Rolls 34-45 (12%) are free powers that pop up on the lane like chests. REPLACE so a live database re-cuts the table.
INSERT OR REPLACE INTO drop_defs VALUES (1, 33, 'NOTHING', 0);
INSERT OR REPLACE INTO drop_defs VALUES (34, 36, 'POWER_RALLY', 0);
INSERT OR REPLACE INTO drop_defs VALUES (37, 38, 'POWER_VOLLEY', 0);
INSERT OR REPLACE INTO drop_defs VALUES (39, 40, 'POWER_REPAIR', 0);
INSERT OR REPLACE INTO drop_defs VALUES (41, 43, 'POWER_TAR', 0);
INSERT OR REPLACE INTO drop_defs VALUES (44, 45, 'POWER_STREAK_SHIELD', 0);
INSERT OR REPLACE INTO drop_defs VALUES (46, 65, 'GOLD', 25);
INSERT OR REPLACE INTO drop_defs VALUES (66, 75, 'GOLD', 100);
INSERT OR REPLACE INTO drop_defs VALUES (76, 82, 'CHEST', 150);
INSERT OR REPLACE INTO drop_defs VALUES (83, 88, 'RELIC', 0);
INSERT OR REPLACE INTO drop_defs VALUES (89, 93, 'MILITIA', 0);
INSERT OR REPLACE INTO drop_defs VALUES (94, 97, 'BOLT', 40);
INSERT OR REPLACE INTO drop_defs VALUES (98, 100, 'CRATE', 0);

INSERT OR IGNORE INTO game_settings VALUES ('castle_hp', '3000');
INSERT OR IGNORE INTO game_settings VALUES ('start_gold', '0');
INSERT OR IGNORE INTO game_settings VALUES ('tick_ms', '50');
INSERT OR IGNORE INTO game_settings VALUES ('countdown_ms', '3000');
INSERT OR IGNORE INTO game_settings VALUES ('overtime_start_ms', '360000');
INSERT OR IGNORE INTO game_settings VALUES ('overtime_multiplier', '2');
INSERT OR IGNORE INTO game_settings VALUES ('afk_ms', '90000');
INSERT OR IGNORE INTO game_settings VALUES ('reconnect_ms', '60000');
INSERT OR IGNORE INTO game_settings VALUES ('heartbeat_timeout_ms', '15000');
INSERT OR IGNORE INTO game_settings VALUES ('ready_timeout_ms', '15000');
INSERT OR IGNORE INTO game_settings VALUES ('challenge_expiry_ms', '30000');
INSERT OR IGNORE INTO game_settings VALUES ('troop_cap', '40');
INSERT OR IGNORE INTO game_settings VALUES ('queue_max', '10');
INSERT OR IGNORE INTO game_settings VALUES ('barracks_max_alive', '3');
INSERT OR IGNORE INTO game_settings VALUES ('match_rating_window', '200');
INSERT OR IGNORE INTO game_settings VALUES ('rating_window_widen', '50');
INSERT OR IGNORE INTO game_settings VALUES ('rating_widen_every_ms', '10000');
INSERT OR IGNORE INTO game_settings VALUES ('elo_k', '32');
INSERT OR IGNORE INTO game_settings VALUES ('start_rating', '1000');
INSERT OR IGNORE INTO game_settings VALUES ('sequence_length_start', '3');
INSERT OR IGNORE INTO game_settings VALUES ('sequence_length_cap', '8');
INSERT OR IGNORE INTO game_settings VALUES ('minigame_base_gold', '5');
INSERT OR IGNORE INTO game_settings VALUES ('streak_multiplier_step', '0.2');
INSERT OR IGNORE INTO game_settings VALUES ('streak_multiplier_cap', '3');
INSERT OR IGNORE INTO game_settings VALUES ('min_ms_per_key', '60');
INSERT OR IGNORE INTO game_settings VALUES ('sequence_ms_per_key', '850');
INSERT OR IGNORE INTO game_settings VALUES ('sequence_min_ms', '4000');
INSERT OR IGNORE INTO game_settings VALUES ('farms_income_l1', '4');
INSERT OR IGNORE INTO game_settings VALUES ('farms_income_l2', '8');
INSERT OR IGNORE INTO game_settings VALUES ('farms_income_l3', '14');
INSERT OR IGNORE INTO game_settings VALUES ('sell_refund_percent', '50');
INSERT OR IGNORE INTO game_settings VALUES ('troop_kill_drop_chance', '35');
INSERT OR IGNORE INTO game_settings VALUES ('troop_kill_drop_percent', '40');
INSERT OR IGNORE INTO game_settings VALUES ('tower_kill_drop_chance', '60');
INSERT OR IGNORE INTO game_settings VALUES ('tower_kill_drop_percent', '50');
INSERT OR IGNORE INTO game_settings VALUES ('slow_duration_ms', '3000');
INSERT OR IGNORE INTO game_settings VALUES ('slow_percent', '50');
INSERT OR REPLACE INTO game_settings VALUES ('stun_duration_ms', '1000');
INSERT OR REPLACE INTO game_settings VALUES ('stun_immunity_ms', '4000');
INSERT OR IGNORE INTO game_settings VALUES ('poison_duration_ms', '4000');
INSERT OR IGNORE INTO game_settings VALUES ('poison_damage_per_second', '6');
INSERT OR IGNORE INTO game_settings VALUES ('item_lifetime_ms', '10000');
INSERT OR IGNORE INTO game_settings VALUES ('chest_gold', '150');
INSERT OR IGNORE INTO game_settings VALUES ('golden_hour_ms', '15000');
INSERT OR IGNORE INTO game_settings VALUES ('golden_hour_multiplier', '2');
INSERT OR IGNORE INTO game_settings VALUES ('sabotage_percent', '25');
INSERT OR IGNORE INTO game_settings VALUES ('queue_tick_ms', '1000');
INSERT OR IGNORE INTO game_settings VALUES ('stats_log_ms', '10000');
-- AI difficulty. Easy is the baseline; each level up is 10% stronger (purchase rate and typing speed).
-- Per level: decision interval (ms), ms per typed key, wrong-key %, and the percent chance per decision round
-- of a troop, a tower, or a power. AiDifficultyTest checks the steps.
INSERT OR REPLACE INTO game_settings VALUES ('ai_easy_decision_ms', '1100');
INSERT OR REPLACE INTO game_settings VALUES ('ai_easy_key_delay_ms', '280');
INSERT OR REPLACE INTO game_settings VALUES ('ai_easy_mistake_percent', '20');
INSERT OR REPLACE INTO game_settings VALUES ('ai_easy_troop_percent', '25');
INSERT OR REPLACE INTO game_settings VALUES ('ai_easy_tower_percent', '8');
INSERT OR REPLACE INTO game_settings VALUES ('ai_easy_power_percent', '5');
INSERT OR REPLACE INTO game_settings VALUES ('ai_medium_decision_ms', '1049');
INSERT OR REPLACE INTO game_settings VALUES ('ai_medium_key_delay_ms', '255');
INSERT OR REPLACE INTO game_settings VALUES ('ai_medium_mistake_percent', '18.2');
INSERT OR REPLACE INTO game_settings VALUES ('ai_medium_troop_percent', '26.2');
INSERT OR REPLACE INTO game_settings VALUES ('ai_medium_tower_percent', '8.4');
INSERT OR REPLACE INTO game_settings VALUES ('ai_medium_power_percent', '5.2');
INSERT OR REPLACE INTO game_settings VALUES ('ai_hard_decision_ms', '1000');
INSERT OR REPLACE INTO game_settings VALUES ('ai_hard_key_delay_ms', '231');
INSERT OR REPLACE INTO game_settings VALUES ('ai_hard_mistake_percent', '16.5');
INSERT OR REPLACE INTO game_settings VALUES ('ai_hard_troop_percent', '27.5');
INSERT OR REPLACE INTO game_settings VALUES ('ai_hard_tower_percent', '8.8');
INSERT OR REPLACE INTO game_settings VALUES ('ai_hard_power_percent', '5.5');
INSERT OR REPLACE INTO game_settings VALUES ('ai_very_hard_decision_ms', '953');
INSERT OR REPLACE INTO game_settings VALUES ('ai_very_hard_key_delay_ms', '210');
INSERT OR REPLACE INTO game_settings VALUES ('ai_very_hard_mistake_percent', '15');
INSERT OR REPLACE INTO game_settings VALUES ('ai_very_hard_troop_percent', '28.8');
INSERT OR REPLACE INTO game_settings VALUES ('ai_very_hard_tower_percent', '9.2');
INSERT OR REPLACE INTO game_settings VALUES ('ai_very_hard_power_percent', '5.8');

-- The AI lord plays under this account. Its name has spaces and parentheses, so no player can register it.
INSERT OR IGNORE INTO users (username, password_hash, salt, is_bot) VALUES ('Lord Varek (AI)', '-', '-', 1);


-- Tutorial match (client only, unrated). The lessons run on a copy of the game numbers with these changes:
-- gold to start with, a very large enemy castle so the first troops of a learner cannot end the lesson, no
-- AFK or overtime during lessons, and slower arrow timers. Free play uses the tutorial_ai_* numbers, which
-- are gentler than Easy. tutorial_cost_cap stops a learner from spending on something too big for a lesson.
INSERT OR IGNORE INTO game_settings VALUES ('tutorial_start_gold', '800');
INSERT OR IGNORE INTO game_settings VALUES ('tutorial_free_start_gold', '200');
INSERT OR IGNORE INTO game_settings VALUES ('tutorial_lesson_castle_hp', '30000');
INSERT OR IGNORE INTO game_settings VALUES ('tutorial_lesson_overtime_ms', '3600000');
INSERT OR IGNORE INTO game_settings VALUES ('tutorial_afk_ms', '3600000');
INSERT OR IGNORE INTO game_settings VALUES ('tutorial_cost_cap', '300');
INSERT OR IGNORE INTO game_settings VALUES ('tutorial_sequences_goal', '3');
INSERT OR IGNORE INTO game_settings VALUES ('tutorial_watch_ms', '12000');
INSERT OR IGNORE INTO game_settings VALUES ('tutorial_sequence_ms_per_key', '1500');
INSERT OR IGNORE INTO game_settings VALUES ('tutorial_sequence_min_ms', '8000');
INSERT OR IGNORE INTO game_settings VALUES ('tutorial_ai_decision_ms', '2000');
INSERT OR IGNORE INTO game_settings VALUES ('tutorial_ai_key_delay_ms', '450');
INSERT OR IGNORE INTO game_settings VALUES ('tutorial_ai_mistake_percent', '35');
INSERT OR IGNORE INTO game_settings VALUES ('tutorial_ai_troop_percent', '12');
INSERT OR IGNORE INTO game_settings VALUES ('tutorial_ai_tower_percent', '4');
INSERT OR IGNORE INTO game_settings VALUES ('tutorial_ai_power_percent', '2');
