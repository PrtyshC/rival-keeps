package com.rivalkeeps.server;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.locks.ReentrantLock;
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
    private final ConcurrentLinkedQueue<Submitted> requests = new ConcurrentLinkedQueue<>();
    private final ReentrantLock lock = new ReentrantLock();

    // Everything below is guarded by lock.
    private final EnumSet<Side> ready = EnumSet.noneOf(Side.class);
    private final Map<Long, Double> lastX = new HashMap<>();
    private Phase phase = Phase.WAITING_READY;
    private final List<String> logLines = new ArrayList<>();
    private Side abandonedBy;
    private double countdownLeftMs;
    private long shownSeconds;

    public Match(long id, GameConfig config, long seed, MessageSink sideA, MessageSink sideB) {
        this.id = id;
        this.tickMs = (long) config.setting("tick_ms");
        this.state = new MatchState(config, seed, (long) config.setting("start_gold"));
        this.sinks = Map.of(Side.A, sideA, Side.B, sideB);
        this.countdownLeftMs = config.setting("countdown_ms");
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
            // Both players get an end, so a crash shows as a result rather than a frozen screen.
            broadcast(out, Message.of(MessageType.MATCH_END, "DRAW", "ERROR", "0"));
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
                out.add(new Outgoing(request.side(), Message.of(MessageType.ERROR, result.name(), describe(result))));
            }
        }
        Simulation.step(state, tickMs);
        for (Notice notice : state.drainNotices()) {
            out.add(new Outgoing(notice.to(), notice.message()));
        }
        for (Side side : Side.values()) {
            out.add(new Outgoing(side, SnapshotCodec.toMessage(SnapshotBuilder.build(state, side, lastX))));
        }
        lastX.clear();
        lastX.putAll(SnapshotBuilder.positions(state));
        if (state.isEnded()) {
            phase = Phase.ENDED;
            String winner = state.winner() == null ? "DRAW" : state.winner().name();
            log("match " + id + " ended: winner " + winner + ", reason " + state.endReason()
                    + ", match time " + state.elapsedMs() + " ms, ticks " + state.tick());
            broadcast(out, Message.of(MessageType.MATCH_END, winner, state.endReason().name(), "0"));
            return true;
        }
        return false;
    }

    private void endAbandoned(List<Outgoing> out) {
        phase = Phase.ENDED;
        Side remaining = abandonedBy.opponent();
        log("match " + id + " ended: side " + abandonedBy + " left, " + remaining + " wins");
        out.add(new Outgoing(remaining, Message.of(MessageType.MATCH_END, remaining.name(), "DISCONNECT", "0")));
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

    /** Plain words for an error code, so the client can show something readable. */
    private static String describe(ActionResult result) {
        return result.name().toLowerCase().replace('_', ' ');
    }
}
