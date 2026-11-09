package com.rivalkeeps.shared;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;

/**
 * Turns a Message into one text line and back (spec 7.1). Both sides use it on their network
 * threads. Fields are split on '|', so encode rejects any field that holds '|' or a line break.
 * Free text such as passwords goes through encodeText first.
 */
public final class MessageCodec {

    private static final char SEPARATOR = '|';

    private MessageCodec() {
    }

    public static String encode(Message message) {
        StringBuilder line = new StringBuilder(message.type().name());
        for (String field : message.fields()) {
            rejectReserved(field);
            line.append(SEPARATOR).append(field);
        }
        return line.toString();
    }

    public static Message decode(String line) {
        if (line == null || line.isEmpty()) {
            throw new ProtocolException("empty line");
        }
        if (line.indexOf('\n') >= 0 || line.indexOf('\r') >= 0) {
            throw new ProtocolException("line contains a line break");
        }
        String[] parts = line.split("\\|", -1);
        MessageType type = parseType(parts[0]);
        List<String> fields = new ArrayList<>(parts.length - 1);
        for (int i = 1; i < parts.length; i++) {
            fields.add(parts[i]);
        }
        return new Message(type, fields);
    }

    public static String encodeText(String text) {
        return Base64.getEncoder().encodeToString(text.getBytes(StandardCharsets.UTF_8));
    }

    public static String decodeText(String encoded) {
        try {
            return new String(Base64.getDecoder().decode(encoded), StandardCharsets.UTF_8);
        } catch (IllegalArgumentException e) {
            throw new ProtocolException("text is not valid Base64");
        }
    }

    private static MessageType parseType(String name) {
        try {
            return MessageType.valueOf(name);
        } catch (IllegalArgumentException e) {
            throw new ProtocolException("unknown message type: " + name);
        }
    }

    private static void rejectReserved(String field) {
        if (field.indexOf(SEPARATOR) >= 0 || field.indexOf('\n') >= 0 || field.indexOf('\r') >= 0) {
            throw new ProtocolException("field holds a reserved character: " + field);
        }
    }
}
