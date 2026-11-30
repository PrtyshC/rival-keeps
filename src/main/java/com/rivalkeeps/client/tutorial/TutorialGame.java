package com.rivalkeeps.client.tutorial;

import java.util.Random;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Predicate;
import java.util.logging.Level;
import java.util.logging.Logger;

import com.rivalkeeps.client.net.GameLink;
import com.rivalkeeps.client.net.ServerConnection.Received;
import com.rivalkeeps.server.ActionMessages;
import com.rivalkeeps.server.Match;
import com.rivalkeeps.server.MessageSink;
import com.rivalkeeps.server.PlayerAction;
import com.rivalkeeps.server.ai.AiLord;
import com.rivalkeeps.shared.AiLevel;
import com.rivalkeeps.shared.GameConfig;
import com.rivalkeeps.shared.Message;
import com.rivalkeeps.shared.MessageType;
import com.rivalkeeps.shared.Side;
import com.rivalkeeps.shared.Snapshot;
import com.rivalkeeps.shared.SnapshotCodec;

/**
 * The tutorial's stand-in for the server. It runs a real Match (the same rules as an online match) inside
 * the client, with the player on side A, and gives the battle screen the same two things a server link does:
 * send() and latest(). Ticks run on its own daemon thread; the Swing thread only calls send(), pause(),
 * resume() and nextEvent(), which hand work over and never wait on a match lock.
 *
 * The lessons run on one match where the enemy does nothing. Free play is a second, normal-sized match
 * with the computer lord switched on, so lesson troops and towers cannot leak into it. Pausing means no
 * ticks. Resuming uses the server's own reconnect path (leave, tick, rejoin, tick), which hands both sides
 * a fresh arrow sequence, so time spent reading never costs the learner a streak.
 *
 * Lesson castles are tougher than real ones so a lesson cannot end by accident. The snapshots sent to the
 * battle screen are scaled down, so the learner reads the real castle_hp ("3000 / 3000"), not the lesson one.
 */
final class TutorialGame implements GameLink {

    private static final Logger LOG = Logger.getLogger(TutorialGame.class.getName());
    private static final String ENEMY_NAME = "Lord Varek";
    private static final String FREE_ENEMY_NAME = "Lord Varek (Tutorial)";

    private final GameConfig lessonConfig;
    private final GameConfig freeConfig;
    private final long tickMs;
    private final double hpScale;
    private final ScheduledExecutorService ticker = Executors.newSingleThreadScheduledExecutor(task -> {
        Thread thread = new Thread(task, "tutorial-ticker");
        thread.setDaemon(true);
        return thread;
    });
    private final AtomicReference<Received> latest = new AtomicReference<>();
    private final ConcurrentLinkedQueue<Message> events = new ConcurrentLinkedQueue<>();
    private final Set<Long> seenItems = ConcurrentHashMap.newKeySet();
    private final MessageSink player = this::fromMatch;
    private final MessageSink nobody = message -> { };
    private volatile Predicate<Message> allowed = message -> false;
    private volatile Match match;
    private volatile AiLord ai;
    private volatile boolean ticking;
    private volatile boolean freePlay;
    private volatile boolean over;
    private volatile boolean stopped;
    private volatile Runnable onLessonSurrender = () -> { };

    TutorialGame(GameConfig base) {
        this.lessonConfig = TutorialConfig.lesson(base);
        this.freeConfig = TutorialConfig.freePlay(base);
        this.tickMs = (long) base.setting("tick_ms");
        this.hpScale = base.setting("castle_hp") / base.setting("tutorial_lesson_castle_hp");
    }

    /** Creates the lesson match and tells the battle screen to start. Call once, from the Swing thread. */
    void start() {
        long seed = System.nanoTime();
        Match lessons = new Match(1, lessonConfig, seed, player, nobody);
        lessons.onReady(Side.B);
        match = lessons;
        events.add(Message.of(MessageType.MATCH_START, "1", Side.A.name(), ENEMY_NAME));
        ticker.scheduleAtFixedRate(this::tickLoop, tickMs, tickMs, TimeUnit.MILLISECONDS);
    }

    @Override
    public void send(Message message) {
        if (stopped) {
            return;
        }
        if (message.type() == MessageType.SURRENDER && !freePlay) {
            // In a lesson the Esc menu's Surrender means the same as the Skip button.
            onLessonSurrender.run();
        } else if (message.type() == MessageType.READY) {
            match.onReady(Side.A);
            if (!freePlay) {
                run(this::fastForward);
            }
        } else if (ticking) {
            submit(message);
        }
    }

    @Override
    public Received latest() {
        return latest.get();
    }

    /** The next message for the battle screen, or null. Swing thread. */
    Message nextEvent() {
        return events.poll();
    }

    /** What the learner may ask for right now. Set by the current lesson step. */
    void allow(Predicate<Message> filter) {
        allowed = filter;
    }

