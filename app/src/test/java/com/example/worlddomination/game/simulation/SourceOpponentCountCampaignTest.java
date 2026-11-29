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
import java.util.Collection;
import java.util.HashSet;
import java.util.Set;
import java.util.zip.GZIPInputStream;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/** Replay occupied and empty opponent seats over independently captured campaigns. */
@RunWith(Parameterized.class)
public final class SourceOpponentCountCampaignTest {
    private final SourceMultiSeedCampaignTest replay;

    public SourceOpponentCountCampaignTest(int opponents, int difficulty, JsonValue capture) {
        assertEquals(opponents, capture.get("setup").get("opponents").size);
        replay = new SourceMultiSeedCampaignTest(
                capture.get("setup").getLong("seed"), difficulty, capture);
    }

    @Parameterized.Parameters(name = "opponents={0}, difficulty={1}")
    public static Collection<Object[]> campaigns() throws Exception {
        JsonValue matrix;
        try (InputStream input = SourceOpponentCountCampaignTest.class.getResourceAsStream(
                "/source-opponent-count-campaigns.json.gz")) {
            assertNotNull("reference campaign matrix", input);
            try (GZIPInputStream gzip = new GZIPInputStream(input)) {
                matrix = new JsonReader().parse(new InputStreamReader(gzip, StandardCharsets.UTF_8));
            }
        }
        assertEquals("source-opponent-count-campaigns-v1", matrix.getString("schema"));
        Collection<Object[]> cases = new ArrayList<>();
        Set<String> coveredSetups = new HashSet<>();
        int capturedTurns = 0;
        for (JsonValue campaign : matrix.get("campaigns")) {
            JsonValue setup = campaign.get("setup");
            int opponents = setup.get("opponents").size;
            int difficulty = setup.getInt("difficulty");
            assertTrue(opponents >= 1 && opponents <= 4);
            assertTrue(difficulty >= 0 && difficulty <= 2);
            assertTrue("each setup occurs once", coveredSetups.add(opponents + "/" + difficulty));
            capturedTurns += campaign.get("turns").size;
            cases.add(new Object[]{opponents, difficulty, campaign});
        }
        assertEquals("four opponent counts and three difficulties", 12, cases.size());
        assertEquals("captured source turns", 405, capturedTurns);
        return cases;
    }

    @Test
    public void simulationMatchesReferenceFromSetupThroughResolvedTurns() {
        replay.canonicalCampaignMatchesIndependentSourceAtEveryTurn();
    }
}
