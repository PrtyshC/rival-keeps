package com.rivalkeeps.shared;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

/** Snapshot round trips, both as objects and through the full text line. */
class SnapshotCodecTest {

    private static Snapshot fullSnapshot() {
        return new Snapshot(
                120, 6000, true, 1240, 7,
                2800, 3000, 3000, 3000,
                List.of(
                        new EntityView(4, EntityKind.TROOP, "KNIGHT", Side.A, 320, 300, 360, EntityAction.WALK),
                        new EntityView(9, EntityKind.BUILDING, "ARROW_TOWER", Side.B, 750, 450, 450, EntityAction.IDLE)),
                Map.of(PowerType.RALLY, 12000L, PowerType.VOLLEY, 0L),
                Map.of(UpgradeType.FARMS, 2, UpgradeType.MASONRY, 1),
                Map.of(UpgradeType.BLACKSMITH, 3),
                4, 2, Map.of(PowerType.STREAK_SHIELD, 12000L), 9000L);
    }

    private static Snapshot emptySnapshot() {
        return new Snapshot(0, 0, false, 0, 0, 3000, 3000, 3000, 3000,
                List.of(), Map.of(), Map.of(), Map.of(), 0, 0, Map.of(), 0L);
    }

    @Test
    void fullSnapshotRoundTripsAsObject() {
        Snapshot s = fullSnapshot();
        assertEquals(s, SnapshotCodec.fromMessage(SnapshotCodec.toMessage(s)));
    }

    @Test
    void fullSnapshotRoundTripsThroughTheWireLine() {
        Snapshot s = fullSnapshot();
        String line = MessageCodec.encode(SnapshotCodec.toMessage(s));
        assertEquals(s, SnapshotCodec.fromMessage(MessageCodec.decode(line)));
    }

    @Test
    void emptySnapshotRoundTrips() {
        Snapshot s = emptySnapshot();
        String line = MessageCodec.encode(SnapshotCodec.toMessage(s));
        assertEquals(s, SnapshotCodec.fromMessage(MessageCodec.decode(line)));
    }

    @Test
    void wireLineMatchesSection74Layout() {
        String line = MessageCodec.encode(SnapshotCodec.toMessage(fullSnapshot()));
        assertEquals("STATE|120|6000|1|1240|7|2800,3000|3000,3000"
                + "|4,T,KNIGHT,A,320,300,360,WALK;9,W,ARROW_TOWER,B,750,450,450,IDLE"
                + "|RALLY:12000,VOLLEY:0|FARMS:2,MASONRY:1|BLACKSMITH:3|4|2|STREAK_SHIELD:12000|9000", line);
    }

    @Test
    void rejectsWrongMessageType() {
        assertThrows(ProtocolException.class, () -> SnapshotCodec.fromMessage(Message.of(MessageType.PING)));
    }

    @Test
    void rejectsWrongFieldCount() {
        assertThrows(ProtocolException.class, () -> SnapshotCodec.fromMessage(Message.of(MessageType.STATE, "1", "2")));
    }

    @Test
    void rejectsNonNumericField() {
        Message good = SnapshotCodec.toMessage(emptySnapshot());
        List<String> bad = new java.util.ArrayList<>(good.fields());
        bad.set(0, "not-a-number");
        assertThrows(ProtocolException.class, () -> SnapshotCodec.fromMessage(new Message(MessageType.STATE, bad)));
    }

    @Test
    void rejectsUnknownPowerName() {
        Message good = SnapshotCodec.toMessage(emptySnapshot());
        List<String> bad = new java.util.ArrayList<>(good.fields());
        bad.set(8, "NUKE:5");
        assertThrows(ProtocolException.class, () -> SnapshotCodec.fromMessage(new Message(MessageType.STATE, bad)));
    }

    @Test
    void rejectsDuplicateCooldownKey() {
        List<String> bad = new java.util.ArrayList<>(SnapshotCodec.toMessage(fullSnapshot()).fields());
        bad.set(8, "RALLY:1,RALLY:2");
        assertThrows(ProtocolException.class, () -> SnapshotCodec.fromMessage(new Message(MessageType.STATE, bad)));
    }

    @Test
    void rejectsDuplicateUpgradeKey() {
        List<String> bad = new java.util.ArrayList<>(SnapshotCodec.toMessage(fullSnapshot()).fields());
        bad.set(9, "FARMS:1,FARMS:2");
        assertThrows(ProtocolException.class, () -> SnapshotCodec.fromMessage(new Message(MessageType.STATE, bad)));
    }
}
