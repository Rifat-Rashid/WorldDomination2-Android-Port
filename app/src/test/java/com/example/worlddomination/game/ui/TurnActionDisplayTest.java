package com.example.worlddomination.game.ui;

import com.example.worlddomination.game.simulation.GameState;
import com.example.worlddomination.game.simulation.WeaponId;
import org.junit.Test;
import static org.junit.Assert.*;

public final class TurnActionDisplayTest {
    @Test public void eachSourceAnnouncementIncludesAiNationsAndDoesNotAlterTheQueue() {
        GameState game = resolvedTurn();
        TurnActionDisplay display = new TurnActionDisplay();
        boolean sawOpponent = false;
        for (GameState.ActionBuildingEvent event : game.getLastTurnActionBuildings()) {
            display.reveal(event.action, game.getLastTurnActionBuildings());
            assertEquals(event.action, display.getAction());
            assertTrue(display.includesPlayer(event.playerId));
            if (event.playerId != 0) sawOpponent = true;
        }
        assertTrue("An enemy's chosen actions must appear in playback", sawOpponent);
        assertEquals(0, game.getQueuedActionCount());
        assertEquals(1, game.getTurn());
    }

    @Test public void changingActionClearsHighlightsForNationsNotPerformingTheNextAction() {
        GameState game = resolvedTurn();
        TurnActionDisplay display = new TurnActionDisplay();
        display.reveal(GameState.Action.RESOURCES, game.getLastTurnActionBuildings());
        assertTrue(display.includesPlayer(0));
        display.reveal(GameState.Action.PRODUCTION, game.getLastTurnActionBuildings());
        assertEquals(GameState.Action.PRODUCTION, display.getAction());
        assertFalse(display.includesPlayer(0));
        display.reveal(GameState.Action.RESOURCES, game.getLastTurnActionBuildings());
        assertTrue(display.includesPlayer(0));
    }

    @Test public void technologySpyFrameHighlightsItsNationForResearch() {
        GameState game = new GameState(0, 151L);
        GameState.WeaponState spy = game.getHuman().getWeapons().get(WeaponId.SPY1);
        spy.active = true;
        spy.inStock = 1;
        game.selectAction(GameState.Action.ATTACK);
        assertTrue(game.configureAttack(1, 0, WeaponId.SPY1));
        assertTrue(game.selectSpyBuilding("tech"));
        assertTrue(game.acceptSelectedAction());
        game.selectAction(GameState.Action.PROPAGANDA);
        assertTrue(game.configurePropaganda(2, 0));
        assertTrue(game.acceptSelectedAction());
        game.confirmTurn();

        TurnActionDisplay display = new TurnActionDisplay();
        // Original seed 151 turn 26 selects the tech spy's participant under
        // Research, even though the settled game order is an Attack.
        display.reveal(GameState.Action.RESEARCH, game.getLastTurnActionBuildings());
        assertEquals(GameState.Action.RESEARCH, display.getAction());
        assertTrue(display.includesPlayer(0));
    }

    @Test public void shipOnlyPreparedRevealKeepsThePreviousCaptionAndParticipants() {
        GameState game = new GameState(0, 151L);
        GameState.WeaponState ship = game.getHuman().getWeapons().get(WeaponId.SHIP);
        ship.active = true;
        ship.inStock = 1;
        game.selectAction(GameState.Action.PREPARED_ATTACK);
        assertTrue(game.configurePreparedCarrier(WeaponId.SHIP));
        assertTrue(game.acceptSelectedAction());
        game.selectAction(GameState.Action.RESOURCES);
        assertTrue(game.acceptSelectedAction());
        game.confirmTurn();

        TurnActionDisplay display = new TurnActionDisplay();
        display.reveal(GameState.Action.RESOURCES, game.getLastTurnActionBuildings());
        assertEquals(GameState.Action.RESOURCES, display.getAction());
        assertTrue(display.includesPlayer(0));
        // The reference timer visits the ship's category, but no selectable
        // ship clip calls curActionText at that interval.
        display.reveal(GameState.Action.PREPARED_ATTACK, game.getLastTurnActionBuildings());
        assertEquals(GameState.Action.RESOURCES, display.getAction());
        assertTrue(display.includesPlayer(0));
    }

    @Test public void sourceOverlayFadesByTwentyPointsToEightyAndBackToZero() {
        GameState game = resolvedTurn();
        TurnActionDisplay display = new TurnActionDisplay();
        display.reveal(GameState.Action.RESOURCES, game.getLastTurnActionBuildings());
        for (int step = 1; step <= 4; step++) {
            display.tick();
            assertEquals(step * 0.2f, display.getAlpha(), 0.0001f);
        }
        assertFalse(display.isAnimating());
        display.hide();
        assertNull(display.getAction());
        assertFalse(display.includesPlayer(0));
        for (int step = 3; step >= 0; step--) {
            display.tick();
            assertEquals(step * 0.2f, display.getAlpha(), 0.0001f);
        }
        assertFalse(display.isAnimating());
    }

    private static GameState resolvedTurn() {
        GameState game = new GameState(1, 17L);
        game.selectAction(GameState.Action.RESOURCES);
        assertTrue(game.acceptSelectedAction());
        game.selectAction(GameState.Action.MASS_MEDIA);
        assertTrue(game.acceptSelectedAction());
        game.confirmTurn();
        return game;
    }
}
