package com.rivalkeeps.server.sim;

import com.rivalkeeps.server.db.SeedConfig;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.rivalkeeps.shared.DropEntry;
import com.rivalkeeps.shared.DropKind;
import com.rivalkeeps.shared.GameConfig;
import com.rivalkeeps.shared.Message;
import com.rivalkeeps.shared.MessageType;
import com.rivalkeeps.shared.PowerType;
import com.rivalkeeps.shared.Side;
import com.rivalkeeps.shared.TowerType;
import com.rivalkeeps.shared.TroopType;

/** The arrow minigame, the claimable items, surrender and the meteor's notices (spec 3.6 and phase 5). */
class MinigameTest {

    /** Wall-clock time when each sequence is sent. ANSWER is one second later: inside the time limit, not too fast. */
    private static final long SENT = 1_000_000_000L;
    private static final long ANSWER = SENT + 1_000_000_000L;

    /** Defaults with a drop table that always lands on one result, so gold is predictable. */
    private static GameConfig withDrop(DropKind kind) {
        GameConfig d = SeedConfig.get();
        return new GameConfig(d.troops(), d.towers(), d.upgrades(), d.powers(), d.settings(),
                List.of(new DropEntry(1, 100, kind, 0)));
    }

    /** A match with both minigames started and the clock at SENT. Its first sequences are still queued. */
    private static MatchState match(GameConfig config, long startGold) {
        MatchState s = new MatchState(config, 7L, startGold);
        s.observeWallClock(SENT);
        s.startMinigames();
        return s;
    }

    /** Types the sequence and answers at the given time. Returns every notice the answer caused. */
    private static List<Notice> submit(MatchState s, Side side, Message sequence, String typed, long atNanos) {
        s.submitSequence(side, Long.parseLong(sequence.fields().get(0)), typed, atNanos);
        return s.drainNotices();
    }

    private static List<Notice> submitRight(MatchState s, Side side, Message sequence) {
        return submit(s, side, sequence, sequence.fields().get(1), ANSWER);
    }

    /** The last message of a type sent to a side, from a list of notices. */
    private static Message last(List<Notice> notices, MessageType type, Side side) {
        return notices.stream()
                .filter(n -> n.message().type() == type && n.to() == side)
                .reduce((a, b) -> b).orElseThrow().message();
    }

    /** The first message of a type, sent to anyone. */
    private static Message first(List<Notice> notices, MessageType type) {
        return notices.stream().filter(n -> n.message().type() == type).findFirst().orElseThrow().message();
    }

    private static long idOf(Message spawnOrSequence) {
        return Long.parseLong(spawnOrSequence.fields().get(0));
    }

    @Test
    void sequenceLengthGrowsWithTheStreakFromThreeToEight() {
        MatchState s = match(withDrop(DropKind.NOTHING), 0);
        Message sequence = last(s.drainNotices(), MessageType.SEQ_NEW, Side.A);
        for (int streak = 0; streak < 12; streak++) {
            assertEquals(Math.min(3 + streak / 2, 8), sequence.fields().get(1).length(), "streak " + streak);
            sequence = last(submitRight(s, Side.A, sequence), MessageType.SEQ_NEW, Side.A);
        }
    }

    @Test
    void aRightAnswerPaysTheFormulaAndRaisesTheStreak() {
        MatchState s = match(withDrop(DropKind.NOTHING), 0);
        Message first = last(s.drainNotices(), MessageType.SEQ_NEW, Side.A);
        List<Notice> afterFirst = submitRight(s, Side.A, first);
        assertEquals("15", last(afterFirst, MessageType.SEQ_RESULT, Side.A).fields().get(2),
                "length 3 x base 5 x multiplier 1.0");
        assertEquals(15, s.gold(Side.A));
        assertEquals(1, s.streak(Side.A));

        Message second = last(afterFirst, MessageType.SEQ_NEW, Side.A);
        assertEquals(3, second.fields().get(1).length(), "the length does not change until streak 2");
        List<Notice> afterSecond = submitRight(s, Side.A, second);
        assertEquals("18", last(afterSecond, MessageType.SEQ_RESULT, Side.A).fields().get(2),
                "multiplier 1.2 at streak 1");
        assertEquals(33, s.gold(Side.A));
    }

