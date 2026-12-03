package com.example.worlddomination.game.simulation;

import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;
import com.example.worlddomination.game.persistence.GameSaveCodec;
import com.example.worlddomination.game.simulation.GameState.Action;

import org.junit.Test;

import java.io.InputStream;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

public final class SourceTechnologyControlLockTest {
    @Test public void sourceTechnologyFlagDoesNotStopTheResearchOrder() throws Exception {
        JsonValue source;
        try (InputStream input = getClass().getResourceAsStream("/source-technology-control-seed73.json")) {
            assertNotNull("source SetupMenu capture", input);
            source = new JsonReader().parse(input);
        }
        GameSetup setup = new GameSetup(source.getLong("seed"));
        setup.setDifficulty(source.getInt("difficulty"));
        for (JsonValue leader : source.get("opponents")) {
            assertTrue(setup.toggleOpponent(leader.asInt()));
        }
        GameState game = new GameState(setup);
        JsonValue probe = source.get("probe");
        for (JsonValue turn : source.get("turns")) {
            if (turn.getInt("turn") == 16) {
                game = GameSaveCodec.decode(GameSaveCodec.encode(game));
            }
            for (JsonValue control : turn.get("controls")) play(game, probe, control);
            game.confirmTurn();
            assertEquals(turn.getInt("turn"), game.getTurn());
            assertEquals("source RNG after turn " + game.getTurn(), turn.getDouble("rng"),
                    game.createPresentationRandomCopy().nextDouble(), 0d);
        }
        assertEquals(probe.getBoolean("techInvented"), game.getHuman().hasTechnology("soldier2"));
        JsonValue result = source.get("result");
        assertEquals(result.getInt("population"), game.getHuman().populationMillions);
        assertEquals(result.getInt("money"), game.getHuman().moneyMillions);
        assertEquals(result.getLong("score"), game.getHuman().score);
    }

    private static void play(GameState game, JsonValue probe, JsonValue control) {
        if (control.has("declined")) {
            JsonValue recorded = control.get("declined");
            GameState.DiplomacyProposal proposal = game.getPendingHumanDiplomacyProposal();
            assertNotNull(proposal);
            assertEquals(recorded.getInt("leader"), proposal.proposerId);
            assertEquals(recorded.getInt("option"), proposal.optionIndex);
            assertTrue(game.respondToDiplomacyProposal(false));
            return;
        }

        String action = control.getString("type");
        switch (action) {
            case "attack":
                game.selectAction(Action.ATTACK);
                assertTrue(game.configureAttack(control.getInt("target"), control.getInt("city"),
                        WeaponId.fromSourceId(control.getString("weapon"))));
                break;
            case "propaganda":
                game.selectAction(Action.PROPAGANDA);
                assertTrue(game.configurePropaganda(control.getInt("target"), control.getInt("city")));
                break;
            case "production":
                game.selectAction(Action.PRODUCTION);
                assertTrue(game.configureProductionSlider("warhead", control.getInt("warhead")));
                assertTrue(game.configureProductionSlider("soldier", control.getInt("soldier")));
                break;
            case "resources":
                game.selectAction(Action.RESOURCES);
                break;
            case "media":
                game.selectAction(Action.MASS_MEDIA);
                break;
            case "research":
                assertTrue("source Player.isBioloaded('research')",
                        game.isActionBioloaded(0, Action.RESEARCH));
                assertTrue(game.isActionBioloaded(0, Action.RESOURCES));
                JsonValue controlLocks = probe.get("controlLocks");
                assertEquals(controlLocks.getBoolean("resources"),
                        game.isHumanActionControlBioloaded(Action.RESOURCES));
                assertEquals(controlLocks.getBoolean("research"),
                        game.isHumanActionControlBioloaded(Action.RESEARCH));
                assertEquals(probe.getInt("budgetBefore"), game.getTurnMoneyMillions());
                assertEquals(probe.getDouble("rngBefore"), game.createPresentationRandomCopy().nextDouble(), 0d);
                game.selectAction(Action.RESEARCH);
                assertEquals("the source Technology button opens", Action.RESEARCH, game.getSelectedAction());
                assertTrue(game.selectResearchTechnology(control.getString("technology")));
                assertTrue(game.acceptSelectedAction());
                assertEquals(probe.getInt("researchFunds"), game.getTurnMoneyMillions());
                assertEquals(probe.getDouble("rngBefore"), game.createPresentationRandomCopy().nextDouble(), 0d);
                return;
            default:
                throw new AssertionError("Unrecognized source control " + action);
        }
        assertTrue("accept " + action + " before turn " + (game.getTurn() + 1),
                game.acceptSelectedAction());
    }
}
