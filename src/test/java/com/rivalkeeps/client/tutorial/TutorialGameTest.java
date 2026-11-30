package com.rivalkeeps.client.tutorial;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.rivalkeeps.server.db.SeedConfig;
import com.rivalkeeps.shared.GameConfig;
import com.rivalkeeps.shared.Message;
import com.rivalkeeps.shared.MessageType;

/** The local match behind the tutorial: pauses, filters, the computer lord, and clean shutdown. */
class TutorialGameTest {

    private final List<Message> seen = new ArrayList<>();
    private String seqId;
    private String seqKeys;

    private static GameConfig shortTimers() {
        GameConfig base = SeedConfig.get();
        var settings = new HashMap<>(base.settings());
        settings.put("tutorial_sequence_min_ms", 1000.0);
        settings.put("tutorial_sequence_ms_per_key", 100.0);
        return new GameConfig(base.troops(), base.towers(), base.upgrades(), base.powers(), settings, base.drops());
    }

    private void drain(TutorialGame game) {
        for (Message m = game.nextEvent(); m != null; m = game.nextEvent()) {
            seen.add(m);
            if (m.type() == MessageType.MATCH_START) {
                game.send(Message.of(MessageType.READY, m.fields().get(0)));
            } else if (m.type() == MessageType.SEQ_NEW) {
                seqId = m.fields().get(0);
                seqKeys = m.fields().get(1);
            }
        }
    }

    private TutorialGame running() throws Exception {
        TutorialGame game = new TutorialGame(shortTimers());
        game.allow(m -> true);
        game.start();
        TutorialTestSupport.await("the first snapshot", () -> {
            drain(game);
            return game.latest() != null && seqId != null;
        });
        return game;
    }

    @Test
    void aLongPauseCostsNoStreakAndGivesAFreshSequence() throws Exception {
        TutorialGame game = running();
        try {
            game.resume();
            TutorialTestSupport.await("a running match", () -> {
                drain(game);
                return game.latest().snapshot().tick() > 0 && seqId != null;
            });
            Thread.sleep(300);
            drain(game);
            game.send(Message.of(MessageType.SEQ_SUBMIT, seqId, seqKeys));
            TutorialTestSupport.await("streak 1", () -> {
                drain(game);
                return game.latest().snapshot().myStreak() == 1;
            });
            String oldId = seqId;
            game.pause();
            // Far longer than the 1 s sequence limit: a clock that kept running would break the streak.
            Thread.sleep(2500);
            drain(game);
            seen.clear();
            game.resume();
            TutorialTestSupport.await("a new sequence", () -> {
                drain(game);
                return !seqId.equals(oldId);
            });
            assertEquals(1, game.latest().snapshot().myStreak());
            assertTrue(seen.stream().noneMatch(m -> m.type() == MessageType.SEQ_RESULT), "no timeout result");
            assertTrue(seen.stream().noneMatch(m -> m.type() == MessageType.PAUSED
                    || m.type() == MessageType.RESUMED), "pause chatter is swallowed");
            // And the learner can still answer the fresh sequence.
            Thread.sleep(300);
            game.send(Message.of(MessageType.SEQ_SUBMIT, seqId, seqKeys));
            TutorialTestSupport.await("streak 2", () -> {
                drain(game);
                return game.latest().snapshot().myStreak() == 2;
            });
        } finally {
            game.stop();
        }
    }

    @Test
    void theFilterBlocksWhatTheStepDoesNotAllow() throws Exception {
        TutorialGame game = running();
        try {
            game.allow(m -> m.type() == MessageType.SEQ_SUBMIT);
            long tick0 = game.latest().snapshot().tick();
            game.resume();
            TutorialTestSupport.await("running", () -> {
                drain(game);
                return game.latest().snapshot().tick() > tick0 + 2;
            });
            long gold = game.latest().snapshot().myGold();
            seen.clear();
            game.send(Message.of(MessageType.BUY_TROOP, "MILITIA"));
            drain(game);
            assertTrue(seen.stream().anyMatch(m -> m.type() == MessageType.ERROR
                    && m.fields().get(0).equals("TUTORIAL")));
            Thread.sleep(300);
            assertEquals(gold, game.latest().snapshot().myGold());
        } finally {
            game.stop();
        }
    }

