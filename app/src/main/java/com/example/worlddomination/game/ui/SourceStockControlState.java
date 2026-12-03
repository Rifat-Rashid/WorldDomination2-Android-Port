package com.example.worlddomination.game.ui;

import com.example.worlddomination.game.simulation.GameState;
import com.example.worlddomination.game.simulation.WeaponId;
import com.example.worlddomination.game.simulation.WeaponCatalog;

/** Source Btn_stock switch state and number, independent of drawing. */
public final class SourceStockControlState {
    public static final int UNAVAILABLE = 1;
    public static final int ELIGIBLE = 2;
    public static final int SELECTED = 3;
    public static final int INACTIVE = 4;

    public static final int UNAVAILABLE_SHAPE = 4490;
    public static final int ELIGIBLE_SHAPE = 4491;
    public static final int SELECTED_SHAPE = 4493;

    private SourceStockControlState() { }

    /** Mirrors Sub_Presenter_interface.updateView's stock state order. */
    public static int state(GameState game, SourceActionMenuState menu, WeaponId weaponName) {
        GameState.WeaponState weapon = weapon(game, weaponName);
        if (weapon == null) return UNAVAILABLE;
        GameState.Action action = game.getSelectedAction();
        int result = isStockAction(action) && !weapon.active ? INACTIVE : eligible(game, weapon, action)
                ? ELIGIBLE : UNAVAILABLE;
        if (isStockAction(action) && menu != null
                && weaponName == menu.getSelectedEquipment()) result = SELECTED;
        // Presenter forcibly resets Satellite outside a selected Space Rocket.
        if (weaponName == WeaponId.SPECIAL_LOAD
                && selectedCarrier(game) != WeaponId.SPACE) result = UNAVAILABLE;
        return result;
    }

    /** The source's -1 means a dash; queued and preview use consume the visible count. */
    public static int displayedCount(GameState game, SourceActionMenuState menu,
                                     WeaponId weaponName) {
        GameState.WeaponState weapon = weapon(game, weaponName);
        if (weapon == null || !weapon.active) return -1;
        int count = game.getAvailableWeaponStock(0, weaponName);
        if (game.getSelectedAction() == GameState.Action.PREPARED_ATTACK
                && game.getPreparedCarrierName(0) == WeaponId.SHIP) {
            count -= game.getSelectedShipPayloadUseCount(weaponName);
        } else if (isStockAction(game.getSelectedAction()) && menu != null
                && weaponName == menu.getSelectedEquipment()) {
            count--;
        }
        return Math.max(0, count);
    }

    public static int shapeId(int state) {
        switch (state) {
            case ELIGIBLE: return ELIGIBLE_SHAPE;
            case SELECTED: return SELECTED_SHAPE;
            case UNAVAILABLE:
            case INACTIVE: return UNAVAILABLE_SHAPE;
            default: throw new IllegalArgumentException("Unknown stock state: " + state);
        }
    }

    /** Index of the cached switch artwork in source frame order. */
    public static int switchIndex(int state) {
        switch (state) {
            case ELIGIBLE: return 1;
            case SELECTED: return 2;
            case UNAVAILABLE:
            case INACTIVE: return 0;
            default: throw new IllegalArgumentException("Unknown stock state: " + state);
        }
    }

    public static boolean usesGrayLabel(int state) { return state == INACTIVE; }

    private static GameState.WeaponState weapon(GameState game, WeaponId name) {
        if (game == null || name == null) return null;
        return game.getHuman().getWeapons().get(name);
    }

    private static WeaponId selectedCarrier(GameState game) {
        WeaponId prepared = game.getPreparedCarrierName(0);
        return prepared == null ? game.getSelectedPreparedCarrier() : prepared;
    }

    private static boolean eligible(GameState game, GameState.WeaponState weapon,
                                    GameState.Action action) {
        if (weapon.inStock <= 0) return false; // Source weaponInStock is raw stock.
        WeaponCatalog.Definition definition = weapon.definition;
        WeaponId id = definition.id;
        if (action == GameState.Action.ATTACK) {
            return (id.isSoldier() || id.isSpy())
                    && (!id.isSpy()
                    || game.getSpyReadiness() >= definition.level * 25);
        }
        if (action == GameState.Action.DEFENSE) return id.isCounter();
        if (action != GameState.Action.PREPARED_ATTACK) return false;
        WeaponId carrierName = game.getPreparedCarrierName(0);
        if (carrierName == null) return id.isCarrier();
        if (definition.id == WeaponId.SPECIAL_LOAD) return carrierName == WeaponId.SPACE;
        if (!id.isRocketLoad()) return false;
        GameState.WeaponState carrier = weapon(game, carrierName);
        return carrier != null && definition.level <= carrier.definition.level;
    }

    private static boolean isStockAction(GameState.Action action) {
        return action == GameState.Action.ATTACK || action == GameState.Action.DEFENSE
                || action == GameState.Action.PREPARED_ATTACK;
    }
}
