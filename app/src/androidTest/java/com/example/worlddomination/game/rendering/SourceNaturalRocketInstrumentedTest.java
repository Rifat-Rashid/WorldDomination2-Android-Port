package com.example.worlddomination.game.rendering;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;
import com.badlogic.gdx.utils.ScreenUtils;
import com.badlogic.gdx.utils.viewport.Viewport;
import com.example.worlddomination.game.WorldDominationGame;
import com.example.worlddomination.game.simulation.GameSetup;
import com.example.worlddomination.game.simulation.GameState;
import com.example.worlddomination.game.simulation.WeaponId;
import com.example.worlddomination.game.ui.BattlefieldCityLayout;
import com.example.worlddomination.game.ui.ConfirmTurnAnimation;
import com.example.worlddomination.game.ui.ProductionScreenLayout;
import com.example.worlddomination.game.ui.SetupScreenLayout;
import com.example.worlddomination.game.ui.SourceActionMenuState;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.InputStream;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.List;

import static com.example.worlddomination.game.rendering.SettingsSaveLoadInstrumentedTest.capture;
import static com.example.worlddomination.game.rendering.SettingsSaveLoadInstrumentedTest.render;
import static com.example.worlddomination.game.rendering.SettingsSaveLoadInstrumentedTest.tap;
import static com.example.worlddomination.game.rendering.SourceBattleCleanupInstrumentedTest.field;
import static com.example.worlddomination.game.rendering.SourceLegalTerminalPlaybackInstrumentedTest.begin;
import static com.example.worlddomination.game.rendering.SourceLegalTerminalPlaybackInstrumentedTest.equipment;
import static com.example.worlddomination.game.rendering.SourceLegalTerminalPlaybackInstrumentedTest.sourceTap;
import static org.junit.Assert.*;

/** Seed 2609, acquired through the original source controls without stock or action injection. */
@RunWith(AndroidJUnit4.class)
public final class SourceNaturalRocketInstrumentedTest {
    @Test public void researchedRocketFourLaunchesThroughLiveCityAndHandsOff() throws Exception {
        JsonValue source;
        try (InputStream input = InstrumentationRegistry.getInstrumentation().getContext()
                .getAssets().open("source-natural-rocket4-seed2609.json")) {
            source = new JsonReader().parse(input);
        }
        SourceBattleCleanupInstrumentedTest.runInGame(app -> {
            GameState game = startMatch(app, source);
            JsonValue launch = source.get("launch");
            WeaponId carrier = WeaponId.fromSourceId(launch.getString("carrier"));
            WeaponId payload = WeaponId.fromSourceId(launch.getString("payload"));
            int player = launch.getInt("player");
            int city = launch.getInt("city");
            JsonValue checkpoints = source.get("checkpoints");
            Method tick = WorldDominationGame.class.getDeclaredMethod("fixedUpdate", float.class);
            tick.setAccessible(true);
            assertCheckpoint(game, checkpoints.get(0), carrier, payload, player, city);
            assertFalse(game.getHuman().hasTechnology("rocket3"));
            assertFalse(game.getHuman().hasTechnology(carrier.sourceId()));

            research(app, game, "rocket3");
            confirmAndPlay(app, game, tick, 1, null);
            assertTrue(game.getHuman().hasTechnology("rocket3"));
            assertCheckpoint(game, checkpoints.get(1), carrier, payload, player, city);

            research(app, game, carrier.sourceId());
            confirmAndPlay(app, game, tick, 2, null);
            assertTrue(game.getHuman().hasTechnology(carrier.sourceId()));
            assertCheckpoint(game, checkpoints.get(2), carrier, payload, player, city);

            begin(app, GameState.Action.PRODUCTION);
            slide(app, game, "rockets", 70);
            slide(app, game, "warhead", 30);
            tap(app, (Rectangle) value(app, "productionAccept"));
            assertEquals(GameState.Action.PRODUCTION, game.getQueuedAction(0));
            confirmAndPlay(app, game, tick, 3, null);
            assertCheckpoint(game, checkpoints.get(3), carrier, payload, player, city);

            equipment(app, carrier.sourceId());
            assertEquals(carrier, game.getSelectedPreparedCarrier());
            sourceTap(app, 307f, 258f);
            assertEquals(GameState.Action.PREPARED_ATTACK, game.getQueuedAction(0));
            assertTrue(game.isQueuedCarrierPreparation(0));
            assertEquals(carrier, game.getQueuedWeaponName(0));
            confirmAndPlay(app, game, tick, 4, null);
            assertCheckpoint(game, checkpoints.get(4), carrier, payload, player, city);

            Rectangle map = (Rectangle) value(app, "mapBounds");
            int liveBattlefield = sampleCenter(app, map);
            begin(app, GameState.Action.PREPARED_ATTACK);
            equipment(app, payload.sourceId());
            SourceActionMenuState menu = (SourceActionMenuState) value(app, "sourceActionMenu");
            assertEquals(payload, menu.getSelectedEquipment());
            assertEquals("preAttack4", menu.getKey());
            assertFalse(game.hasSelectedActionCityTarget());
            // If the picker is presented with a mode control, use it. Live-picking
            // builds open the very same battlefield directly and hide that control.
            useModeIfVisible(app, "MAP");
            assertTrue("The selected payload enables the battlefield picker", menu.isMapSelection());
            assertNotEquals("The map is available for the city touch", "MAP", centerViewButtonText(app));
            assertEquals("Targeting paints the same central water as the live battlefield",
                    liveBattlefield, sampleCenter(app, map));
            SourceLegalTerminalPlaybackInstrumentedTest.tap(app,
                    BattlefieldCityLayout.x(map, player, city), BattlefieldCityLayout.y(map, player, city));
            assertTrue(game.hasSelectedActionCityTarget());
            assertEquals(payload, game.getSelectedPreparedPayload());
            assertEquals(player, game.getSelectedTargetPlayer());
            assertEquals(city, game.getSelectedTargetCity());
            useModeIfVisible(app, "DETAILS");
            assertEquals("preAttack3-warhead", menu.getKey());
            assertTrue("The prepared strike can be accepted", menu.isAcceptVisible());
            assertEquals("MAP", centerViewButtonText(app));
            assertNotEquals("The rendered strike review covers the battlefield",
                    liveBattlefield, sampleCenter(app, map));
            capture(app, "source-natural-rocket4-launch-details.png");
            sourceTap(app, 307f, 258f);
            assertEquals(GameState.Action.PREPARED_ATTACK, game.getQueuedAction(0));
            assertFalse(game.isQueuedCarrierPreparation(0));
            assertEquals(player, game.getQueuedTargetPlayer(0));
            assertEquals(city, game.getQueuedTargetCity(0));

            confirmAndPlay(app, game, tick, 5, launch);
            List<GameState.CombatEvent> impacts = game.getLastTurnCombatEvents();
            assertEquals("The source turn emits one combat event", 1, impacts.size());
            GameState.CombatEvent impact = impacts.get(0);
            assertEquals(GameState.CombatEventType.STRIKE_IMPACT, impact.type);
            assertEquals(0, impact.attackerPlayerId);
            assertEquals(player, impact.defenderPlayerId);
            assertEquals(city, impact.cityIndex);
            assertEquals(carrier, impact.weaponName);
            assertEquals(payload, impact.payloadName);
            assertEquals(launch.getInt("casualties"), impact.casualtiesMillions);
            assertCheckpoint(game, checkpoints.get(5), carrier, payload, player, city);
        });
    }

