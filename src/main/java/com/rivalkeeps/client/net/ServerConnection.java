package com.rivalkeeps.client.net;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.atomic.AtomicReference;
import java.util.logging.Logger;

import com.rivalkeeps.shared.Message;
import com.rivalkeeps.shared.MessageCodec;
import com.rivalkeeps.shared.MessageType;
import com.rivalkeeps.shared.ProtocolException;
import com.rivalkeeps.shared.Snapshot;
import com.rivalkeeps.shared.SnapshotCodec;

/**
 * The client's link to the server. A reader thread and a writer thread do the socket work. The reader
 * keeps only the newest STATE (older ones are never needed) and queues every other message for the screen.
 * The Swing thread only polls these, so it never waits on the network.
 */
public final class ServerConnection {

    private static final Logger LOG = Logger.getLogger(ServerConnection.class.getName());

    /** A snapshot and the moment it arrived, so the screen can interpolate between two of them. */
    public record Received(Snapshot snapshot, long arrivedNanos) {
    }

    private final AtomicReference<Received> latest = new AtomicReference<>();
    private final ConcurrentLinkedQueue<Message> events = new ConcurrentLinkedQueue<>();
    private final BlockingQueue<String> outgoing = new LinkedBlockingQueue<>();
    private volatile boolean open;

    /** Opens the socket and starts the two threads. Throws IOException if the server cannot be reached. */
    public void connect(String host, int port) throws IOException {
        Socket socket = new Socket(host, port);
        socket.setTcpNoDelay(true);
        open = true;
        daemon(() -> readLoop(socket), "net-reader").start();
        daemon(() -> writeLoop(socket), "net-writer").start();
    }

    /** Queues a message to the server. Safe to call from any thread, and does nothing when not connected. */
    public void send(Message message) {
        if (open) {
            outgoing.add(MessageCodec.encode(message));
        }
    }

    public Received latest() {
        return latest.get();
    }

    /** Drops the newest snapshot, so a new match never draws the last one from the match before. */
    public void forgetSnapshot() {
        latest.set(null);
    }

    /** The next non-snapshot message from the server, or null. Call from the Swing thread. */
    public Message nextEvent() {
        return events.poll();
    }

    public boolean isOpen() {
        return open;
    }

    private void readLoop(Socket socket) {
        try (BufferedReader in = new BufferedReader(
                new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = in.readLine()) != null) {
                handle(line);
            }
        } catch (IOException e) {
            LOG.warning("lost the connection to the server: " + e.getMessage());
            events.add(Message.of(MessageType.ERROR, "DISCONNECTED", "lost the connection to the server"));
        } finally {
            open = false;
        }
    }

    private void handle(String line) {
        try {
            Message message = MessageCodec.decode(line);
            if (message.type() == MessageType.STATE) {
                latest.set(new Received(SnapshotCodec.fromMessage(message), System.nanoTime()));
            } else {
                events.add(message);
            }
        } catch (ProtocolException e) {
            LOG.warning("bad line from the server (" + e.getMessage() + "): " + line);
            events.add(Message.of(MessageType.ERROR, "BAD_LINE", "a message from the server could not be read"));
        }
    }

    private void writeLoop(Socket socket) {
        try (BufferedWriter out = new BufferedWriter(
                new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8))) {
            while (true) {
                String line = outgoing.take();
                out.write(line);
                out.write('\n');
                out.flush();
            }
        } catch (IOException e) {
            open = false;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static Thread daemon(Runnable task, String name) {
        Thread thread = new Thread(task, name);
        thread.setDaemon(true);
        return thread;
    }
}