    /** What to do when the learner confirms Surrender during a lesson. Swing thread. */
    void onLessonSurrender(Runnable action) {
        onLessonSurrender = action;
    }

    boolean isOver() {
        return over;
    }

    boolean isFreePlay() {
        return freePlay;
    }

    boolean aiActive() {
        return ai != null;
    }

    /** Stops ticking. The battle screen is told, so its arrow box freezes instead of running down. */
    void pause() {
        run(() -> {
            if (ticking) {
                ticking = false;
                events.add(Message.of(MessageType.PAUSED, "LESSON", "0"));
            }
        });
    }

    /** Starts ticking again, with a fresh arrow sequence. Does nothing if already running. */
    void resume() {
        run(() -> {
            if (ticking || over || stopped) {
                return;
            }
            Match m = match;
            if (latest.get() == null) {
                ticking = true;
                return;
            }
            m.leave(Side.A);
            m.tick();
            m.rejoin(Side.A);
            over = m.tick();
            ticking = !over;
        });
    }

    /** Ends the lessons and starts the real match against the gentle computer lord. Also the "Try again". */
    void startFreePlay() {
        run(() -> {
            if (stopped || (freePlay && !over)) {
                return;
            }
            ticking = false;
            freePlay = true;
            over = false;
            seenItems.clear();
            latest.set(null);
            long seed = System.nanoTime();
            AiLord lord = new AiLord(freeConfig, AiLevel.EASY, ticker, new Random(seed));
            Match real = new Match(2, freeConfig, seed, player, lord);
            lord.bind(real);
            match = real;
            ai = lord;
            allowed = message -> true;
            events.add(Message.of(MessageType.MATCH_START, "2", Side.A.name(), FREE_ENEMY_NAME));
            lord.start();
            ticking = true;
        });
    }

    /** Safe to call twice. Ends the ticker and the computer lord; nothing keeps running. */
    void stop() {
        if (stopped) {
            return;
        }
        stopped = true;
        ticking = false;
        AiLord lord = ai;
        if (lord != null) {
            lord.stop();
        }
        ticker.shutdownNow();
    }

    /** Hands work to the ticker. After stop() there is no ticker, so the work is dropped, not thrown. */
    private void run(Runnable work) {
        if (stopped) {
            return;
        }
        try {
            ticker.execute(work);
        } catch (RejectedExecutionException e) {
            LOG.fine("tutorial stopped while work was queued");
        }
    }

    private void tickLoop() {
        if (!ticking || stopped) {
            return;
        }
        try {
            if (match.tick()) {
                finished();
            }
        } catch (RuntimeException e) {
            LOG.log(Level.WARNING, "tutorial tick failed", e);
            finished();
        }
    }

    private void finished() {
        over = true;
        ticking = false;
        AiLord lord = ai;
        if (lord != null) {
            lord.stop();
        }
    }

    /** Runs the lesson match's countdown at full speed, so the first screen is ready at once. Ticker thread. */
    private void fastForward() {
        Match lessons = match;
        int limit = (int) (lessonConfig.setting("countdown_ms") / tickMs) + 20;
        for (int i = 0; i < limit && latest.get() == null && !stopped; i++) {
            lessons.tick();
        }
        events.add(Message.of(MessageType.PAUSED, "LESSON", "0"));
    }

    private void submit(Message message) {
        try {
            PlayerAction action = ActionMessages.parse(message, System.nanoTime());
            if (action == null) {
                return;
            }
            if (action instanceof PlayerAction.Surrender || allowed.test(message)) {
                match.submit(Side.A, action);
            } else {
                events.add(Message.of(MessageType.ERROR, "TUTORIAL", "Not in this lesson. Follow the highlighted step, or pick something cheaper."));
            }
        } catch (IllegalArgumentException e) {
            LOG.fine("tutorial ignored a bad request: " + e.getMessage());
        }
    }

    /** What the match sends to the player. Runs on the ticker thread, outside the match lock. */
    private void fromMatch(Message message) {
        switch (message.type()) {
            case STATE -> {
                Snapshot state = SnapshotCodec.fromMessage(message);
                latest.set(new Received(freePlay ? state : TutorialConfig.scaleCastles(state, hpScale),
                        System.nanoTime()));
            }
            case COUNTDOWN -> {
                if (freePlay) {
                    events.add(message);
                }
            }
            // Pausing is the tutorial's own business; the battle screen hears about it from pause().
            case PAUSED, RESUMED -> {
            }
            case ERROR -> {
                if (!message.fields().get(0).equals("PAUSED")) {
                    events.add(message);
                }
            }
            // A resume re-announces items that are still on the lane. The screen already has them.
            case ITEM_SPAWN -> {
                if (seenItems.add(Long.parseLong(message.fields().get(0)))) {
                    events.add(message);
                }
            }
            default -> events.add(message);
        }
    }
}
