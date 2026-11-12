package com.rivalkeeps.server;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.logging.Level;
import java.util.logging.Logger;

import com.rivalkeeps.shared.Message;
import com.rivalkeeps.shared.MessageCodec;
import com.rivalkeeps.shared.MessageType;
import com.rivalkeeps.shared.ProtocolException;

/**
 * One connected client. It owns two threads: a reader that turns lines into messages and hands them to
 * the Server, and a writer that takes messages from its OutgoingQueue and writes them. A slow client only
 * slows its own writer, never a match (plan 8.1).
 */
public final class ClientConnection implements MessageSink {

    private static final Logger LOG = Logger.getLogger(ClientConnection.class.getName());
    private static final int QUEUE_CAPACITY = 256;

    /** Receives what clients send, and learns when a connection closes. Implemented by Server. */
    public interface Listener {

        void onMessage(ClientConnection from, Message message);

        void onClosed(ClientConnection who);
    }

    private final Socket socket;
    private final Listener listener;
    private final OutgoingQueue outgoing = new OutgoingQueue(QUEUE_CAPACITY);
    private final AtomicBoolean closed = new AtomicBoolean();
    // Guarded by this. Login and a drop can race on different threads, so both go through these methods.
    private Session session;
    private boolean dropped;
    private volatile long lastHeardNanos = System.nanoTime();

    public ClientConnection(Socket socket, Listener listener) {
        this.socket = socket;
        this.listener = listener;
    }

    /** The logged-in player on this connection, or null before login. */
    public synchronized Session session() {
        return session;
    }

    /** Detaches the player after a logout. The connection stays open, so the client can log in again. */
    public synchronized void unbindSession() {
        session = null;
    }

    /** Attaches a logged-in player. Returns false if the connection has already dropped. */
    public synchronized boolean bindSession(Session player) {
        if (dropped) {
            return false;
        }
        session = player;
        return true;
    }

    /** Called once, when the connection closes. Returns the player, so the server can clean up after them. */
    synchronized Session dropSession() {
        dropped = true;
        return session;
    }

    /** How long since this client last sent anything. The server drops a client that stays silent (plan 8.5). */
    public long silentMs() {
        return (System.nanoTime() - lastHeardNanos) / 1_000_000L;
    }

    public void start() {
        thread(this::readLoop, "reader").start();
        thread(this::writeLoop, "writer").start();
    }

    /** Queues a message for this client. Never blocks; a client too slow to keep up is disconnected. */
    @Override
    public void send(Message message) {
        if (!outgoing.offer(message)) {
            LOG.warning("client queue full of unsent messages; disconnecting it");
            close();
        }
    }

    private void readLoop() {
        try (BufferedReader in = new BufferedReader(
                new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = in.readLine()) != null) {
                lastHeardNanos = System.nanoTime();
                handle(line);
            }
        } catch (IOException e) {
            LOG.fine("connection read failed: " + e.getMessage());
        }
        close();
    }

    private void handle(String line) {
        Message message;
        try {
            message = MessageCodec.decode(line);
        } catch (ProtocolException e) {
            send(Message.of(MessageType.ERROR, "BAD_LINE", "the line could not be read"));
            return;
        }
        try {
            listener.onMessage(this, message);
        } catch (RuntimeException e) {
            LOG.log(Level.WARNING, "message handling failed", e);
            send(Message.of(MessageType.ERROR, "BAD_REQUEST", "the request could not be handled"));
        }
    }

    private void writeLoop() {
        try (BufferedWriter out = new BufferedWriter(
                new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8))) {
            Message message;
            while ((message = outgoing.take()) != null) {
                out.write(MessageCodec.encode(message));
                out.write('\n');
                out.flush();
            }
        } catch (IOException e) {
            LOG.fine("connection write failed: " + e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        close();
    }

    /** Closes once; the second and later calls do nothing. */
    public void close() {
        if (closed.compareAndSet(false, true)) {
            outgoing.close();
            try {
                socket.close();
            } catch (IOException e) {
                LOG.fine("socket close failed: " + e.getMessage());
            }
            listener.onClosed(this);
        }
    }

    private Thread thread(Runnable task, String role) {
        Thread thread = new Thread(task, role + "-" + socket.getRemoteSocketAddress());
        thread.setDaemon(true);
        return thread;
    }
}
