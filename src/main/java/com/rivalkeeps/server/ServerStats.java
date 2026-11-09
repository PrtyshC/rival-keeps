package com.rivalkeeps.server;

import java.util.Locale;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Tick timing for the server log (plan 6.8). Tick threads record each match tick; the lobby timer takes and
 * clears the numbers every log period. The three counters are read one by one, so a line may be off by a
 * tick at the boundary. That is fine for a log.
 */
final class ServerStats {

    private static final double NANOS_PER_MS = 1_000_000.0;

    private final AtomicLong ticks = new AtomicLong();
    private final AtomicLong totalNanos = new AtomicLong();
    private final AtomicLong maxNanos = new AtomicLong();

    void recordTick(long nanos) {
        ticks.incrementAndGet();
        totalNanos.addAndGet(nanos);
        maxNanos.accumulateAndGet(nanos, Math::max);
    }

    /** One log line for the period just ended, then the counters start again from zero. */
    String summaryAndReset(int activeMatches) {
        long count = ticks.getAndSet(0);
        long total = totalNanos.getAndSet(0);
        long max = maxNanos.getAndSet(0);
        double avgMs = count == 0 ? 0 : total / (double) count / NANOS_PER_MS;
        return String.format(Locale.ROOT, "stats: %d active matches, %d ticks, avg tick %.2f ms, max tick %.2f ms",
                activeMatches, count, avgMs, max / NANOS_PER_MS);
    }
}
