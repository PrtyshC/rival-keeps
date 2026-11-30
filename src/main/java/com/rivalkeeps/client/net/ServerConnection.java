package com.rivalkeeps.client.net;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.Executors;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.logging.Logger;

import com.rivalkeeps.shared.Message;
import com.rivalkeeps.shared.MessageCodec;
import com.rivalkeeps.shared.MessageType;
import com.rivalkeeps.shared.Protocol;
import com.rivalkeeps.shared.ProtocolException;
import com.rivalkeeps.shared.Snapshot;
import com.rivalkeeps.shared.SnapshotCodec;

/**
 * The client's link to the server. A reader thread and a writer thread do the socket work, and a heartbeat
 * thread sends PING every 5 s (spec 8.4). The reader keeps only the newest STATE and queues every other
 * message for the screen, so the Swing thread only polls and never waits on the network. When the socket
 * dies, the reader tries to reconnect with the login token: 3 tries, 2 s apart (spec Phase 10).
 */
public final class ServerConnection implements GameLink {

    private static final Logger LOG = Logger.getLogger(ServerConnection.class.getName());
    private static final long PING_MS = 5000;
    /** With a PING every 5 s the server answers at least that often. Longer silence means the link is dead. */
    private static final long SILENCE_LIMIT_MS = 15_000;
    private static final int CONNECT_TIMEOUT_MS = 3000;
    private static final int RECONNECT_TRIES = 3;
    private static final long RECONNECT_GAP_MS = 2000;
    /** Put in a link's queue to stop its writer thread. */
    private static final String STOP = "";

    /** A snapshot and the moment it arrived, so the screen can interpolate between two of them. */
    public record Received(Snapshot snapshot, long arrivedNanos) {
    }

    /** One socket and the lines waiting to be written to it. A reconnect makes a new one. */
    private record Link(Socket socket, BlockingQueue<String> outgoing) {
    }

    private final AtomicReference<Received> latest = new AtomicReference<>();
    private final ConcurrentLinkedQueue<Message> events = new ConcurrentLinkedQueue<>();
    private final ScheduledExecutorService heartbeat = Executors.newSingleThreadScheduledExecutor(
            task -> daemon(task, "net-heartbeat"));
    private volatile Link link;
    private volatile boolean open;
    private volatile long lastHeardNanos;
    private volatile String token;
    private String host;
    private int port;

    /** Opens the socket and starts the threads. Throws IOException if the server cannot be reached. */
    public void connect(String host, int port) throws IOException {
        this.host = host;
        this.port = port;
        open();
        heartbeat.scheduleAtFixedRate(this::beat, PING_MS, PING_MS, TimeUnit.MILLISECONDS);
    }

    /**
     * Opens a new socket to the same server after the old one was lost, and says HELLO. The login screen
     * calls this so the player can log in again without restarting the game.
     */
    public void reopen() throws IOException {
        open();
        send(Message.of(MessageType.HELLO, Integer.toString(Protocol.VERSION)));
    }

    /** Remembers the login token for a reconnect. Null (after a logout) turns reconnecting off. */
    public void token(String loginToken) {
        token = loginToken;
    }

    /** Queues a message to the server. Safe to call from any thread, and does nothing when not connected. */
    @Override
    public void send(Message message) {
        Link current = link;
        if (open && current != null) {
            current.outgoing().add(MessageCodec.encode(message));
        }
    }

    @Override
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

    private void open() throws IOException {
        Socket socket = new Socket();
        socket.connect(new InetSocketAddress(host, port), CONNECT_TIMEOUT_MS);
        socket.setTcpNoDelay(true);
        Link fresh = new Link(socket, new LinkedBlockingQueue<>());
        lastHeardNanos = System.nanoTime();
        link = fresh;
        open = true;
        daemon(() -> readLoop(fresh), "net-reader").start();
        daemon(() -> writeLoop(fresh), "net-writer").start();
    }

    /** Sends PING. If the server has been silent too long, closes the socket so the reader reconnects. */
    private void beat() {
        Link current = link;
        if (!open || current == null) {
            return;
        }
        if ((System.nanoTime() - lastHeardNanos) / 1_000_000L > SILENCE_LIMIT_MS) {
            LOG.warning("the server has been silent too long; dropping the connection");
            closeQuietly(current.socket());
        } else {
            send(Message.of(MessageType.PING));
        }
    }

    private void readLoop(Link mine) {
        try (BufferedReader in = new BufferedReader(
                new InputStreamReader(mine.socket().getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = in.readLine()) != null) {
                lastHeardNanos = System.nanoTime();
                handle(line);
            }
        } catch (IOException e) {
            LOG.warning("lost the connection to the server: " + e.getMessage());
        }
        open = false;
        mine.outgoing().add(STOP);
        closeQuietly(mine.socket());
        if (token == null || !reconnect()) {
            events.add(Message.of(MessageType.ERROR, "DISCONNECTED", "lost the connection to the server"));
        }
    }

    /** Runs on the old reader thread. True once a new socket is open and RECONNECT has been sent. */
    private boolean reconnect() {
        events.add(Message.of(MessageType.ERROR, "RECONNECTING", "Reconnecting..."));
        for (int attempt = 1; attempt <= RECONNECT_TRIES; attempt++) {
            try {
                open();
                send(Message.of(MessageType.HELLO, Integer.toString(Protocol.VERSION)));
                send(Message.of(MessageType.RECONNECT, token));
                LOG.info("reconnected on try " + attempt);
                return true;
            } catch (IOException e) {
                LOG.warning("reconnect try " + attempt + " failed: " + e.getMessage());
            }
            try {
                Thread.sleep(RECONNECT_GAP_MS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return false;
            }
        }
        return false;
    }

    private void handle(String line) {
        try {
            Message message = MessageCodec.decode(line);
            if (message.type() == MessageType.STATE) {
                latest.set(new Received(SnapshotCodec.fromMessage(message), System.nanoTime()));
            } else if (message.type() != MessageType.PONG) {
                events.add(message);
            }
        } catch (ProtocolException e) {
            LOG.warning("bad line from the server (" + e.getMessage() + "): " + line);
            events.add(Message.of(MessageType.ERROR, "BAD_LINE", "a message from the server could not be read"));
        }
    }

    private void writeLoop(Link mine) {
        try (BufferedWriter out = new BufferedWriter(
                new OutputStreamWriter(mine.socket().getOutputStream(), StandardCharsets.UTF_8))) {
            for (String line = mine.outgoing().take(); !line.equals(STOP); line = mine.outgoing().take()) {
                out.write(line);
                out.write('\n');
                out.flush();
            }
        } catch (IOException e) {
            // The reader sees the same broken socket and handles it; nothing more to do here.
            closeQuietly(mine.socket());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static void closeQuietly(Socket socket) {
        try {
            socket.close();
        } catch (IOException e) {
            LOG.fine("socket close failed: " + e.getMessage());
        }
    }

    private static Thread daemon(Runnable task, String name) {
        Thread thread = new Thread(task, name);
        thread.setDaemon(true);
        return thread;
    }
}
