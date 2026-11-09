package com.rivalkeeps.server;

import java.util.ArrayDeque;
import java.util.Iterator;
import java.util.concurrent.locks.Condition;
import java.util.concurrent.locks.ReentrantLock;

import com.rivalkeeps.shared.Message;
import com.rivalkeeps.shared.MessageType;

/**
 * The messages waiting to be written to one client. The match thread adds to it and the client's writer
 * thread takes from it. When it is full, the oldest STATE snapshot is dropped, because a newer one is
 * already on its way (plan 8.2). Other messages are never dropped; a client whose queue is full of them
 * is too slow and is disconnected. The lock is never held during I/O.
 */
public final class OutgoingQueue {

    private final int capacity;
    private final ArrayDeque<Message> items = new ArrayDeque<>();
    private final ReentrantLock lock = new ReentrantLock();
    private final Condition notEmpty = lock.newCondition();
    private boolean closed;

    public OutgoingQueue(int capacity) {
        this.capacity = capacity;
    }

    /** Returns false only when the client must be dropped: its queue is full of messages that cannot be lost. */
    public boolean offer(Message message) {
        lock.lock();
        try {
            if (closed) {
                return false;
            }
            if (items.size() >= capacity && !dropOldestSnapshot()) {
                return message.type() == MessageType.STATE;
            }
            items.addLast(message);
            notEmpty.signal();
            return true;
        } finally {
            lock.unlock();
        }
    }

    /** Blocks until a message is ready. Returns null once the queue is closed and empty. */
    public Message take() throws InterruptedException {
        lock.lock();
        try {
            while (items.isEmpty() && !closed) {
                notEmpty.await();
            }
            return items.pollFirst();
        } finally {
            lock.unlock();
        }
    }

    public void close() {
        lock.lock();
        try {
            closed = true;
            notEmpty.signalAll();
        } finally {
            lock.unlock();
        }
    }

    /** Caller holds the lock. Removes the oldest STATE message, if there is one. */
    private boolean dropOldestSnapshot() {
        Iterator<Message> it = items.iterator();
        while (it.hasNext()) {
            if (it.next().type() == MessageType.STATE) {
                it.remove();
                return true;
            }
        }
        return false;
    }

    public int size() {
        lock.lock();
        try {
            return items.size();
        } finally {
            lock.unlock();
        }
    }
}
