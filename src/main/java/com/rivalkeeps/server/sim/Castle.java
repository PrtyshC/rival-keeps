package com.rivalkeeps.server.sim;

import com.rivalkeeps.shared.Arena;

import com.rivalkeeps.shared.Side;

/**
 * A lord's castle. Its x is the inner edge that faces the enemy (spec 3.2), so enemy troops
 * measure distance to it from there. Losing it (hp 0) ends the match.
 */
public final class Castle extends Entity {

    Castle(long id, Side side, int maxHp) {
        super(id, side, Arena.castleEdge(side), maxHp);
    }
}
