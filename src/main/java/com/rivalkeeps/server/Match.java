package com.rivalkeeps.server;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.ToIntFunction;
import java.util.logging.Level;
import java.util.logging.Logger;

import com.rivalkeeps.server.sim.ActionResult;
import com.rivalkeeps.server.sim.EndReason;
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
 * queue, so they never wait on the lock. Messages are sent only after the lock is released. A match whose
 * player dropped pauses (it keeps ticking, but nothing advances) until they return or the window closes.
 */
public final class Match {

    private static final Logger LOG = Logger.getLogger(Match.class.getName());

    private record Submitted(Side side, PlayerAction action) {
    }

    private record Outgoing(Side to, Message message) {
    }

    /** What the match ended with. Read once, by the server, after the last tick. */
    public record Outcome(Side winner, String endReason, long durationMs, List<MatchEvent> events,
            int bestStreakA, int bestStreakB) {

        public int bestStreak(Side side) {
            return side == Side.A ? bestStreakA : bestStreakB;
        }
    }

    private final long id;
    private final long tickMs;
    private final MatchState state;
    private final Map<Side, MessageSink> sinks;
    private final ToIntFunction<Side> gainFor;
    private final ConcurrentLinkedQueue<Submitted> requests = new ConcurrentLinkedQueue<>();
    private final ReentrantLock lock = new ReentrantLock();

    // Everything below is guarded by lock.
    private final StartGate gate;
    private final Attendance attendance;
    private final Map<Long, Double> lastX = new HashMap<>();
    private final List<String> logLines = new ArrayList<>();
    private final List<MatchEvent> events = new ArrayList<>();
    private final int[] bestStreak = new int[Side.values().length];
    private boolean over;
    private Side winnerSide;
    private String endReason;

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
        this.gainFor = gainFor;
        this.gate = new StartGate(config.setting("countdown_ms"), (long) config.setting("ready_timeout_ms"));
        this.attendance = new Attendance((long) config.setting("reconnect_ms"), (long) config.setting("afk_ms"));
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
        locked(() -> gate.ready(side));
    }

    /** Called when a player's connection drops. The match pauses on its next tick. */
    public void leave(Side side) {
        locked(() -> attendance.leave(side));
    }

    /** Called when a player is back on a new connection. The match resumes once nobody is away. */
    public void rejoin(Side side) {
        locked(() -> attendance.rejoin(side));
    }

    private void locked(Runnable change) {
        lock.lock();
        try {
            change.run();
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
        boolean ended;
        lock.lock();
        try {
            state.observeWallClock(System.nanoTime());
            ended = advance(out);
        } catch (RuntimeException e) {
            failure = e;
            over = true;
            ended = true;
            endReason = "ERROR";
            // Both players get an end, so a crash shows as a result rather than a frozen screen.
            sendEnd(out, null, "ERROR");
        } finally {
            lines = new ArrayList<>(logLines);
            logLines.clear();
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
        return ended;
    }

    /** Caller holds the lock. Keeps a line to write once the lock is released. */
    private void log(String line) {
        logLines.add(line);
    }

    /** Caller holds the lock. Fills out with the messages to send and returns true when the match is over. */
    private boolean advance(List<Outgoing> out) {
        if (over) {
            return true;
        }
        if (attendance.anyAway()) {
            waitForReturn(out);
        } else {
            welcomeBack(out);
            if (gate.isOpen()) {
                runOneTick(out);
            } else {
                reject(out, "NOT_STARTED", "the match has not started yet");
                waitAtGate(out);
            }
        }
        return finishIfEnded(out);
    }

    /**
     * Somebody's connection is down. Nothing advances; both players hear how long is left once a second.
     * When the reconnect window closes, the first player who left forfeits.
     */
    private void waitForReturn(List<Outgoing> out) {
        long leftMs = attendance.pause();
        if (attendance.secondJustStarted(tickMs)) {
            broadcast(out, Message.of(MessageType.PAUSED, "DISCONNECT", Long.toString(leftMs)));
        }
        reject(out, "PAUSED", "the match is paused");
        Side loser = attendance.waitOneTick(tickMs);
        if (loser != null) {
            log("match " + id + ": side " + loser + " did not come back in time");
            state.forfeit(loser, EndReason.DISCONNECT);
        }
    }

    /**
     * Everybody is here. A pause ends, and anyone on a new connection gets what a snapshot does not carry.
     * Sequences restart after a pause, because their time limits ran on while the match stood still.
     */
    private void welcomeBack(List<Outgoing> out) {
        Set<Side> back = attendance.takeBack();
        boolean resumed = attendance.resume();
        if (resumed) {
            log("match " + id + ": resumed");
            broadcast(out, Message.of(MessageType.RESUMED, "RECONNECTED"));
        }
        if (!gate.isOpen()) {
            return;
        }
        for (Side side : Side.values()) {
            if (back.contains(side)) {
                state.resync(side);
            }
            if (resumed || back.contains(side)) {
                state.restartMinigame(side);
            }
        }
    }

    /** Before the start: wait for both READYs, then count down. A wait that times out cancels the match. */
    private void waitAtGate(List<Outgoing> out) {
        switch (gate.tick(tickMs)) {
            case SHOW_SECONDS -> broadcast(out, Message.of(MessageType.COUNTDOWN, Long.toString(gate.seconds())));
            case OPENED -> {
                log("match " + id + ": running");
                state.startMinigames();
            }
            case TIMED_OUT -> {
                log("match " + id + ": cancelled, a player was not ready in time");
                state.forfeit(null, EndReason.CANCELLED);
            }
            default -> {
            }
        }
    }

    private void runOneTick(List<Outgoing> out) {
        for (Submitted request = requests.poll(); request != null; request = requests.poll()) {
            attendance.played(request.side());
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
        Set<Side> idle = attendance.idleTooLong(tickMs);
        if (!idle.isEmpty()) {
            // Both silent at once is a draw; one silent player forfeits (spec 3.5).
            state.forfeit(idle.size() > 1 ? null : idle.iterator().next(), EndReason.AFK);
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
    }

    /** Caller holds the lock. Once the rules say the match is over, both players are told, exactly once. */
    private boolean finishIfEnded(List<Outgoing> out) {
        if (!state.isEnded()) {
            return false;
        }
        over = true;
        winnerSide = state.winner();
        endReason = state.endReason().name();
        log("match " + id + " ended: winner " + (winnerSide == null ? "DRAW" : winnerSide.name()) + ", reason "
                + endReason + ", match time " + state.elapsedMs() + " ms, ticks " + state.tick());
        sendEnd(out, winnerSide, endReason);
        return true;
    }

    /** Each player gets the same result with their own rating change: +gain for the winner, -gain for the other. */
    private void sendEnd(List<Outgoing> out, Side winner, String reason) {
        for (Side side : Side.values()) {
            out.add(new Outgoing(side, MatchMessages.end(side, winner, reason, gainFor)));
        }
    }

    /** Refuses every waiting request with one reason: the match is not running right now. */
    private void reject(List<Outgoing> out, String code, String text) {
        for (Submitted request = requests.poll(); request != null; request = requests.poll()) {
            out.add(new Outgoing(request.side(), Message.of(MessageType.ERROR, code, text)));
        }
    }

    private void broadcast(List<Outgoing> out, Message message) {
        for (Side side : Side.values()) {
            out.add(new Outgoing(side, message));
        }
    }
}
