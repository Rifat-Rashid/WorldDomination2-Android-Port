package com.example.worlddomination.game.ui;

import com.example.worlddomination.game.simulation.GameState;
import com.example.worlddomination.game.simulation.WeaponId;
import org.junit.Before;
import org.junit.Test;
import static org.junit.Assert.*;

/** Source Btn_stock state and visible count at selection boundaries. */
public final class SourceStockControlStateTest {
    private GameState game;
    private SourceActionMenuState menu;

    @Before public void create() {
        game = new GameState(1, 17L);
        menu = new SourceActionMenuState();
    }

    @Test public void idleUnresearchedAndBioloadedStockKeepSourceStates() {
        assertEquals(SourceStockControlState.UNAVAILABLE, state(WeaponId.SOLDIER1));
        assertEquals(SourceStockControlState.UNAVAILABLE,
                SourceStockControlState.state(game, menu, null));
        assertEquals(-1, count(null));
        GameState.WeaponState unresearched = game.getHuman().getWeapons().get(WeaponId.SOLDIER4);
        unresearched.active = false;
        unresearched.inStock = 1;
        assertEquals(SourceStockControlState.UNAVAILABLE, state(WeaponId.SOLDIER4));
        assertEquals(-1, count(WeaponId.SOLDIER4));
        stock(WeaponId.SOLDIER1, 2);
        game.getHuman().getWeapons().get(WeaponId.SOLDIER1).bioloaded = true;
        begin(GameState.Action.ATTACK);
        assertEquals("Biological marker does not replace Btn_stock's active/stock predicates",
                SourceStockControlState.ELIGIBLE, state(WeaponId.SOLDIER1));
        assertEquals(2, count(WeaponId.SOLDIER1));
        assertEquals(SourceStockControlState.INACTIVE, state(WeaponId.SOLDIER4));
        assertTrue(SourceStockControlState.usesGrayLabel(state(WeaponId.SOLDIER4)));
        assertEquals(SourceStockControlState.UNAVAILABLE_SHAPE,
                SourceStockControlState.shapeId(SourceStockControlState.INACTIVE));
    }

    @Test public void attackEligibilitySpyGateAndPreviewUse() {
        stock(WeaponId.SOLDIER1, 2);
        stock(WeaponId.SPY2, 1);
        begin(GameState.Action.ATTACK);
        assertEquals(SourceStockControlState.ELIGIBLE, state(WeaponId.SOLDIER1));
        assertEquals(SourceStockControlState.UNAVAILABLE, state(WeaponId.SPY2));
        game.getHuman().spyReadiness = 50;
        assertEquals(SourceStockControlState.ELIGIBLE, state(WeaponId.SPY2));
        assertTrue(menu.chooseEquipment(game, WeaponId.SOLDIER1));
        assertEquals(SourceStockControlState.SELECTED, state(WeaponId.SOLDIER1));
        assertEquals(SourceStockControlState.SELECTED_SHAPE,
                SourceStockControlState.shapeId(state(WeaponId.SOLDIER1)));
        assertEquals(1, count(WeaponId.SOLDIER1));
        assertEquals(SourceStockControlState.UNAVAILABLE, state(WeaponId.WARHEAD1));
        assertEquals(SourceStockControlState.ELIGIBLE_SHAPE,
                SourceStockControlState.shapeId(state(WeaponId.SPY2)));
    }

    @Test public void defenseUsesAntiStockAndGrayInactiveLabel() {
        stock(WeaponId.ANTI_AIR, 1);
        GameState.WeaponState antiRocket = game.getHuman().getWeapons().get(WeaponId.ANTI_ROCKET);
        antiRocket.active = false;
        antiRocket.inStock = 1;
        begin(GameState.Action.DEFENSE);
        assertEquals(SourceStockControlState.ELIGIBLE, state(WeaponId.ANTI_AIR));
        assertEquals(SourceStockControlState.INACTIVE, state(WeaponId.ANTI_ROCKET));
        assertEquals(SourceStockControlState.UNAVAILABLE, state(WeaponId.SOLDIER1));
        assertTrue(menu.chooseEquipment(game, WeaponId.ANTI_AIR));
        assertEquals(SourceStockControlState.SELECTED, state(WeaponId.ANTI_AIR));
        assertEquals(0, count(WeaponId.ANTI_AIR));
    }

    @Test public void queuedExhaustionChangesCountButSourceRawStockPredicateRemains() {
        stock(WeaponId.SOLDIER1, 1);
        begin(GameState.Action.ATTACK);
        assertTrue(menu.chooseEquipment(game, WeaponId.SOLDIER1));
        assertTrue(menu.chooseCity(game, 1, 0));
        assertTrue(menu.accept(game));
        assertEquals(0, game.getAvailableWeaponStock(0, WeaponId.SOLDIER1));
        assertEquals(0, count(WeaponId.SOLDIER1));
        begin(GameState.Action.ATTACK);
        assertEquals(SourceStockControlState.ELIGIBLE, state(WeaponId.SOLDIER1));
        assertFalse("Native selection still rejects the exhausted stock",
                menu.chooseEquipment(game, WeaponId.SOLDIER1));
        assertEquals(0, count(WeaponId.SOLDIER1));
    }

