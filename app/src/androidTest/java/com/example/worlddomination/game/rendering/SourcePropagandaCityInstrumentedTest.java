package com.example.worlddomination.game.rendering;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import com.example.worlddomination.game.WorldDominationGame;
import com.example.worlddomination.game.simulation.GameSetup;
import com.example.worlddomination.game.simulation.GameState;
import java.lang.reflect.Method;
import org.junit.Test;
import org.junit.runner.RunWith;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

@RunWith(AndroidJUnit4.class)
public final class SourcePropagandaCityInstrumentedTest {
    @Test public void recipientRetainsDustThroughTheSourceForwardFrameSeek() throws Exception {
        assertCityPlayback(4, 2, 3, 4, 30, true);
    }

    @Test public void targetDropsDustOnTheSourceBackwardFrameSeek() throws Exception {
        assertCityPlayback(1, 6, 6, 5, 29, false);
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
