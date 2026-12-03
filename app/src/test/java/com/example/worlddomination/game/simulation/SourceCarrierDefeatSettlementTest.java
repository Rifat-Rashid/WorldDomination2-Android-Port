package com.example.worlddomination.game.simulation;

import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.Parameterized;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.GZIPInputStream;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

@RunWith(Parameterized.class)
public final class SourceCarrierDefeatSettlementTest {
    @Parameterized.Parameters(name = "seed={0}")
    public static List<Object[]> captures() throws Exception {
        List<Object[]> fixtures = new ArrayList<>();
        try (InputStream input = SourceCarrierDefeatSettlementTest.class.getResourceAsStream(
                "/source-carrier-defeat-settlement.json.gz")) {
            assertNotNull(input);
            try (GZIPInputStream stream = new GZIPInputStream(input)) {
                JsonValue fixture = new JsonReader().parse(new InputStreamReader(stream, StandardCharsets.UTF_8));
                for (JsonValue capture : fixture.get("captures")) {
                    fixtures.add(new Object[]{capture.get("setup").getLong("seed"), capture});
                }
            }
        }
        assertEquals(2, fixtures.size());
        return fixtures;
    }

    private final long seed;
    private final JsonValue capture;

    public SourceCarrierDefeatSettlementTest(long seed, JsonValue capture) {
        this.seed = seed;
        this.capture = capture;
    }

    @Test
    public void preparationInTheDefeatTurnAppearsInPlaybackWithoutBecomingReady() {
        JsonValue sourceSetup = capture.get("setup");
        int difficulty = sourceSetup.getInt("difficulty");
        GameSetup setup = new GameSetup(seed);
        setup.setDifficulty(difficulty);
        for (JsonValue opponent : sourceSetup.get("opponents")) {
            assertTrue(setup.toggleOpponent(opponent.asInt()));
        }
        GameState game = new GameState(setup);
        SourceMultiSeedCampaignTest reference = new SourceMultiSeedCampaignTest(seed, difficulty, capture);
        reference.assertState(game, capture.get("initial"));

        for (JsonValue turn : capture.get("turns")) {
            int number = turn.getInt("turn");
            String label = "turn " + number;
            for (JsonValue control : turn.get("controls")) {
                applyControl(game, control, label);
            }
            game.confirmTurn();
            JsonValue expected = turn.get("state");
            JsonValue prepared = turn.get("prepared");
            assertEquals(label, number, game.getTurn());
            for (int playerId = 0; playerId < prepared.size; playerId++) {
                assertEquals(label + " prepared carrier for nation " + playerId,
                        WeaponId.fromSourceId(prepared.getString(playerId)), game.getPreparedCarrierName(playerId));
            }
            if (expected.get("players").get(0).getBoolean("alive")) {
                reference.assertState(game, expected);
            } else {
                assertDefeatPreparation(game, expected);
            }
        }
        assertEquals(GameState.MatchStatus.DEFEAT, game.getMatchStatus());
    }

    private void assertDefeatPreparation(GameState game, JsonValue expected) {
        assertEquals(GameState.MatchStatus.DEFEAT, game.getMatchStatus());
        assertEquals(expected.getDouble("canonicalRngNext"),
                game.createPresentationRandomCopy().nextDouble(), 0d);
        JsonValue preparation = capture.get("carrierPreparation");
        int nation = preparation.getInt("player");
        String carrier = preparation.getString("carrier");
        JsonValue source = expected.get("players").get(nation);
        assertEquals(source.get("stocks").getInt(carrier), game.getWeaponStock(nation, WeaponId.fromSourceId(carrier)));
        assertTrue("The preparation still has its playback building",
                game.getLastTurnActionBuildings().stream().anyMatch(building ->
                        building.playerId == nation && building.action == GameState.Action.PREPARED_ATTACK
                                && preparation.getString("frame").equals(building.frameName)));
    }

    private static void applyControl(GameState game, JsonValue control, String label) {
        if (control.has("response")) {
            JsonValue response = control.get("response");
            GameState.DiplomacyProposal proposal = game.getPendingHumanDiplomacyProposal();
            assertNotNull(label, proposal);
            assertEquals(label, response.getInt("leader"), proposal.proposerId);
            assertEquals(label, response.getInt("option"), proposal.optionIndex);
            assertTrue(label, game.respondToDiplomacyProposal(response.getBoolean("accepted")));
            return;
        }
        String action = control.getString("type");
        switch (action) {
            case "research":
                game.selectAction(GameState.Action.RESEARCH);
                for (JsonValue technology : control.get("technologies")) {
                    assertTrue(label, game.selectResearchTechnology(technology.asString()));
                }
                break;
            case "production":
                game.selectAction(GameState.Action.PRODUCTION);
                for (JsonValue allocation : control.get("allocations")) {
                    assertTrue(label, game.configureProductionSlider(allocation.name, allocation.asInt()));
                }
                break;
            case "prepare":
                game.selectAction(GameState.Action.PREPARED_ATTACK);
                assertTrue(label, game.configurePreparedCarrier(WeaponId.fromSourceId(control.getString("carrier"))));
                break;
            case "launch":
                game.selectAction(GameState.Action.PREPARED_ATTACK);
                assertTrue(label, game.configurePreparedLaunch(
                        control.getInt("target"), control.getInt("city"), WeaponId.fromSourceId(control.getString("weapon"))));
                break;
            case "defense":
                game.selectAction(GameState.Action.DEFENSE);
                assertTrue(label, game.configureDefense(WeaponId.fromSourceId(control.getString("weapon"))));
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
}
