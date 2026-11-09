package com.rivalkeeps.client.screens;

import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.List;

import com.rivalkeeps.client.Catalog;
import com.rivalkeeps.client.render.ScreenLayout;
import com.rivalkeeps.shared.Message;
import com.rivalkeeps.shared.MessageType;
import com.rivalkeeps.shared.TowerType;
import com.rivalkeeps.shared.TroopType;

/**
 * The shop in the bottom-right box: one row of troop buttons and one row of tower buttons. Clicking a
 * troop asks the server to buy it. Clicking a tower selects it, and the next click on an empty slot on
 * your side builds it. Buttons you cannot afford are greyed out and do nothing. The server still checks
 * everything; the greying is only a convenience.
 */
public final class ShopBar {

    private static final int BUTTON_W = 66;
    private static final int BUTTON_H = 46;
    private static final int GAP = 6;
    private static final Font LABEL = new Font(Font.SANS_SERIF, Font.BOLD, 11);
    private static final Font SMALL = new Font(Font.SANS_SERIF, Font.PLAIN, 11);
    private static final Font TITLE = new Font(Font.SANS_SERIF, Font.BOLD, 18);
    private static final Color PANEL = new Color(0x1E2430);
    private static final Color BUTTON = new Color(0x2F3A4F);
    private static final Color BUTTON_OFF = new Color(0x242A36);
    private static final Color SELECTED = new Color(0xE8B33A);
    private static final Color TEXT = new Color(0xF2EBD9);
    private static final Color TEXT_OFF = new Color(0x6E7686);

    private record Button(Rectangle bounds, TroopType troop, TowerType tower) {
    }

    private final List<Button> buttons = new ArrayList<>();
    private TowerType selectedTower;

    public ShopBar() {
        Rectangle box = ScreenLayout.SHOP;
        int x = box.x + 16;
        for (TroopType type : TroopType.values()) {
            buttons.add(new Button(new Rectangle(x, box.y + 50, BUTTON_W, BUTTON_H), type, null));
            x += BUTTON_W + GAP;
        }
        x = box.x + 16;
        for (TowerType type : TowerType.values()) {
            buttons.add(new Button(new Rectangle(x, box.y + 120, BUTTON_W, BUTTON_H), null, type));
            x += BUTTON_W + GAP;
        }
    }

    public TowerType selectedTower() {
        return selectedTower;
    }

    public void draw(Graphics2D g, long myGold) {
        Rectangle box = ScreenLayout.SHOP;
        g.setColor(PANEL);
        g.fillRect(box.x, box.y, box.width, box.height);
        g.setFont(TITLE);
        g.setColor(TEXT);
        g.drawString("SHOP  (gold " + myGold + ")", box.x + 16, box.y + 32);
        g.setFont(SMALL);
        g.setColor(TEXT);
        g.drawString("Troops  (keys 1 to 8)", box.x + 16, box.y + 46);
        g.drawString("Towers  (click one, then an empty slot on your side)", box.x + 16, box.y + 116);
        g.drawString("Keys 1-8 buy troops. Click a selected tower again to cancel it.", box.x + 16, box.y + 190);
        for (Button button : buttons) {
            drawButton(g, button, myGold);
        }
    }

    private void drawButton(Graphics2D g, Button button, long myGold) {
        Rectangle r = button.bounds();
        long cost = button.troop() != null
                ? Catalog.CONFIG.troops().get(button.troop()).cost()
                : Catalog.CONFIG.towers().get(button.tower()).cost();
        boolean affordable = cost <= myGold;
        boolean selected = button.tower() != null && button.tower() == selectedTower;
        g.setColor(affordable ? BUTTON : BUTTON_OFF);
        g.fillRect(r.x, r.y, r.width, r.height);
        if (selected) {
            g.setColor(SELECTED);
            g.drawRect(r.x, r.y, r.width - 1, r.height - 1);
            g.drawRect(r.x + 1, r.y + 1, r.width - 3, r.height - 3);
        }
        g.setFont(LABEL);
        g.setColor(affordable ? TEXT : TEXT_OFF);
        g.drawString(label(button), r.x + 5, r.y + 18);
        g.setFont(SMALL);
        g.drawString(Long.toString(cost), r.x + 5, r.y + 36);
    }

    /**
     * Handles a click inside the shop. Returns the message to send to the server, or null when the click
     * changed nothing (a tower was selected, or the button was greyed out).
     */
    public Message click(int x, int y, long myGold) {
        for (Button button : buttons) {
            if (button.bounds().contains(x, y)) {
                return activate(button, myGold);
            }
        }
        return null;
    }

    /** Keys 1 to 8 buy the troop in that position of the troop row. */
    public Message troopHotkey(int number, long myGold) {
        TroopType[] types = TroopType.values();
        if (number < 1 || number > types.length) {
            return null;
        }
        TroopType type = types[number - 1];
        return Catalog.CONFIG.troops().get(type).cost() <= myGold ? buyMessage(type) : null;
    }

    /** The message that builds a tower in a slot. */
    public static Message buildMessage(int slot, TowerType type) {
        return Message.of(MessageType.BUILD_TOWER, Integer.toString(slot), type.name());
    }

    private Message activate(Button button, long myGold) {
        if (button.troop() != null) {
            long cost = Catalog.CONFIG.troops().get(button.troop()).cost();
            return cost <= myGold ? buyMessage(button.troop()) : null;
        }
        selectedTower = selectedTower == button.tower() ? null : button.tower();
        return null;
    }

    private static Message buyMessage(TroopType type) {
        return Message.of(MessageType.BUY_TROOP, type.name());
    }

    private static String label(Button button) {
        if (button.troop() != null) {
            return switch (button.troop()) {
                case MILITIA -> "Militia";
                case SCOUT -> "Scout";
                case FOOTMAN -> "Footman";
                case ARCHER -> "Archer";
                case KNIGHT -> "Knight";
                case GRIFFIN -> "Griffin";
                case RAM -> "Ram";
                case SAPPER -> "Sapper";
            };
        }
        return switch (button.tower()) {
            case ARROW_TOWER -> "Archer T.";
            case BALLISTA -> "Ballista";
            case FIRE_POT -> "Fire Pot";
            case BOLAS -> "Bolas";
            case WINDLASS -> "Windlass";
            case CAULDRON -> "Cauldron";
            case BARRACKS -> "Barracks";
            case WALL -> "Wall";
        };
    }
}
