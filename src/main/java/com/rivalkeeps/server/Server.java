package com.rivalkeeps.server;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;

import com.rivalkeeps.server.db.Storage;
import com.rivalkeeps.shared.GameConfig;
import com.rivalkeeps.shared.Message;
import com.rivalkeeps.shared.MessageType;
import com.rivalkeeps.shared.PowerType;
import com.rivalkeeps.shared.Protocol;
import com.rivalkeeps.shared.TowerType;
import com.rivalkeeps.shared.TroopType;
import com.rivalkeeps.shared.UpgradeType;

/**
 * Accepts clients and routes their messages (plan 6.2). A client says HELLO, registers or logs in, and then
 * challenges someone or joins the random queue. Each message is handed to the service that owns it;
 * MatchLauncher starts and ends matches. The acceptor runs on its own thread, and each client has a reader
 * and a writer thread (see ClientConnection).
 */
public final class Server implements ClientConnection.Listener {

    private static final Logger LOG = Logger.getLogger(Server.class.getName());
    private static final long QUEUE_TICK_MS = 1000;

    private final int requestedPort;
    private final GameConfig config;
    private final ServerStats stats = new ServerStats();
    private final MatchManager matches;
    private final SessionRegistry sessions = new SessionRegistry();
    private final ChallengeService challenges;
    private final MatchmakingQueue queue;
    private final Storage storage;
    private final LoginHandler logins;
    private final FriendService friends;
    private final StatsService statistics;
    private final ScheduledExecutorService lobbyTimers;
    private volatile ServerSocket listenSocket;
    private volatile boolean running;

    public Server(int port, GameConfig config, Storage storage) {
        this.requestedPort = port;
        this.config = config;
        this.storage = storage;
        this.matches = new MatchManager(Runtime.getRuntime().availableProcessors(), stats);
        this.lobbyTimers = Executors.newSingleThreadScheduledExecutor(task -> {
            Thread thread = new Thread(task, "lobby-timers");
            thread.setDaemon(true);
            return thread;
        });
        MatchStarter launcher = new MatchLauncher(config, matches, sessions, new MatchResults(storage, sessions));
        this.challenges = new ChallengeService(sessions, launcher, lobbyTimers,
                (long) config.setting("challenge_expiry_ms"));
        this.queue = new MatchmakingQueue(sessions, launcher, config, () -> System.nanoTime() / 1_000_000L);
        this.friends = new FriendService(storage, sessions);
        this.statistics = new StatsService(storage);
        this.logins = new LoginHandler(storage, sessions, challenges, queue, friends);
    }

    /** Binds the port and starts the acceptor. Port 0 picks any free port (used by the tests). */
    public void start() throws IOException {
        listenSocket = new ServerSocket(requestedPort);
        running = true;
        Thread acceptor = new Thread(this::acceptLoop, "acceptor");
        acceptor.start();
        repeat(queue::tick, QUEUE_TICK_MS);
        repeat(() -> LOG.info(stats.summaryAndReset(matches.activeMatches())),
                (long) config.setting("stats_log_ms"));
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
        lobbyTimers.shutdownNow();
        matches.shutdown();
    }

    /** A scheduled task that keeps running. A scheduled task that throws silently stops (plan 8.2), so catch. */
    private void repeat(Runnable task, long everyMs) {
        lobbyTimers.scheduleAtFixedRate(() -> {
            try {
                task.run();
            } catch (RuntimeException e) {
                LOG.log(Level.SEVERE, "lobby task failed; it will run again next period", e);
            }
        }, everyMs, everyMs, TimeUnit.MILLISECONDS);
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
            case REGISTER -> logins.register(from, message);
            case LOGIN -> logins.login(from, message);
            case LOGOUT -> logins.logout(from);
            case FRIEND_REQUEST -> withSession(from, s -> friends.request(s, field(message, 0)));
            case FRIEND_ACCEPT -> withSession(from, s -> friends.accept(s, field(message, 0)));
            case FRIEND_DECLINE -> withSession(from, s -> friends.decline(s, field(message, 0)));
            case FRIEND_REMOVE -> withSession(from, s -> friends.remove(s, field(message, 0)));
            case GET_LEADERBOARD -> withSession(from, statistics::leaderboard);
            case GET_STATS -> withSession(from, s -> statistics.stats(s, field(message, 0)));
            case CHALLENGE -> withSession(from, s -> challenges.challenge(s, field(message, 0)));
            case CHALLENGE_ACCEPT -> withSession(from, s -> challenges.accept(s, longField(message, 0)));
            case CHALLENGE_DECLINE -> withSession(from, s -> challenges.decline(s, longField(message, 0)));
            case QUEUE_JOIN -> withSession(from, queue::join);
            case QUEUE_LEAVE -> withSession(from, queue::leave);
            case READY -> withSession(from, this::ready);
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
        Session gone = who.dropSession();
        if (gone == null) {
            LOG.fine("a client disconnected before logging in");
            return;
        }
        gone.disconnected();
        sessions.remove(gone);
        storage.auth().logout(gone.token());
        challenges.cancelFor(gone);
        queue.onDisconnect(gone);
        Seat seat = gone.seat();
        if (seat == null) {
            LOG.info(gone.name() + " left the lobby");
        } else {
            LOG.info("match " + seat.match().id() + ": " + gone.name() + " disconnected");
            seat.match().abandon(seat.side());
        }
        sessions.announce(gone);
    }

    private void hello(ClientConnection from, Message message) {
        if (message.fields().isEmpty() || !message.fields().get(0).equals(Integer.toString(Protocol.VERSION))) {
            from.send(Message.of(MessageType.ERROR, "BAD_VERSION", "client and server protocol versions differ"));
            return;
        }
        from.send(Message.of(MessageType.WELCOME, Integer.toString(Protocol.VERSION)));
    }

    /** Runs the action for a logged-in player. Anyone else gets NOT_LOGGED_IN. */
    private static void withSession(ClientConnection from, Consumer<Session> action) {
        Session player = from.session();
        if (player == null) {
            from.send(Message.of(MessageType.ERROR, "NOT_LOGGED_IN", "log in first"));
            return;
        }
        action.accept(player);
    }

    private void ready(Session player) {
        Seat seat = player.seat();
        if (seat == null) {
            player.send(Message.of(MessageType.ERROR, "NOT_IN_MATCH", "you are not in a match"));
            return;
        }
        seat.match().onReady(seat.side());
    }

    /** Hands a game request to the player's match. The match applies it on its next tick. */
    private static void forward(ClientConnection from, PlayerAction action) {
        withSession(from, player -> {
            Seat seat = player.seat();
            if (seat == null) {
                player.send(Message.of(MessageType.ERROR, "NOT_IN_MATCH", "you are not in a match"));
                return;
            }
            seat.match().submit(seat.side(), action);
        });
    }
}
