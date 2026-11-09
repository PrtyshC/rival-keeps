package com.rivalkeeps.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.function.BooleanSupplier;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.rivalkeeps.shared.Message;
import com.rivalkeeps.shared.MessageType;

/** Challenges with real threads and a real timer, but no sockets. */
class ChallengeServiceTest {

    private SessionRegistry registry;
    private RecordingStarter starter;
    private ScheduledExecutorService timers;

    @BeforeEach
    void setUp() {
        registry = new SessionRegistry();
        starter = new RecordingStarter();
        timers = Executors.newSingleThreadScheduledExecutor();
    }

    @AfterEach
    void tearDown() {
        timers.shutdownNow();
    }

    private Session player(String name, RecordingSink sink) {
        return registry.add(name, 1000, sink);
    }

    private static long challengeId(RecordingSink target) {
        return Long.parseLong(target.of(MessageType.CHALLENGE_IN).findFirst().orElseThrow().fields().get(0));
    }

    @Test
    void twoChallengesAcceptedAtOnceMakeExactlyOneMatch() throws Exception {
        ChallengeService service = new ChallengeService(registry, starter, timers, 30_000);
        RecordingSink targetSink = new RecordingSink();
        Session target = player("target", targetSink);
        Session first = player("first", new RecordingSink());
        Session second = player("second", new RecordingSink());

        runTogether(() -> service.challenge(first, "target"), () -> service.challenge(second, "target"));
        List<Message> incoming = targetSink.of(MessageType.CHALLENGE_IN).toList();
        assertEquals(2, incoming.size(), "both challenges reach the target");

        long a = Long.parseLong(incoming.get(0).fields().get(0));
        long b = Long.parseLong(incoming.get(1).fields().get(0));
        runTogether(() -> service.accept(target, a), () -> service.accept(target, b));

        assertEquals(1, starter.pvp.size(), "exactly one match is created");
        assertEquals(PlayerState.IN_MATCH, target.state());
        long inMatch = List.of(first, second).stream().filter(s -> s.state() == PlayerState.IN_MATCH).count();
        long backInLobby = List.of(first, second).stream().filter(s -> s.state() == PlayerState.LOBBY).count();
        assertEquals(1, inMatch, "one challenger is in the match");
        assertEquals(1, backInLobby, "the other goes back to the lobby");
    }

    @Test
    void anUnansweredChallengeExpires() throws Exception {
        ChallengeService service = new ChallengeService(registry, starter, timers, 50);
        RecordingSink targetSink = new RecordingSink();
        RecordingSink challengerSink = new RecordingSink();
        Session target = player("target", targetSink);
        Session challenger = player("challenger", challengerSink);

        service.challenge(challenger, "target");
        waitUntil(() -> challengerSink.of(MessageType.CHALLENGE_UPDATE)
                .anyMatch(m -> m.fields().get(1).equals("EXPIRED")));

        assertEquals(PlayerState.LOBBY, challenger.state());
        assertEquals(PlayerState.LOBBY, target.state());
        assertTrue(starter.pvp.isEmpty());
        assertTrue(targetSink.of(MessageType.CHALLENGE_UPDATE).anyMatch(m -> m.fields().get(1).equals("EXPIRED")));
    }

    @Test
    void aDeclinedChallengeReturnsTheChallengerToTheLobby() {
        ChallengeService service = new ChallengeService(registry, starter, timers, 30_000);
        RecordingSink targetSink = new RecordingSink();
        RecordingSink challengerSink = new RecordingSink();
        Session target = player("target", targetSink);
        Session challenger = player("challenger", challengerSink);

        service.challenge(challenger, "target");
        service.decline(target, challengeId(targetSink));

        assertEquals(PlayerState.LOBBY, challenger.state());
        assertTrue(challengerSink.of(MessageType.CHALLENGE_UPDATE).anyMatch(m -> m.fields().get(1).equals("DECLINED")));
        assertTrue(starter.pvp.isEmpty());
    }

    @Test
    void aPlayerInTheQueueCannotChallenge() {
        ChallengeService service = new ChallengeService(registry, starter, timers, 30_000);
        RecordingSink challengerSink = new RecordingSink();
        Session challenger = player("challenger", challengerSink);
        player("target", new RecordingSink());
        challenger.moveTo(PlayerState.LOBBY, PlayerState.QUEUED);

        service.challenge(challenger, "target");

        assertTrue(challengerSink.of(MessageType.ERROR).anyMatch(m -> m.fields().get(0).equals("BUSY")));
        assertEquals(PlayerState.QUEUED, challenger.state());
    }

    @Test
    void aChallengeEndsIfTheChallengerLeaves() {
        ChallengeService service = new ChallengeService(registry, starter, timers, 30_000);
        RecordingSink targetSink = new RecordingSink();
        Session target = player("target", targetSink);
        Session challenger = player("challenger", new RecordingSink());

        service.challenge(challenger, "target");
        challenger.disconnected();
        service.cancelFor(challenger);

        assertTrue(targetSink.of(MessageType.CHALLENGE_UPDATE).anyMatch(m -> m.fields().get(1).equals("CANCELLED")));
        assertEquals(PlayerState.LOBBY, target.state());
    }

    @Test
    void anAcceptAfterExpiryIsRefused() throws Exception {
        ChallengeService service = new ChallengeService(registry, starter, timers, 30);
        RecordingSink targetSink = new RecordingSink();
        Session target = player("target", targetSink);
        Session challenger = player("challenger", new RecordingSink());

        service.challenge(challenger, "target");
        long id = challengeId(targetSink);
        waitUntil(() -> challenger.state() == PlayerState.LOBBY);
        service.accept(target, id);

        assertTrue(targetSink.of(MessageType.ERROR).anyMatch(m -> m.fields().get(0).equals("NO_CHALLENGE")));
        assertTrue(starter.pvp.isEmpty());
    }

    /** Starts both actions at the same instant on two threads and waits for both to finish. */
    private static void runTogether(Runnable first, Runnable second) throws InterruptedException {
        CountDownLatch go = new CountDownLatch(1);
        Thread a = new Thread(() -> await(go, first));
        Thread b = new Thread(() -> await(go, second));
        a.start();
        b.start();
        go.countDown();
        a.join();
        b.join();
    }

    private static void await(CountDownLatch go, Runnable action) {
        try {
            go.await();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return;
        }
        action.run();
    }

    private static void waitUntil(BooleanSupplier condition) throws InterruptedException {
        long deadline = System.currentTimeMillis() + 5_000;
        while (!condition.getAsBoolean()) {
            if (System.currentTimeMillis() > deadline) {
                throw new AssertionError("condition not met in time");
            }
            Thread.sleep(10);
        }
    }
}
