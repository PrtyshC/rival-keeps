package com.rivalkeeps.server.ai;

import java.util.Random;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

import com.rivalkeeps.server.Match;
import com.rivalkeeps.server.MessageSink;
import com.rivalkeeps.server.PlayerAction;
import com.rivalkeeps.shared.AiLevel;
import com.rivalkeeps.shared.Arena;
import com.rivalkeeps.shared.EntityKind;
import com.rivalkeeps.shared.EntityView;
import com.rivalkeeps.shared.GameConfig;
import com.rivalkeeps.shared.Message;
import com.rivalkeeps.shared.MessageType;
import com.rivalkeeps.shared.PowerType;
import com.rivalkeeps.shared.Side;
import com.rivalkeeps.shared.Snapshot;
import com.rivalkeeps.shared.SnapshotCodec;
import com.rivalkeeps.shared.TowerType;
import com.rivalkeeps.shared.TroopType;

/**
 * The computer opponent (plan 6.2). It plays through the same door as a human: it reads the same STATE and
 * SEQ_NEW messages a client gets, and it sends the same PlayerAction requests. The match checks them, so the
 * AI cannot spend gold it does not have. Its decisions run on the shared tick scheduler, never on the match
 * thread, and it never touches MatchState.
 */
public final class AiLord implements MessageSink {

    /** The account the AI plays under. Every level uses it, so stats and ratings are kept in one place. */
    public static final String NAME = "Lord Varek (AI)";
    private static final Side SIDE = Side.B;
    private static final char[] ARROWS = {'U', 'D', 'L', 'R'};

    private final GameConfig config;
    private final AiLevel level;
    private final ScheduledExecutorService timers;
    private final Random rng;
    private volatile Match match;
    private volatile Snapshot latest;
    private volatile ScheduledFuture<?> decisions;
    private volatile boolean stopped;

    public AiLord(GameConfig config, AiLevel level, ScheduledExecutorService timers, Random rng) {
        this.config = config;
        this.level = level;
        this.timers = timers;
        this.rng = rng;
    }

    /** The name the human sees on the other side, for example "Lord Varek (Hard)". */
    public static String displayName(AiLevel level) {
        return "Lord Varek (" + level.label() + ")";
    }

    /** Called once, after the match exists and before it starts. The match needs the AI to exist first. */
    public void bind(Match match) {
        this.match = match;
    }

    /** Marks the AI ready (it has no battle screen to load) and starts its decisions. */
    public void start() {
        match.onReady(SIDE);
        long everyMs = (long) config.setting(level.setting("decision_ms"));
        decisions = timers.scheduleAtFixedRate(this::decide, everyMs, everyMs, TimeUnit.MILLISECONDS);
    }

    /** Called when the match ends. No more decisions or answers after this. */
    public void stop() {
        stopped = true;
        ScheduledFuture<?> running = decisions;
        if (running != null) {
            running.cancel(false);
        }
    }

    /** Receives what the match sends to side B. Runs on the tick thread, so it only stores or schedules. */
    @Override
    public void send(Message message) {
        if (message.type() == MessageType.STATE) {
            latest = SnapshotCodec.fromMessage(message);
        } else if (message.type() == MessageType.SEQ_NEW) {
            long id = Long.parseLong(message.fields().get(0));
            String keys = message.fields().get(1);
            long delayMs = Math.round(keys.length() * config.setting(level.setting("key_delay_ms")));
            try {
                timers.schedule(() -> answer(id, keys), delayMs, TimeUnit.MILLISECONDS);
            } catch (RejectedExecutionException e) {
                // The shared scheduler was shut down (the tutorial closed); the AI simply stops typing.
            }
        }
    }

    /** Types the sequence, with an occasional wrong key. Timed on the AI's own clock, like a human's. */
    private void answer(long id, String keys) {
        if (stopped) {
            return;
        }
        String typed = roll(level.setting("mistake_percent")) ? mistake(keys) : keys;
        match.submit(SIDE, new PlayerAction.SubmitSequence(id, typed, System.nanoTime()));
    }

    /** A decision round: maybe a troop, maybe a tower, maybe a power. Each is checked by the match. */
    private void decide() {
        Snapshot s = latest;
        if (stopped || s == null) {
            return;
        }
        if (roll(level.setting("troop_percent"))) {
            TroopType type = TroopType.values()[rng.nextInt(TroopType.values().length)];
            if (config.troops().get(type).cost() <= s.myGold()) {
                match.submit(SIDE, new PlayerAction.BuyTroop(type));
            }
        }
        if (roll(level.setting("tower_percent"))) {
            tryBuildTower(s);
        }
        if (roll(level.setting("power_percent"))) {
            tryUsePower(s);
        }
    }

    private void tryBuildTower(Snapshot s) {
        int slot = randomFreeSlot(s);
        if (slot < 0) {
            return;
        }
        TowerType type = TowerType.values()[rng.nextInt(TowerType.values().length)];
        if (config.towers().get(type).cost() <= s.myGold()) {
            match.submit(SIDE, new PlayerAction.BuildTower(slot, type));
        }
    }

    private void tryUsePower(Snapshot s) {
        PowerType type = PowerType.values()[rng.nextInt(PowerType.values().length)];
        // The AI keeps to the repeatable powers. Meteor is a once-per-match purchase it does not make.
        if (type == PowerType.METEOR) {
            return;
        }
        boolean ready = s.cooldowns().getOrDefault(type, 0L) == 0 && !s.activePowers().containsKey(type);
        if (ready && config.powers().get(type).cost() <= s.myGold()) {
            match.submit(SIDE, new PlayerAction.UsePower(type));
        }
    }

    /** A random slot on the AI's half with no building in it, or -1. */
    private int randomFreeSlot(Snapshot s) {
        boolean[] taken = new boolean[Arena.slotCount()];
        for (EntityView e : s.entities()) {
            if (e.kind() == EntityKind.BUILDING && e.side() == SIDE) {
                taken[Arena.slotAt(SIDE, e.x())] = true;
            }
        }
        int free = 0;
        for (boolean t : taken) {
            if (!t) {
                free++;
            }
        }
        if (free == 0) {
            return -1;
        }
        int pick = rng.nextInt(free);
        for (int slot = 0; slot < taken.length; slot++) {
            if (!taken[slot] && pick-- == 0) {
                return slot;
            }
        }
        return -1;
    }

    /** True with the chance (in percent) that the named setting gives. */
    private boolean roll(String setting) {
        return rng.nextInt(100) < config.setting(setting);
    }

    /** The same sequence with one arrow changed, so the answer is wrong and the streak is at risk. */
    private String mistake(String keys) {
        char[] wrong = keys.toCharArray();
        int at = rng.nextInt(wrong.length);
        char replacement;
        do {
            replacement = ARROWS[rng.nextInt(ARROWS.length)];
        } while (replacement == wrong[at]);
        wrong[at] = replacement;
        return new String(wrong);
    }
}
