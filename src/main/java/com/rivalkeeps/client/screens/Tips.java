package com.rivalkeeps.client.screens;

/**
 * The gameplay hints the lobby cycles through in its status bar while nothing else is being said. The text
 * lives here so it can be changed in one place. EDT only (read by the lobby's timer).
 */
final class Tips {

    private static final String[] TEXT = {
        "Tip: type the arrows fast and clean; a mistake wastes the whole word.",
        "Tip: gold comes from typing, so keep typing between fights.",
        "Tip: send troops in a mix; archers behind footmen last longer.",
        "Tip: a tower near your keep guards you while you type.",
        "Tip: the tutorial is a quick practice match against the AI.",
        "Tip: open the Glossary to read what every troop and tower does.",
    };

    private Tips() {
    }

    static int count() {
        return TEXT.length;
    }

    /** The tip for a position in the rotation; any number is safe, it wraps. */
    static String at(int index) {
        return TEXT[Math.floorMod(index, TEXT.length)];
    }
}
