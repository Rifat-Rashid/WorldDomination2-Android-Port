package com.example.worlddomination.game.rendering;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import com.example.worlddomination.game.WorldDominationGame;
import com.example.worlddomination.game.simulation.CityState;
import com.example.worlddomination.game.simulation.GameSetup;
import com.example.worlddomination.game.simulation.GameState;
import com.example.worlddomination.game.simulation.WeaponId;
import com.example.worlddomination.game.simulation.ReferenceRandom;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;
import org.junit.Test;
import org.junit.runner.RunWith;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

@RunWith(AndroidJUnit4.class)
public final class SourcePropagandaCityInstrumentedTest {
    @Test public void recipientRetainsDustThroughTheSourceForwardFrameSeek() throws Exception {
        assertCityPlayback(4, 2, 3, 4, 30, true);
    }

    @Test public void targetDropsDustOnTheSourceBackwardFrameSeek() throws Exception {
        assertCityPlayback(1, 6, 6, 5, 29, false);
    }

    @Test public void repeatedPropagandaReplacesPendingDustAtTheSourceReveal() throws Exception {
        SourceBattleCleanupInstrumentedTest.runInGame(app ->
                SourceBiologicalPlaybackInstrumentedTest.withSourceSound(app, ignored -> {
            GameState game = prepareSeed91Turn17();
            SettingsSaveLoadInstrumentedTest.installMatch(app, game);
            Method confirm = WorldDominationGame.class.getDeclaredMethod("confirmTurnAndPreparePlayback");
            confirm.setAccessible(true);
            confirm.invoke(app);

            assertEquals(17, game.getTurn());
            List<GameState.PropagandaEvent> events = game.getLastTurnPropagandaEvents();
            assertEquals("Two source propaganda callbacks target the same city", 2, events.size());
            assertEquals("Source visits player 4 first", 4, events.get(0).attackerPlayerId);
            assertEquals("Source then visits player 1", 1, events.get(1).attackerPlayerId);
            for (GameState.PropagandaEvent event : events) {
                assertEquals(0, event.targetPlayerId);
                assertEquals(1, event.targetCityIndex);
                assertEquals(11, event.transferredMillions);
            }

            int city = 1;
            CityState canonical = game.getHuman().getCity(city);
            assertEquals(58, canonical.populationMillions);
            assertEquals(4, canonical.getArtworkFrame());
            assertEquals(80, game.getBattlePresentationCity(0, city).populationMillions);
            BattlefieldCityRenderer cities = (BattlefieldCityRenderer)
                    SourceBattleCleanupInstrumentedTest.field(WorldDominationGame.class,
                            "cityRenderer").get(app);
            Field impacts = SourceBattleCleanupInstrumentedTest.field(
                    BattlefieldCityRenderer.class, "sourceImpacts");
            SourceCityImpactState impact = ((SourceCityImpactState[]) impacts.get(cities))[city];
            assertNotNull(impact);
            List<?> dustByCity = (List<?>) SourceBattleCleanupInstrumentedTest.field(
                    BattlefieldCityRenderer.class, "sourceDust").get(cities);
            List<?> cityDust = (List<?>) dustByCity.get(city);
            ReferenceRandom privateRandom = (ReferenceRandom) SourceBattleCleanupInstrumentedTest
                    .field(WorldDominationGame.class, "battlePresentationRandom").get(app);
            TurnPlaybackSequence playback = (TurnPlaybackSequence) SourceBattleCleanupInstrumentedTest
                    .field(WorldDominationGame.class, "turnPlaybackSequence").get(app);
            Method tick = WorldDominationGame.class.getDeclaredMethod("fixedUpdate", float.class);
            tick.setAccessible(true);

            // Live source trace of the seed-91 Hard advanced carrier campaign.
            // Tick, city frame, raw alpha, latest dust name, occupied depth, zero-based dust frame.
            int[][] anchors = {
                    {229, 6, 100, -1, -1, -1},
                    {230, 6, 100, -1, -1, -1},
                    {231, 6, 100, 67054, -1, -1},
                    {232, 6, 85, 67054, 28, 0},
                    {233, 6, 70, 67054, 28, 1},
                    {238, 6, -5, 67054, 28, 6},
                    {239, 6, -5, 67054, 28, 7},
                    {240, 4, -5, 67054, -1, -1},
                    {241, 4, 10, 67054, -1, -1},
                    {246, 4, 85, 67054, -1, -1},
                    {247, 4, 100, 67054, -1, -1},
                    {257, 4, 100, 67054, -1, -1}
            };
            int elapsed = 0;
            for (int[] anchor : anchors) {
                while (elapsed < anchor[0]) {
                    tick.invoke(app, 1f / 24f);
                    elapsed++;
                }
                String at = "Human city 1 at tick " + elapsed;
                assertEquals(at + " private population", 80, impact.getPrivatePopulation());
                assertEquals(at + " canonical population", 58, canonical.populationMillions);
                assertEquals(at + " accumulated losses", elapsed < 231 ? 0d : 22d,
                        impact.getCumulativeCasualties(), 0d);
                assertEquals(at + " city artwork", anchor[1], cities.getSourceCityFrame(city));
                assertEquals(at + " raw alpha", anchor[2], cities.getSourceCityAlpha(city));
                assertEquals(at + " replacement dust name", anchor[3], cities.getCityDustName(city));
                assertEquals(at + " occupied depth", anchor[4], cities.getCityDustDepth(city));
                assertEquals(at + " dust frame", anchor[5], cities.getCityDustFrame(city));
                int occupiedDust = 0;
                for (Object child : cityDust) {
                    if (SourceBattleCleanupInstrumentedTest.field(child.getClass(), "depth")
                            .getInt(child) >= 0) {
                        occupiedDust++;
                    }
                }
                assertEquals(at + " physically attached dust count", anchor[4] < 0 ? 0 : 1,
                        occupiedDust);
                assertEquals(at + " private RNG", elapsed < 231 ? 0.4540583868603164 : 0.2099886474157997,
                        privateRandom.copy().nextDouble(), 0d);
                assertEquals(at + " canonical RNG", 0.5893627373350977,
                        game.createPresentationRandomCopy().nextDouble(), 0d);
                if (elapsed == 232 || elapsed == 247) {
                    SourceBattleCleanupInstrumentedTest.capture(app,
                            "source-repeated-propaganda-city1-t" + elapsed + ".png");
                }
            }
            for (int next = elapsed + 1; next < 565; next++) tick.invoke(app, 1f / 24f);
            assertEquals(TurnPlaybackSequence.Phase.CLEANUP_HANDOFF, playback.getPhase());
            tick.invoke(app, 1f / 24f);
            assertEquals("Source handoff at tick 565", TurnPlaybackSequence.Phase.IDLE, playback.getPhase());
            assertFalse(cities.isBattleActive());
            assertNull("No private impact on the canonical city",
                    ((SourceCityImpactState[]) impacts.get(cities))[city]);
            assertEquals(58, canonical.populationMillions);
            assertEquals(4, cities.getSourceCityFrame(city));
            assertEquals(100, cities.getSourceCityAlpha(city));
            assertEquals(-1, cities.getCityDustName(city));
            assertEquals(-1, cities.getCityDustDepth(city));
            assertEquals(0.5893627373350977, game.createPresentationRandomCopy().nextDouble(), 0d);
        }));
    }

