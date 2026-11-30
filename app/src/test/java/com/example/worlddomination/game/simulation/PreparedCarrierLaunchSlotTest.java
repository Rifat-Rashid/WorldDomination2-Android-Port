package com.example.worlddomination.game.simulation;

import com.example.worlddomination.game.persistence.GameSaveCodec;

import org.junit.Test;

import java.io.IOException;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public final class PreparedCarrierLaunchSlotTest {
    @Test
    public void readyShipKeepsItsPreparationSlotAfterSaveAndLoad() throws IOException {
        GameState game = new GameState(0, 151L, false);
        stock(game, "ship");
        stock(game, "warhead1");
        production(game);
        prepare(game, "ship");
        game.confirmTurn();
        assertEquals(2, slot(game, "ship"));

        GameState restored = GameSaveCodec.decode(GameSaveCodec.encode(game));
        restored.selectAction(GameState.Action.PREPARED_ATTACK);
        assertTrue(restored.configurePreparedShipStrike(1, 0, "warhead1"));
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
    public void spaceCarrierKeepsItsPreparedSlotWithADifferentCompanionOnLaunch() {
        GameState game = new GameState(0, 0L, false);
        stock(game, "space");
        stock(game, "specialLoad");
        production(game);
        prepare(game, "space");
        game.confirmTurn();
        assertEquals(2, slot(game, "space"));

        game.selectAction(GameState.Action.PREPARED_ATTACK);
        assertTrue(game.configurePreparedLaunch(1, 0, "specialLoad"));
        assertTrue(game.acceptSelectedAction());
        resources(game);
        game.confirmTurn();

        // Original Medium seed 0, turn 28 kept space on ab0_2 and Resources on ab0_1.
        assertEquals(2, slot(game, "space"));
        assertEquals(1, slot(game, "resources"));
        assertEquals(2, game.getLastTurnCombatEvents().get(0).actionBuildingSlot);
    }

    private static void prepare(GameState game, String carrier) {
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

    private static void stock(GameState game, String name) {
        GameState.WeaponState weapon = game.getHuman().getWeapons().get(name);
        weapon.active = true;
        weapon.inStock = 1;
    }

    private static int slot(GameState game, String frame) {
        for (GameState.ActionBuildingEvent event : game.getLastTurnActionBuildings()) {
            if (event.playerId == 0 && frame.equals(event.frameName)) return event.slot;
        }
        throw new AssertionError("Missing building " + frame);
    }
}
