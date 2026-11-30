package com.rivalkeeps.client.tutorial;

import java.util.function.Consumer;

import com.rivalkeeps.client.net.GameLink;
import com.rivalkeeps.client.net.ServerConnection.Received;
import com.rivalkeeps.shared.GameConfig;
import com.rivalkeeps.shared.Message;
import com.rivalkeeps.shared.MessageType;
import com.rivalkeeps.shared.Snapshot;

/**
 * Joins the script to the local match: each time the step changes it pauses or resumes the game, sets which
 * requests are allowed, and starts free play at the end. The panel polls it from the Swing thread and
 * forwards what it drains to the battle screen. It has no Swing code of its own, so a test can play a
 * whole tutorial through it with a scripted player.
 */
final class TutorialSession {

    private final GameConfig config;
    private final TutorialGame game;
    private final TutorialScript script;
    private final TutorialMode mode;
    private Received seen;
    private boolean ended;

    TutorialSession(GameConfig config) {
        this(config, TutorialMode.ADVANCED);
    }

    TutorialSession(GameConfig config, TutorialMode mode) {
        this.config = config;
        this.mode = mode;
        this.game = new TutorialGame(config);
        this.script = new TutorialScript(config, mode);
    }

    TutorialMode mode() {
        return mode;
    }

    GameLink link() {
        return game;
    }

    TutorialScript script() {
        return script;
    }

    TutorialGame game() {
        return game;
    }

    GameConfig config() {
        return config;
    }

    void start() {
        game.start();
        apply();
    }

    /** True once the match has ended (surrendered, won or lost). */
    boolean hasEnded() {
        return ended;
    }

    /** The newest snapshot the learner has seen, or null. */
    Snapshot snapshot() {
        return seen == null ? null : seen.snapshot();
    }

    /**
     * Passes every waiting message to the battle screen, then lets the script look at the newest snapshot.
     * Returns true when the step changed, so the panel knows to redraw the overlay.
     */
    boolean poll(Consumer<Message> screen) {
        for (Message m = game.nextEvent(); m != null; m = game.nextEvent()) {
            script.observe(m);
            if (m.type() == MessageType.MATCH_END) {
                ended = true;
            }
            screen.accept(m);
        }
        Received received = game.latest();
        if (received != null && received != seen) {
            seen = received;
            script.observe(received.snapshot());
        }
        if (script.update()) {
            apply();
            return true;
        }
        return false;
    }

    /** "Try again" after a lost free-play match: a fresh match, with the end-of-match state forgotten. */
    void restartFreePlay() {
        ended = false;
        seen = null;
        game.startFreePlay();
    }

    void next() {
        if (script.next()) {
            apply();
        }
    }

    void back() {
        if (script.back()) {
            apply();
        }
    }

    void stop() {
        game.stop();
    }

    /** Puts the match in the state the current step needs. */
    private void apply() {
        game.allow(script.filter());
        switch (script.current().kind()) {
            case EXPLAIN -> game.pause();
            case DO -> game.resume();
            case FREE -> game.startFreePlay();
        }
    }
}
