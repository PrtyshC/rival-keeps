package com.rivalkeeps.server;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import java.util.logging.Level;
import java.util.logging.Logger;

import com.rivalkeeps.shared.GameConfig;
import com.rivalkeeps.shared.Message;
import com.rivalkeeps.shared.MessageType;
import com.rivalkeeps.shared.PowerType;
import com.rivalkeeps.shared.Protocol;
import com.rivalkeeps.shared.Side;
import com.rivalkeeps.shared.TowerType;
import com.rivalkeeps.shared.TroopType;
import com.rivalkeeps.shared.UpgradeType;

/**
 * Accepts clients and routes their messages (plan 6.2). Phase 4 pairs the first two clients who say HELLO
 * into one match; the lobby and login come later. The acceptor runs on its own thread, and each client has
 * a reader and a writer thread (see ClientConnection).
 */
public final class Server implements ClientConnection.Listener {

    private static final Logger LOG = Logger.getLogger(Server.class.getName());
    private static final String PLAYER_A_NAME = "Player 1";
    private static final String PLAYER_B_NAME = "Player 2";

    private final int requestedPort;
    private final GameConfig config;
    private final MatchManager matches;
    private final Object lobby = new Object();
    private final List<ClientConnection> waiting = new ArrayList<>();
    private final AtomicLong matchIds = new AtomicLong(1);
    private volatile ServerSocket listenSocket;
    private volatile boolean running;

    public Server(int port, GameConfig config) {
        this.requestedPort = port;
        this.config = config;
        this.matches = new MatchManager(Runtime.getRuntime().availableProcessors());
    }

    /** Binds the port and starts the acceptor. Port 0 picks any free port (used by the tests). */
    public void start() throws IOException {
        listenSocket = new ServerSocket(requestedPort);
        running = true;
        Thread acceptor = new Thread(this::acceptLoop, "acceptor");
        acceptor.start();
    }

    public int port() {
        return listenSocket.getLocalPort();
    }

    public void stop() {
        running = false;
        try {
            listenSocket.close();
        } catch (IOException e) {
            LOG.fine("listen socket close failed: " + e.getMessage());
        }
        matches.shutdown();
    }

    private void acceptLoop() {
        while (running) {
            try {
                Socket socket = listenSocket.accept();
                socket.setTcpNoDelay(true);
                new ClientConnection(socket, this).start();
            } catch (IOException e) {
                if (running) {
                    LOG.log(Level.WARNING, "accept failed", e);
                }
            }
        }
    }

    @Override
    public void onMessage(ClientConnection from, Message message) {
        try {
            route(from, message);
        } catch (IllegalArgumentException e) {
            // Bad enum names and bad numbers both land here, so one bad line cannot crash the reader.
            LOG.warning("bad " + message.type() + " from a client: " + e.getMessage());
            from.send(Message.of(MessageType.ERROR, "BAD_LINE", "a message from the client could not be read"));
        }
    }

    private void route(ClientConnection from, Message message) {
        switch (message.type()) {
            case HELLO -> hello(from, message);
            case READY -> ready(from);
            case BUY_TROOP -> forward(from, new PlayerAction.BuyTroop(TroopType.valueOf(field(message, 0))));
            case BUILD_TOWER -> forward(from, new PlayerAction.BuildTower(intField(message, 0),
                    TowerType.valueOf(field(message, 1))));
            case SELL_TOWER -> forward(from, new PlayerAction.SellTower(intField(message, 0)));
            case BUY_UPGRADE -> forward(from, new PlayerAction.BuyUpgrade(UpgradeType.valueOf(field(message, 0))));
            case USE_POWER -> forward(from, new PlayerAction.UsePower(PowerType.valueOf(field(message, 0))));
            // The time is taken here, on the reader thread, so the wait for the next tick is not counted.
            case SEQ_SUBMIT -> forward(from, new PlayerAction.SubmitSequence(longField(message, 0),
                    field(message, 1), System.nanoTime()));
            case CLAIM_ITEM -> forward(from, new PlayerAction.ClaimItem(longField(message, 0)));
            case SURRENDER -> forward(from, new PlayerAction.Surrender());
            default -> from.send(Message.of(MessageType.ERROR, "NOT_SUPPORTED",
                    "this message is not supported yet"));
        }
    }

    private static String field(Message message, int index) {
        if (index >= message.fields().size()) {
            throw new IllegalArgumentException("missing field " + index + " in " + message.type());
        }
        return message.fields().get(index);
    }

    private static int intField(Message message, int index) {
        return Integer.parseInt(field(message, index));
    }

    private static long longField(Message message, int index) {
        return Long.parseLong(field(message, index));
    }

    @Override
    public void onClosed(ClientConnection who) {
        synchronized (lobby) {
            waiting.remove(who);
        }
        Seat seat = who.seat();
        if (seat == null) {
            LOG.info("a client disconnected before a match");
        } else {
            LOG.info("match " + seat.match().id() + ": side " + seat.side() + " disconnected");
            seat.match().abandon(seat.side());
        }
    }

    private void hello(ClientConnection from, Message message) {
        if (message.fields().isEmpty() || !message.fields().get(0).equals(Integer.toString(Protocol.VERSION))) {
            from.send(Message.of(MessageType.ERROR, "BAD_VERSION", "client and server protocol versions differ"));
            return;
        }
        from.send(Message.of(MessageType.WELCOME, Integer.toString(Protocol.VERSION)));
        synchronized (lobby) {
            if (from.seat() != null || waiting.contains(from)) {
                return;
            }
            waiting.add(from);
            LOG.info("a client joined the queue (" + waiting.size() + " waiting)");
            if (waiting.size() >= 2) {
                ClientConnection first = waiting.remove(0);
                ClientConnection second = waiting.remove(0);
                startMatch(first, second);
            }
        }
    }

    /** Caller holds the lobby lock. Sends only queue messages, so it never blocks on the network. */
    private void startMatch(ClientConnection first, ClientConnection second) {
        long id = matchIds.getAndIncrement();
        long seed = System.nanoTime() ^ id;
        Match match = new Match(id, config, seed, first, second);
        first.seat(new Seat(match, Side.A));
        second.seat(new Seat(match, Side.B));
        first.send(Message.of(MessageType.MATCH_START, Long.toString(id), Side.A.name(), PLAYER_B_NAME));
        second.send(Message.of(MessageType.MATCH_START, Long.toString(id), Side.B.name(), PLAYER_A_NAME));
        matches.start(match);
        LOG.info("match " + id + " started");
    }

    private void ready(ClientConnection from) {
        Seat seat = from.seat();
        if (seat == null) {
            from.send(Message.of(MessageType.ERROR, "NOT_IN_MATCH", "you are not in a match"));
            return;
        }
        seat.match().onReady(seat.side());
    }

    /** Hands a game request to the player's match. The match applies it on its next tick. */
    private static void forward(ClientConnection from, PlayerAction action) {
        Seat seat = from.seat();
        if (seat == null) {
            from.send(Message.of(MessageType.ERROR, "NOT_IN_MATCH", "you are not in a match"));
            return;
        }
        seat.match().submit(seat.side(), action);
    }
}
