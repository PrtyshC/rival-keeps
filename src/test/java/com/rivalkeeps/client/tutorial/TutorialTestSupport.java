package com.rivalkeeps.client.tutorial;

import java.util.HashMap;
import java.util.Map;
import java.util.function.BooleanSupplier;

import com.rivalkeeps.server.db.SeedConfig;
import com.rivalkeeps.shared.GameConfig;
import com.rivalkeeps.shared.Message;
import com.rivalkeeps.shared.MessageType;

/**
 * Shared helpers for the tutorial tests: a config with short waits so a whole tutorial runs in seconds, a
 * wait-until helper, and a scripted headless player that does what each lesson asks. No Swing.
 */
final class TutorialTestSupport {

    private static final long KEY_MS = 70;

    private String seqId;
    private String seqKeys;
    private long seqAt;
    private boolean readySent;

    /** The seed numbers with a short watch step and roomy arrow timers, so a slow test machine is safe. */
    static GameConfig quickConfig() {
        return quickConfig(600);
    }

    static GameConfig quickConfig(long watchMs) {
        GameConfig base = SeedConfig.get();
        Map<String, Double> settings = new HashMap<>(base.settings());
        settings.put("tutorial_watch_ms", (double) watchMs);
        settings.put("tutorial_sequence_min_ms", 20_000.0);
        return new GameConfig(base.troops(), base.towers(), base.upgrades(), base.powers(), settings, base.drops());
    }

    static void await(String what, BooleanSupplier condition) throws InterruptedException {
        long end = System.nanoTime() + 20_000_000_000L;
        while (!condition.getAsBoolean()) {
            if (System.nanoTime() > end) {
                throw new AssertionError("timed out waiting for " + what);
            }
            Thread.sleep(10);
        }
    }

    /** Remembers the newest arrow sequence and answers the match's READY, like the battle screen does. */
    void onMessage(TutorialSession session, Message m) {
        if (m.type() == MessageType.SEQ_NEW) {
            seqId = m.fields().get(0);
            seqKeys = m.fields().get(1);
            seqAt = System.nanoTime();
        }
        if (m.type() == MessageType.MATCH_START) {
            session.link().send(Message.of(MessageType.READY, m.fields().get(0)));
        }
    }

    /** Types the open sequence correctly, once it has been open long enough not to look inhuman. */
    void answerSequence(TutorialSession session) {
        if (seqId != null && System.nanoTime() - seqAt > seqKeys.length() * KEY_MS * 1_000_000L) {
            session.link().send(Message.of(MessageType.SEQ_SUBMIT, seqId, seqKeys));
            seqId = null;
        }
    }

    /** One beat of the scripted player: drain, then do what the current step wants. */
    void step(TutorialSession session) {
        session.poll(m -> onMessage(session, m));
        act(session);
    }

    /** Does what the current step asks, without draining messages (the caller already does). */
    void act(TutorialSession session) {
        TutorialStep step = session.script().current();
        switch (step.kind()) {
            case EXPLAIN -> session.next();
            case DO -> doStep(session, step.id());
            case FREE -> { }
        }
    }

    private void doStep(TutorialSession session, String id) {
        answerSequence(session);
        switch (id) {
            case "buy-troop" -> send(session, MessageType.BUY_TROOP, "MILITIA");
            case "build-tower" -> send(session, MessageType.BUILD_TOWER, "0", "ARROW_TOWER");
            case "buy-upgrade" -> send(session, MessageType.BUY_UPGRADE, "MASONRY");
            case "use-power" -> send(session, MessageType.USE_POWER, "STREAK_SHIELD");
            default -> { }
        }
    }

    private static void send(TutorialSession session, MessageType type, String... fields) {
        session.link().send(Message.of(type, fields));
    }
}