    @Test public void preparedCarrierPayloadLevelAndSpecialLoadFollowSource() {
        stock(WeaponId.ROCKET2, 1);
        stock(WeaponId.WARHEAD1, 1);
        stock(WeaponId.WARHEAD3, 1);
        stock(WeaponId.SPECIAL_LOAD, 1);
        begin(GameState.Action.PREPARED_ATTACK);
        assertEquals(SourceStockControlState.ELIGIBLE, state(WeaponId.ROCKET2));
        assertEquals(SourceStockControlState.UNAVAILABLE, state(WeaponId.WARHEAD1));
        assertEquals(SourceStockControlState.UNAVAILABLE, state(WeaponId.SPECIAL_LOAD));
        assertTrue(menu.chooseEquipment(game, WeaponId.ROCKET2));
        assertEquals(SourceStockControlState.SELECTED, state(WeaponId.ROCKET2));
        assertEquals(SourceStockControlState.UNAVAILABLE, state(WeaponId.SPECIAL_LOAD));
        assertTrue(menu.accept(game));
        game.selectAction(GameState.Action.RESOURCES);
        assertTrue(game.acceptSelectedAction());
        game.confirmTurn();
        assertEquals(WeaponId.ROCKET2, game.getPreparedCarrierName(0));
        begin(GameState.Action.PREPARED_ATTACK);
        assertEquals(SourceStockControlState.ELIGIBLE, state(WeaponId.WARHEAD1));
        assertEquals(SourceStockControlState.UNAVAILABLE, state(WeaponId.WARHEAD3));
        assertEquals(SourceStockControlState.UNAVAILABLE, state(WeaponId.ROCKET2));
        assertEquals(SourceStockControlState.UNAVAILABLE, state(WeaponId.SPECIAL_LOAD));
    }

    @Test public void preparedSpacePermitsSatelliteOnlyAfterCarrierReady() {
        stock(WeaponId.SPACE, 1);
        stock(WeaponId.SPECIAL_LOAD, 1);
        stock(WeaponId.WARHEAD1, 1);
        begin(GameState.Action.PREPARED_ATTACK);
        assertEquals(SourceStockControlState.UNAVAILABLE, state(WeaponId.SPECIAL_LOAD));
        assertTrue(menu.chooseEquipment(game, WeaponId.SPACE));
        assertEquals(SourceStockControlState.UNAVAILABLE, state(WeaponId.SPECIAL_LOAD));
        assertTrue(menu.accept(game));
        game.selectAction(GameState.Action.RESOURCES);
        assertTrue(game.acceptSelectedAction());
        game.confirmTurn();
        begin(GameState.Action.PREPARED_ATTACK);
        assertEquals(WeaponId.SPACE, game.getPreparedCarrierName(0));
        assertEquals(SourceStockControlState.ELIGIBLE, state(WeaponId.SPECIAL_LOAD));
        assertEquals("Source switch checks payload level, not carrier compatibility",
                SourceStockControlState.ELIGIBLE, state(WeaponId.WARHEAD1));
        assertFalse("Native action still rejects an incompatible Space payload",
                menu.chooseEquipment(game, WeaponId.WARHEAD1));
    }

    @Test public void shipPayloadCountSubtractsChosenStrikesWithoutAffectingRawState() {
        stock(WeaponId.SHIP, 1);
        stock(WeaponId.WARHEAD1, 2);
        begin(GameState.Action.PREPARED_ATTACK);
        assertTrue(menu.chooseEquipment(game, WeaponId.SHIP));
        assertTrue(menu.accept(game));
        game.selectAction(GameState.Action.RESOURCES);
        assertTrue(game.acceptSelectedAction());
        game.confirmTurn();
        begin(GameState.Action.PREPARED_ATTACK);
        assertEquals(WeaponId.SHIP, game.getPreparedCarrierName(0));
        assertEquals(2, count(WeaponId.WARHEAD1));
        assertTrue(menu.chooseEquipment(game, WeaponId.WARHEAD1));
        assertTrue(menu.chooseCity(game, 1, 0));
        assertEquals(1, count(WeaponId.WARHEAD1));
        assertEquals(SourceStockControlState.ELIGIBLE, state(WeaponId.WARHEAD1));
        assertTrue(menu.chooseEquipment(game, WeaponId.WARHEAD1));
        assertTrue(menu.chooseCity(game, 1, 1));
        assertEquals(0, count(WeaponId.WARHEAD1));
        assertEquals(SourceStockControlState.ELIGIBLE, state(WeaponId.WARHEAD1));
        assertFalse(menu.chooseEquipment(game, WeaponId.WARHEAD1));
    }

    private void begin(GameState.Action action) {
        game.selectAction(action);
        menu.begin(game);
    }

    private void stock(WeaponId name, int quantity) {
        GameState.WeaponState weapon = game.getHuman().getWeapons().get(name);
        weapon.active = true;
        weapon.inStock = quantity;
    }

    private int state(WeaponId name) { return SourceStockControlState.state(game, menu, name); }
    private int count(WeaponId name) { return SourceStockControlState.displayedCount(game, menu, name); }
}
