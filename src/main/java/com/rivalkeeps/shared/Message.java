package com.rivalkeeps.shared;

import java.util.List;

/**
 * One protocol line as an object: a type and its fields in order. MessageCodec turns it into text
 * and back. The record copies its field list, so nothing can change it after it is built.
 */
public record Message(MessageType type, List<String> fields) {

    public Message {
        fields = List.copyOf(fields);
    }

    public static Message of(MessageType type, String... fields) {
        return new Message(type, List.of(fields));
    }
}
