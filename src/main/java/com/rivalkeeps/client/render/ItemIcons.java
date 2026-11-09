package com.rivalkeeps.client.render;

import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

import com.rivalkeeps.shared.DropKind;

/**
 * The clickable chests, relics and crates on your half of the lane (spec 3.6). The server says where
 * each one is and how long it lasts; the icon hides itself when that time is up. Clicking one claims it,
 * and the server decides the result. Swing thread only.
 */
public final class ItemIcons {

    private record Icon(long id, DropKind kind, double worldX, long expiresAtMs) {
    }

    private static final int SIZE = 40;
    private static final int Y = ScreenLayout.LANE_Y + 40;
    private static final Font LABEL = new Font(Font.SANS_SERIF, Font.BOLD, 12);
    private static final Color CHEST = new Color(0xB07A2A);
    private static final Color RELIC = new Color(0x8E5FD0);
    private static final Color CRATE = new Color(0xC0622B);
    private static final Color TEXT = new Color(0xF2EBD9);

    private final Camera camera;
    private final List<Icon> icons = new ArrayList<>();

    public ItemIcons(Camera camera) {
        this.camera = camera;
    }

    /** A new item from the server. expiresInMs counts from now. */
    public void spawn(long id, DropKind kind, double worldX, long expiresInMs, long nowMs) {
        icons.add(new Icon(id, kind, worldX, nowMs + expiresInMs));
    }

    /** The server removed an item, because it was claimed or ran out. */
    public void gone(long id) {
        icons.removeIf(icon -> icon.id() == id);
    }

    public void draw(Graphics2D g, long nowMs) {
        for (Icon icon : icons) {
            if (nowMs >= icon.expiresAtMs()) {
                continue;
            }
            Rectangle r = bounds(icon);
            g.setColor(colorOf(icon.kind()));
            g.fillRoundRect(r.x, r.y, r.width, r.height, 8, 8);
            g.setColor(TEXT);
            g.setFont(LABEL);
            g.drawString(nameOf(icon.kind()), r.x - 4, r.y + r.height + 14);
            g.drawString(Math.max(1, Math.round((icon.expiresAtMs() - nowMs) / 1000.0)) + " s", r.x + 4, r.y - 4);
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
        return new Rectangle(cx - SIZE / 2, Y, SIZE, SIZE);
    }

    private static Color colorOf(DropKind kind) {
        return switch (kind) {
            case RELIC -> RELIC;
            case CRATE -> CRATE;
            default -> CHEST;
        };
    }

    private static String nameOf(DropKind kind) {
        return switch (kind) {
            case RELIC -> "Relic";
            case CRATE -> "Crate";
            default -> "Chest";
        };
    }
}
