package com.example.worlddomination.game.simulation;

import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;
import org.junit.Test;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import static org.junit.Assert.*;

/** Seeded SetupMenu UI capture, instant logical turns; not a playback or endgame-screen oracle. */
public final class SourceLegalDefeatCampaignTest {
    private static final String FIXTURE = "/source-campaign-seed1.json";
    private static final String SHA256 = "e270960743ffef77cf5e940da5775b706026460dfbbf5f30dcd585bdb05f732c";

    @Test public void legalResourcesAndMassMediaCampaignMatchesEveryCapturedState() throws Exception {
        GameState game = replayCampaign(-1);
        assertEquals(315456L, game.getHuman().score);
        // Neither surviving rival recorded an early Propaganda or Spy result.
        for (GameState.PlayerState player : game.getPlayers()) {
            assertEquals("Terminal reports for nation " + player.id,
                    Collections.emptyList(), game.getMessages(player.id));
        }
    }

    @Test public void survivingRivalKeepsEarlyPropagandaReportOnHumanDefeat() throws Exception {
        // Read-only SetupMenu replay changed only the last slot on turn 29:
        // instead of Mass Media the human used Propaganda on rival 1, city 0.
        GameState game = replayCampaign(1);
        assertTrue(game.getPlayerState(1).alive);
        assertEquals(0.10340270920963646, game.createPresentationRandomCopy().nextDouble(), 0d);
        assertEquals(Collections.emptyList(), game.getMessages(0));
        assertEquals(1, game.getMessages(1).size());
        assertTrue(game.getMessages(1).get(0).startsWith("You lost 14.000.000 citizens from propaganda"));
        assertEquals(Collections.emptyList(), game.getMessages(2));
    }

    private GameState replayCampaign(int terminalPropagandaTarget) throws Exception {
        byte[] bytes;
        try (InputStream stream = getClass().getResourceAsStream(FIXTURE)) {
            assertNotNull("source capture resource", stream);
            bytes = stream.readAllBytes();
        }
        byte[] digest = MessageDigest.getInstance("SHA-256").digest(bytes);
        StringBuilder hash = new StringBuilder();
        for (byte b : digest) hash.append(String.format(java.util.Locale.US, "%02x", b & 0xff));
        assertEquals("source logical capture bytes", SHA256, hash.toString());
        JsonValue capture = new JsonReader().parse(new String(bytes, StandardCharsets.UTF_8));
        GameSetup setup = new GameSetup(1L);
        setup.setDifficulty(1);
        assertTrue(setup.toggleOpponent(0));
        assertTrue(setup.toggleOpponent(1));
        GameState game = new GameState(setup);
        assertState(game, capture.get("initial"));
        JsonValue turns = capture.get("turns");
        assertEquals(29, turns.size);
        for (JsonValue turn : turns) {
            int number = turn.getInt("turn");
            for (JsonValue rejected : turn.get("offersRejected")) {
                GameState.DiplomacyProposal proposal = game.getPendingHumanDiplomacyProposal();
                assertNotNull("turn " + number + " expected pending offer", proposal);
                JsonValue expected = rejected.get("sourceProposal");
                assertEquals("proposer turn " + number, expected.getInt("_leader"), proposal.proposerId);
                assertEquals("option turn " + number, expected.getInt("_option"), proposal.optionIndex);
                assertEquals("RNG before rejection turn " + number,
                        rejected.getDouble("rngBefore"), game.createPresentationRandomCopy().nextDouble(), 0d);
                assertTrue("reject pending offer", game.respondToDiplomacyProposal(false));
            }
            assertNull("unexpected pending offer turn " + number, game.getPendingHumanDiplomacyProposal());
            game.selectAction(GameState.Action.RESOURCES);
            assertTrue("resources turn " + number, game.acceptSelectedAction());
            boolean usesPropaganda = terminalPropagandaTarget >= 0 && turn.next == null;
            if (usesPropaganda) {
                game.selectAction(GameState.Action.PROPAGANDA);
                assertTrue(game.configurePropaganda(terminalPropagandaTarget, 0));
            } else {
                game.selectAction(GameState.Action.MASS_MEDIA);
            }
            assertTrue("second action turn " + number, game.acceptSelectedAction());
            game.confirmTurn();
            if (!usesPropaganda) {
                assertState(game, turn.get("state"));
            }
        }
        assertEquals(GameState.MatchStatus.DEFEAT, game.getMatchStatus());
        assertEquals(29, game.getTurn());
        return game;
    }

    private static void assertState(GameState game, JsonValue state) {
        int turn = state.getInt("turn");
        String where = "turn " + turn + " ";
        assertEquals(where + "turn", turn, game.getTurn());
        assertEquals(where + "canonical RNG", state.getDouble("canonicalRngNext"),
                game.createPresentationRandomCopy().nextDouble(), 0d);
        String expectedAction = state.get("humanAction").isNull() ? null : state.getString("humanAction");
        if ("diplomacyPending".equals(expectedAction)) {
            assertNotNull(where + "pending human action", game.getPendingHumanDiplomacyProposal());
        } else {
            assertNull(where + "unexpected source human action " + expectedAction, expectedAction);
            assertNull(where + "selected action", game.getSelectedAction());
        }
        JsonValue players = state.get("players");
        assertEquals(where + "player count", 3, players.size);
        for (JsonValue expected : players) {
            int id = expected.getInt("id");
            String prefix = where + "player " + id + " ";
            GameState.PlayerState actual = game.getPlayerState(id);
            assertEquals(prefix + "alive", expected.getBoolean("alive"), actual.alive);
            assertEquals(prefix + "money", expected.getInt("money"), actual.moneyMillions);
            assertEquals(prefix + "turnMoney", expected.getInt("turnMoney"), actual.turnMoneyMillions);
            assertEquals(prefix + "population", expected.getInt("population"), actual.populationMillions);
            assertEquals(prefix + "religion", expected.getInt("religion"), actual.religion);
            assertEquals(prefix + "score", expected.getLong("score"), actual.score);
            JsonValue cities = expected.get("cityPopulations");
            assertEquals(prefix + "city count", 5, cities.size);
            for (int i = 0; i < 5; i++)
                assertEquals(prefix + "city " + i, cities.getInt(i), actual.getCity(i).populationMillions);
            Map<String, Integer> stocks = new TreeMap<>();
            for (JsonValue stock : expected.get("stocks")) stocks.put(stock.name, stock.asInt());
            Map<String, Integer> nativeStocks = new TreeMap<>();
            actual.getWeapons().forEach((name, weapon) -> {
                if (!weapon.definition.id.isCounter()) nativeStocks.put(name.sourceId(), weapon.inStock);
            });
            assertEquals(prefix + "non-anti stocks", stocks, nativeStocks);
            for (JsonValue anti : expected.get("antiStocks"))
                assertEquals(prefix + anti.name, anti.asInt(), actual.getWeaponStockByName(WeaponId.fromSourceId(anti.name)));
            List<String> technologies = new ArrayList<>();
            for (JsonValue tech : expected.get("inventedTech")) technologies.add(tech.asString());
            List<String> nativeTechnologies = new ArrayList<>(actual.getInventedTechnologies());
            Collections.sort(nativeTechnologies);
            assertEquals(prefix + "invented technology", technologies, nativeTechnologies);
        }
    }
}
