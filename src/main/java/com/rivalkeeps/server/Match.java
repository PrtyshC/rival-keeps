package com.rivalkeeps.server;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.ToIntFunction;
import java.util.logging.Level;
import java.util.logging.Logger;

import com.rivalkeeps.server.sim.ActionResult;
import com.rivalkeeps.server.sim.MatchState;
import com.rivalkeeps.server.sim.Notice;
import com.rivalkeeps.server.sim.Simulation;
import com.rivalkeeps.shared.GameConfig;
import com.rivalkeeps.shared.Message;
import com.rivalkeeps.shared.MessageType;
import com.rivalkeeps.shared.Side;
import com.rivalkeeps.shared.SnapshotCodec;

/**
 * One two-player game on the server (plan 8.2). Each tick it applies the queued player requests, runs the
 * simulation one step, and builds one snapshot per player. Requests arrive from reader threads into a
 * queue, so they never wait on the lock. Messages are sent only after the lock is released.
 */
public final class Match {

    private static final Logger LOG = Logger.getLogger(Match.class.getName());

    private enum Phase { WAITING_READY, COUNTDOWN, RUNNING, ENDED }

    private record Submitted(Side side, PlayerAction action) {
    }

    private record Outgoing(Side to, Message message) {
    }

    private final long id;
    private final long tickMs;
    private final MatchState state;
    private final Map<Side, MessageSink> sinks;
    private final ToIntFunction<Side> gainFor;
    private final ConcurrentLinkedQueue<Submitted> requests = new ConcurrentLinkedQueue<>();
    private final ReentrantLock lock = new ReentrantLock();

    /** What the match ended with. Read once, by the server, after the last tick. */
    public record Outcome(Side winner, String endReason, long durationMs, List<MatchEvent> events,
            int bestStreakA, int bestStreakB) {

        public int bestStreak(Side side) {
            return side == Side.A ? bestStreakA : bestStreakB;
        }
    }

    // Everything below is guarded by lock.
    private final EnumSet<Side> ready = EnumSet.noneOf(Side.class);
    private final Map<Long, Double> lastX = new HashMap<>();
    private Phase phase = Phase.WAITING_READY;
    private final List<String> logLines = new ArrayList<>();
    private final List<MatchEvent> events = new ArrayList<>();
    private final int[] bestStreak = new int[Side.values().length];
    private Side abandonedBy;
    private Side winnerSide;
    private String endReason;
    private double countdownLeftMs;
    private long shownSeconds;

    public Match(long id, GameConfig config, long seed, MessageSink sideA, MessageSink sideB) {
        this(id, config, seed, sideA, sideB, side -> 0);
    }

    /**
     * gainFor says how many rating points a side gains by winning; the other side loses the same. An unrated
     * match passes a function that always returns 0. The server works it out from the ratings at match start.
     */
    public Match(long id, GameConfig config, long seed, MessageSink sideA, MessageSink sideB,
            ToIntFunction<Side> gainFor) {
        this.id = id;
        this.tickMs = (long) config.setting("tick_ms");
        this.state = new MatchState(config, seed, (long) config.setting("start_gold"));
        this.sinks = Map.of(Side.A, sideA, Side.B, sideB);
        this.countdownLeftMs = config.setting("countdown_ms");
        this.gainFor = gainFor;
    }

    /** The result of a finished match. Call it only after tick has returned true. */
    public Outcome outcome() {
        lock.lock();
        try {
            return new Outcome(winnerSide, endReason, state.elapsedMs(), List.copyOf(events),
                    bestStreak[Side.A.ordinal()], bestStreak[Side.B.ordinal()]);
        } finally {
            lock.unlock();
        }
    }

    public long id() {
        return id;
    }

    public long tickMs() {
        return tickMs;
    }

    /** Called from a reader thread. The request is applied at the start of the next tick. */
    public void submit(Side side, PlayerAction action) {
        requests.add(new Submitted(side, action));
    }

    /** Called from a reader thread when a client says its battle screen is loaded. */
    public void onReady(Side side) {
        lock.lock();
        try {
            if (phase == Phase.WAITING_READY) {
                ready.add(side);
            }
        } finally {
            lock.unlock();
        }
    }

    /** Called when a player's connection drops. The other player gets a DISCONNECT result on the next tick. */
    public void abandon(Side side) {
        lock.lock();
        try {
            if (abandonedBy == null) {
                abandonedBy = side;
            }
        } finally {
            lock.unlock();
        }
    }

    /**
     * One tick, run by the scheduler. Returns true once the match is over, and keeps returning true on
     * every later call, so the scheduler can stop it whenever it notices.
     */
    public boolean tick() {
        List<Outgoing> out = new ArrayList<>();
        List<String> lines;
        RuntimeException failure = null;
        boolean over;
        lock.lock();
        try {
            state.observeWallClock(System.nanoTime());
            over = advance(out);
        } catch (RuntimeException e) {
            failure = e;
            phase = Phase.ENDED;
            over = true;
            endReason = "ERROR";
            // Both players get an end, so a crash shows as a result rather than a frozen screen.
            sendEnd(out, null, "ERROR");
        } finally {
            lines = takeLog();
            lock.unlock();
        }
        // File and console writes happen here, after the lock is released.
        lines.forEach(LOG::info);
        if (failure != null) {
            LOG.log(Level.SEVERE, "match " + id + " stopped after an error; both players were told", failure);
        }
        for (Outgoing o : out) {
            sinks.get(o.to()).send(o.message());
        }
        return over;
    }

