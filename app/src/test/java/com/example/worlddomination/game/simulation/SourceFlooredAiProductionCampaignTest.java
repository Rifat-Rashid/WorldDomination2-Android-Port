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

public final class SourceFlooredAiProductionCampaignTest {
    @Test
    public void positiveAiAllocationsThatFloorToZeroStillAdvanceSourceRandom() throws Exception {
        JsonValue capture;
        try (InputStream input = getClass().getResourceAsStream("/source-floored-ai-production.json.gz")) {
            assertNotNull(input);
            try (GZIPInputStream stream = new GZIPInputStream(input)) {
                capture = new JsonReader().parse(new InputStreamReader(stream, StandardCharsets.UTF_8));
            }
        }

        JsonValue sourceSetup = capture.get("setup");
        long seed = sourceSetup.getLong("seed");
        int difficulty = sourceSetup.getInt("difficulty");
        GameSetup setup = new GameSetup(seed);
        setup.setDifficulty(difficulty);
        for (JsonValue opponent : sourceSetup.get("opponents")) {
            assertTrue(setup.toggleOpponent(opponent.asInt()));
        }
        GameState game = new GameState(setup);
        SourceMultiSeedCampaignTest reference = new SourceMultiSeedCampaignTest(seed, difficulty, capture);
        reference.assertState(game, capture.get("initial"));
        assertEquals(13, capture.get("turns").size);
        for (JsonValue turn : capture.get("turns")) {
            int number = turn.getInt("turn");
            String context = "turn " + number;
            for (JsonValue control : turn.get("controls")) {
                applyControl(game, control, context);
            }
            game.confirmTurn();
            reference.assertState(game, turn.get("state"));
            for (int player = 0; player < game.getPlayers().length; player++) {
                assertEquals(context + " carrier for " + player, WeaponId.fromSourceId(turn.get("prepared").getString(player)),
                        game.getPlayerState(player).getPreparedCarrierName());
            }
            if (number == 13) {
                // The source's 90M diplomacy payment leaves 3M. Allocations of
                // 22% to defense and 18% to warheads emit zero-budget results.
                assertEquals(3, game.getPlayerState(1).moneyMillions);
                assertTrue(game.getPlayerState(1).hasCeasefireWith(2));
            }
        }
    }

    private static void applyControl(GameState game, JsonValue control, String context) {
        if (control.has("declined")) {
            JsonValue expected = control.get("declined");
            GameState.DiplomacyProposal actual = game.getPendingHumanDiplomacyProposal();
            assertNotNull(context, actual);
            assertEquals(context, expected.getInt("leader"), actual.proposerId);
            assertEquals(context, expected.getInt("option"), actual.optionIndex);
            assertTrue(context, game.respondToDiplomacyProposal(false));
            return;
        }

        String type = control.getString("type");
        switch (type) {
            case "prepare":
                game.selectAction(GameState.Action.PREPARED_ATTACK);
                assertTrue(context, game.configurePreparedCarrier(WeaponId.fromSourceId(control.getString("carrier"))));
                break;
            case "launch":
                game.selectAction(GameState.Action.PREPARED_ATTACK);
                assertTrue(context, game.configurePreparedLaunch(
                        control.getInt("target"), control.getInt("city"), WeaponId.fromSourceId(control.getString("weapon"))));
                break;
            case "defense":
                game.selectAction(GameState.Action.DEFENSE);
                assertTrue(context, game.configureDefense(WeaponId.fromSourceId(control.getString("weapon"))));
                break;
            case "production":
                game.selectAction(GameState.Action.PRODUCTION);
                for (JsonValue investment : control.get("allocations")) {
                    assertTrue(context, game.configureProductionSlider(investment.name, investment.asInt()));
                }
                break;
            case "resources":
                game.selectAction(GameState.Action.RESOURCES);
                break;
            case "media":
                game.selectAction(GameState.Action.MASS_MEDIA);
                break;
            default:
                fail(context + " unexpected action " + type);
        }
        assertTrue(context + " " + type, game.acceptSelectedAction());
    }
}
