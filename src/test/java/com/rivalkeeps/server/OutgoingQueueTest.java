package com.rivalkeeps.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.rivalkeeps.shared.Message;
import com.rivalkeeps.shared.MessageType;

/** The outgoing queue's full-queue rule: drop the oldest snapshot, never another message. No sockets here. */
class OutgoingQueueTest {

    private static final Message STATE_1 = Message.of(MessageType.STATE, "1");
    private static final Message STATE_2 = Message.of(MessageType.STATE, "2");
    private static final Message STATE_3 = Message.of(MessageType.STATE, "3");
    private static final Message COUNTDOWN = Message.of(MessageType.COUNTDOWN, "3");
    private static final Message END = Message.of(MessageType.MATCH_END, "A", "CASTLE", "0");

    @Test
    void deliversInOrder() throws InterruptedException {
        OutgoingQueue queue = new OutgoingQueue(4);
        queue.offer(COUNTDOWN);
        queue.offer(STATE_1);
        assertEquals(COUNTDOWN, queue.take());
        assertEquals(STATE_1, queue.take());
    }

    @Test
    void fullQueueDropsTheOldestSnapshotFirst() throws InterruptedException {
        OutgoingQueue queue = new OutgoingQueue(2);
        queue.offer(STATE_1);
        queue.offer(STATE_2);
        assertTrue(queue.offer(END));
        assertEquals(STATE_2, queue.take());
        assertEquals(END, queue.take());
    }

    @Test
    void fullQueueOfNonSnapshotsDisconnectsTheClient() {
        OutgoingQueue queue = new OutgoingQueue(2);
        queue.offer(COUNTDOWN);
        queue.offer(END);
        assertFalse(queue.offer(COUNTDOWN));
    }

    @Test
    void fullQueueOfNonSnapshotsDropsTheNewSnapshotQuietly() throws InterruptedException {
        OutgoingQueue queue = new OutgoingQueue(2);
        queue.offer(COUNTDOWN);
        queue.offer(END);
        assertTrue(queue.offer(STATE_3));
        assertEquals(2, queue.size());
        assertEquals(COUNTDOWN, queue.take());
    }

    @Test
    void closedEmptyQueueGivesNull() throws InterruptedException {
        OutgoingQueue queue = new OutgoingQueue(2);
        queue.close();
        assertNull(queue.take());
        assertFalse(queue.offer(COUNTDOWN));
    }
}