    /** First 17 turns of the original seed91-d2 advanced carrier control schedule. */
    private static GameState prepareSeed91Turn17() {
        GameSetup setup = new GameSetup(91L);
        setup.setDifficulty(2);
        for (int rival = 0; rival < 4; rival++) assertTrue(setup.toggleOpponent(rival));
        GameState game = new GameState(setup);

        game.selectAction(GameState.Action.RESEARCH);
        assertTrue(game.selectResearchTechnology("plane2"));
        assertTrue(game.selectResearchTechnology("warhead2"));
        assertTrue(game.acceptSelectedAction());
        resourcesAndConfirm(game); // 1

        production(game, 50, 50, 0);
        defenseAndConfirm(game, WeaponId.ANTI_AIR); // 2
        answer(game, 3, 1, true);
        prepare(game, WeaponId.PLANE2);
        resourcesAndConfirm(game); // 3
        launch(game, 2, WeaponId.WARHEAD2);
        defenseAndConfirm(game, WeaponId.ANTI_AIR); // 4
        prepare(game, WeaponId.PLANE2);
        resourcesAndConfirm(game); // 5
        launch(game, 2, WeaponId.WARHEAD2);
        resourcesAndConfirm(game); // 6
        prepare(game, WeaponId.PLANE1);
        resourcesAndConfirm(game); // 7
        answer(game, 2, 5, true);
        launch(game, 4, WeaponId.WARHEAD1);
        resourcesAndConfirm(game); // 8
        production(game, 30, 30, 40);
        resourcesAndConfirm(game); // 9
        prepare(game, WeaponId.PLANE2);
        resourcesAndConfirm(game); // 10
        launch(game, 4, WeaponId.WARHEAD2);
        defenseAndConfirm(game, WeaponId.ANTI_ROCKET); // 11
        prepare(game, WeaponId.PLANE1);
        defenseAndConfirm(game, WeaponId.ANTI_AIR); // 12
        launch(game, 4, WeaponId.WARHEAD1);
        resourcesAndConfirm(game); // 13
        prepare(game, WeaponId.PLANE1);
        defenseAndConfirm(game, WeaponId.ANTI_ROCKET); // 14
        launch(game, 4, WeaponId.WARHEAD1);
        resourcesAndConfirm(game); // 15
        answer(game, 3, 5, false);
        production(game, 50, 50, 0);
        resourcesAndConfirm(game); // 16

        assertEquals(16, game.getTurn());
        prepare(game, WeaponId.PLANE2);
        resources(game); // Turn 17 is resolved through the native game above.
        assertEquals(2, game.getQueuedActionCount());
        return game;
    }

    private static void production(GameState game, int planes, int warhead, int defense) {
        game.selectAction(GameState.Action.PRODUCTION);
        assertTrue(game.configureProductionSlider("planes", planes));
        assertTrue(game.configureProductionSlider("warhead", warhead));
        if (defense > 0) assertTrue(game.configureProductionSlider("defense", defense));
        assertTrue(game.acceptSelectedAction());
    }

