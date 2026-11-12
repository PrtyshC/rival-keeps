package com.rivalkeeps.bot;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

import com.rivalkeeps.shared.GameConfig;
import com.rivalkeeps.shared.Message;
import com.rivalkeeps.shared.MessageCodec;
import com.rivalkeeps.shared.MessageType;
import com.rivalkeeps.shared.PowerType;
import com.rivalkeeps.shared.Protocol;
import com.rivalkeeps.shared.Snapshot;
import com.rivalkeeps.shared.SnapshotCodec;
import com.rivalkeeps.shared.TowerType;
import com.rivalkeeps.shared.TroopType;
import com.rivalkeeps.shared.UpgradeType;

/**
 * One headless test player (spec Phase 11). It speaks the same protocol as the real client: it registers
 * or logs in as bot_NN, pairs up by challenge, answers sequences with human-like delays and some mistakes,
 * and buys something random every two seconds. Its own thread reads the socket; timed actions run on a
 * scheduler shared by all bots. Writes are synchronized, because both of those threads send.
 */
final class BotPlayer {

    private static final String PASSWORD = "bot-password";
    private static final long BUY_EVERY_MS = 2000;
    private static final long PING_EVERY_MS = 5000;
    private static final int MISTAKE_PERCENT = 10;
    private static final int POWER_PERCENT = 15;
    /** Refusals that are part of normal play: the bot acts on a snapshot that is a moment old. */
    private static final Set<String> GAME_REFUSALS = Set.of("NOT_ENOUGH_GOLD", "QUEUE_FULL", "SLOT_TAKEN",
            "ON_COOLDOWN", "ALREADY_USED", "MAX_LEVEL", "STALE_SEQUENCE", "SEQUENCE_EXPIRED", "MATCH_OVER",
            "NOT_STARTED", "PAUSED", "NOT_IN_MATCH");

    private final String name;
    private final String challengeTarget;
    private final long surrenderAfterMs;
    private final GameConfig config;
    private final ScheduledExecutorService timers;
    private final Random rng;
    private final CompletableFuture<String> result = new CompletableFuture<>();
    private volatile Snapshot latest;
    private volatile boolean playing;
    private Socket socket;
    private BufferedWriter out;

    /**
     * challengeTarget is the bot this one challenges, or null for a bot that waits to be challenged.
     * surrenderAfterMs ends a match early so a stress run finishes on time; 0 plays to the end.
     */
    BotPlayer(String name, String challengeTarget, long surrenderAfterMs, GameConfig config,
            ScheduledExecutorService timers, Random rng) {
        this.name = name;
        this.challengeTarget = challengeTarget;
        this.surrenderAfterMs = surrenderAfterMs;
        this.config = config;
        this.timers = timers;
        this.rng = rng;
    }

    /** Finishes with the match's end reason, or fails with what went wrong. */
    CompletableFuture<String> result() {
        return result;
    }

    void start(String host, int port) {
        Thread reader = new Thread(() -> run(host, port), "bot-" + name);
        reader.setDaemon(true);
        reader.start();
    }

