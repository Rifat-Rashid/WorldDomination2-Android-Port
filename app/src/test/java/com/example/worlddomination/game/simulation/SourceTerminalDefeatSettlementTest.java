package com.example.worlddomination.game.simulation;

import com.example.worlddomination.game.persistence.GameSaveCodec;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class SourceTerminalDefeatSettlementTest {
    @Test
    public void defeatKeepsFinalStrikeAttributionAfterReloadingTheQueuedTurn() throws Exception {
        // Original Hard seed 26017, with leaders 0 through 3 selected in order.
        GameSetup setup = new GameSetup(26017L);
        setup.setDifficulty(2);
        for (int rival = 0; rival < 4; rival++) {
            assertTrue(setup.toggleOpponent(rival));
        }
        GameState game = new GameState(setup);
        int declinedOffers = 0;
        for (int turn = 1; turn <= 23; turn++) {
            assertEquals(GameState.MatchStatus.ONGOING, game.getMatchStatus());
            while (game.getPendingHumanDiplomacyProposal() != null) {
                assertTrue(game.respondToDiplomacyProposal(false));
                declinedOffers++;
            }
            game.selectAction(GameState.Action.PRODUCTION);
            assertTrue(game.configureProductionSlider("warhead", 100));
            assertTrue(game.acceptSelectedAction());
            game.selectAction(turn == 14 ? GameState.Action.SKIP : GameState.Action.RESOURCES);
            assertTrue(game.acceptSelectedAction());
            if (turn < 23) {
                game.confirmTurn();
            }
        }

        assertEquals(6, declinedOffers);
        assertEquals(40, game.getHuman().populationMillions);
        assertEquals(85, game.getHuman().moneyMillions);
        assertEquals(0, game.getTurnMoneyMillions());
        assertEquals(210480L, game.getHuman().score);
        GameState reloaded = GameSaveCodec.decode(GameSaveCodec.encode(game));
        assertDefeatSettlement(game);
        assertDefeatSettlement(reloaded);
    }

    private static void assertDefeatSettlement(GameState game) {
        game.confirmTurn();

        assertEquals(23, game.getTurn());
        assertEquals(GameState.MatchStatus.DEFEAT, game.getMatchStatus());
        assertEquals(88, game.getHuman().moneyMillions);
        assertEquals(0, game.getTurnMoneyMillions());
        assertEquals(211686L, game.getHuman().score);
        assertEquals(3, game.getHuman().getLastAttackedByPlayerId());
        // The two hits caused 36M and 4M casualties. Attribution keeps the larger hit.
        assertEquals(36, game.getHuman().getLastAttackedByCasualties());
    }
}
