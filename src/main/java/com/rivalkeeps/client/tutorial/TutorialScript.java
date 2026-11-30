package com.rivalkeeps.client.tutorial;

import java.util.List;
import java.util.function.Predicate;

import com.rivalkeeps.client.tutorial.TutorialStep.Kind;
import com.rivalkeeps.shared.GameConfig;
import com.rivalkeeps.shared.Message;
import com.rivalkeeps.shared.MessageType;
import com.rivalkeeps.shared.Snapshot;

/**
 * Where the learner is in the tutorial. It holds the ordered steps and what has happened during the current
 * one (the snapshot when it began, the newest snapshot, arrows finished), and moves on when a DO step's
 * condition is met. It knows nothing about Swing or threads, so tests can walk it with made-up snapshots.
 * Used from the Swing thread only.
 */
final class TutorialScript {

    private final GameConfig config;
    private final List<TutorialStep> steps;
    private volatile int index;
    private Snapshot latest;
    private Snapshot start;
    private int sequences;

    TutorialScript(GameConfig config) {
        this(config, TutorialMode.ADVANCED);
    }

    TutorialScript(GameConfig config, TutorialMode mode) {
        this.config = config;
        this.steps = TutorialSteps.build(config, mode);
    }

    TutorialStep current() {
        return steps.get(index);
    }

    /** The position of the current step, counted from 0. */
    int index() {
        return index;
    }

    int count() {
        return steps.size();
    }

    boolean isFreePlay() {
        return current().kind() == Kind.FREE;
    }

    /** The learner finished arrows. Only messages from the match matter here. */
    void observe(Message message) {
        if (message.type() == MessageType.SEQ_RESULT && message.fields().get(0).equals("1")) {
            sequences++;
        }
    }

    void observe(Snapshot snapshot) {
        latest = snapshot;
        if (start == null) {
            start = snapshot;
        }
    }

    /** Checks the current DO step. Returns true if it was finished and the script moved on. */
    boolean update() {
        TutorialStep step = current();
        if (step.kind() != Kind.DO || latest == null) {
            return false;
        }
        if (step.done().test(new TutorialStep.Progress(latest, start, sequences))) {
            return next();
        }
        return false;
    }

    /** Moves to the next step. False at the end. */
    boolean next() {
        if (index >= steps.size() - 1) {
            return false;
        }
        index++;
        sequences = 0;
        start = latest;
        return true;
    }

    /** Back is only for reading: it goes to the step just before, if that one is an explain step. */
    boolean canBack() {
        return index > 0 && current().kind() == Kind.EXPLAIN && steps.get(index - 1).kind() == Kind.EXPLAIN;
    }

    boolean back() {
        if (!canBack()) {
            return false;
        }
        index--;
        return true;
    }

    /** A line of help under a DO step: when the learner cannot afford it yet, how to earn the gold. */
    String hint() {
        TutorialStep step = current();
        if (step.kind() == Kind.DO && latest != null && latest.myGold() < step.minGold()) {
            return "You need " + step.minGold() + " gold for this. Keep typing arrows to earn it.";
        }
        return "";
    }

    /** What the learner may send during the current step. */
    Predicate<Message> filter() {
        return message -> current().permits(message, config);
    }
}
