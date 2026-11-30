package com.rivalkeeps.client.tutorial;

/**
 * Which tutorial the learner chose. BASIC teaches only the essentials (arrows, troops, towers) in about ten
 * short steps; ADVANCED is the full lesson. Both end in the same free-play match. Public because the lobby's
 * router picks it; plain data, any thread.
 */
public enum TutorialMode { BASIC, ADVANCED }
