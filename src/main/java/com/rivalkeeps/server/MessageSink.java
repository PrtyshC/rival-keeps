package com.rivalkeeps.server;

import com.rivalkeeps.shared.Message;

/**
 * Where a match sends its messages. A ClientConnection is the real sink; tests use a recording one.
 * Match calls this only after it has released its lock, and send must never block on the network.
 */
public interface MessageSink {

    void send(Message message);
}