    private void run(String host, int port) {
        try (Socket s = new Socket(host, port)) {
            s.setTcpNoDelay(true);
            synchronized (this) {
                socket = s;
                out = new BufferedWriter(new OutputStreamWriter(s.getOutputStream(), StandardCharsets.UTF_8));
            }
            BufferedReader in = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8));
            send(Message.of(MessageType.HELLO, Integer.toString(Protocol.VERSION)));
            timers.scheduleAtFixedRate(() -> send(Message.of(MessageType.PING)), PING_EVERY_MS, PING_EVERY_MS,
                    TimeUnit.MILLISECONDS);
            String line;
            while (!result.isDone() && (line = in.readLine()) != null) {
                handle(MessageCodec.decode(line));
            }
            fail("the server closed the connection");
        } catch (IOException | RuntimeException e) {
            fail(e.toString());
        }
    }

    private void handle(Message m) {
        List<String> f = m.fields();
        switch (m.type()) {
            case WELCOME -> send(Message.of(MessageType.REGISTER, name, MessageCodec.encodeText(PASSWORD)));
            case AUTH_FAIL -> {
                // The account exists from an earlier run, so log in instead.
                if (f.get(0).equals("NAME_TAKEN")) {
                    send(Message.of(MessageType.LOGIN, name, MessageCodec.encodeText(PASSWORD)));
                } else {
                    fail("login refused: " + f.get(0));
                }
            }
            case AUTH_OK -> challenge();
            case CHALLENGE_IN -> send(Message.of(MessageType.CHALLENGE_ACCEPT, f.get(0)));
            case MATCH_START -> startPlaying(f.get(0));
            case STATE -> onSnapshot(SnapshotCodec.fromMessage(m));
            case SEQ_NEW -> answerLater(f.get(0), f.get(1));
            case MATCH_END -> {
                playing = false;
                if (f.get(1).equals("ERROR")) {
                    fail("the match ended with a server error");
                } else {
                    result.complete(f.get(1));
                }
                close();
            }
            case ERROR -> onError(f.get(0));
            default -> {
            }
        }
    }

    private void challenge() {
        if (challengeTarget != null && !playing && !result.isDone()) {
            send(Message.of(MessageType.CHALLENGE, challengeTarget));
        }
    }

    private void onError(String code) {
        if (code.equals("NOT_ONLINE") || code.equals("TARGET_BUSY") || code.equals("BUSY")) {
            // The partner bot is still logging in. Ask again shortly.
            timers.schedule(this::challenge, 300, TimeUnit.MILLISECONDS);
        } else if (!GAME_REFUSALS.contains(code)) {
            fail("unexpected error from the server: " + code);
        }
    }

    private void startPlaying(String matchId) {
        playing = true;
        send(Message.of(MessageType.READY, matchId));
        timers.scheduleAtFixedRate(this::buySomething, BUY_EVERY_MS, BUY_EVERY_MS, TimeUnit.MILLISECONDS);
    }

    /**
     * The first snapshot means the countdown is over and the match is running. The surrender timer starts
     * here, not at MATCH_START, because a surrender sent during the countdown is refused.
     */
    private void onSnapshot(Snapshot snapshot) {
        boolean first = latest == null;
        latest = snapshot;
        if (first && surrenderAfterMs > 0 && challengeTarget != null) {
            timers.schedule(() -> send(Message.of(MessageType.SURRENDER)), surrenderAfterMs, TimeUnit.MILLISECONDS);
        }
    }

    /** Types the sequence after 80 to 200 ms per key, and gets one key wrong about one time in ten. */
    private void answerLater(String id, String keys) {
        long delayMs = 0;
        for (int i = 0; i < keys.length(); i++) {
            delayMs += 80 + rng.nextInt(121);
        }
        String typed = rng.nextInt(100) < MISTAKE_PERCENT ? "X" + keys.substring(1) : keys;
        timers.schedule(() -> send(Message.of(MessageType.SEQ_SUBMIT, id, typed)), delayMs, TimeUnit.MILLISECONDS);
    }

    /** Buys one random thing it can afford: a troop, a tower, an upgrade, or sometimes a power. */
    private void buySomething() {
        Snapshot s = latest;
        if (!playing || s == null) {
            return;
        }
        long gold = s.myGold();
        if (rng.nextInt(100) < POWER_PERCENT) {
            PowerType power = PowerType.values()[rng.nextInt(PowerType.values().length)];
            if (config.powers().get(power).cost() <= gold && s.cooldowns().getOrDefault(power, 0L) == 0) {
                send(Message.of(MessageType.USE_POWER, power.name()));
            }
            return;
        }
        switch (rng.nextInt(4)) {
            case 0 -> {
                TowerType tower = TowerType.values()[rng.nextInt(TowerType.values().length)];
                if (config.towers().get(tower).cost() <= gold) {
                    send(Message.of(MessageType.BUILD_TOWER, Integer.toString(rng.nextInt(4)), tower.name()));
                }
            }
            case 1 -> {
                UpgradeType upgrade = UpgradeType.values()[rng.nextInt(UpgradeType.values().length)];
                if (config.upgrades().get(upgrade).costs().get(0) <= gold) {
                    send(Message.of(MessageType.BUY_UPGRADE, upgrade.name()));
                }
            }
            default -> {
                TroopType troop = TroopType.values()[rng.nextInt(TroopType.values().length)];
                if (config.troops().get(troop).cost() <= gold) {
                    send(Message.of(MessageType.BUY_TROOP, troop.name()));
                }
            }
        }
    }

    private synchronized void send(Message message) {
        if (out == null || result.isDone()) {
            return;
        }
        try {
            out.write(MessageCodec.encode(message));
            out.write('\n');
            out.flush();
        } catch (IOException e) {
            fail("write failed: " + e.getMessage());
        }
    }

    private void fail(String why) {
        result.completeExceptionally(new IllegalStateException(name + ": " + why));
        close();
    }

    private synchronized void close() {
        try {
            if (socket != null) {
                socket.close();
            }
        } catch (IOException e) {
            // Already closing; nothing useful to do with a failed close.
        }
    }
}
