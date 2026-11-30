package com.rivalkeeps.server;

import com.rivalkeeps.shared.Message;
import com.rivalkeeps.shared.PowerType;
import com.rivalkeeps.shared.TowerType;
import com.rivalkeeps.shared.TroopType;
import com.rivalkeeps.shared.UpgradeType;

/**
 * Turns a client's game request into the PlayerAction it means. It is the one place that does this, so the
 * real server (reader threads) and the tutorial's local match (Swing thread) read requests the same way.
 */
public final class ActionMessages {

    private ActionMessages() {
    }

    /**
     * The action a game request asks for, or null when the message is not a game request. Bad names or
     * numbers throw IllegalArgumentException. receivedNanos is when the request arrived, for minigame timing.
     */
    public static PlayerAction parse(Message message, long receivedNanos) {
        return switch (message.type()) {
            case BUY_TROOP -> new PlayerAction.BuyTroop(TroopType.valueOf(field(message, 0)));
            case BUILD_TOWER -> new PlayerAction.BuildTower(intField(message, 0), TowerType.valueOf(field(message, 1)));
            case SELL_TOWER -> new PlayerAction.SellTower(intField(message, 0));
            case BUY_UPGRADE -> new PlayerAction.BuyUpgrade(UpgradeType.valueOf(field(message, 0)));
            case USE_POWER -> new PlayerAction.UsePower(PowerType.valueOf(field(message, 0)));
            case SEQ_SUBMIT -> new PlayerAction.SubmitSequence(longField(message, 0), field(message, 1), receivedNanos);
            case CLAIM_ITEM -> new PlayerAction.ClaimItem(longField(message, 0));
            case SURRENDER -> new PlayerAction.Surrender();
            default -> null;
        };
    }

    static String field(Message message, int index) {
        if (index >= message.fields().size()) {
            throw new IllegalArgumentException("missing field " + index + " in " + message.type());
        }
        return message.fields().get(index);
    }

    static int intField(Message message, int index) {
        return Integer.parseInt(field(message, index));
    }

    static long longField(Message message, int index) {
        return Long.parseLong(field(message, index));
    }
}
