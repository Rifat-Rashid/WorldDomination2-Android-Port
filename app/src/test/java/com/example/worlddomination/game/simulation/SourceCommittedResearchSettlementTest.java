package com.example.worlddomination.game.simulation;

import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;
import org.junit.Test;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

public final class SourceCommittedResearchSettlementTest {
    @Test
    public void queuedResearchChargesForTechnologiesUnlockedByTheSameTurnSpy() throws Exception {
        JsonValue capture;
        try (InputStream stream = getClass().getResourceAsStream(
                "/source-committed-research-settlement.json")) {
            assertNotNull(stream);
            capture = new JsonReader().parse(new InputStreamReader(stream, StandardCharsets.UTF_8));
        }
        GameSetup setup = new GameSetup(capture.getLong("seed"));
        setup.setDifficulty(capture.getInt("difficulty"));
        for (JsonValue opponent : capture.get("opponents")) {
            assertTrue(setup.toggleOpponent(opponent.asInt()));
        }
        GameState game = new GameState(setup);
        assertHumanState("initial", game, capture.get("initial"));
        assertEquals(4, capture.get("turns").size);
        for (JsonValue turn : capture.get("turns")) {
            int number = turn.getInt("turn");
            String label = "turn " + number;
            for (JsonValue control : turn.get("controls")) {
                applyControl(game, control, label);
            }
            if (number == 4) {
                assertEquals(67, game.getHuman().moneyMillions);
                assertEquals(37, game.getTurnMoneyMillions());
                assertFalse(game.getHuman().hasTechnology("rocket2"));
                assertFalse(game.getHuman().hasTechnology("soldier2"));
            }
            game.confirmTurn();
            assertEquals(number, game.getTurn());
            assertHumanState(label, game, turn.get("state"));
        }
        // The spy unlocked rocket2 and soldier2 and brought back 12M.
        // The three already-queued purchases still cost 30M in total.
        assertEquals(49, game.getHuman().moneyMillions);
        assertFalse(game.isResearchAvailable("rocket2"));
        assertFalse(game.isResearchAvailable("soldier2"));
    }

    private static void applyControl(GameState game, JsonValue control, String label) {
        if (control.has("declined")) {
            GameState.DiplomacyProposal actual = game.getPendingHumanDiplomacyProposal();
            assertNotNull(label, actual);
            JsonValue expected = control.get("declined");
            assertEquals(label, expected.getInt("leader"), actual.proposerId);
            assertEquals(label, expected.getInt("option"), actual.optionIndex);
            assertTrue(label, game.respondToDiplomacyProposal(false));
            return;
        }

        String action = control.getString("type");
        switch (action) {
            case "research":
                game.selectAction(GameState.Action.RESEARCH);
                for (JsonValue technology : control.get("tech")) {
                    assertTrue(label, game.selectResearchTechnology(technology.asString()));
                }
                break;
            case "production":
                game.selectAction(GameState.Action.PRODUCTION);
                assertTrue(label, game.configureProductionSlider(
                        control.getString("category"), control.getInt("percent")));
                break;
            case "attack":
                int sourceCityId = control.getInt("cityID");
                game.selectAction(GameState.Action.ATTACK);
                assertTrue(label, game.configureAttack(
                        sourceCityId / 5, sourceCityId % 5, WeaponId.fromSourceId(control.getString("weapon"))));
                break;
            case "resources":
                game.selectAction(GameState.Action.RESOURCES);
                break;
            case "media":
                game.selectAction(GameState.Action.MASS_MEDIA);
                break;
            default:
                fail(label + " unexpected action " + action);
        }
        assertTrue(label + " " + action, game.acceptSelectedAction());
    }

    private static void assertHumanState(String label, GameState game, JsonValue expected) {
        assertEquals(label + " RNG", expected.getDouble("rngNext"),
                game.createPresentationRandomCopy().nextDouble(), 0d);
        assertEquals(label + " cash", expected.getInt("cash"), game.getHuman().moneyMillions);
        assertEquals(label + " budget", expected.getInt("budget"), game.getTurnMoneyMillions());
        assertEquals(label + " score", expected.getLong("score"), game.getHuman().score);
        Set<String> invented = new HashSet<>();
        for (JsonValue technology : expected.get("invented")) {
            invented.add(technology.asString());
        }
        assertEquals(label + " research", invented, game.getHuman().getInventedTechnologies());
        for (JsonValue entry : expected.get("stock")) {
            assertEquals(label + " " + entry.name, entry.asInt(), game.getWeaponStock(WeaponId.fromSourceId(entry.name)));
        }
    }
}
