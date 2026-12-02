package com.rivalkeeps.client.render;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Optional;

import com.rivalkeeps.client.audio.Sound;
import com.rivalkeeps.shared.DropKind;

/**
 * The clickable chests, relics and crates on your half of the lane (spec 3.6). The server says where
 * each one is and how long it lasts; the icon hides itself when that time is up. Each one glows, bobs, and
 * wears a ring that drains as its time runs out, so the player can see at a glance how long is left to
 * grab it. Clicking one claims it, and the server decides the result. Swing thread only.
 */
public final class ItemIcons {

    private record Icon(long id, DropKind kind, double worldX, long spawnedAtMs, long expiresAtMs) {
    }

    private static final int SIZE = 48;
    private static final int Y = ScreenLayout.LANE_Y + 40;

    private final Camera camera;
    private final Icons art = new Icons(Theme.art());
    private final List<Icon> icons = new ArrayList<>();

    public ItemIcons(Camera camera) {
        this.camera = camera;
    }

    /** A new item from the server. expiresInMs counts from now. */
    public void spawn(long id, DropKind kind, double worldX, long expiresInMs, long nowMs) {
        icons.add(new Icon(id, kind, worldX, nowMs, nowMs + expiresInMs));
        Sound.play("item_spawn");
    }

    /** The server removed an item, because it was claimed or ran out. */
    public void gone(long id) {
        icons.removeIf(icon -> icon.id() == id);
    }

    /** The kind of an item, for the claim effect, or null if it is not here. */
    public DropKind kindOf(long id) {
        for (Icon icon : icons) {
            if (icon.id() == id) {
                return icon.kind();
            }
        }
        return null;
    }

    public void draw(Graphics2D g, long nowMs) {
        for (Icon icon : icons) {
            if (nowMs >= icon.expiresAtMs()) {
                continue;
            }
            Rectangle r = bounds(icon);
            int cx = r.x + r.width / 2;
            int cy = r.y + r.height / 2;
            double left = (icon.expiresAtMs() - nowMs) / (double) (icon.expiresAtMs() - icon.spawnedAtMs());
            Color tint = colorOf(icon.kind());
            // The glow beats faster in the last third, the same way the minigame timer does.
            double beat = Math.sin(nowMs / (left < 0.34 ? 70.0 : 190.0));
            int glow = 30 + (int) (6 * beat);
            g.setColor(new Color(tint.getRed(), tint.getGreen(), tint.getBlue(), 70));
            g.fillOval(cx - glow, cy - glow, 2 * glow, 2 * glow);
            g.setStroke(new BasicStroke(4f));
            g.setColor(Theme.INK);
            g.drawOval(cx - 27, cy - 27, 54, 54);
            g.setColor(left < 0.34 ? Theme.DANGER : tint);
            g.drawArc(cx - 27, cy - 27, 54, 54, 90, (int) (360 * left));
            g.setStroke(new BasicStroke(1f));
            int bob = (int) (3 * Math.sin(nowMs / 230.0 + icon.id()));
            Optional<BufferedImage> image = art.of(icon.kind());
            if (image.isPresent()) {
                SpriteDraw.fit(g, image.get(), cx - 19, cy - 19 + bob, 38);
            } else {
                g.setColor(tint);
                g.fillRoundRect(cx - 14, cy - 14 + bob, 28, 28, 8, 8);
            }
            Theme.centered(g, nameOf(icon.kind()), cx, r.y + r.height + 20, Theme.font(13), Theme.TEXT);
        }
    }

    /** The id of the item under the click, or -1. Expired items are dropped here too. */
    public long claimAt(int x, int y, long nowMs) {
        Iterator<Icon> it = icons.iterator();
        while (it.hasNext()) {
            if (nowMs >= it.next().expiresAtMs()) {
                it.remove();
            }
        }
        for (Icon icon : icons) {
            if (bounds(icon).contains(x, y)) {
                return icon.id();
            }
        }
        return -1;
    }

    private Rectangle bounds(Icon icon) {
        int cx = (int) Math.round(camera.screenX(icon.worldX()));
        return new Rectangle(cx - SIZE / 2 - 6, Y - 6, SIZE + 12, SIZE + 12);
    }

    private static Color colorOf(DropKind kind) {
        return switch (kind) {
            case RELIC -> new Color(0xC47CE8);
            case CRATE -> new Color(0xF08A3C);
            case POWER_RALLY, POWER_VOLLEY, POWER_REPAIR, POWER_TAR, POWER_STREAK_SHIELD -> new Color(0x4FC3F7);
            case NOTHING, GOLD, CHEST, MILITIA, BOLT -> Theme.GOLD;
        };
    }

    private static String nameOf(DropKind kind) {
        return switch (kind) {
            case RELIC -> "Relic";
            case CRATE -> "Crate";
            case POWER_RALLY -> "Rally Horn";
            case POWER_VOLLEY -> "Arrow Volley";
            case POWER_REPAIR -> "Repair Crews";
            case POWER_TAR -> "Tar Pit";
            case POWER_STREAK_SHIELD -> "Streak Shield";
            case NOTHING, GOLD, CHEST, MILITIA, BOLT -> "Chest";
        };
    }
}