    private static GameState startMatch(WorldDominationGame app, JsonValue source) throws Exception {
        // The harness selects only the random seed. Start and setup are real hits.
        field(WorldDominationGame.class, "setup").set(app, new GameSetup(source.getLong("seed")));
        render(app);
        SetupScreenLayout layout = (SetupScreenLayout) value(app, "setupLayout");
        tap(app, layout.difficultyButtons[source.getInt("difficulty")]);
        tap(app, layout.colorSwatches[source.getInt("color") - 1]);
        tap(app, layout.buildingButtons[source.getInt("building") - 1]);
        int[] leaders = source.get("opponents").asIntArray();
        int leaderCount = GameSetup.leaders().size();
        for (int leader : leaders) {
            int offset = Math.floorMod(leader - (int) value(app, "setupLeaderListStart"), leaderCount);
            for (int steps = 0; offset >= layout.leaderCards.length && steps < leaderCount; steps++) {
                tap(app, layout.leaderPrevious);
                offset = Math.floorMod(leader - (int) value(app, "setupLeaderListStart"), leaderCount);
            }
            assertTrue("The requested leader appears in the carousel", offset < layout.leaderCards.length);
            tap(app, layout.leaderCards[offset]);
        }
        tap(app, layout.startButton);
        GameState game = (GameState) value(app, "game");
        assertNotNull("Start touch activates the seeded match", game);
        for (int index = 0; index < leaders.length; index++) {
            assertEquals(leaders[index], game.getPlayerState(index + 1).getLeaderId());
        }
        assertFalse(game.getPlayerState(leaders.length + 1).alive);
        return game;
    }

    private static void research(WorldDominationGame app, GameState game, String technology)
            throws Exception {
        begin(app, GameState.Action.RESEARCH);
        int index = Arrays.asList((String[]) value(app, "researchChoiceByCard")).indexOf(technology);
        assertTrue("Visible technology card for " + technology, index >= 0);
        tap(app, ((Rectangle[]) value(app, "technologyCards"))[index]);
        assertTrue(game.isResearchTechnologySelected(technology));
        tap(app, (Rectangle) value(app, "technologyAccept"));
        assertEquals(GameState.Action.RESEARCH, game.getQueuedAction(0));
    }

    private static void slide(WorldDominationGame app, GameState game, String category, int percent)
            throws Exception {
        int index = 0;
        while (!category.equals(ProductionScreenLayout.categoryKey(index))) index++;
        Rectangle modal = (Rectangle) value(app, "modal");
        tap(app, ProductionScreenLayout.setHandleBounds(index, percent + 1, modal, new Rectangle()));
        assertEquals(category, percent, game.getProductionPercent(category));
    }

