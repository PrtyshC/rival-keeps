package com.rivalkeeps.client.tutorial;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.rivalkeeps.client.tutorial.TutorialStep.Kind;
import com.rivalkeeps.shared.Message;
import com.rivalkeeps.shared.MessageType;

/** Plays the whole tutorial with a scripted headless player: every DO step can be finished, then free play. */
class TutorialSessionTest {

    @Test
    void everyStepCanBeCompletedThroughToFreePlay() throws Exception {
        TutorialSession session = new TutorialSession(TutorialTestSupport.quickConfig());
        TutorialTestSupport player = new TutorialTestSupport();
        List<String> visited = new ArrayList<>();
        session.start();
        try {
            TutorialTestSupport.await("free play", () -> {
                record(visited, session);
                player.step(session);
                record(visited, session);
                return session.script().isFreePlay();
            });
            // Explain steps may flash past in one beat; every doing step must have been seen and finished.
            List<String> doing = TutorialSteps.build(TutorialTestSupport.quickConfig()).stream()
                    .filter(step -> step.kind() == Kind.DO).map(TutorialStep::id).toList();
            assertEquals(doing, visited.stream().filter(doing::contains).toList());
            assertEquals("free", visited.get(visited.size() - 1));
            // The real match starts: a second MATCH_START arrives and snapshots keep coming.
            List<Message> starts = new ArrayList<>();
            TutorialTestSupport.await("the free-play match", () -> {
                session.poll(m -> {
                    player.onMessage(session, m);
                    if (m.type() == MessageType.MATCH_START) {
                        starts.add(m);
                    }
                });
                return !starts.isEmpty() && session.snapshot() != null;
            });
            assertEquals("2", starts.get(0).fields().get(0));
            assertTrue(session.game().aiActive());
            assertFalse(session.hasEnded());
        } finally {
            session.stop();
        }
    }

    private static void record(List<String> visited, TutorialSession session) {
        String id = session.script().current().id();
        if (visited.isEmpty() || !visited.get(visited.size() - 1).equals(id)) {
            visited.add(id);
        }
    }

    @Test
    void aDoingStepRunsTheMatchWithoutAnyInput() throws Exception {
        TutorialSession session = new TutorialSession(TutorialTestSupport.quickConfig());
        TutorialTestSupport player = new TutorialTestSupport();
        session.start();
        try {
            TutorialTestSupport.await("the first doing step", () -> {
                player.step(session);
                return session.script().current().kind() == Kind.DO && session.snapshot() != null;
            });
            long tickBefore = session.snapshot().tick();
            TutorialTestSupport.await("ticks", () -> {
                session.poll(m -> player.onMessage(session, m));
                return session.snapshot().tick() > tickBefore + 5;
            });
        } finally {
            session.stop();
        }
    }

    @Test
    void theBasicTutorialReachesFreePlayWithoutUpgradesPowersOrMeteor() throws Exception {
        var config = TutorialTestSupport.quickConfig();
        List<TutorialStep> steps = TutorialSteps.build(config, TutorialMode.BASIC);
        assertTrue(steps.size() <= 12 && steps.size() >= 9, "about ten steps: " + steps.size());
        var forbidden = java.util.Set.of(MessageType.BUY_UPGRADE, MessageType.USE_POWER, MessageType.SELL_TOWER);
        for (TutorialStep step : steps) {
            assertTrue(java.util.Collections.disjoint(step.allowed(), forbidden), step.id());
            String t = step.text().toLowerCase();
            assertFalse(t.contains("upgrade") || t.contains("power") || t.contains("meteor")
                    || t.contains("overtime") || t.contains("sell") || t.contains("relic"), step.id());
            long sentences = t.replaceAll("[0-9][.]", "").chars().filter(c -> c == '.' || c == '!' || c == '?').count();
            assertTrue(sentences <= (step.kind() == Kind.DO ? 5 : 2), step.id() + " has " + sentences);
        }
        TutorialSession session = new TutorialSession(config, TutorialMode.BASIC);
        TutorialTestSupport player = new TutorialTestSupport();
        session.start();
        try {
            TutorialTestSupport.await("free play", () -> {
                player.step(session);
                return session.script().isFreePlay();
            });
            assertEquals(steps.size(), session.script().count());
        } finally {
            session.stop();
        }
    }
}
