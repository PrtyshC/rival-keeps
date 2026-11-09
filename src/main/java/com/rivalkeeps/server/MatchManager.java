package com.rivalkeeps.server;

import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Owns the shared tick scheduler (plan 8.1). Every match ticks on this pool; a match never runs two ticks
 * at once, because scheduleAtFixedRate does not overlap a task with itself. A finished match is cancelled
 * on the first tick that sees it is over, and its end callback runs once, outside the match lock.
 */
public final class MatchManager {

    private static final Logger LOG = Logger.getLogger(MatchManager.class.getName());

    private final ScheduledExecutorService scheduler;
    private final ServerStats stats;
    private final AtomicInteger active = new AtomicInteger();

    public MatchManager(int threads, ServerStats stats) {
        AtomicInteger names = new AtomicInteger();
        this.scheduler = Executors.newScheduledThreadPool(threads, task -> {
            Thread thread = new Thread(task, "tick-" + names.incrementAndGet());
            thread.setDaemon(true);
            return thread;
        });
        this.stats = stats;
    }

    /** Starts ticking a match. onEnd runs once when the match ends, for any reason. */
    public void start(Match match, Runnable onEnd) {
        active.incrementAndGet();
        AtomicReference<ScheduledFuture<?>> handle = new AtomicReference<>();
        AtomicBoolean ended = new AtomicBoolean();
        Runnable finish = () -> {
            ScheduledFuture<?> self = handle.get();
            if (self != null) {
                self.cancel(false);
            }
            if (ended.compareAndSet(false, true)) {
                active.decrementAndGet();
                onEnd.run();
            }
        };
        ScheduledFuture<?> future = scheduler.scheduleAtFixedRate(() -> {
            try {
                long began = System.nanoTime();
                boolean over = match.tick();
                stats.recordTick(System.nanoTime() - began);
                if (over) {
                    finish.run();
                }
            } catch (RuntimeException | Error e) {
                LOG.log(Level.SEVERE, "match " + match.id() + " tick failed; stopping it", e);
                finish.run();
            }
        }, match.tickMs(), match.tickMs(), TimeUnit.MILLISECONDS);
        handle.set(future);
    }

    /** The shared pool. AI decisions run here too, so a match has one set of threads to think about. */
    public ScheduledExecutorService scheduler() {
        return scheduler;
    }

    public int activeMatches() {
        return active.get();
    }

    public void shutdown() {
        scheduler.shutdownNow();
    }
}
