package com.example.worlddomination.game.simulation;

import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;
import org.junit.Test;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.zip.GZIPInputStream;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

public final class SourceCarrierFallbackCampaignTest {
    @Test
    public void aiUsesOrdinarySpyTargetWhenItsPreparedRouteHasNoCarrier() throws Exception {
        JsonValue capture;
        try (InputStream input = getClass().getResourceAsStream(
                "/source-carrier-fallback-campaign.json.gz")) {
            assertNotNull(input);
            try (GZIPInputStream stream = new GZIPInputStream(input)) {
                capture = new JsonReader().parse(new InputStreamReader(stream, StandardCharsets.UTF_8));
            }
        }

        long seed = capture.getLong("seed");
        int difficulty = capture.getInt("difficulty");
        GameSetup setup = new GameSetup(seed);
        setup.setDifficulty(difficulty);
        for (JsonValue opponent : capture.get("opponents")) {
            assertTrue(setup.toggleOpponent(opponent.asInt()));
        }
        GameState game = new GameState(setup);
        SourceMultiSeedCampaignTest reference = new SourceMultiSeedCampaignTest(seed, difficulty, capture);
        reference.assertState(game, capture.get("initial"));
        assertEquals(14, capture.get("turns").size);
        for (JsonValue turn : capture.get("turns")) {
            int number = turn.getInt("turn");
            for (JsonValue control : turn.get("controls")) {
                applyControl(game, control, "turn " + number);
            }
            game.confirmTurn();
            reference.assertState(game, turn.get("state"));
            if (number == 13) {
                // The source's threshold draw was 235M. The human had 139M,
                // and nation 4 dispatched a spy to nation 3's factory.
                assertEquals(139, game.getHuman().moneyMillions);
                assertTrue(game.getLastTurnSpyMissions().stream().anyMatch(event ->
                        event.attackerPlayerId == 4 && event.defenderPlayerId == 3
                                && "factory".equals(event.actionBuildingFrame)));
            }
        }
    }

    private static void applyControl(GameState game, JsonValue control, String context) {
        if (control.has("declined")) {
            GameState.DiplomacyProposal actual = game.getPendingHumanDiplomacyProposal();
            assertNotNull(context, actual);
            JsonValue expected = control.get("declined");
            assertEquals(context, expected.getInt("leader"), actual.proposerId);
            assertEquals(context, expected.getInt("option"), actual.optionIndex);
            assertTrue(context, game.respondToDiplomacyProposal(false));
            return;
        }

        String type = control.getString("type");
        switch (type) {
            case "attack":
                game.selectAction(GameState.Action.ATTACK);
                assertTrue(context, game.configureAttack(control.getInt("target"),
                        control.getInt("city"), WeaponId.fromSourceId(control.getString("weapon"))));
                break;
            case "propaganda":
                game.selectAction(GameState.Action.PROPAGANDA);
                assertTrue(context, game.configurePropaganda(
                        control.getInt("target"), control.getInt("city")));
                break;
            case "production":
                game.selectAction(GameState.Action.PRODUCTION);
                assertTrue(context, game.configureProductionSlider("warhead", control.getInt("warhead")));
                assertTrue(context, game.configureProductionSlider("soldier", control.getInt("soldier")));
                break;
            case "media":
                game.selectAction(GameState.Action.MASS_MEDIA);
                break;
            case "resources":
                game.selectAction(GameState.Action.RESOURCES);
                break;
            default:
                fail(context + " unexpected action " + type);
        }
        assertTrue(context + " " + type, game.acceptSelectedAction());
    }
}
