package com.rivalkeeps.server;

import com.rivalkeeps.server.db.SeedConfig;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.Test;

import com.rivalkeeps.shared.GameConfig;
import com.rivalkeeps.shared.MessageType;
import com.rivalkeeps.shared.Side;

/** Ten matches tick at once on ten threads, with fake connections. No match may fail or touch another. */
class MatchConcurrencyTest {

    private static final int MATCHES = 10;
    private static final int TICKS = 200;

    @Test
    void tenMatchesTickAtTheSameTimeWithoutErrors() throws Exception {
        GameConfig config = SeedConfig.get();
        List<Match> matches = new ArrayList<>();
        List<RecordingSink> sinksA = new ArrayList<>();
        for (int i = 0; i < MATCHES; i++) {
            RecordingSink a = new RecordingSink();
            RecordingSink b = new RecordingSink();
            Match match = new Match(i + 1, config, 100L + i, a, b);
            match.onReady(Side.A);
            match.onReady(Side.B);
            matches.add(match);
            sinksA.add(a);
        }

        ExecutorService pool = Executors.newFixedThreadPool(MATCHES);
        CyclicBarrier together = new CyclicBarrier(MATCHES);
        List<Future<?>> done = new ArrayList<>();
        for (Match match : matches) {
            done.add(pool.submit(() -> {
                together.await();
                for (int t = 0; t < TICKS; t++) {
                    match.tick();
                }
                return null;
            }));
        }
        for (Future<?> f : done) {
            f.get();
        }
        pool.shutdownNow();

        for (RecordingSink a : sinksA) {
            assertTrue(a.has(MessageType.STATE), "every match sent snapshots");
            assertTrue(a.of(MessageType.MATCH_END).noneMatch(m -> m.fields().get(1).equals("ERROR")),
                    "no match stopped after an error");
        }
        assertEquals(MATCHES, matches.size());
    }
}
