package com.rivalkeeps.shared;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Converts a Snapshot to and from its STATE line (spec 7.4). The server builds one per player
 * per tick, and the client parses it on its network reader thread. Kept apart from MessageCodec so
 * each class stays small.
 */
public final class SnapshotCodec {

    private static final int STATE_FIELD_COUNT = 15;

    private SnapshotCodec() {
    }

    public static Message toMessage(Snapshot s) {
        return new Message(MessageType.STATE, List.of(
                Long.toString(s.tick()),
                Long.toString(s.elapsedMs()),
                s.overtime() ? "1" : "0",
                Long.toString(s.myGold()),
                Integer.toString(s.myStreak()),
                s.castleAHp() + "," + s.castleAMax(),
                s.castleBHp() + "," + s.castleBMax(),
                encodeEntities(s.entities()),
                encodeCooldowns(s.cooldowns()),
                encodeUpgrades(s.upgradesA()),
                encodeUpgrades(s.upgradesB()),
                Integer.toString(s.queueA()),
                Integer.toString(s.queueB()),
                encodeCooldowns(s.activePowers()),
                Long.toString(s.goldenHourLeftMs())));
    }

    public static Snapshot fromMessage(Message m) {
        List<String> f = m.fields();
        if (m.type() != MessageType.STATE || f.size() != STATE_FIELD_COUNT) {
            throw new ProtocolException("expected a STATE message with " + STATE_FIELD_COUNT + " fields");
        }
        int[] castleA = pair(f.get(5));
        int[] castleB = pair(f.get(6));
        return new Snapshot(
                parseLong(f.get(0)),
                parseLong(f.get(1)),
                parseFlag(f.get(2)),
                parseLong(f.get(3)),
                parseInt(f.get(4)),
                castleA[0], castleA[1],
                castleB[0], castleB[1],
                decodeEntities(f.get(7)),
                decodeCooldowns(f.get(8)),
                decodeUpgrades(f.get(9)),
                decodeUpgrades(f.get(10)),
                parseInt(f.get(11)),
                parseInt(f.get(12)),
                decodeCooldowns(f.get(13)),
                parseLong(f.get(14)));
    }

    // entities: id,kind,type,side,x,hp,maxHp,action;...
    private static String encodeEntities(List<EntityView> entities) {
        List<String> items = new ArrayList<>();
        for (EntityView e : entities) {
            items.add(String.join(",",
                    Long.toString(e.id()),
                    e.kind() == EntityKind.TROOP ? "T" : "W",
                    safe(e.type()),
                    e.side().name(),
                    Integer.toString(e.x()),
                    Integer.toString(e.hp()),
                    Integer.toString(e.maxHp()),
                    e.action().name()));
        }
        return String.join(";", items);
    }

    private static List<EntityView> decodeEntities(String field) {
        if (field.isEmpty()) {
            return List.of();
        }
        List<EntityView> out = new ArrayList<>();
        for (String item : field.split(";", -1)) {
            String[] p = item.split(",", -1);
            if (p.length != 8) {
                throw new ProtocolException("bad entity: " + item);
            }
            out.add(new EntityView(
                    parseLong(p[0]),
                    parseKind(p[1]),
                    p[2],
                    parseEnum(Side.class, p[3]),
                    parseInt(p[4]),
                    parseInt(p[5]),
                    parseInt(p[6]),
                    parseEnum(EntityAction.class, p[7])));
        }
        return out;
    }

    // myCooldowns and activePowers: RALLY:12000,VOLLEY:0,...   (milliseconds left)
    private static String encodeCooldowns(Map<PowerType, Long> cooldowns) {
        List<String> items = new ArrayList<>();
        cooldowns.entrySet().stream()
                .sorted(Map.Entry.comparingByKey())
                .forEach(e -> items.add(e.getKey().name() + ":" + e.getValue()));
        return String.join(",", items);
    }

    private static Map<PowerType, Long> decodeCooldowns(String field) {
        if (field.isEmpty()) {
            return Map.of();
        }
        Map<PowerType, Long> out = new EnumMap<>(PowerType.class);
        for (String item : field.split(",", -1)) {
            String[] p = item.split(":", -1);
            if (p.length != 2) {
                throw new ProtocolException("bad cooldown: " + item);
            }
            if (out.put(parseEnum(PowerType.class, p[0]), parseLong(p[1])) != null) {
                throw new ProtocolException("duplicate cooldown: " + p[0]);
            }
        }
        return out;
    }

    // upgradesA / upgradesB: FARMS:2,MASONRY:1,...
    private static String encodeUpgrades(Map<UpgradeType, Integer> levels) {
        List<String> items = new ArrayList<>();
        levels.entrySet().stream()
                .sorted(Map.Entry.comparingByKey())
                .forEach(e -> items.add(e.getKey().name() + ":" + e.getValue()));
        return String.join(",", items);
    }

    private static Map<UpgradeType, Integer> decodeUpgrades(String field) {
        if (field.isEmpty()) {
            return Map.of();
        }
        Map<UpgradeType, Integer> out = new EnumMap<>(UpgradeType.class);
        for (String item : field.split(",", -1)) {
            String[] p = item.split(":", -1);
            if (p.length != 2) {
                throw new ProtocolException("bad upgrade level: " + item);
            }
            if (out.put(parseEnum(UpgradeType.class, p[0]), parseInt(p[1])) != null) {
                throw new ProtocolException("duplicate upgrade level: " + p[0]);
            }
        }
        return out;
    }

    private static int[] pair(String field) {
        String[] p = field.split(",", -1);
        if (p.length != 2) {
            throw new ProtocolException("expected two numbers: " + field);
        }
        return new int[] {parseInt(p[0]), parseInt(p[1])};
    }

    private static EntityKind parseKind(String code) {
        return switch (code) {
            case "T" -> EntityKind.TROOP;
            case "W" -> EntityKind.BUILDING;
            default -> throw new ProtocolException("bad entity kind: " + code);
        };
    }

    private static boolean parseFlag(String value) {
        return switch (value) {
            case "0" -> false;
            case "1" -> true;
            default -> throw new ProtocolException("expected 0 or 1: " + value);
        };
    }

    private static <E extends Enum<E>> E parseEnum(Class<E> type, String name) {
        try {
            return Enum.valueOf(type, name);
        } catch (IllegalArgumentException e) {
            throw new ProtocolException("bad " + type.getSimpleName() + ": " + name);
        }
    }

    private static int parseInt(String value) {
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException e) {
            throw new ProtocolException("expected an integer: " + value);
        }
    }

    private static long parseLong(String value) {
        try {
            return Long.parseLong(value);
        } catch (NumberFormatException e) {
            throw new ProtocolException("expected a number: " + value);
        }
    }

    /** Names and types must not contain the list separators, or the line could not be read back. */
    private static String safe(String text) {
        if (text.matches(".*[,;:|].*")) {
            throw new ProtocolException("text holds a reserved character: " + text);
        }
        return text;
    }
}
