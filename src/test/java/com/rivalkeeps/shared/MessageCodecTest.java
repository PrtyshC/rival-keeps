package com.rivalkeeps.shared;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

/** Round trips and rejected input for the text protocol. No sockets, no threads. */
class MessageCodecTest {

    @Test
    void roundTripsEveryMessageType() {
        for (MessageType type : MessageType.values()) {
            Message noFields = new Message(type, List.of());
            Message withFields = Message.of(type, "alpha", "", "gamma");
            assertEquals(noFields, MessageCodec.decode(MessageCodec.encode(noFields)), type.name());
            assertEquals(withFields, MessageCodec.decode(MessageCodec.encode(withFields)), type.name());
        }
    }

    @Test
    void noFieldsAndOneEmptyFieldAreDifferent() {
        assertEquals(List.of(), MessageCodec.decode("PING").fields());
        assertEquals(List.of(""), MessageCodec.decode("PING|").fields());
    }

    @Test
    void passwordWithPipeAndNewlineSurvivesBase64() {
        String password = "pa|ss\nword";
        String line = MessageCodec.encode(Message.of(MessageType.REGISTER, "bob_1", MessageCodec.encodeText(password)));
        assertTrue(line.indexOf('\n') < 0);
        Message back = MessageCodec.decode(line);
        assertEquals(password, MessageCodec.decodeText(back.fields().get(1)));
    }

    @Test
    void encodeRejectsPipeInField() {
        assertThrows(ProtocolException.class, () -> MessageCodec.encode(Message.of(MessageType.LOGIN, "a|b")));
    }

    @Test
    void encodeRejectsLineBreakInField() {
        assertThrows(ProtocolException.class, () -> MessageCodec.encode(Message.of(MessageType.LOGIN, "a\nb")));
    }

    @Test
    void decodeRejectsUnknownType() {
        assertThrows(ProtocolException.class, () -> MessageCodec.decode("NOT_A_MESSAGE|x"));
    }

    @Test
    void decodeRejectsEmptyAndMultiLineInput() {
        assertThrows(ProtocolException.class, () -> MessageCodec.decode(""));
        assertThrows(ProtocolException.class, () -> MessageCodec.decode(null));
        assertThrows(ProtocolException.class, () -> MessageCodec.decode("PING\nPONG"));
    }

    @Test
    void decodeTextRejectsBadBase64() {
        assertThrows(ProtocolException.class, () -> MessageCodec.decodeText("!!not base64!!"));
    }
}
