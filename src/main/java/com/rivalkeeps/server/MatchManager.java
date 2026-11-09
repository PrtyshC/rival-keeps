package com.rivalkeeps.server;

import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Owns the shared tick scheduler (plan 8.1). Every match ticks on this pool; a match never runs two ticks
 * at once, because scheduleAtFixedRate does not overlap a task with itself. A finished match is cancelled
 * on the first tick that sees it is over.
 */
public final class MatchManager {

    private static final Logger LOG = Logger.getLogger(MatchManager.class.getName());

    private final ScheduledExecutorService scheduler;

    public MatchManager(int threads) {
        AtomicInteger names = new AtomicInteger();
        this.scheduler = Executors.newScheduledThreadPool(threads, task -> {
            Thread thread = new Thread(task, "tick-" + names.incrementAndGet());
            thread.setDaemon(true);
            return thread;
        });
    }

    public void start(Match match) {
        AtomicReference<ScheduledFuture<?>> handle = new AtomicReference<>();
        ScheduledFuture<?> future = scheduler.scheduleAtFixedRate(() -> {
            try {
                if (match.tick()) {
                    ScheduledFuture<?> self = handle.get();
                    if (self != null) {
                        self.cancel(false);
                    }
                }
            } catch (RuntimeException | Error e) {
                LOG.log(Level.SEVERE, "match " + match.id() + " tick failed; stopping it", e);
                ScheduledFuture<?> self = handle.get();
                if (self != null) {
                    self.cancel(false);
                }
            }
        }, match.tickMs(), match.tickMs(), TimeUnit.MILLISECONDS);
        handle.set(future);
    }

    public void shutdown() {
        scheduler.shutdownNow();
    }
}