    @Test
    void aWrongKeyResetsTheStreakAndPaysNothing() {
        MatchState s = match(withDrop(DropKind.NOTHING), 0);
        List<Notice> afterFirst = submitRight(s, Side.A, last(s.drainNotices(), MessageType.SEQ_NEW, Side.A));
        Message second = last(afterFirst, MessageType.SEQ_NEW, Side.A);
        Message result = last(submit(s, Side.A, second, "X", ANSWER), MessageType.SEQ_RESULT, Side.A);
        assertEquals("0", result.fields().get(0), "not ok");
        assertEquals("0", result.fields().get(1), "the streak is back to 0");
        assertEquals(15, s.gold(Side.A), "the missed sequence paid nothing");
    }

    @Test
    void anAnswerTypedTooFastIsRejected() {
        MatchState s = match(withDrop(DropKind.NOTHING), 0);
        Message sequence = last(s.drainNotices(), MessageType.SEQ_NEW, Side.A);
        List<Notice> notices = submit(s, Side.A, sequence, sequence.fields().get(1), SENT + 1_000_000L);
        Message result = last(notices, MessageType.SEQ_RESULT, Side.A);
        assertEquals("0", result.fields().get(0));
        assertEquals("0", result.fields().get(2), "no gold for a rejected answer");
        assertEquals(0, s.gold(Side.A));
    }

    @Test
    void goldenHourAndOvertimeTogetherQuadrupleTheGold() {
        MatchState s = match(withDrop(DropKind.NOTHING), 0);
        s.beginTick(360_000);
        s.beginTick(50);
        assertTrue(s.isOvertime());
        s.side(Side.A).startGoldenHour(15_000);
        Message sequence = last(s.drainNotices(), MessageType.SEQ_NEW, Side.A);
        submitRight(s, Side.A, sequence);
        assertEquals(60, s.gold(Side.A), "15 base x2 golden hour x2 overtime");
    }

    @Test
    void streakShieldKeepsTheStreakButTheMissedSequencePaysNothing() {
        MatchState s = match(withDrop(DropKind.NOTHING), 0);
        List<Notice> afterFirst = submitRight(s, Side.A, last(s.drainNotices(), MessageType.SEQ_NEW, Side.A));
        s.startTimer(Side.A, PowerType.STREAK_SHIELD);
        Message second = last(afterFirst, MessageType.SEQ_NEW, Side.A);
        Message result = last(submit(s, Side.A, second, "X", ANSWER), MessageType.SEQ_RESULT, Side.A);
        assertEquals("0", result.fields().get(0), "the sequence still counts as missed");
        assertEquals("1", result.fields().get(1), "but the streak of 1 is kept");
        assertEquals(1, s.streak(Side.A));
        assertEquals(15, s.gold(Side.A));
    }

    @Test
    void anAnswerToAnOldSequenceIsRefused() {
        MatchState s = match(withDrop(DropKind.NOTHING), 0);
        Message first = last(s.drainNotices(), MessageType.SEQ_NEW, Side.A);
        submitRight(s, Side.A, first);
        assertEquals(ActionResult.STALE_SEQUENCE,
                s.submitSequence(Side.A, idOf(first), first.fields().get(1), ANSWER));
    }

    @Test
    void aChestPaysOnceAndOnlyItsOwnerCanClaimIt() {
        MatchState s = match(withDrop(DropKind.CHEST), 0);
        List<Notice> afterFirst = submitRight(s, Side.A, last(s.drainNotices(), MessageType.SEQ_NEW, Side.A));
        long id = idOf(first(afterFirst, MessageType.ITEM_SPAWN));
        assertEquals(ActionResult.NO_SUCH_ITEM, s.claimItem(Side.B, id));
        assertEquals(ActionResult.OK, s.claimItem(Side.A, id));
        assertEquals(15 + 150, s.gold(Side.A));
        assertEquals(ActionResult.NO_SUCH_ITEM, s.claimItem(Side.A, id));
    }

