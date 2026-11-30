package com.rivalkeeps.client.tutorial;

import java.awt.Component;
import java.awt.Dimension;
import java.awt.Rectangle;
import java.util.List;
import java.util.function.Consumer;

import javax.swing.JPanel;
import javax.swing.Timer;

import com.rivalkeeps.client.Catalog;
import com.rivalkeeps.client.ClientMain;
import com.rivalkeeps.client.screens.GamePanel;
import com.rivalkeeps.shared.GameConfig;
import com.rivalkeeps.shared.Message;
import com.rivalkeeps.shared.MessageType;
import com.rivalkeeps.shared.Side;

/**
 * The tutorial screen: the real battle screen with the teaching overlay stacked above it, both fed by a local
 * match instead of the server. A 16 ms timer on the Swing thread moves messages from the match to the battle
 * screen, lets the script notice finished steps, and refreshes the overlay. When the learner leaves, the
 * callback says whether they want a real match against the computer. EDT only.
 */
public final class TutorialPanel extends JPanel {

    private static final long serialVersionUID = 1L;
    private static final int POLL_MS = 16;
    /** How long the end card is shown before the "you are ready" card appears. */
    private static final long END_CARD_MS = 3500;
    /** A tip stays at least this long, so the line never flickers between two hints. */
    private static final long TIP_HOLD_MS = 4000;

    private final transient TutorialSession session;
    private final transient Consumer<Boolean> onFinish;
    private final transient Runnable onAdvanced;
    private final TutorialOverlay overlay;
    private final Timer poller = new Timer(POLL_MS, e -> poll());
    private GamePanel game;
    private int matches;
    private long endedAtMs;
    private boolean choiceShown;
    private boolean won;
    private List<Rectangle> lit = List.of();
    private String tip;
    private long tipSinceMs;
    private transient Consumer<Message> tap = message -> { };

    /**
     * onFinish gets true to start an Easy match against the computer, false to go back to the lobby.
     * onAdvanced is the end card's "Advanced tutorial" after a Basic win.
     */
    public TutorialPanel(TutorialMode mode, Consumer<Boolean> onFinish, Runnable onAdvanced) {
        this(Catalog.CONFIG, mode, onFinish, onAdvanced);
    }

    TutorialPanel(GameConfig config, Consumer<Boolean> onFinish) {
        this(config, TutorialMode.ADVANCED, onFinish, () -> { });
    }

    TutorialPanel(GameConfig config, TutorialMode mode, Consumer<Boolean> onFinish, Runnable onAdvanced) {
        this.onFinish = onFinish;
        this.onAdvanced = onAdvanced;
        this.session = new TutorialSession(config, mode);
        setLayout(null);
        setPreferredSize(new Dimension(ClientMain.WIDTH, ClientMain.HEIGHT));
        overlay = new TutorialOverlay(this::next, this::back, this::askSkip);
        session.game().onLessonSurrender(this::askSkip);
        add(overlay);
        game = new GamePanel(session.link());
        add(game);
    }

    /** The overlay is painted over the battle screen, so the parts must be allowed to overlap. */
    @Override
    public boolean isOptimizedDrawingEnabled() {
        return false;
    }

    @Override
    public void doLayout() {
        for (Component part : getComponents()) {
            part.setBounds(0, 0, getWidth(), getHeight());
        }
    }

    /** Starts the lesson match and the timer. Call once, after the panel is on screen. */
    public void start() {
        session.start();
        game.start();
        showStep();
        poller.start();
    }

    /** Ends everything: the timer, the battle screen's timer, and the match thread. Safe to call twice. */
    public void stop() {
        poller.stop();
        game.stop();
        session.stop();
    }

    /** The Next button, Enter or a click: on to the following step, and the overlay shows it. */
    void next() {
        session.next();
        showStep();
    }

    void back() {
        session.back();
        showStep();
    }

    /** One timer beat. Package-private so a test can step the panel without waiting for the timer. */
    void poll() {
        if (session.poll(this::deliver)) {
            showStep();
        }
        long now = System.currentTimeMillis();
        if (session.script().isFreePlay() && !session.hasEnded()) {
            updateTip(now);
        } else if (session.script().current().kind() == TutorialStep.Kind.DO) {
            overlay.hint(session.script().hint());
        }
        List<Rectangle> wanted = TutorialSpots.of(session.script().current().spot(), game.shopTab());
        if (!wanted.equals(lit) && overlay.mode() != TutorialOverlay.Mode.MODAL) {
            lit = wanted;
            overlay.relight(wanted);
        }
        if (session.hasEnded()) {
            endedAtMs = endedAtMs == 0 ? now : endedAtMs;
            if (!choiceShown && now - endedAtMs >= END_CARD_MS) {
                showChoice();
            }
        }
        overlay.repaint();
    }

