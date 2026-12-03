package com.example.worlddomination.game.simulation;

import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;
import com.example.worlddomination.game.simulation.GameState.Action;

import org.junit.Test;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/** Source SetupMenu session ending at the disabled Resources control. */
public final class SourceDisabledActionSelectionTest {
    @Test public void disabledResourcesKeepsTheCurrentProductionDraft() throws Exception {
        JsonValue capture;
        try (InputStream stream = getClass().getResourceAsStream("/source-disabled-action-seed72.json")) {
            assertNotNull("source capture", stream);
            capture = new JsonReader().parse(stream);
        }
        GameSetup setup = new GameSetup(capture.getLong("seed"));
        setup.setDifficulty(capture.getInt("difficulty"));
        for (JsonValue leader : capture.get("opponents")) {
            assertTrue(setup.toggleOpponent(leader.asInt()));
        }
        GameState game = new GameState(setup);
        for (JsonValue turn : capture.get("turns")) {
            for (JsonValue control : turn.get("controls")) play(game, control);
            game.confirmTurn();
            assertEquals(turn.getInt("turn"), game.getTurn());
            assertEquals("canonical random draw after turn " + game.getTurn(),
                    turn.getDouble("rng"), game.createPresentationRandomCopy().nextDouble(), 0d);
        }
        assertTrue(game.isActionBioloaded(0, Action.RESOURCES));
        assertEquals(capture.get("lastState").getInt("population"), game.getHuman().populationMillions);
        assertEquals(capture.get("lastState").getLong("score"), game.getHuman().score);

        JsonValue probe = capture.get("probe");
        List<String> messages = new ArrayList<>(game.getMessages());
        assertSnapshot(game, probe.get("idle"));
        game.selectAction(Action.RESOURCES);
        assertSnapshot(game, probe.get("idleAfter"));
        assertEquals(messages, game.getMessages());

        game.selectAction(Action.MASS_MEDIA);
        assertTrue(game.acceptSelectedAction());
        game.selectAction(Action.PRODUCTION);
        assertTrue(game.configureProductionSlider("soldier", 50));
        assertSnapshot(game, probe.get("selected"));
        messages = new ArrayList<>(game.getMessages());
        game.selectAction(Action.RESOURCES);
        assertSnapshot(game, probe.get("retained"));
        assertEquals(messages, game.getMessages());
        assertTrue(game.acceptSelectedAction());
        assertSnapshot(game, probe.get("accepted"));

        JsonValue fullQueue = capture.get("fullQueue");
        assertSnapshot(game, fullQueue.get("before"));
        messages = new ArrayList<>(game.getMessages());
        game.selectAction(Action.RESEARCH);
        assertSnapshot(game, fullQueue.get("after"));
        assertEquals(messages, game.getMessages());

        game.removeQueuedAction(1);
        assertSnapshot(game, fullQueue.get("queuedProductionRemoved"));
    }

    private static void play(GameState game, JsonValue control) {
        if (control.has("declined")) {
            JsonValue declined = control.get("declined");
            GameState.DiplomacyProposal proposal = game.getPendingHumanDiplomacyProposal();
            assertNotNull(proposal);
            assertEquals(declined.getInt("leader"), proposal.proposerId);
            assertEquals(declined.getInt("option"), proposal.optionIndex);
            assertTrue(game.respondToDiplomacyProposal(false));
            return;
        }
        Action action = sourceAction(control.getString("type"));
        game.selectAction(action);
        switch (action) {
            case ATTACK:
                assertTrue(game.configureAttack(control.getInt("target"), control.getInt("city"),
                        WeaponId.fromSourceId(control.getString("weapon"))));
                break;
            case PROPAGANDA:
                assertTrue(game.configurePropaganda(control.getInt("target"), control.getInt("city")));
                break;
            case PRODUCTION:
                assertTrue(game.configureProductionSlider("warhead", control.getInt("warhead")));
                assertTrue(game.configureProductionSlider("soldier", control.getInt("soldier")));
                break;
            default:
                break;
        }
        assertTrue("accept " + action + " from turn " + game.getTurn(), game.acceptSelectedAction());
    }

    private static void assertSnapshot(GameState game, JsonValue expected) {
        assertEquals(sourceAction(expected.getString("selectedAction", null)), game.getSelectedAction());
        JsonValue planned = expected.get("plannedActions");
        for (int slot = 0; slot < planned.size; slot++) {
            assertEquals(sourceAction(planned.get(slot).isNull() ? null : planned.getString(slot)),
                    game.getQueuedAction(slot));
        }
        assertEquals(expected.getInt("fundsAvailable"), game.getTurnMoneyMillions());
        assertEquals(expected.getDouble("rng"), game.createPresentationRandomCopy().nextDouble(), 0d);
        if (game.getSelectedAction() == Action.PRODUCTION) {
            assertEquals(expected.getInt("soldierSlider"), game.getProductionPercent("soldier"));
        }
    }

    private static Action sourceAction(String action) {
        if (action == null) return null;
        switch (action) {
            case "media":
            case "religion": return Action.MASS_MEDIA;
            case "resources": return Action.RESOURCES;
            case "production": return Action.PRODUCTION;
            case "attack": return Action.ATTACK;
            case "propaganda": return Action.PROPAGANDA;
            default: throw new IllegalArgumentException(action);
        }
    }
}
