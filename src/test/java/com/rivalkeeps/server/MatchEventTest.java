package com.rivalkeeps.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

import com.rivalkeeps.server.sim.ActionResult;
import com.rivalkeeps.shared.Side;
import com.rivalkeeps.shared.TroopType;

/** Only successful, game-changing actions are logged; failed ones and surrenders leave no row. */
class MatchEventTest {

    @Test
    void aSuccessfulPurchaseIsLoggedWithTheTroopName() {
        MatchEvent event = MatchEvent.of(7, Side.A, new PlayerAction.BuyTroop(TroopType.MILITIA), ActionResult.OK);
        assertEquals(new MatchEvent(7, Side.A, "BUY_TROOP", "MILITIA"), event);
    }

    @Test
    void aFailedPurchaseIsNotLogged() {
        assertNull(MatchEvent.of(7, Side.A, new PlayerAction.BuyTroop(TroopType.MILITIA),
                ActionResult.NOT_ENOUGH_GOLD));
    }

    @Test
    void aSurrenderIsNotAnEvent() {
        assertNull(MatchEvent.of(7, Side.A, new PlayerAction.Surrender(), ActionResult.OK));
    }
}