    /** Caller holds the lock. Keeps a line to write once the lock is released. */
    private void log(String line) {
        logLines.add(line);
    }

    /** Caller holds the lock. Hands over the waiting log lines and clears them. */
    private List<String> takeLog() {
        List<String> out = new ArrayList<>(logLines);
        logLines.clear();
        return out;
    }

    /** Caller holds the lock. Fills out with the messages to send and returns true when the match is over. */
    private boolean advance(List<Outgoing> out) {
        if (phase == Phase.ENDED) {
            return true;
        }
        if (abandonedBy != null) {
            endAbandoned(out);
            return true;
        }
        if (phase != Phase.RUNNING) {
            rejectRequestsNotStarted(out);
        }
        switch (phase) {
            case WAITING_READY -> {
                if (ready.size() == Side.values().length) {
                    startCountdown(out);
                }
            }
            case COUNTDOWN -> countDown(out);
            case RUNNING -> {
                return runOneTick(out);
            }
            default -> {
            }
        }
        return false;
    }

    private void startCountdown(List<Outgoing> out) {
        log("match " + id + ": both players ready, countdown started");
        phase = Phase.COUNTDOWN;
        shownSeconds = seconds(countdownLeftMs);
        broadcast(out, Message.of(MessageType.COUNTDOWN, Long.toString(shownSeconds)));
    }

    private void countDown(List<Outgoing> out) {
        countdownLeftMs -= tickMs;
        if (countdownLeftMs <= 0) {
            phase = Phase.RUNNING;
            log("match " + id + ": running");
            state.startMinigames();
            return;
        }
        long secondsLeft = seconds(countdownLeftMs);
        if (secondsLeft != shownSeconds) {
            shownSeconds = secondsLeft;
            broadcast(out, Message.of(MessageType.COUNTDOWN, Long.toString(secondsLeft)));
        }
    }

    private boolean runOneTick(List<Outgoing> out) {
        for (Submitted request = requests.poll(); request != null; request = requests.poll()) {
            ActionResult result = request.action().applyTo(state, request.side());
            log("match " + id + " " + request.side() + " " + request.action() + " -> " + result
                    + " at " + state.elapsedMs() + " ms");
            if (result != ActionResult.OK) {
                out.add(new Outgoing(request.side(),
                        Message.of(MessageType.ERROR, result.name(), MatchMessages.describe(result))));
            }
            MatchEvent event = MatchEvent.of((int) state.tick(), request.side(), request.action(), result);
            if (event != null) {
                events.add(event);
            }
        }
        Simulation.step(state, tickMs);
        for (Notice notice : state.drainNotices()) {
            out.add(new Outgoing(notice.to(), notice.message()));
        }
        for (Side side : Side.values()) {
            bestStreak[side.ordinal()] = Math.max(bestStreak[side.ordinal()], state.streak(side));
            out.add(new Outgoing(side, SnapshotCodec.toMessage(SnapshotBuilder.build(state, side, lastX))));
        }
        lastX.clear();
        lastX.putAll(SnapshotBuilder.positions(state));
        if (state.isEnded()) {
            phase = Phase.ENDED;
            winnerSide = state.winner();
            endReason = state.endReason().name();
            String winner = winnerSide == null ? "DRAW" : winnerSide.name();
            log("match " + id + " ended: winner " + winner + ", reason " + endReason
                    + ", match time " + state.elapsedMs() + " ms, ticks " + state.tick());
            sendEnd(out, winnerSide, endReason);
            return true;
        }
        return false;
    }

    private void endAbandoned(List<Outgoing> out) {
        phase = Phase.ENDED;
        Side remaining = abandonedBy.opponent();
        winnerSide = remaining;
        endReason = "DISCONNECT";
        log("match " + id + " ended: side " + abandonedBy + " left, " + remaining + " wins");
        // The player who left has no connection to tell, so only the remaining player gets the result.
        out.add(new Outgoing(remaining, MatchMessages.end(remaining, remaining, endReason, gainFor)));
    }

    /** Each player gets the same result with their own rating change: +gain for the winner, -gain for the other. */
    private void sendEnd(List<Outgoing> out, Side winner, String reason) {
        for (Side side : Side.values()) {
            out.add(new Outgoing(side, MatchMessages.end(side, winner, reason, gainFor)));
        }
    }

    private void rejectRequestsNotStarted(List<Outgoing> out) {
        for (Submitted request = requests.poll(); request != null; request = requests.poll()) {
            out.add(new Outgoing(request.side(), Message.of(MessageType.ERROR, "NOT_STARTED",
                    "the match has not started yet")));
        }
    }

    private void broadcast(List<Outgoing> out, Message message) {
        for (Side side : Side.values()) {
            out.add(new Outgoing(side, message));
        }
    }

    private static long seconds(double ms) {
        return (long) Math.ceil(ms / 1000.0);
    }
}