    private static void useModeIfVisible(WorldDominationGame app, String caption) throws Exception {
        if (caption.equals(centerViewButtonText(app))) tap(app, (Rectangle) value(app, "actionMapButton"));
    }

    private static String centerViewButtonText(WorldDominationGame app) throws Exception {
        Method text = WorldDominationGame.class.getDeclaredMethod("centerViewButtonText");
        text.setAccessible(true);
        return (String) text.invoke(app);
    }

    private static int sampleCenter(WorldDominationGame app, Rectangle map) throws Exception {
        render(app);
        Viewport viewport = (Viewport) value(app, "viewport");
        Vector2 water = viewport.project(new Vector2(map.x + map.width * .5f, map.y + map.height * .85f));
        Pixmap sample = ScreenUtils.getFrameBufferPixmap(Math.round(water.x), Math.round(water.y), 1, 1);
        try {
            return sample.getPixel(0, 0);
        } finally {
            sample.dispose();
        }
    }

    private static void confirmAndPlay(WorldDominationGame app, GameState game, Method tick,
                                       int turn, JsonValue launch) throws Exception {
        begin(app, GameState.Action.RESOURCES);
        tap(app, (Rectangle) value(app, "modalAccept"));
        assertEquals(GameState.Action.RESOURCES, game.getQueuedAction(1));
        assertNull(game.getPendingHumanDiplomacyProposal());
        for (int index = 0; index < 24; index++) tick.invoke(app, 1f / 24f);
        ConfirmTurnAnimation confirm = (ConfirmTurnAnimation) value(app, "confirmTurnAnimation");
        tap(app, (Rectangle) value(app, "confirmButton"));
        assertTrue("Confirm touch closes the turn hatch", confirm.isPending());

        TurnPlaybackSequence playback = (TurnPlaybackSequence) value(app, "turnPlaybackSequence");
        SourceRocketPlayback flight = null;
        boolean capturedFlight = false;
        int elapsed = 0;
        do {
            assertTrue("Turn " + turn + " reaches handoff", ++elapsed <= 1500);
            tick.invoke(app, 1f / 24f);
            if (launch != null && game.getTurn() == turn && playback.isBlockingInput()) {
                if (flight == null) flight = findRocket(app, launch);
                // Capture the descending body after it returns to the stage.
                if (flight != null && !capturedFlight && flight.isBodyAttached()
                        && flight.isDropping() && flight.getRenderY() > 60d) {
                    capture(app, "source-natural-rocket4-flight.png");
                    capturedFlight = true;
                }
            }
        } while (game.getTurn() < turn || confirm.isPending() || playback.isBlockingInput());
        assertEquals(turn, game.getTurn());
        assertEquals(TurnPlaybackSequence.Phase.IDLE, playback.getPhase());
        assertFalse(((BattlefieldCityRenderer) value(app, "cityRenderer")).isBattleActive());
        assertNull("The private RNG is discarded at handoff", value(app, "battlePresentationRandom"));
        if (launch != null) {
            assertTrue("The actual silo rocket enters the visible descent", capturedFlight);
            assertNotNull(flight);
            assertTrue("The source rocket leaves the private display", flight.isRemoved());
        }
    }

    @SuppressWarnings("unchecked")
    private static SourceRocketPlayback findRocket(WorldDominationGame app, JsonValue launch)
            throws Exception {
        for (FlashRocketAnimation rocket : (List<FlashRocketAnimation>) value(app, "rocketBattleAnimations")) {
            FlashBattleRoutes.RocketStrike route = rocket.getRoute();
            if (route.attackerPlayerId == 0 && route.targetPlayerId == launch.getInt("player")
                    && route.targetCityIndex == launch.getInt("city")) {
                assertFalse(route.submarineLaunch);
                assertFalse(route.intercepted);
                return rocket.getSourcePlayback();
            }
        }
        return null;
    }

    private static void assertCheckpoint(GameState game, JsonValue expected, WeaponId carrier,
                                         WeaponId payload, int player, int city) {
        String position = "Turn " + game.getTurn();
        assertEquals(position, expected.getInt("money"), game.getHuman().moneyMillions);
        assertEquals(position, expected.getInt("rocketStock"), game.getWeaponStock(carrier));
        assertEquals(position, expected.getInt("payloadStock"), game.getWeaponStock(payload));
        JsonValue prepared = expected.get("prepared");
        assertEquals(position, prepared.isNull() ? null : WeaponId.fromSourceId(prepared.asString()), game.getPreparedCarrierName(0));
        assertEquals(position, expected.getInt("targetPopulation"),
                game.getPlayerState(player).getCity(city).populationMillions);
        assertEquals(position, expected.getDouble("rng"), game.createPresentationRandomCopy().nextDouble(), 0d);
        assertEquals(position, 0, game.getQueuedActionCount());
        assertNull(position, game.getPendingHumanDiplomacyProposal());
    }

    private static Object value(WorldDominationGame app, String name) throws Exception {
        return field(WorldDominationGame.class, name).get(app);
    }
}
