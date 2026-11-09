package com.rivalkeeps.server;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Stream;

import com.rivalkeeps.shared.Message;
import com.rivalkeeps.shared.MessageType;

/** Stands in for a connection in tests. It keeps every message, and is safe to send to from many threads. */
final class RecordingSink implements MessageSink {

    private final List<Message> messages = new CopyOnWriteArrayList<>();

    @Override
    public void send(Message message) {
        messages.add(message);
    }

    Stream<Message> of(MessageType type) {
        return messages.stream().filter(m -> m.type() == type);
    }

    boolean has(MessageType type) {
        return of(type).findAny().isPresent();
    }
}
