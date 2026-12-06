package com.example.worlddomination.game.simulation;

import com.example.worlddomination.game.persistence.GameSaveCodec;
import org.junit.Test;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.*;

public final class SourceShortStockShipStrikeTest {
    @Test public void readyRivalShipFliesThreeSortiesWithOneCompatiblePayload() throws Exception {
        // Normal seed 26113, rival 0. The unmodified app produced this checkpoint
        // after 63 legal turns matched the original SetupMenu campaign.
        GameState game;
        try (InputStream input = getClass().getResourceAsStream("/source-prepared-ship-turn63.wd2")) {
            assertNotNull(input);
            game = GameSaveCodec.decode(input.readAllBytes());
        }
        assertEquals(63, game.getTurn());
        assertEquals(91, game.getHuman().getCity(4).populationMillions);
        assertEquals(WeaponId.SHIP, game.getPreparedCarrierName(1));
        assertEquals(1, game.getWeaponStock(1, WeaponId.BIOLOAD1));
        assertEquals(1, game.getWeaponStock(1, WeaponId.BIOLOAD4));
        game.selectAction(GameState.Action.ATTACK);
        assertTrue(game.configureAttack(1, 4, WeaponId.SOLDIER1));
        assertTrue(game.acceptSelectedAction());
        game.selectAction(GameState.Action.PROPAGANDA);
        assertTrue(game.configurePropaganda(1, 4));
        assertTrue(game.acceptSelectedAction());
        game.confirmTurn();

        List<Integer> casualties = new ArrayList<>();
        for (GameState.CombatEvent event : game.getLastTurnCombatEvents()) {
            if (event.weaponName != WeaponId.SHIP) continue;
            assertEquals(GameState.CombatEventType.STRIKE_IMPACT, event.type);
            assertEquals(WeaponId.BIOLOAD1, event.payloadName);
            assertEquals(1, event.attackerPlayerId);
            assertEquals(0, event.defenderPlayerId);
            assertEquals(4, event.cityIndex);
            casualties.add(event.casualtiesMillions);
        }
        assertEquals(Arrays.asList(8, 8, 5), casualties);
        assertEquals(77, game.getHuman().populationMillions);
        assertEquals(181, game.getPlayerState(1).populationMillions);
        assertEquals(-2, game.getWeaponStock(1, WeaponId.BIOLOAD1));
        assertEquals(1, game.getWeaponStock(1, WeaponId.BIOLOAD4));
        assertNull(game.getPreparedCarrierName(1));
        assertEquals(0.5834779188085429, game.createPresentationRandomCopy().nextDouble(), 0d);
        GameState restored = GameSaveCodec.decode(GameSaveCodec.encode(game));
        assertEquals(-2, restored.getWeaponStock(1, WeaponId.BIOLOAD1));
    }
}
