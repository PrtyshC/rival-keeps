package com.rivalkeeps.server;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/** Records which matches the lobby and queue asked for, without building any. */
final class RecordingStarter implements MatchStarter {

    final List<String> pvp = new CopyOnWriteArrayList<>();
    final List<String> ai = new CopyOnWriteArrayList<>();

    @Override
    public void startPlayers(Session first, Session second) {
        pvp.add(first.name() + " vs " + second.name());
    }

    @Override
    public void startAgainstAi(Session human) {
        ai.add(human.name());
    }
}
