package com.rivalkeeps.shared;

/**
 * Constants both sides must agree on. The version is sent in HELLO and WELCOME, so a client built for a
 * different protocol is refused before any game message is read. Shared by client, server and bots.
 */
public final class Protocol {

    public static final int VERSION = 1;
    public static final int DEFAULT_PORT = 5555;
    public static final String DEFAULT_HOST = "localhost";

    private Protocol() {
    }
}
