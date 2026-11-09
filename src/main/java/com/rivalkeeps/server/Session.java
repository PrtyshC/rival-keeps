package com.rivalkeeps.server;

import java.util.concurrent.atomic.AtomicReference;

import com.rivalkeeps.shared.Message;

/**
 * One logged-in player: name, rating, state, and the match seat while playing. Its state is changed only
 * with compare-and-set (moveTo), so the lobby, the queue and the match can never claim the same player.
 * Writes go to a MessageSink, which is the real connection in play and a recorder in tests.
 */
public final class Session implements MessageSink {

    private final String name;
    private final int rating;
    private final MessageSink sink;
    private final AtomicReference<PlayerState> state = new AtomicReference<>(PlayerState.LOBBY);
    private volatile Seat seat;

    public Session(String name, int rating, MessageSink sink) {
        this.name = name;
        this.rating = rating;
        this.sink = sink;
    }

    public String name() {
        return name;
    }

    public int rating() {
        return rating;
    }

    public PlayerState state() {
        return state.get();
    }

    /** Moves to the new state only if the player is still in the expected one. Returns true on success. */
    public boolean moveTo(PlayerState from, PlayerState to) {
        return state.compareAndSet(from, to);
    }

    /** Used only when the connection drops, which ends any state the player was in. */
    public void disconnected() {
        state.set(PlayerState.DISCONNECTED);
    }

    public Seat seat() {
        return seat;
    }

    public void seat(Seat seat) {
        this.seat = seat;
    }

    @Override
    public void send(Message message) {
        sink.send(message);
    }
}
