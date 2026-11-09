package com.rivalkeeps.server.sim;

import java.util.ArrayList;
import java.util.List;

import com.rivalkeeps.shared.Message;
import com.rivalkeeps.shared.Side;

/**
 * Messages waiting for the players. The rules add to it during a tick, and Match sends them after it has
 * released the match lock. Match thread only, so it needs no lock.
 */
final class Outbox {

    private final List<Notice> notices = new ArrayList<>();

    void tell(Side to, Message message) {
        notices.add(new Notice(to, message));
    }

    void tellBoth(Message message) {
        for (Side side : Side.values()) {
            tell(side, message);
        }
    }

    /** Hands over everything queued so far and empties the queue. */
    List<Notice> drain() {
        List<Notice> out = new ArrayList<>(notices);
        notices.clear();
        return out;
    }
}
