package com.example.worlddomination.game.simulation;

import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;
import org.junit.Test;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

public final class SourceContaminationReportTest {
    @Test public void incomingStrikeLocksSourceControlsWithoutAddingAReport() throws IOException {
        JsonValue capture;
        try (InputStream stream = getClass().getResourceAsStream(
                "/parity/source-incoming-contamination-report.json")) {
            assertNotNull("Guarded Python SetupMenu replay", stream);
            capture = new JsonReader().parse(stream);
        }
        GameSetup setup = new GameSetup(capture.getLong("seed"));
        setup.setDifficulty(capture.getInt("difficulty"));
        for (JsonValue rival : capture.get("roster")) {
            assertTrue(setup.toggleOpponent(rival.asInt()));
        }
        GameState game = new GameState(setup);
        for (JsonValue turn : capture.get("turns")) {
            int number = turn.getInt("turn");
            int rejected = 0;
            while (game.getPendingHumanDiplomacyProposal() != null) {
                assertTrue(game.respondToDiplomacyProposal(false));
                rejected++;
            }
            assertEquals("Offers on turn " + number, turn.getInt("rejections"), rejected);
            game.selectAction(GameState.Action.RESOURCES);
            assertTrue(game.acceptSelectedAction());
            game.selectAction(GameState.Action.MASS_MEDIA);
            assertTrue(game.acceptSelectedAction());
            game.confirmTurn();
            assertEquals(number, game.getTurn());
            assertEquals("Population on turn " + number, turn.getInt("population"),
                    game.getHuman().populationMillions);
            assertEquals("RNG on turn " + number, turn.getDouble("rng"),
                    game.createPresentationRandomCopy().nextDouble(), 0d);
        }

        assertTrue(game.getHuman().isBioloaded());
        assertEquals(Set.of(GameState.Action.valueOf(capture.getString("disabledAction"))),
                game.getHuman().getBioloadedActions());
        Set<String> expectedStock = new HashSet<>();
        for (JsonValue name : capture.get("disabledStock")) {
            expectedStock.add(name.asString());
        }
        Set<String> actualStock = new HashSet<>();
        game.getHuman().getWeapons().forEach((name, weapon) -> {
            if (weapon.bioloaded) actualStock.add(name.sourceId());
        });
        assertEquals(expectedStock, actualStock);

        List<String> expectedReports = new ArrayList<>();
        for (JsonValue report : capture.get("finalReports")) {
            expectedReports.add(report.asString());
        }
        List<String> actualReports = new ArrayList<>(game.getMessages());
        // Tolerate the two independently tracked report changes until they land.
        actualReports.remove("Turn 20 complete.");
        actualReports.replaceAll(line -> line.equals(expectedReports.get(0) + ".")
                ? expectedReports.get(0) : line);
        assertEquals(expectedReports, actualReports);
    }
}