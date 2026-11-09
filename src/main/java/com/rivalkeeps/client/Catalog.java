package com.rivalkeeps.client;

import com.rivalkeeps.server.db.SeedConfig;

import com.rivalkeeps.shared.GameConfig;

/**
 * The names, costs and stats the screen shows. It reads the same defaults the server uses, so both sides
 * agree. Phase 7 replaces this with the CONFIG message from the database.
 */
public final class Catalog {

    public static final GameConfig CONFIG = SeedConfig.get();

    private Catalog() {
    }
}
