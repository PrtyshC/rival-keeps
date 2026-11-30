package com.rivalkeeps.client.net;

import com.rivalkeeps.shared.Message;

/**
 * What the battle screen needs from "the other end": a way to send a request and the newest snapshot.
 * The real server connection implements it, and so does the tutorial's local match, so the battle screen
 * cannot tell them apart. Both methods are safe to call from the Swing thread and never block.
 */
public interface GameLink {

    /** Queues a request. It never blocks and does nothing when there is nobody to hear it. */
    void send(Message message);

    /** The newest snapshot with the moment it arrived, or null before the first one. */
    ServerConnection.Received latest();
}
