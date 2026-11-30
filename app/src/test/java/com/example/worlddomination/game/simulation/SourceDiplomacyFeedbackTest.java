package com.example.worlddomination.game.simulation;

import java.util.List;
import java.util.stream.Collectors;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

public final class SourceDiplomacyFeedbackTest {
    @Test public void originalCampaignReportsBothAcceptedTermsToTheHumanProposer() {
        GameSetup setup = new GameSetup(129L);
        setup.setDifficulty(0);
        for (int leader = 0; leader < 4; leader++) assertTrue(setup.toggleOpponent(leader));
        GameState game = new GameState(setup);

        // Legal controls captured from the original SetupMenu for turns 1?5.
        game.selectAction(GameState.Action.ATTACK);
        assertTrue(game.configureAttack(1, 4, "spy1"));
        assertTrue(game.selectSpyBuilding("factory"));
        assertTrue(game.acceptSelectedAction());
        research(game, "spy3");
        game.confirmTurn();
        assertEquals(73, game.getHuman().moneyMillions);

        proposeAfterResources(game, 2, 5);
        assertEquals(129, game.getHuman().moneyMillions);
        assertNotNull(game.getPendingDiplomacyProposal(2));
        assertEquals(List.of(), diplomacyMessages(game, 0));

        resources(game);
        research(game, "spy4");
        game.confirmTurn();
        assertEquals(255, game.getHuman().moneyMillions);
        assertTrue(game.getHuman().hasCeasefireWith(2));
        assertEquals(List.of("Diplomacy was accepted. $ 90.000.000 was added to you bank account."),
                diplomacyMessages(game, 0));
        assertEquals(List.of(), diplomacyMessages(game, 2));

        proposeAfterResources(game, 3, 2);
        assertEquals(184, game.getHuman().moneyMillions);
        assertFalse(game.getHuman().hasCeasefireWith(3));
        assertEquals(List.of(), diplomacyMessages(game, 0));

        resources(game);
        game.selectAction(GameState.Action.PRODUCTION);
        assertTrue(game.configureProductionSlider("spy", 100));
        assertTrue(game.acceptSelectedAction());
        game.confirmTurn();
        assertEquals(64, game.getHuman().moneyMillions);
        assertTrue(game.getHuman().hasCeasefireWith(3));
        assertEquals(List.of("Diplomacy was accepted."), diplomacyMessages(game, 0));
        assertEquals(List.of(), diplomacyMessages(game, 3));
    }

    private static void proposeAfterResources(GameState game, int receiver, int option) {
        resources(game);
        game.selectAction(GameState.Action.DIPLOMACY);
        assertTrue(game.selectDiplomacyTarget(receiver));
        assertTrue(game.selectDiplomacyOption(option));
        assertTrue(game.acceptSelectedAction());
        game.confirmTurn();
    }

    private static void research(GameState game, String technology) {
        game.selectAction(GameState.Action.RESEARCH);
        assertTrue(game.selectResearchTechnology(technology));
        assertTrue(game.acceptSelectedAction());
    }

    private static void resources(GameState game) {
        game.selectAction(GameState.Action.RESOURCES);
        assertTrue(game.acceptSelectedAction());
    }

    private static List<String> diplomacyMessages(GameState game, int playerId) {
        return game.getMessages(playerId).stream()
                .filter(message -> message.toLowerCase(java.util.Locale.ROOT).contains("diplomacy"))
                .collect(Collectors.toList());
    }
}
