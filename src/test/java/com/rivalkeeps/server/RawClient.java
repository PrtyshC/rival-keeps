package com.rivalkeeps.server;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.function.Predicate;

import com.rivalkeeps.shared.Message;
import com.rivalkeeps.shared.MessageCodec;
import com.rivalkeeps.shared.MessageType;
import com.rivalkeeps.shared.Protocol;
import com.rivalkeeps.shared.Snapshot;
import com.rivalkeeps.shared.SnapshotCodec;

/** A bare socket client: reads and writes protocol lines. */
final class RawClient implements AutoCloseable {
    private final Socket socket;
    private final BufferedReader in;
    private final BufferedWriter out;
    String name;

    RawClient(int port) throws Exception {
        socket = new Socket("localhost", port);
        socket.setSoTimeout(ServerLoopbackTest.TIMEOUT_MS);
        in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
        out = new BufferedWriter(new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8));
    }

    /** Changes how long a read waits before it gives up. */
    void timeout(int ms) throws Exception {
        socket.setSoTimeout(ms);
    }

    void send(Message message) throws Exception {
        out.write(MessageCodec.encode(message));
        out.write('\n');
        out.flush();
    }

    void sendRaw(String line) throws Exception {
        out.write(line);
        out.write('\n');
        out.flush();
    }

    Message next() throws Exception {
        String line = in.readLine();
        if (line == null) {
            throw new AssertionError("server closed the connection");
        }
        return MessageCodec.decode(line);
    }

    /** Reads until a message of this type arrives. */
    Message expect(MessageType type) throws Exception {
        while (true) {
            Message message = next();
            if (message.type() == type) {
                return message;
            }
        }
    }

    /** Reads until a snapshot matches the test. */
    Snapshot waitFor(Predicate<Snapshot> test) throws Exception {
        while (true) {
            Message message = next();
            if (message.type() == MessageType.STATE) {
                Snapshot snapshot = SnapshotCodec.fromMessage(message);
                if (test.test(snapshot)) {
                    return snapshot;
                }
            }
        }
    }

    @Override
    public void close() throws Exception {
        socket.close();
    }

    /** Says HELLO, then registers a new account and is logged in as it. Returns the AUTH_OK. */
    Message register(String userName, String password) throws Exception {
        send(Message.of(MessageType.HELLO, Integer.toString(Protocol.VERSION)));
        expect(MessageType.WELCOME);
        send(Message.of(MessageType.REGISTER, userName, MessageCodec.encodeText(password)));
        name = userName;
        return expect(MessageType.AUTH_OK);
    }
}
