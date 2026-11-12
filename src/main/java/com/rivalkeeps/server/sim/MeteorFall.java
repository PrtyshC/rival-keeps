package com.rivalkeeps.server.sim;

import com.rivalkeeps.shared.Side;

/** A meteor on its way down. It lands when its time runs out, unless the buyer's castle falls first. */
final class MeteorFall {

    private final Side buyer;
    private long remainingMs;

    MeteorFall(Side buyer, long remainingMs) {
        this.buyer = buyer;
        this.remainingMs = remainingMs;
    }

    Side buyer() {
        return buyer;
    }

    long remainingMs() {
        return remainingMs;
    }

    void advance(long dt) {
        remainingMs -= dt;
    }

    boolean hasLanded() {
        return remainingMs <= 0;
    }
}
