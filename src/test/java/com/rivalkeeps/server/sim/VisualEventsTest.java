package com.rivalkeeps.server.sim;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.rivalkeeps.server.db.SeedConfig;
import com.rivalkeeps.shared.MessageType;
import com.rivalkeeps.shared.PowerType;
import com.rivalkeeps.shared.Side;
import com.rivalkeeps.shared.TowerType;
import com.rivalkeeps.shared.TroopType;

/**
 * The EVENT messages the client turns into projectiles, explosions and floating gold (spec 7.5). They
 * carry no rules: the damage is already applied when they are sent. These tests pin who is told what.
 */
class VisualEventsTest {

    private static final long TICK = 50;

    private static MatchState match() {
        return new MatchState(SeedConfig.get(), 1, 20_000);
    }

    /** Runs n ticks and returns every EVENT of this type as "to:fields". */
    private static List<String> events(MatchState s, int ticks, String type) {
        for (int i = 0; i < ticks; i++) {
            Simulation.step(s, TICK);
        }
        return s.drainNotices().stream()
                .filter(n -> n.message().type() == MessageType.EVENT && n.message().fields().get(0).equals(type))
                .map(n -> n.to() + ":" + String.join(",", n.message().fields().subList(1, n.message().fields().size())))
                .toList();
    }

    @Test
    void aTowerShotIsShownToBothPlayers() {
        MatchState s = match();
        s.buildTower(Side.B, 3, TowerType.ARROW_TOWER);
        s.placeTroop(Side.A, TroopType.FOOTMAN, 500, false);
        List<String> shots = events(s, 1, "SHOT");
        assertEquals(List.of("A:550,500,ARROW_TOWER,0", "B:550,500,ARROW_TOWER,0"), shots);
    }

    @Test
    void aShotAtAFlyerIsMarkedAsAir() {
        MatchState s = match();
        s.buildTower(Side.B, 3, TowerType.WINDLASS);
        s.placeTroop(Side.A, TroopType.GRIFFIN, 500, false);
        assertTrue(events(s, 1, "SHOT").get(0).endsWith(",WINDLASS,1"));
    }

    @Test
    void anArcherShootsButAFootmanDoesNot() {
        MatchState s = match();
        s.placeTroop(Side.A, TroopType.ARCHER, 400, false);
        s.placeTroop(Side.A, TroopType.FOOTMAN, 480, false);
        s.placeTroop(Side.B, TroopType.FOOTMAN, 500, false);
        List<String> shots = events(s, 1, "SHOT");
        assertEquals(2, shots.size(), "one archer shot, sent to both players");
        assertTrue(shots.get(0).contains(",ARCHER,"));
    }

    @Test
    void aSapperExplosionIsShownWhereItHit() {
        MatchState s = match();
        s.buildTower(Side.B, 3, TowerType.WALL);
        s.placeTroop(Side.A, TroopType.SAPPER, 530, false);
        assertEquals(List.of("A:550", "B:550"), events(s, 1, "EXPLODE"));
    }

    @Test
    void usingAPowerIsShownToBothPlayers() {
        MatchState s = match();
        s.usePower(Side.A, PowerType.RALLY);
        assertEquals(List.of("A:A,RALLY", "B:A,RALLY"), events(s, 0, "POWER_USED"));
    }

    @Test
    void killGoldIsToldOnlyToTheKiller() {
        MatchState s = match();
        // Many weak troops walk into a strong one, so several die and some of them drop gold.
        s.placeTroop(Side.A, TroopType.KNIGHT, 500, false);
        for (int i = 0; i < 12; i++) {
            s.placeTroop(Side.B, TroopType.SCOUT, 515 + i, false);
        }
        s.usePower(Side.A, PowerType.VOLLEY);
        List<String> drops = events(s, 200, "DROP");
        assertFalse(drops.isEmpty(), "with 12 kills at a 35% chance, some gold drops");
        assertTrue(drops.stream().allMatch(d -> d.startsWith("A:")), "side B must not learn side A's gold");
        // A scout costs 70 and pays 40% of that.
        assertTrue(drops.get(0).endsWith(",28"), drops.get(0));
    }
}