    @Test
    void aChestCannotBeClaimedAfterItExpires() {
        MatchState s = match(withDrop(DropKind.CHEST), 0);
        List<Notice> afterFirst = submitRight(s, Side.A, last(s.drainNotices(), MessageType.SEQ_NEW, Side.A));
        long id = idOf(first(afterFirst, MessageType.ITEM_SPAWN));
        s.beginTick(10_000);
        assertEquals(ActionResult.ITEM_EXPIRED, s.claimItem(Side.A, id));
        assertEquals(15, s.gold(Side.A), "the expired chest paid nothing");
    }

    @Test
    void aSabotageCrateCutsAnEnemyTowerByAQuarter() {
        MatchState s = new MatchState(withDrop(DropKind.CRATE), 7L, 1000);
        s.observeWallClock(SENT);
        s.startMinigames();
        assertEquals(ActionResult.OK, s.buildTower(Side.B, 0, TowerType.ARROW_TOWER));
        Tower tower = s.towers().get(0);
        int before = tower.hp();
        List<Notice> afterFirst = submitRight(s, Side.A, last(s.drainNotices(), MessageType.SEQ_NEW, Side.A));
        long id = idOf(first(afterFirst, MessageType.ITEM_SPAWN));
        assertEquals(ActionResult.OK, s.claimItem(Side.A, id));
        assertEquals(before - (int) (tower.maxHp() * 0.25), tower.hp());
    }

    @Test
    void aPopupPowerIsFreeAndWorksWithoutCostOrCooldown() {
        MatchState s = match(withDrop(DropKind.POWER_VOLLEY), 0);
        Troop enemy = s.placeTroop(Side.B, TroopType.MILITIA, 300, false);
        List<Notice> afterFirst = submitRight(s, Side.A, last(s.drainNotices(), MessageType.SEQ_NEW, Side.A));
        long id = idOf(first(afterFirst, MessageType.ITEM_SPAWN));
        long gold = s.gold(Side.A);
        assertEquals(ActionResult.OK, s.claimItem(Side.A, id));
        assertTrue(s.gold(Side.A) >= gold, "no cost (a kill may even pay a bounty)");
        assertTrue(enemy.isDead(), "the volley hit the enemy on A's half");
        assertEquals(0, s.cooldownLeftMs(Side.A, PowerType.VOLLEY), "no cooldown either");
    }

    @Test
    void surrenderEndsTheMatchForTheOtherSide() {
        MatchState s = match(withDrop(DropKind.NOTHING), 0);
        assertEquals(ActionResult.OK, s.surrender(Side.A));
        assertTrue(s.isEnded());
        assertEquals(Side.B, s.winner());
        assertEquals(EndReason.SURRENDER, s.endReason());
        assertEquals(ActionResult.MATCH_OVER, s.submitSequence(Side.B, 1, "U", ANSWER));
    }

    @Test
    void aMeteorTellsBothSidesWhenItStarts() {
        MatchState s = match(withDrop(DropKind.NOTHING), 10_000);
        s.drainNotices();
        assertEquals(ActionResult.OK, s.usePower(Side.A, PowerType.METEOR));
        List<Notice> events = s.drainNotices().stream()
                .filter(n -> n.message().type() == MessageType.EVENT
                        && n.message().fields().get(0).equals("METEOR_START")).toList();
        assertEquals(2, events.size(), "both players see the warning");
        Message warning = events.get(0).message();
        assertEquals("METEOR_START", warning.fields().get(0));
        assertEquals("B", warning.fields().get(1), "the target is the other castle");
        assertEquals("5000", warning.fields().get(2), "the fall takes 5 s");
    }
}