    /** A test or screenshot tool can listen to what the battle screen is sent. */
    void tap(Consumer<Message> listener) {
        tap = listener;
    }

    TutorialOverlay overlay() {
        return overlay;
    }

    GamePanel game() {
        return game;
    }

    TutorialSession session() {
        return session;
    }

    /** The second match is free play: it gets a fresh battle screen, so lesson state cannot leak into it. */
    private void deliver(Message message) {
        if (message.type() == MessageType.MATCH_START && ++matches > 1) {
            game.stop();
            remove(game);
            game = new GamePanel(session.link());
            add(game);
            doLayout();
            game.start();
        }
        if (message.type() == MessageType.MATCH_END) {
            won = message.fields().get(0).equals(Side.A.name());
        }
        tap.accept(message);
        game.onMessage(message);
    }

    private void showStep() {
        TutorialStep step = session.script().current();
        lit = TutorialSpots.of(step.spot(), game.shopTab());
        String label = "Step " + (session.script().index() + 1) + " of " + (session.script().count() - 1);
        switch (step.kind()) {
            case EXPLAIN -> overlay.explain(label, step.text(), lit, session.script().canBack());
            case DO -> {
                overlay.action(label, step.text(), lit);
                game.requestFocusInWindow();
            }
            case FREE -> {
                overlay.free();
                game.requestFocusInWindow();
            }
        }
    }

    private void updateTip(long now) {
        String wanted = TutorialTips.pick(session.snapshot(), session.config(), session.mode());
        if (!java.util.Objects.equals(wanted, tip) && now - tipSinceMs >= TIP_HOLD_MS) {
            tip = wanted;
            tipSinceMs = now;
            overlay.tip(tip);
        }
    }

    /** A DO step is paused while the question is open, so the game cannot hurt the learner meanwhile. */
    private void askSkip() {
        if (session.script().current().kind() == TutorialStep.Kind.DO) {
            session.game().pause();
        }
        overlay.ask("Skip the tutorial?", "You will go back to the lobby. You can come back to it any time.",
                "Skip tutorial", () -> onFinish.accept(false), "Keep learning", this::keepLearning);
    }

    private void keepLearning() {
        overlay.closeAsk();
        game.requestFocusInWindow();
        if (session.script().current().kind() == TutorialStep.Kind.EXPLAIN) {
            overlay.requestFocusInWindow();
        } else if (session.script().current().kind() == TutorialStep.Kind.DO) {
            session.game().resume();
        }
    }

    /** After the end card: the match is done, so the choice is simply "play for real" or "go back". */
    private void showChoice() {
        choiceShown = true;
        boolean played = session.game().isFreePlay();
        boolean lost = played && !won;
        if (played && !lost && session.mode() == TutorialMode.BASIC) {
            overlay.askThree("You are ready!", "You know the basics. Learn the rest in the Advanced tutorial, "
                    + "play the computer, or go back to the lobby.", "Advanced tutorial", onAdvanced,
                    "Play vs AI (Easy)", () -> onFinish.accept(true), "Back to lobby", () -> onFinish.accept(false));
            return;
        }
        overlay.ask(lost ? "Good try!" : played ? "You are ready!" : "Tutorial over",
                lost ? "The computer lord won this time. Try again, or go back to the lobby."
                        : played ? "You know how to play. Try a match against the computer, or go back to the lobby."
                        : "You ended the lesson early. You can play the tutorial again from the lobby.",
                lost ? "Try again" : "Play vs AI (Easy)", lost ? this::tryAgain : () -> onFinish.accept(true),
                "Back to lobby", () -> onFinish.accept(false), true);
    }

    /** A new free-play match on this screen; deliver() gives it a fresh battle screen. */
    private void tryAgain() {
        overlay.closeAsk();
        choiceShown = false;
        endedAtMs = 0;
        tip = null;
        session.restartFreePlay();
        game.requestFocusInWindow();
    }
}
