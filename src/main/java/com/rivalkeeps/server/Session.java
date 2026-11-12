package com.rivalkeeps.server;

import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

import com.rivalkeeps.shared.Message;

/**
 * One logged-in player: account id, name, rating, state, and the match seat while playing. Its state is
 * changed only with compare-and-set (moveTo), so the lobby, the queue and the match can never claim the same
 * player. Writes go to a MessageSink, which is the real connection in play and a recorder in tests.
 * A session made without an account (userId 0, no token) is only used by the tests.
 */
public final class Session implements MessageSink {

    private final String name;
    private final long userId;
    private final String token;
    private final MessageSink sink;
    private final AtomicReference<PlayerState> state = new AtomicReference<>(PlayerState.LOBBY);
    private volatile int rating;
    private volatile Seat seat;
    private volatile Set<String> friends = Set.of();

    public Session(String name, int rating, MessageSink sink) {
        this(name, 0, rating, null, sink);
    }

    public Session(String name, long userId, int rating, String token, MessageSink sink) {
        this.name = name;
        this.userId = userId;
        this.rating = rating;
        this.token = token;
        this.sink = sink;
    }

    public String name() {
        return name;
    }

    public long userId() {
        return userId;
    }

    public String token() {
        return token;
    }

    public int rating() {
        return rating;
    }

    /** Set after a rated match is saved, to the rating the database now holds. */
    public void rating(int newRating) {
        this.rating = newRating;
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

    /** The names of this player's friends, so presence can be pushed without a database read. */
    public Set<String> friends() {
        return friends;
    }

    public void friends(Set<String> names) {
        this.friends = Set.copyOf(names);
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