    @Test
    void theComputerLordSleepsInLessonsAndWakesInFreePlay() throws Exception {
        TutorialGame game = running();
        try {
            game.resume();
            Thread.sleep(1500);
            assertFalse(game.aiActive());
            assertEquals(0, game.latest().snapshot().queueB());
            game.startFreePlay();
            TutorialTestSupport.await("the lord", game::aiActive);
            TutorialTestSupport.await("the second match", () -> {
                drain(game);
                return seen.stream().filter(m -> m.type() == MessageType.MATCH_START).count() == 2
                        && game.latest() != null;
            });
            assertTrue(game.isFreePlay());
        } finally {
            game.stop();
        }
    }

    @Test
    void stopEndsEveryThreadAndCanBeCalledTwice() throws Exception {
        TutorialGame game = running();
        game.resume();
        game.startFreePlay();
        TutorialTestSupport.await("free play", game::aiActive);
        game.stop();
        game.stop();
        TutorialTestSupport.await("the ticker to end", () -> Thread.getAllStackTraces().keySet().stream()
                .noneMatch(t -> t.getName().equals("tutorial-ticker") && t.isAlive()));
    }

    @Test
    void tutorialNumbersNeverLeakIntoTheSharedConfig() {
        GameConfig base = SeedConfig.get();
        var before = new HashMap<>(base.settings());
        GameConfig lesson = TutorialConfig.lesson(base);
        GameConfig free = TutorialConfig.freePlay(base);
        assertEquals(before, base.settings());
        assertEquals(base.setting("tutorial_start_gold"), lesson.setting("start_gold"));
        assertEquals(base.setting("tutorial_lesson_castle_hp"), lesson.setting("castle_hp"));
        assertEquals(base.setting("castle_hp"), free.setting("castle_hp"));
        assertEquals(base.setting("tutorial_ai_decision_ms"), free.setting("ai_easy_decision_ms"));
        assertTrue(free.setting("ai_easy_decision_ms") > base.setting("ai_easy_decision_ms"));
        assertEquals(0.0, base.setting("start_gold"));
        assertEquals(1100.0, base.setting("ai_easy_decision_ms"));
    }

    @Test
    void pauseResumeAndFreePlayAfterStopDoNotThrow() throws Exception {
        TutorialGame game = running();
        game.stop();
        game.pause();
        game.resume();
        game.startFreePlay();
        game.send(Message.of(MessageType.READY, "1"));
    }

    @Test
    void theComputerLordSchedulingAfterShutdownDoesNotThrow() {
        var timers = java.util.concurrent.Executors.newSingleThreadScheduledExecutor();
        com.rivalkeeps.server.ai.AiLord lord = new com.rivalkeeps.server.ai.AiLord(SeedConfig.get(),
                com.rivalkeeps.shared.AiLevel.EASY, timers, new java.util.Random(1));
        timers.shutdownNow();
        lord.send(Message.of(MessageType.SEQ_NEW, "1", "UDLR"));
    }

    @Test
    void lessonCastlesReadAsRealOnesOnTheScreen() throws Exception {
        TutorialGame game = running();
        try {
            var s = game.latest().snapshot();
            int real = (int) SeedConfig.get().setting("castle_hp");
            assertEquals(real, s.castleAHp());
            assertEquals(real, s.castleAMax());
            assertEquals(real, s.castleBHp());
        } finally {
            game.stop();
        }
        var tiny = new com.rivalkeeps.shared.Snapshot(1, 0, false, 0, 0, 3, 30, 0, 30, java.util.List.of(),
                java.util.Map.of(), java.util.Map.of(), java.util.Map.of(), 0, 0, java.util.Map.of(), 0);
        var shown = TutorialConfig.scaleCastles(tiny, 0.1);
        assertEquals(1, shown.castleAHp(), "a living castle never shows as dead");
        assertEquals(3, shown.castleAMax());
        assertEquals(0, shown.castleBHp());
    }

    @Test
    void surrenderInALessonIsHandedToTheScreenInsteadOfEndingTheMatch() throws Exception {
        TutorialGame game = running();
        try {
            int[] asked = new int[1];
            game.onLessonSurrender(() -> asked[0]++);
            game.resume();
            game.send(Message.of(MessageType.SURRENDER));
            assertEquals(1, asked[0]);
            Thread.sleep(300);
            drain(game);
            assertTrue(seen.stream().noneMatch(m -> m.type() == MessageType.MATCH_END));
            assertFalse(game.isOver());
        } finally {
            game.stop();
        }
    }
}
