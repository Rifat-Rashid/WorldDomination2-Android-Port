package com.example.worlddomination.game.simulation;

import com.example.worlddomination.game.persistence.GameSaveCodec;

import org.junit.Test;

import java.io.IOException;
import java.lang.reflect.Field;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public final class PreparedCarrierLaunchSlotTest {
    @Test
    public void readyShipKeepsItsPreparationSlotAfterSaveAndLoad() throws IOException {
        GameState game = new GameState(0, 151L, false);
        stock(game, WeaponId.SHIP);
        stock(game, WeaponId.WARHEAD1);
        production(game);
        prepare(game, WeaponId.SHIP);
        game.confirmTurn();
        assertEquals(2, slot(game, "ship"));

        GameState restored = GameSaveCodec.decode(GameSaveCodec.encode(game));
        restored.selectAction(GameState.Action.PREPARED_ATTACK);
        assertTrue(restored.configurePreparedShipStrike(1, 0, WeaponId.WARHEAD1));
        assertTrue(restored.acceptSelectedAction());
        resources(restored);
        restored.confirmTurn();

        // In the bridged original turn 22, the ship uses ab1_2 and the
        // attacking nation's Resources order is placed in ab1_1.
        assertEquals(2, slot(restored, "ship"));
        assertEquals(1, slot(restored, "resources"));
        assertEquals(1, restored.getLastTurnCombatEvents().size());
    }

    @Test
    public void spaceStrikeWithoutAnOriginKeepsItsLogicalLabelAfterSaveAndLoad() throws IOException {
        GameState game = prepareSpaceInSecondSlot();
        GameState restored = GameSaveCodec.decode(GameSaveCodec.encode(game));
        launchSatellite(game);
        launchSatellite(restored);

        for (GameState state : new GameState[]{game, restored}) {
            assertFalse(building(state, "space").hasPhysicalSlot());
            assertEquals(1, slot(state, "resources"));
            assertEquals(-1, state.getLastTurnCombatEvents().get(0).actionBuildingSlot);
        }
        assertEquals(game.createPresentationRandomCopy().nextDouble(),
                restored.createPresentationRandomCopy().nextDouble(), 0d);
    }

    @Test
    public void spaceStrikeWithAnOriginInALegacySaveKeepsItsSecondSlot() throws Exception {
        GameState game = prepareSpaceInSecondSlot();
        // Older Android saves carried the actual prior View location. This
        // fixture reproduces those bytes and the archived bridged source case.
        Field slot = GameState.PlayerState.class.getDeclaredField("preparedLaunchSlot");
        slot.setAccessible(true);
        slot.setInt(game.getHuman(), 2);
        GameState restored = GameSaveCodec.decode(GameSaveCodec.encode(game));
        launchSatellite(restored);

        assertTrue(building(restored, "space").hasPhysicalSlot());
        assertEquals(2, slot(restored, "space"));
        assertEquals(1, slot(restored, "resources"));
        assertEquals(2, restored.getLastTurnCombatEvents().get(0).actionBuildingSlot);
    }

    private static GameState prepareSpaceInSecondSlot() {
        GameState game = new GameState(0, 0L, false);
        stock(game, WeaponId.SPACE);
        stock(game, WeaponId.SPECIAL_LOAD);
        production(game);
        prepare(game, WeaponId.SPACE);
        game.confirmTurn();
        assertEquals(2, slot(game, "space"));
        return game;
    }

    private static void launchSatellite(GameState game) {
        game.selectAction(GameState.Action.PREPARED_ATTACK);
        assertTrue(game.configurePreparedLaunch(1, 0, WeaponId.SPECIAL_LOAD));
        assertTrue(game.acceptSelectedAction());
        resources(game);
        game.confirmTurn();
    }

    private static void prepare(GameState game, WeaponId carrier) {
        game.selectAction(GameState.Action.PREPARED_ATTACK);
        assertTrue(game.configurePreparedCarrier(carrier));
        assertTrue(game.acceptSelectedAction());
    }

    private static void resources(GameState game) {
        game.selectAction(GameState.Action.RESOURCES);
        assertTrue(game.acceptSelectedAction());
    }

    private static void production(GameState game) {
        game.selectAction(GameState.Action.PRODUCTION);
        assertTrue(game.configureProductionSlider("soldier", 20));
        assertTrue(game.acceptSelectedAction());
    }

    private static void stock(GameState game, WeaponId name) {
        GameState.WeaponState weapon = game.getHuman().getWeapons().get(name);
        weapon.active = true;
        weapon.inStock = 1;
    }

    private static int slot(GameState game, String frame) {
        return building(game, frame).slot;
    }

    private static GameState.ActionBuildingEvent building(GameState game, String frame) {
        for (GameState.ActionBuildingEvent event : game.getLastTurnActionBuildings()) {
            if (event.playerId == 0 && frame.equals(event.frameName)) return event;
        }
        throw new AssertionError("Missing building " + frame);
    }
}
