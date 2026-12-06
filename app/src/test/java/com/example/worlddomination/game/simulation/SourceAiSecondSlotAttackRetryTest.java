package com.example.worlddomination.game.simulation;

import org.junit.Test;

import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class SourceAiSecondSlotAttackRetryTest {
    @Test
    public void acceptedResearchRetryAdvancesPastTheRejectedAttackInSlotTwo() {
        // Original Easy seed 26601 with leader 0. All ten turns use legal controls.
        GameSetup setup = new GameSetup(26601L);
        setup.setDifficulty(0);
        assertTrue(setup.toggleOpponent(0));
        GameState game = new GameState(setup);
        queueResearch(game, "soldier3");
        queueSoldierProduction(game);
        game.confirmTurn();

        WeaponId[] soldiers = {WeaponId.SOLDIER3, WeaponId.SOLDIER2, WeaponId.SOLDIER2,
                WeaponId.SOLDIER4, WeaponId.SOLDIER3, WeaponId.SOLDIER4,
                WeaponId.SOLDIER4, WeaponId.SOLDIER4, WeaponId.SOLDIER3};
        int[] cities = {1, 1, 1, 1, 0, 0, 0, 3, 3};
        for (int turn = 2; turn <= 10; turn++) {
            assertNull(game.getPendingHumanDiplomacyProposal());
            game.selectAction(GameState.Action.ATTACK);
            assertTrue(game.configureAttack(1, cities[turn - 2], soldiers[turn - 2]));
            assertTrue(game.acceptSelectedAction());
            if (turn == 3) {
                queueResearch(game, "soldier4");
            } else if (turn >= 4 && turn % 2 == 0) {
                queueSoldierProduction(game);
            } else {
                game.selectAction(GameState.Action.RESOURCES);
                assertTrue(game.acceptSelectedAction());
            }
            if (turn < 10) {
                game.confirmTurn();
            }
        }

        assertEquals(75, game.getPlayerState(1).moneyMillions);
        assertEquals(0.1448501559717239, game.createPresentationRandomCopy().nextDouble(), 0d);
        game.beginOpponentPlanning();
        game.finishOpponentPlanning(Collections.emptyMap());

        List<TurnPlan.Order> rivalOrders = game.getLastCommittedOrders(1);
        assertEquals(2, rivalOrders.size());
        assertEquals(GameState.Action.RESEARCH, rivalOrders.get(0).action);
        assertEquals(List.of("bioload4"), rivalOrders.get(0).technologies);
        assertEquals(GameState.Action.PRODUCTION, rivalOrders.get(1).action);
        assertEquals(Map.of("soldier", 33, "spy", 16), rivalOrders.get(1).productionBudgets);
        assertEquals(1, game.getHuman().moneyMillions);
        assertEquals(10, game.getPlayerState(1).moneyMillions);
        assertEquals(302, game.getPlayerState(1).populationMillions);
        assertEquals(0.6976922240439943, game.createPresentationRandomCopy().nextDouble(), 0d);
    }

    private static void queueResearch(GameState game, String technology) {
        game.selectAction(GameState.Action.RESEARCH);
        assertTrue(game.selectResearchTechnology(technology));
        assertTrue(game.acceptSelectedAction());
    }

    private static void queueSoldierProduction(GameState game) {
        game.selectAction(GameState.Action.PRODUCTION);
        assertTrue(game.configureProductionSlider("soldier", 100));
        assertTrue(game.acceptSelectedAction());
    }
}
