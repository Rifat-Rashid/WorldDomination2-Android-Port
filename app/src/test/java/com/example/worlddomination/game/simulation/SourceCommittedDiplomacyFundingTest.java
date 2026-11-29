package com.example.worlddomination.game.simulation;

import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;
import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public final class SourceCommittedDiplomacyFundingTest {
    @Test
    public void committedOfferSettlesAfterSpyTheftAndSurvivesReload() throws Exception {
        JsonValue capture;
        try (InputStream stream = getClass().getResourceAsStream(
                "/source-committed-diplomacy-funding.json")) {
            assertNotNull(stream);
            capture = new JsonReader().parse(new InputStreamReader(stream, StandardCharsets.UTF_8));
        }
        GameSetup setup = new GameSetup(capture.getLong("seed"));
        setup.setDifficulty(capture.getInt("difficulty"));
        for (JsonValue opponent : capture.get("opponents")) {
            assertTrue(setup.toggleOpponent(opponent.asInt()));
        }
        GameState game = new GameState(setup);
        assertState("initial", game, capture.get("initial"));
        assertEquals(8, capture.get("turns").size);
        for (JsonValue turn : capture.get("turns")) {
            int number = turn.getInt("turn");
            String context = "turn " + number;
            for (JsonValue control : turn.get("controls")) {
                if (control.has("declined")) {
                    assertProposal(context, control.get("declined"),
                            game.getPendingHumanDiplomacyProposal());
                    assertTrue(context, game.respondToDiplomacyProposal(false));
                    continue;
                }
                GameState.Action action = GameState.Action.valueOf(control.getString("action"));
                game.selectAction(action);
                if (action == GameState.Action.DIPLOMACY) {
                    assertTrue(context, game.selectDiplomacyTarget(control.getInt("target")));
                    assertTrue(context, game.selectDiplomacyOption(control.getInt("option")));
                }
                assertTrue(context + " " + action, game.acceptSelectedAction());
            }
            game.confirmTurn();
            assertEquals(number, game.getTurn());
            assertState(context, game, turn.get("state"));
            if (number == 7) {
                // Two rivals steal 35M and 26M from 118M before the 90M offer settles.
                assertEquals(-33, game.getHuman().moneyMillions);
                assertEquals(-33, game.getTurnMoneyMillions());
                assertEquals(2, game.getPendingDiplomacyProposal(2, 0).optionIndex);

                ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                try (DataOutputStream output = new DataOutputStream(bytes)) {
                    game.writeCheckpoint(output);
                }
                try (DataInputStream input = new DataInputStream(
                        new ByteArrayInputStream(bytes.toByteArray()))) {
                    game = GameState.readCheckpoint(input);
                }
                assertState("after reload", game, turn.get("state"));
            }
        }
        // Turn 8 repairs the negative balance during upkeep, adds Resources,
        // and settles the receiver's acceptance from escrow.
        assertEquals(29, game.getHuman().moneyMillions);
        assertTrue(game.getHuman().hasCeasefireWith(2));
        assertNull(game.getPendingDiplomacyProposal(2, 0));
    }

    @Test
    public void newUnaffordableOfferDoesNotChargeOrQueue() {
        GameState game = new GameState(2, 2L);
        int startingCash = game.getHuman().moneyMillions;
        assertTrue(startingCash < game.getDiplomacyOptionAmount(2));
        assertFalse(game.submitDiplomacyProposal(0, 2, 2));
        assertEquals(startingCash, game.getHuman().moneyMillions);
        assertNull(game.getPendingDiplomacyProposal(2, 0));
    }

    private static void assertState(String context, GameState game, JsonValue expected) {
        assertEquals(context + " RNG", expected.getDouble("rngNext"),
                game.createPresentationRandomCopy().nextDouble(), 0d);
        for (JsonValue player : expected.get("players")) {
            int playerId = player.getInt("id");
            String label = context + " player " + playerId;
            GameState.PlayerState actual = game.getPlayerState(playerId);
            assertEquals(label + " cash", player.getInt("money"), actual.moneyMillions);
            assertEquals(label + " reserved budget", player.getInt("turnMoney"), actual.turnMoneyMillions);
            assertEquals(label + " score", player.getLong("score"), actual.score);
            for (int other = 0; other < game.getPlayers().length; other++) {
                String pair = label + " toward " + other;
                assertEquals(pair + " regard", player.get("regards").getDouble(other),
                        actual.getRegardTowardExact(other), 0d);
                JsonValue ceasefire = player.get("ceasefires").get(other);
                assertEquals(pair + " ceasefire", ceasefire.getBoolean("status"),
                        actual.hasCeasefireWith(other));
                assertEquals(pair + " ceasefire duration", ceasefire.getInt("turnsLeft"),
                        actual.getCeasefireTurnsWith(other));
                assertEquals(pair + " offer cooldown", player.get("diplomacyOfferedLastTurn").getInt(other),
                        actual.getDiplomacyOfferedLastTurn(other));
                JsonValue proposal = null;
                for (JsonValue pending : player.get("pendingDiplomacy")) {
                    if (pending.getInt("leader") == other) {
                        proposal = pending;
                        break;
                    }
                }
                if (proposal == null) {
                    assertNull(pair + " unexpected proposal", actual.getPendingDiplomacyFrom(other));
                } else {
                    assertProposal(pair, proposal, actual.getPendingDiplomacyFrom(other));
                }
            }
        }
    }

    private static void assertProposal(String context, JsonValue expected,
                                       GameState.DiplomacyProposal actual) {
        assertNotNull(context + " missing proposal", actual);
        assertEquals(context + " proposer", expected.getInt("leader"), actual.proposerId);
        assertEquals(context + " option", expected.getInt("option"), actual.optionIndex);
    }
}
