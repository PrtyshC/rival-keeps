package com.rivalkeeps.server.sim;

import com.rivalkeeps.shared.Message;
import com.rivalkeeps.shared.Side;

/**
 * A message the rules want sent to one side, such as a new sequence or a claimed item. The simulation
 * never touches a socket: it queues notices, and Match sends them after the lock is released.
 */
public record Notice(Side to, Message message) {
}