    private static void answer(GameState game, int proposer, int option, boolean accept) {
        GameState.DiplomacyProposal proposal = game.getPendingHumanDiplomacyProposal();
        assertNotNull(proposal);
        assertEquals(proposer, proposal.proposerId);
        assertEquals(option, proposal.optionIndex);
        assertTrue(game.respondToDiplomacyProposal(accept));
    }

    private static void prepare(GameState game, WeaponId carrier) {
        game.selectAction(GameState.Action.PREPARED_ATTACK);
        assertTrue(game.configurePreparedCarrier(carrier));
        assertTrue(game.acceptSelectedAction());
    }

    private static void launch(GameState game, int city, WeaponId payload) {
        game.selectAction(GameState.Action.PREPARED_ATTACK);
        assertTrue(game.configurePreparedLaunch(1, city, payload));
        assertTrue(game.acceptSelectedAction());
    }

    private static void resourcesAndConfirm(GameState game) {
        resources(game);
        game.confirmTurn();
    }

    private static void resources(GameState game) {
        game.selectAction(GameState.Action.RESOURCES);
        assertTrue(game.acceptSelectedAction());
    }

    private static void defenseAndConfirm(GameState game, WeaponId counter) {
        game.selectAction(GameState.Action.DEFENSE);
        assertTrue(game.configureDefense(counter));
        assertTrue(game.acceptSelectedAction());
        game.confirmTurn();
    }

    private static void assertCityPlayback(int selectedCity, int animatedAddress, int initialFrame,
                                           int resizedFrame, int dustDepth, boolean retainsDust)
            throws Exception {
        SourceBattleCleanupInstrumentedTest.runInGame(app -> {
            GameSetup setup = new GameSetup(157L);
            setup.setDifficulty(0);
            for (int leader = 1; leader <= 4; leader++) assertTrue(setup.toggleOpponent(leader));
            GameState game = new GameState(setup);
            SettingsSaveLoadInstrumentedTest.installMatch(app, game);
            game.selectAction(GameState.Action.PROPAGANDA);
            assertTrue(game.configurePropaganda(1, selectedCity));
            assertTrue(game.acceptSelectedAction());
            game.selectAction(GameState.Action.RESOURCES);
            assertTrue(game.acceptSelectedAction());
            Method confirm = WorldDominationGame.class
                    .getDeclaredMethod("confirmTurnAndPreparePlayback");
            confirm.setAccessible(true);
            confirm.invoke(app);

            assertEquals(retainsDust ? 3 : 1,
                    game.getBattlePresentationCity(0, 2).propagandaGainMillions);
            assertEquals(retainsDust ? 17 : 7, game.getLastTurnPropagandaEvents()
                    .get(0).transferredMillions);
            BattlefieldCityRenderer cities = (BattlefieldCityRenderer)
                    SourceBattleCleanupInstrumentedTest.field(WorldDominationGame.class,
                            "cityRenderer").get(app);
            Method tick = WorldDominationGame.class.getDeclaredMethod("fixedUpdate", float.class);
            tick.setAccessible(true);
            double simulationNext = game.createPresentationRandomCopy().nextDouble();

            for (int elapsed = 1; elapsed <= 172; elapsed++) {
                tick.invoke(app, 1f / 24f);
                if (elapsed == 38 || elapsed == 154) {
                    assertEquals(initialFrame, cities.getSourceCityFrame(animatedAddress));
                    assertEquals(100, cities.getSourceCityAlpha(animatedAddress));
                    assertEquals(-1, cities.getCityDustDepth(animatedAddress));
                }
                if (elapsed == 154) {
                    assertEquals(21983, cities.getCityDustName(animatedAddress));
                    SourceBattleCleanupInstrumentedTest.capture(app,
                            "source-propaganda-city-" + selectedCity + "-reveal.png");
                }
                if (elapsed == 155) {
                    assertEquals(85, cities.getSourceCityAlpha(animatedAddress));
                    assertEquals(0, cities.getCityDustFrame(animatedAddress));
                    assertEquals(dustDepth, cities.getCityDustDepth(animatedAddress));
                }
                if (elapsed == 163) {
                    assertEquals(resizedFrame, cities.getSourceCityFrame(animatedAddress));
                    assertEquals(-5, cities.getSourceCityAlpha(animatedAddress));
                    assertEquals(retainsDust ? 8 : -1, cities.getCityDustFrame(animatedAddress));
                }
                if (elapsed == 170) {
                    assertEquals(resizedFrame, cities.getSourceCityFrame(animatedAddress));
                    assertEquals(100, cities.getSourceCityAlpha(animatedAddress));
                    SourceBattleCleanupInstrumentedTest.capture(app,
                            "source-propaganda-city-" + selectedCity + "-resized.png");
                }
            }
            assertEquals(retainsDust ? 6 : 3, cities.getSourceCityFrame(retainsDust ? 9 : 2));
            assertEquals(simulationNext, game.createPresentationRandomCopy().nextDouble(), 0d);
        });
    }
}
