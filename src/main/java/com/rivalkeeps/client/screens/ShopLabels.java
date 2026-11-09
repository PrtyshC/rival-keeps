package com.rivalkeeps.client.screens;

import com.rivalkeeps.shared.PowerType;
import com.rivalkeeps.shared.TowerType;
import com.rivalkeeps.shared.TroopType;
import com.rivalkeeps.shared.UpgradeType;

/** Short names for the shop buttons. Kept apart so ShopBar only handles layout and clicks. */
final class ShopLabels {

    private ShopLabels() {
    }

    /** The button name for any shop item, whichever kind it is. */
    static String of(Enum<?> item) {
        if (item instanceof TroopType type) {
            return troop(type);
        }
        if (item instanceof TowerType type) {
            return tower(type);
        }
        if (item instanceof UpgradeType type) {
            return upgrade(type);
        }
        return power((PowerType) item);
    }

    static String troop(TroopType type) {
        return switch (type) {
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

    static String tower(TowerType type) {
        return switch (type) {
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

    static String upgrade(UpgradeType type) {
        return switch (type) {
            case FARMS -> "Farms";
            case MASONRY -> "Masonry";
            case BLACKSMITH -> "Blacksmith";
            case ARMORY -> "Armory";
            case FLETCHING -> "Fletching";
            case DRILL_YARD -> "Drill Yard";
            case CASTLE_WALLS -> "Walls";
        };
    }

    static String power(PowerType type) {
        return switch (type) {
            case RALLY -> "Rally";
            case VOLLEY -> "Volley";
            case REPAIR -> "Repair";
            case TAR -> "Tar Pit";
            case STREAK_SHIELD -> "Shield";
            case METEOR -> "Meteor";
        };
    }
}
