package com.rivalkeeps.bot;

import java.io.PrintStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import com.rivalkeeps.server.db.SeedConfig;
import com.rivalkeeps.shared.GameConfig;
import com.rivalkeeps.shared.Protocol;

/**
 * The stress test (spec Phase 11). It starts 2N headless bots against a running server, pairs them by
 * challenge into N matches that all run at once, waits for every match to end, and prints what happened.
 * Bots are test tools; they never open a window. The in-game opponent is the server's AiLord, not this.
 */
public final class BotMain {

    /** How long past the planned match length a run may take before it counts as stuck. */
    private static final long GRACE_SECONDS = 60;
    private static final long NO_LIMIT_SECONDS = 30 * 60;

    private BotMain() {
    }

    public static void main(String[] args) {
        String host = Protocol.DEFAULT_HOST;
        int port = Protocol.DEFAULT_PORT;
        int matches = 10;
        int seconds = 60;
        for (int i = 0; i + 1 < args.length; i++) {
            switch (args[i]) {
                case "--host" -> host = args[i + 1];
                case "--port" -> port = Integer.parseInt(args[i + 1]);
                case "--matches" -> matches = Integer.parseInt(args[i + 1]);
                case "--seconds" -> seconds = Integer.parseInt(args[i + 1]);
                default -> {
                }
            }
        }
        int errors = run(host, port, matches, seconds, System.out);
        System.exit(errors == 0 ? 0 : 1);
    }

    /**
     * Runs the whole test and returns the number of errors. seconds is how long each match lasts before the
     * challenger surrenders; 0 lets every match play to its natural end.
     */
    public static int run(String host, int port, int matches, int seconds, PrintStream out) {
        GameConfig config = SeedConfig.get();
        ScheduledExecutorService timers = Executors.newScheduledThreadPool(4, task -> {
            Thread thread = new Thread(task, "bot-timers");
            thread.setDaemon(true);
            return thread;
        });
        List<BotPlayer> bots = new ArrayList<>();
        for (int m = 0; m < matches; m++) {
            String waiter = String.format("bot_%03d", 2 * m + 1);
            String challenger = String.format("bot_%03d", 2 * m + 2);
            bots.add(new BotPlayer(waiter, null, 0, config, timers, new Random(2L * m + 1)));
            bots.add(new BotPlayer(challenger, waiter, seconds * 1000L, config, timers, new Random(2L * m + 2)));
        }
        out.println("starting " + bots.size() + " bots for " + matches + " matches on " + host + ":" + port);
        long began = System.nanoTime();
        bots.forEach(bot -> bot.start(host, port));

        long limitSeconds = seconds > 0 ? seconds + GRACE_SECONDS : NO_LIMIT_SECONDS;
        CompletableFuture<Void> all = CompletableFuture.allOf(
                bots.stream().map(BotPlayer::result).toArray(CompletableFuture[]::new));
        try {
            all.get(limitSeconds, TimeUnit.SECONDS);
        } catch (TimeoutException e) {
            out.println("ERROR: not every match ended within " + limitSeconds + " s");
        } catch (ExecutionException e) {
            // Counted per bot below.
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        timers.shutdownNow();
        return report(bots, matches, (System.nanoTime() - began) / 1_000_000_000.0, out);
    }

    private static int report(List<BotPlayer> bots, int matches, double tookSeconds, PrintStream out) {
        int errors = 0;
        int finishedBots = 0;
        Map<String, Integer> reasons = new TreeMap<>();
        for (BotPlayer bot : bots) {
            CompletableFuture<String> result = bot.result();
            if (!result.isDone()) {
                errors++;
                out.println("ERROR: a bot never finished its match");
            } else if (result.isCompletedExceptionally()) {
                errors++;
                out.println("ERROR: " + result.handle((ok, failure) -> failure.getMessage()).join());
            } else {
                finishedBots++;
                reasons.merge(result.join(), 1, Integer::sum);
            }
        }
        // Both bots of a match report its end, so two finished bots are one finished match.
        out.println("matches finished: " + finishedBots / 2 + " of " + matches);
        reasons.forEach((reason, count) -> out.println("  ended by " + reason + ": " + count / 2));
        out.println("errors: " + errors);
        out.printf("took %.1f s%n", tookSeconds);
        out.println("server tick times: see the \"stats:\" lines in the server window or logs\\server-*.log");
        return errors;
    }
}
