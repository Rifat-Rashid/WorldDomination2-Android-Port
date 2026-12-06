package com.example.worlddomination.game.rendering;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.audio.Music;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.PixmapIO;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.graphics.glutils.FrameBuffer;
import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.utils.viewport.Viewport;
import com.badlogic.gdx.utils.ScreenUtils;
import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;
import com.example.worlddomination.MainActivity;
import com.example.worlddomination.game.WorldDominationGame;
import com.example.worlddomination.game.assets.OriginalFlashAnimationAssets;
import com.example.worlddomination.game.audio.OriginalAudio;
import com.example.worlddomination.game.audio.SatelliteAudioPlayback;
import com.example.worlddomination.game.persistence.GameSaveCodec;
import com.example.worlddomination.game.ui.TurnActionDisplay;
import com.example.worlddomination.game.simulation.GameSetup;
import com.example.worlddomination.game.simulation.GameState;
import com.example.worlddomination.game.simulation.ReferenceRandom;
import com.example.worlddomination.game.simulation.WeaponId;
import com.example.worlddomination.game.ui.BattlefieldCityLayout;
import com.example.worlddomination.testing.GameActivityScenario;
import java.io.BufferedReader;
import java.io.File;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.List;
import java.util.ArrayList;
import java.util.function.Function;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

/** Real fixed-update playback of the UI-reachable seed-zero source turn 28. */
@RunWith(AndroidJUnit4.class)
public final class SatelliteTurnPlaybackInstrumentedTest {
    private static final int LAST_TICK = 533;

    @Test public void legacySatelliteLaunchKeepsSecondSlotAndReplaysTheFreshClip() throws Exception {
        SourceBattleCleanupInstrumentedTest.runInGame(app -> {
            GameState queued = prepareTurn28(true, 0);
            // Medium seed 0 prepares in ab0_2. The archived source oracle
            // bridged that private View position into the fresh strike scene.
            assertTrue(queued.getLastTurnActionBuildings().stream().anyMatch(building ->
                    building.playerId == 0 && building.slot == 2 && "space".equals(building.frameName)));
            Field savedSlot = SourceBattleCleanupInstrumentedTest.field(
                    GameState.PlayerState.class, "preparedLaunchSlot");
            savedSlot.setInt(queued.getHuman(), 2);
            GameState game = GameSaveCodec.decode(GameSaveCodec.encode(queued));
            field("game").set(app, game);
            ((BattlefieldCityRenderer) field("cityRenderer").get(app)).reset(game);
            ((SourceBattleRecordClock) field("battleRecordClock").get(app)).reset();

            invoke(app, "confirmTurnAndPreparePlayback");

            assertEquals(28, game.getTurn());
            BattlefieldDisplayState display = (BattlefieldDisplayState) field("battlefieldDisplay").get(app);
            FlashActionBuildingAnimation resources = (FlashActionBuildingAnimation)
                    display.actionBuilding(0, 1).getValue().owner;
            FlashActionBuildingAnimation space = (FlashActionBuildingAnimation)
                    display.actionBuilding(0, 2).getValue().owner;
            assertNotNull(resources);
            assertNotNull(space);
            assertEquals("resources", resources.frameName);
            assertEquals("space", space.frameName);

            OriginalAudio audio = (OriginalAudio) field("audio").get(app);
            boolean soundWasEnabled = audio.isSoundEnabled();
            if (!soundWasEnabled) audio.toggleSound();
            try (SourceBattleAudioProbe probe = new SourceBattleAudioProbe(audio)) {
                probe.instrumentOneShot(OriginalAudio.Cue.SPACE_ROCKET_LAUNCH,
                        "30_building_space_launch.wav");
                for (int tick = 1; tick <= 210; tick++) {
                    probe.tick = tick;
                    advance(app);
                    if (tick == 116 || tick == 117 || tick == 210) {
                        assertEquals("Fresh legacy sprite at tick " + tick,
                                Math.min(tick - 116, 94), space.getNestedFrameIndex(5638, 95));
                    }
                    assertEquals(tick < 117 ? 0 : 1, probe.voices.size());
                }
                assertEquals(117, probe.voices.get(0).start);
                TurnPlaybackSequence playback = (TurnPlaybackSequence) field("turnPlaybackSequence").get(app);
                for (int tick = 211; tick <= 600 && playback.isBlockingInput(); tick++) {
                    probe.tick = tick;
                    advance(app);
                }
                assertFalse("Legacy satellite playback hands off", playback.isBlockingInput());
                assertEquals("Source handoff with the saved launch location", 554, probe.tick);
                probe.assertRegistryCleared();
            } finally {
                if (!soundWasEnabled) audio.toggleSound();
            }
        });
    }

    @Test public void spacePreparationPlaysLaunchOnceBeforeTheSatelliteStrike()
            throws Exception {
        SourceBattleCleanupInstrumentedTest.runInGame(app -> {
            GameState game = seed109ReadyToPrepareSpace();
            field("game").set(app, game);
            ((BattlefieldCityRenderer) field("cityRenderer").get(app)).reset(game);
            OriginalAudio audio = (OriginalAudio) field("audio").get(app);
            boolean soundWasEnabled = audio.isSoundEnabled();
            boolean outputWasMuted = audio.isOutputMuted();
            if (!soundWasEnabled) audio.toggleSound();
            if (outputWasMuted) audio.toggleOutputMuted();
            try (SourceBattleAudioProbe probe = new SourceBattleAudioProbe(audio)) {
                probe.instrumentNativeOneShot(OriginalAudio.Cue.SPACE_ROCKET_LAUNCH,
                        "30_building_space_launch.wav");
                invoke(app, "confirmTurnAndPreparePlayback");
                assertEquals(10, game.getTurn());
                BattlefieldDisplayState display = (BattlefieldDisplayState) field("battlefieldDisplay").get(app);
                FlashActionBuildingAnimation space = (FlashActionBuildingAnimation)
                        display.actionBuilding(0, 1).getValue().owner;
                assertNotNull(space);
                assertEquals("space", space.frameName);
                OriginalFlashAnimationAssets assets =
                        (OriginalFlashAnimationAssets) field("flashAnimationAssets").get(app);
                int[] symbols = {5632, 5638, 5644, 5649, 5655};
                for (int symbol : symbols) {
                    FlashAnimationTimeline rocket = assets.getTimelineBySymbolId(symbol);
                    assertNotNull("Packaged launch artwork " + symbol, rocket);
                    assertEquals(95, rocket.getFrameCount());
                }
                TurnPlaybackSequence playback = (TurnPlaybackSequence) field("turnPlaybackSequence").get(app);
                for (int tick = 1; tick <= 500 && playback.isBlockingInput(); tick++) {
                    probe.tick = tick;
                    advance(app);
                    if (tick == 119 || tick == 163 || tick == 232 || tick == 309) {
                        assertSourceExhaustState(app, space, tick);
                    }
                    if (tick == 116 || tick == 117 || tick == 142 || tick == 163 || tick == 210) {
                        assertEquals("Source sprite frame at " + tick, Math.min(tick - 116, 94),
                                space.getNestedFrameIndex(5644, 95));
                    }
                    assertEquals("Space prep cue count after tick " + tick, tick < 117 ? 0 : 1,
                            probe.voices.size());
                    if (tick == 116 || tick == 163 || tick == 210) {
                        assertSpaceRocketInk(app, space, tick);
                        SourceBattleCleanupInstrumentedTest.capture(app,
                                "space-prepare-seed109-t" + tick + ".png");
                    }
                }
                assertFalse("Space preparation hands off", playback.isBlockingInput());
                assertEquals("Source preparation handoff", 431, probe.tick);
                assertEquals(1, probe.voices.size());
                SourceBattleAudioProbe.Voice voice = probe.voices.get(0);
                assertEquals(117, voice.start);
                assertEquals(1, voice.plays);
                assertEquals(0f, voice.initialPan, 0f);
                assertEquals(1f, voice.initialVolume, 0f);
                assertTrue("Private battle stops its retained voice", voice.stop > voice.start);
                probe.assertRegistryCleared();

                assertNull(game.getPendingHumanDiplomacyProposal());
                game.selectAction(GameState.Action.PREPARED_ATTACK);
                assertTrue(game.configurePreparedLaunch(1, 4, WeaponId.SPECIAL_LOAD));
                assertTrue(game.acceptSelectedAction());
                resources(game);
                invoke(app, "confirmTurnAndPreparePlayback");
                assertEquals(11, game.getTurn());
                assertTrue("Source space row still schedules the Prepared Attack label",
                        game.getLastTurnActionBuildings().stream().anyMatch(building ->
                                building.playerId == 0 && "space".equals(building.frameName)
                                        && !building.hasPhysicalSlot()));
                FlashActionBuildingAnimation resources = (FlashActionBuildingAnimation)
                        display.actionBuilding(0, 1).getValue().owner;
                assertNotNull(resources);
                assertEquals("resources", resources.frameName);
                assertNull("The ordinary Space strike has no authored building",
                        display.actionBuilding(0, 2).getValue().owner);
                TurnActionDisplay actionDisplay = (TurnActionDisplay) field("turnActionDisplay").get(app);
                for (int tick = 1; tick <= 600 && playback.isBlockingInput(); tick++) {
                    probe.tick = tick;
                    advance(app);
                    assertEquals("Do not replay Space preparation on satellite strike", 1,
                            probe.voices.size());
                    if (tick == 154) {
                        assertEquals(GameState.Action.PREPARED_ATTACK, playback.getCurrentAction());
                        assertFalse(actionDisplay.getAction() == GameState.Action.PREPARED_ATTACK
                                && actionDisplay.includesPlayer(0));
                    }
                }
                assertFalse("Satellite strike hands off", playback.isBlockingInput());
                assertEquals("Source satellite handoff", 576, probe.tick);
            } finally {
                if (outputWasMuted) audio.toggleOutputMuted();
                if (!soundWasEnabled) audio.toggleSound();
            }
        });
    }

    private static void assertSourceExhaustState(WorldDominationGame app,
            FlashActionBuildingAnimation space, int tick) throws Exception {
        ReferenceRandom battle = (ReferenceRandom) field("battlePresentationRandom").get(app);
        SourceSpaceRocketTrail trail = space.getSourceSpaceRocketTrail(5644);
        if (tick == 309) {
            assertNull("8000 ms timer removed all trail siblings", trail);
            assertEquals(0.8075059251457655d, battle.copy().nextDouble(), 0d);
            return;
        }
        assertNotNull("Emitter still active at tick " + tick, trail);
        assertEquals(tick - 118, trail.getCreatedCount());
        int newest = trail.getCreatedCount() - 1;
        assertEquals(5 + newest, trail.getDepth(newest));
        if (tick == 119) {
            assertEquals(64.4d, trail.getX(newest), 0d);
            assertEquals(80.4d, trail.getY(newest), 0d);
            assertEquals(0.13356211459672962d, battle.copy().nextDouble(), 0d);
        } else if (tick == 163) {
            assertEquals(78.4d, trail.getX(0), 0d);
            assertEquals(81.95d, trail.getY(0), 0d);
            assertEquals(67.4d, trail.getX(newest), 0d);
            assertEquals(39.15d, trail.getY(newest), 0d);
            assertEquals(0.6255471812600141d, battle.copy().nextDouble(), 0d);
        } else {
            // A separate earlier display callback consumes four draws on tick 232.
            assertEquals(69.4d, trail.getX(newest), 0d);
            assertEquals(-498.6d, trail.getY(newest), 0d);
            assertEquals(0.06177721027588878d, battle.copy().nextDouble(), 0d);
        }
    }

    private static void assertSpaceRocketInk(WorldDominationGame app,
            FlashActionBuildingAnimation space, int tick) throws Exception {
        FlashBattleUnitRenderer renderer = (FlashBattleUnitRenderer) field("battleUnitRenderer").get(app);
        int width = 800, height = 600;
        SpriteBatch batch = new SpriteBatch();
        FrameBuffer buffer = new FrameBuffer(Pixmap.Format.RGBA8888, width, height, false, true);
        try {
            buffer.begin();
            byte[] pixels;
            try {
                Gdx.gl.glClearColor(0f, 0f, 0f, 0f);
                Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT | GL20.GL_STENCIL_BUFFER_BIT);
                batch.setProjectionMatrix(new Matrix4().setToOrtho2D(0, 0, width, height));
                batch.begin();
                try {
                    renderer.drawActionBuilding(batch, new Rectangle(0, 0, width, height), space);
                } finally { batch.end(); }
                pixels = ScreenUtils.getFrameBufferPixels(0, 0, width, height, true);
            } finally { buffer.end(); }

            // The independently CPU-rendered Flash building at stage size has
            // 673 alpha>64 pixels in this crop on tick 163, and none on 116/210.
            int ink = 0;
            int left = 430, right = 375, top = 235;
            for (int y = 195; y < 235; y++) {
                for (int x = 375; x < 430; x++) {
                    if ((pixels[(y * width + x) * 4 + 3] & 255) <= 64) continue;
                    ink++;
                    left = Math.min(left, x);
                    right = Math.max(right, x);
                    top = Math.min(top, y);
                }
            }
            if (tick == 163) {
                assertTrue("Rocket ink near 673 source pixels: " + ink, ink >= 400 && ink <= 850);
                assertEquals("Source rocket left", 391, left, 3);
                assertEquals("Source rocket right", 413, right, 3);
                assertEquals("Source rocket top", 198, top, 3);
                // At source stage size this area beneath the nozzle has 409
                // bright neutral pixels with trail sprites and 32 without them.
                int brightExhaust = 0;
                for (int y = 270; y < 324; y++) {
                    for (int x = 382; x < 411; x++) {
                        int offset = (y * width + x) * 4;
                        int red = pixels[offset] & 255;
                        int green = pixels[offset + 1] & 255;
                        int blue = pixels[offset + 2] & 255;
                        int low = Math.min(red, Math.min(green, blue));
                        int high = Math.max(red, Math.max(green, blue));
                        if (low >= 170 && high - low <= 18) brightExhaust++;
                    }
                }
                assertTrue("Original white launch exhaust beneath nozzle: " + brightExhaust,
                        brightExhaust >= 200 && brightExhaust <= 650);
            } else {
                assertEquals("Source crop is empty at tick " + tick, 0, ink);
            }
        } finally {
            buffer.dispose();
            batch.dispose();
        }
    }

    private static GameState seed109ReadyToPrepareSpace() {
        GameSetup setup = new GameSetup(109L);
        setup.setDifficulty(0);
        for (int leader = 0; leader < 4; leader++) assertTrue(setup.toggleOpponent(leader));
        GameState game = new GameState(setup);
        for (String[] choices : new String[][]{
                {"rocket3", "warhead3", "soldier3"}, {"rocket4", "warhead4", "soldier4"},
                {"sub"}, {"ship"}, {"space"}, {"specialLoad"}}) {
            game.selectAction(GameState.Action.RESEARCH);
            for (String name : choices) assertTrue(name, game.selectResearchTechnology(name));
            assertTrue(game.acceptSelectedAction());
            resources(game);
            game.confirmTurn();
        }
        for (int i = 0; i < 3; i++) {
            game.selectAction(GameState.Action.PRODUCTION);
            assertTrue(game.configureProductionSlider("special", 100));
            assertTrue(game.acceptSelectedAction());
            resources(game);
            game.confirmTurn();
        }
        GameState.DiplomacyProposal proposal = game.getPendingHumanDiplomacyProposal();
        assertNotNull(proposal);
        assertEquals(3, proposal.proposerId);
        assertEquals(1, proposal.optionIndex);
        assertTrue(game.respondToDiplomacyProposal(false));
        game.selectAction(GameState.Action.PREPARED_ATTACK);
        assertTrue(game.configurePreparedCarrier(WeaponId.SPACE));
        assertTrue(game.acceptSelectedAction());
        resources(game);
        return game;
    }

    @Test public void satelliteAndConcurrentChinookKeepSourceOrderThroughCleanup()
            throws Exception {
        Observation[] source = readSource();
        JsonValue sourceAudio;
        try (InputStreamReader reader = new InputStreamReader(InstrumentationRegistry
                .getInstrumentation().getContext().getAssets()
                .open("source-satellite-audio-pan.json"), StandardCharsets.UTF_8)) {
            sourceAudio = new JsonReader().parse(reader);
        }
        try (GameActivityScenario scenario = GameActivityScenario.launch(MainActivity.class)) {
            CountDownLatch done = new CountDownLatch(1);
            AtomicReference<Throwable> failure = new AtomicReference<>();
            scenario.onActivity(activity -> Gdx.app.postRunnable(() -> {
                try {
                    WorldDominationGame app = (WorldDominationGame) Gdx.app.getApplicationListener();
                    invoke(app, "initializeGameplayAssets");
                    Object splash = field("splashState").get(app);
                    splash.getClass().getMethod("dismiss").invoke(splash);
                    OriginalFlashAnimationAssets assets = (OriginalFlashAnimationAssets)
                            field("flashAnimationAssets").get(app);
                    long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(45);
                    while (!assets.update() && System.nanoTime() < deadline) Thread.sleep(5);
                    assertTrue("Authored battle assets ready", assets.isLoaded());

                    GameState game = prepareTurn28(false, 0);
                    field("game").set(app, game);
                    ((BattlefieldCityRenderer) field("cityRenderer").get(app)).reset(game);
                    ((SourceBattleRecordClock) field("battleRecordClock").get(app)).reset();
                    OriginalAudio audio = (OriginalAudio) field("audio").get(app);
                    SatelliteAudioPlayback soundPlayback = (SatelliteAudioPlayback)
                            SourceBattleCleanupInstrumentedTest.field(OriginalAudio.class,
                                    "satellitePlayback").get(audio);
                    Field factoryField = SourceBattleCleanupInstrumentedTest.field(
                            SatelliteAudioPlayback.class, "factory");
                    @SuppressWarnings("unchecked")
                    Function<OriginalAudio.Cue, Music> originalFactory =
                            (Function<OriginalAudio.Cue, Music>) factoryField.get(soundPlayback);
                    List<RecordedMusic> recorded = new ArrayList<>();
                    factoryField.set(soundPlayback, (Function<OriginalAudio.Cue, Music>) cue -> {
                        RecordedMusic music = new RecordedMusic(originalFactory.apply(cue));
                        recorded.add(music);
                        return music;
                    });
                    invoke(app, "confirmTurnAndPreparePlayback");
                    assertEquals(2, recorded.size());
                    RecordedMusic laser = recorded.get(0), attack = recorded.get(1);
                    int warmPanWrites = laser.panWrites;
                    int sourcePanWrites = 0;
                    @SuppressWarnings("unchecked")
                    List<Object> soundVoices = (List<Object>) SourceBattleCleanupInstrumentedTest
                            .field(SatelliteAudioPlayback.class, "voices").get(soundPlayback);
                    assertEquals("Prepare both original Music clips before the laser", 1,
                            soundVoices.size());
                    Object satelliteSound = soundVoices.get(0);
                    Field soundUsed = SourceBattleCleanupInstrumentedTest.field(
                            satelliteSound.getClass(), "used");
                    Field soundClosed = SourceBattleCleanupInstrumentedTest.field(
                            satelliteSound.getClass(), "closed");
                    assertNotNull(SourceBattleCleanupInstrumentedTest.field(
                            satelliteSound.getClass(), "laser").get(satelliteSound));
                    assertNotNull(SourceBattleCleanupInstrumentedTest.field(
                            satelliteSound.getClass(), "attack").get(satelliteSound));
                    assertEquals(28, game.getTurn());
                    assertEquals("source action records", 4,
                            game.getLastTurnBattleRecords().size());
                    int satelliteEvents = 0;
                    int chinookEvents = 0;
                    for (GameState.CombatEvent event : game.getLastTurnCombatEvents()) {
                        if (FlashBattleRoutes.supportsSatelliteStrike(event)) {
                            satelliteEvents++;
                            assertEquals(2, event.battleStartNum);
                            assertEquals(93, event.casualtiesMillions);
                        }
                        if (FlashBattleRoutes.supportsChinookTank(event)) {
                            chinookEvents++;
                            assertEquals(3, event.battleStartNum);
                        }
                    }
                    assertEquals(1, satelliteEvents);
                    assertEquals(1, chinookEvents);
                    @SuppressWarnings("unchecked")
                    List<FlashSatelliteAnimation> satellites = (List<FlashSatelliteAnimation>)
                            field("satelliteBattleAnimations").get(app);
                    @SuppressWarnings("unchecked")
                    List<FlashChinookTankAnimation> tanks = (List<FlashChinookTankAnimation>)
                            field("chinookTankAnimations").get(app);
                    assertEquals("one source satellite wrapper", 1, satellites.size());
                    assertEquals("one source Chinook/tank cohort", 1, tanks.size());
                    FlashSatelliteAnimation satellite = satellites.get(0);
                    FlashChinookTankAnimation chinookTank = tanks.get(0);
                    SourceBattleTicker ticker = (SourceBattleTicker) field("battleTicker").get(app);
                    SourceStoppedClipQueue queue = (SourceStoppedClipQueue)
                            field("sourceStoppedClips").get(app);
                    TurnPlaybackSequence sequence = (TurnPlaybackSequence)
                            field("turnPlaybackSequence").get(app);
                    assertFrame(0, source[0], satellite, ticker, queue);

                    for (int tick = 1; tick <= LAST_TICK; tick++) {
                        advance(app);
                        assertFrame(tick, source[tick], satellite, ticker, queue);
                        assertEquals("Laser sound starts on the source firing visit " + tick,
                                tick >= 397, soundUsed.getBoolean(satelliteSound));
                        assertEquals("Sound remains owned until endBattle " + tick,
                                tick == LAST_TICK, soundClosed.getBoolean(satelliteSound));
                        for (JsonValue visit : sourceAudio.get("panVisitTicks")) {
                            if (visit.asInt() == tick) sourcePanWrites++;
                        }
                        assertEquals("Source updatePan visits including stop-frame break " + tick,
                                warmPanWrites + sourcePanWrites, laser.panWrites);
                        JsonValue mix = sourceAudio.get("ticks").get(tick);
                        if (!mix.get("pan").isNull()) {
                            assertEquals("Laser source gain " + tick,
                                    mix.getInt("volume") / 100f, laser.volume, 0f);
                            assertEquals("Laser source pan " + tick,
                                    mix.getInt("pan") / 100f, laser.pan, 0f);
                            assertEquals("Attack shares its Unit pan " + tick, laser.pan, attack.pan, 0f);
                            assertEquals("Attack shares its Unit gain " + tick, laser.volume, attack.volume, 0f);
                        }
                        if (tick == 397) {
                            JsonValue start = sourceAudio.get("events").get(0);
                            assertEquals(1, laser.plays);
                            assertEquals(start.getInt("pan") / 100f, laser.startedPan, 0f);
                            assertEquals(start.getInt("volume") / 100f, laser.startedVolume, 0f);
                            // Match the fixture's explicitly synthetic completion. Natural
                            // Android timing is tested by SatelliteAudioInstrumentedTest.
                            laser.listener.onCompletion(laser);
                            JsonValue next = sourceAudio.get("completionBoundary").get("after");
                            assertEquals(1, attack.plays);
                            assertEquals(next.getInt("pan") / 100f, attack.startedPan, 0f);
                            assertEquals(next.getInt("volume") / 100f, attack.startedVolume, 0f);
                        }
                        if (tick < LAST_TICK) {
                            assertEquals("One prepared voice; no per-frame sound allocation " + tick,
                                    1, soundVoices.size());
                        }
                        if (tick == 423 || tick == 424 || tick == 425
                                || tick == 457 || tick == 458) {
                            FlashChinookTankAnimation.Actor chinook = chinookTank.getActor(0);
                            float expectedX = tick == 423 ? 1081.75f
                                    : tick == 424 ? 1087.75f
                                    : tick == 425 ? 1093.75f
                                    : tick == 457 ? 1285.75f : 1291.75f;
                            float expectedY = tick == 423 ? 829.75f
                                    : tick == 424 ? 833.75f
                                    : tick == 425 ? 837.75f
                                    : tick == 457 ? 965.75f : 969.75f;
                            assertEquals("Chinook X tick " + tick, expectedX,
                                    chinook.sourceX, 0.001f);
                            assertEquals("Chinook Y tick " + tick, expectedY,
                                    chinook.sourceY, 0.001f);
                            assertEquals("Chinook stop tick " + tick,
                                    tick >= 457, chinookTank.isChinookStopped());
                            assertEquals("Chinook removal tick " + tick,
                                    tick >= 458, chinookTank.isChinookRemoved());
                        }
                        if (tick == 470 || tick == 471) {
                            assertEquals("tank body stop tick " + tick,
                                    true, chinookTank.isTankStopped());
                            assertEquals("turret stop tick " + tick,
                                    true, chinookTank.isTurretStopped());
                            assertEquals("tank body removal tick " + tick,
                                    tick == 471, chinookTank.isTankRemoved());
                            assertEquals("turret removal tick " + tick,
                                    tick == 471, chinookTank.isTurretRemoved());
                        }
                        if (tick == 424) {
                            assertTrue("source laser stop breaks after Chinook visit",
                                    satellite.didStopSourceFrame());
                            assertEquals(0, queue.size());
                        }
                        if (tick == 472) {
                            assertFalse("source ticker stops after final active wrapper",
                                    ticker.isRunning());
                            assertEquals(4, queue.size());
                        }
                        if (tick == 532) {
                            assertEquals(TurnPlaybackSequence.Phase.CLEANUP_HANDOFF,
                                    sequence.getPhase());
                            assertFalse(satellite.isClipVisible());
                            assertEquals(4, queue.size());
                        }
                    }
                    assertEquals(TurnPlaybackSequence.Phase.IDLE, sequence.getPhase());
                    assertFalse(sequence.isBlockingInput());
                    assertEquals("EndBattle releases deletion-list references", 0, queue.size());
                    assertTrue("EndBattle releases completion-driven voices", soundVoices.isEmpty());
                    assertEquals(1, laser.disposals);
                    assertEquals(1, attack.disposals);
                    assertEquals("No retained animation-to-sound owners after handoff", 0,
                            ((java.util.Map<?, ?>) field("satelliteAudioOwners").get(app)).size());
                } catch (Throwable error) {
                    failure.set(error);
                } finally { done.countDown(); }
            }));
            assertTrue("Satellite turn playback timed out", done.await(150, TimeUnit.SECONDS));
            if (failure.get() != null) throw new AssertionError("Satellite turn playback", failure.get());
        }
    }

    @Test public void satelliteImpactMatchesOriginalBirthAndFirstPaintOnThePhone() throws Exception {
        SourceBattleCleanupInstrumentedTest.runInGame(app -> {
            GameState game = prepareTurn28(false, 3);
            field("game").set(app, game);
            ((BattlefieldCityRenderer) field("cityRenderer").get(app)).reset(game);
            ((SourceBattleRecordClock) field("battleRecordClock").get(app)).reset();
            invoke(app, "confirmTurnAndPreparePlayback");
            BattlefieldDisplayState display =
                    (BattlefieldDisplayState) field("battlefieldDisplay").get(app);
            SourceDisplayList<BattlefieldDisplayState.Item> clips = display.clips();
            for (int tick = 1; tick < 396; tick++) advance(app);
            SourceDisplayList.Entry<BattlefieldDisplayState.Item> body =
                    requireClip(clips, 22509, "unit1");
            SourceDisplayList.Entry<BattlefieldDisplayState.Item> dot =
                    requireClip(clips, 22510, "targetDotunit1");
            assertNull("No impact one tick before the firing callback", clips.atDepth(22516));
            advance(app);
            SourceDisplayList.Entry<BattlefieldDisplayState.Item> impactClip =
                    requireClip(clips, 22516, "unit1explosion");
            @SuppressWarnings("unchecked")
            List<BattleAnimationSequence> active =
                    (List<BattleAnimationSequence>) field("battleAnimations").get(app);
            BattleAnimationSequence impact = active.stream().filter(effect ->
                    "explosion_warhead_4".equals(effect.timeline.linkage)).findFirst().get();
            assertTrue("unit1explosion is on authored frame one at tick 396", impact.isStarted());
            assertNull("The first nine authored frames have no artwork", impact.getCurrentFrame());
            for (int tick = 397; tick <= 404; tick++) {
                advance(app);
                assertNull("Empty explosion at tick " + tick, impact.getCurrentFrame());
            }
            advance(app);
            assertNotNull("First paint is frame ten on tick 405", impact.getCurrentFrame());
            assertEquals(1581, impact.getCurrentFrame().shapeId);
            OriginalFlashAnimationAssets assets =
                    (OriginalFlashAnimationAssets) field("flashAnimationAssets").get(app);
            BattleExplosionRenderer renderer = new BattleExplosionRenderer(assets);
            compareImpactArtwork(renderer, assets, impact, 1581, 405);
            for (int tick = 406; tick <= 410; tick++) advance(app);
            compareImpactArtwork(renderer, assets, impact, 1585, 410);
            assertImpactCoversLaser(app, game, renderer, impact, clips, body, impactClip);
            for (int tick = 411; tick <= 531; tick++) {
                advance(app);
                if (tick >= 486) {
                    assertTrue("Impact retained at tick " + tick, active.contains(impact));
                    assertEquals("Stopped on source frame 91", 1661, impact.getCurrentFrame().shapeId);
                }
            }
            assertTrue("Stopped satellite body stays on the battlefield", body.isAttached());
            assertTrue("Target dot stays attached to the battlefield", dot.isAttached());
            assertTrue("Stopped explosion stays on the battlefield", impactClip.isAttached());
            advance(app);
            assertFalse("The owner releases its explosion on tick 532", active.contains(impact));
            assertFalse("Cleanup detaches the satellite body", body.isAttached());
            assertTrue("The target dot stays on the private root during local cleanup", dot.isAttached());
            assertFalse("Cleanup detaches the independent impact", impactClip.isAttached());
        });
    }

    private static SourceDisplayList.Entry<BattlefieldDisplayState.Item> requireClip(
            SourceDisplayList<BattlefieldDisplayState.Item> clips, int depth, String name) {
        SourceDisplayList.Entry<BattlefieldDisplayState.Item> entry = clips.atDepth(depth);
        assertNotNull(name + " at source depth " + depth, entry);
        assertEquals(name, entry.getValue().name);
        return entry;
    }

    private static void assertImpactCoversLaser(WorldDominationGame app, GameState game,
            BattleExplosionRenderer renderer, BattleAnimationSequence impact,
            SourceDisplayList<BattlefieldDisplayState.Item> clips,
            SourceDisplayList.Entry<BattlefieldDisplayState.Item> body,
            SourceDisplayList.Entry<BattlefieldDisplayState.Item> impactClip) throws Exception {
        ((BattlefieldTerrainRenderer) field("terrainRenderer").get(app)).prepare(game);
        invoke(app, "preparePhonePanels");
        Viewport viewport = (Viewport) field("viewport").get(app);
        Rectangle bounds = (Rectangle) field("mapBounds").get(app);
        SpriteBatch batch = (SpriteBatch) field("batch").get(app);
        float scale = BattlefieldCityLayout.sourceScale(bounds);
        float impactX = BattlefieldCityLayout.movingClipX(bounds, impact.sourceX);
        float impactY = BattlefieldCityLayout.sourceY(bounds, impact.sourceY);
        // This tight crop includes the laser endpoint on the authored plume at tick 410.
        Vector2 lower = viewport.project(new Vector2(impactX - 8f * scale, impactY - 54f * scale));
        Vector2 upper = viewport.project(new Vector2(impactX + 98f * scale, impactY + 8f * scale));
        Rectangle crop = new Rectangle(Math.round(lower.x), Math.round(lower.y),
                Math.round(upper.x) - Math.round(lower.x), Math.round(upper.y) - Math.round(lower.y));
        Method drawPanels = WorldDominationGame.class.getDeclaredMethod(
                "drawPanelsAndMap", boolean.class);
        drawPanels.setAccessible(true);
        Field frame = SourceBattleCleanupInstrumentedTest.field(
                BattleAnimationSequence.class, "currentFrameIndex");
        int impactFrame = frame.getInt(impact);
        FrameBuffer buffer = new FrameBuffer(Pixmap.Format.RGBA8888,
                Gdx.graphics.getBackBufferWidth(), Gdx.graphics.getBackBufferHeight(), false, true);
        try {
            byte[] actual = paintBattlefield(app, drawPanels, viewport, buffer, crop, () -> {
                Pixmap image = Pixmap.createFromFrameBuffer(0, 0, buffer.getWidth(), buffer.getHeight());
                try {
                    File directory = InstrumentationRegistry.getInstrumentation()
                            .getTargetContext().getExternalFilesDir("beta-ui-evidence");
                    assertNotNull(directory);
                    File png = new File(directory, "satellite-battle-t410.png");
                    PixmapIO.writePNG(Gdx.files.absolute(png.getAbsolutePath()), image, -1, true);
                } finally {
                    image.dispose();
                }
            });
            byte[] expected;
            try {
                frame.setInt(impact, 0); // The attached but empty first authored frame.
                expected = paintBattlefield(app, drawPanels, viewport, buffer, crop, () -> {
                    // Paint the original registered impact above a complete backdrop with its laser.
                    frame.setInt(impact, impactFrame);
                    batch.begin();
                    try {
                        renderer.draw(batch, bounds, Collections.singletonList(impact));
                    } finally {
                        batch.end();
                    }
                });
            } finally {
                frame.setInt(impact, impactFrame);
            }
            clips.swapDepths(body, impactClip);
            byte[] reversed;
            try {
                reversed = paintBattlefield(app, drawPanels, viewport, buffer, crop, () -> {});
            } finally {
                clips.swapDepths(body, impactClip);
            }
            int overlap = 0;
            for (int pixel = 0; pixel < expected.length; pixel += 4) {
                if (pixelDiffers(expected, reversed, pixel)) {
                    overlap++;
                    assertFalse("The impact must cover the laser at crop pixel " + pixel / 4,
                            pixelDiffers(expected, actual, pixel));
                }
            }
            assertTrue("Reversing source depths exposes laser pixels through the plume", overlap > 5);
            assertEquals(GL20.GL_NO_ERROR, Gdx.gl.glGetError());
        } finally {
            buffer.dispose();
        }
    }

    private static byte[] paintBattlefield(WorldDominationGame app, Method drawPanels,
            Viewport viewport, FrameBuffer buffer, Rectangle crop, PaintOverlay overlay)
            throws Exception {
        buffer.begin();
        try {
            Gdx.gl.glViewport(viewport.getScreenX(), viewport.getScreenY(),
                    viewport.getScreenWidth(), viewport.getScreenHeight());
            Gdx.gl.glClearColor(0f, 0f, 0f, 1f);
            Gdx.gl.glStencilMask(0xff);
            Gdx.gl.glClearStencil(0);
            Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT | GL20.GL_STENCIL_BUFFER_BIT);
            drawPanels.invoke(app, true);
            overlay.draw();
            return ScreenUtils.getFrameBufferPixels((int) crop.x, (int) crop.y,
                    (int) crop.width, (int) crop.height, false);
        } finally {
            buffer.end();
        }
    }

    private static boolean pixelDiffers(byte[] first, byte[] second, int pixel) {
        for (int channel = 0; channel < 3; channel++) {
            if (Math.abs((first[pixel + channel] & 255) - (second[pixel + channel] & 255)) > 2) {
                return true;
            }
        }
        return false;
    }

    private interface PaintOverlay { void draw() throws Exception; }

    private static void compareImpactArtwork(BattleExplosionRenderer renderer,
            OriginalFlashAnimationAssets assets, BattleAnimationSequence impact, int shapeId, int tick) {
        TextureRegion leaf = assets.getShape(shapeId);
        assertNotNull(leaf);
        SpriteBatch batch = new SpriteBatch();
        try {
            for (int width : new int[]{800, 1194}) {
                Rectangle bounds = new Rectangle(0, 0, width, 600);
                FrameBuffer buffer = new FrameBuffer(Pixmap.Format.RGBA8888, width, 600, false);
                try {
                    batch.setProjectionMatrix(new Matrix4().setToOrtho2D(0, 0, width, 600));
                    // The original projected unit1explosion, then registered the 200 x 206 bitmap.
                    float rootX = width == 800 ? 251.25f : 301.73125f;
                    byte[] expected = paintImpact(buffer, batch, () -> batch.draw(leaf,
                            rootX - 104f, 600f - 76.85f + 135.95f - 206f, 200f, 206f));
                    byte[] actual = paintImpact(buffer, batch, () -> renderer.draw(batch,
                            bounds, java.util.Collections.singletonList(impact)));
                    int visible = 0;
                    for (int i = 0; i < expected.length; i += 4) {
                        if ((expected[i] & 255) != 12 || (expected[i + 1] & 255) != 31
                                || (expected[i + 2] & 255) != 54) visible++;
                    }
                    assertTrue("The original frame paints on-screen pixels", visible > 20);
                    assertArrayEquals("Registered impact, width " + width + " tick " + tick,
                            expected, actual);
                    if (width == 1194) {
                        File directory = InstrumentationRegistry.getInstrumentation()
                                .getTargetContext().getExternalFilesDir("beta-ui-evidence");
                        assertNotNull(directory);
                        assertTrue(directory.isDirectory() || directory.mkdirs());
                        Pixmap image = new Pixmap(width, 600, Pixmap.Format.RGBA8888);
                        try {
                            image.getPixels().put(actual).position(0);
                            File png = new File(directory, "satellite-impact-t" + tick + ".png");
                            PixmapIO.writePNG(Gdx.files.absolute(png.getAbsolutePath()), image, -1, true);
                        } finally { image.dispose(); }
                    }
                } finally { buffer.dispose(); }
            }
        } finally { batch.dispose(); }
    }

    private static byte[] paintImpact(FrameBuffer buffer, SpriteBatch batch, Runnable draw) {
        buffer.begin();
        try {
            Gdx.gl.glClearColor(12f / 255f, 31f / 255f, 54f / 255f, 1f);
            Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT);
            batch.begin();
            try { draw.run(); } finally { batch.end(); }
            return ScreenUtils.getFrameBufferPixels(0, 0, buffer.getWidth(), buffer.getHeight(), false);
        } finally { buffer.end(); }
    }

    private static GameState prepareTurn28(boolean prepareWithFactory, int targetCity) {
        GameSetup setup = new GameSetup(0L);
        assertTrue(setup.toggleOpponent(0));
        assertTrue(setup.toggleOpponent(1));
        GameState game = new GameState(setup);
        String[] research = {"rocket2", "rocket3", "rocket4", "warhead2",
                "warhead3", "warhead4", "bioload2", "bioload3", "bioload4",
                "soldier2", "soldier3", "soldier4", "sub", "ship", "space",
                "specialLoad"};
        int rejected = 0;
        for (String technology : research) {
            rejected += rejectPending(game);
            game.selectAction(GameState.Action.RESEARCH);
            assertTrue("research " + technology, game.selectResearchTechnology(technology));
            assertTrue(game.acceptSelectedAction());
            resources(game);
            game.confirmTurn();
        }
        for (int turn = 17; turn <= 26; turn++) {
            rejected += rejectPending(game);
            game.selectAction(GameState.Action.PRODUCTION);
            assertTrue("special production turn " + turn,
                    game.configureProduction("special", 100));
            assertTrue(game.acceptSelectedAction());
            resources(game);
            game.confirmTurn();
        }
        rejected += rejectPending(game);
        if (prepareWithFactory) {
            game.selectAction(GameState.Action.PRODUCTION);
            assertTrue(game.configureProductionSlider("soldier", 100));
            assertTrue(game.acceptSelectedAction());
        }
        game.selectAction(GameState.Action.PREPARED_ATTACK);
        assertTrue(game.configurePreparedCarrier(WeaponId.SPACE));
        assertTrue(game.acceptSelectedAction());
        if (!prepareWithFactory) resources(game);
        game.confirmTurn();
        assertEquals(27, game.getTurn());
        rejected += rejectPending(game);
        game.selectAction(GameState.Action.PREPARED_ATTACK);
        assertTrue(game.configurePreparedLaunch(1, targetCity, WeaponId.SPECIAL_LOAD));
        assertTrue(game.acceptSelectedAction());
        resources(game);
        assertEquals(2, rejected);
        assertEquals(2, game.getQueuedActionCount());
        return game;
    }

    private static int rejectPending(GameState game) {
        int count = 0;
        GameState.DiplomacyProposal proposal;
        while ((proposal = game.getPendingHumanDiplomacyProposal()) != null) {
            if (game.getTurn() == 12) {
                assertEquals(1, proposal.proposerId);
                assertEquals(5, proposal.optionIndex);
            } else if (game.getTurn() == 26) {
                assertEquals(2, proposal.proposerId);
                assertEquals(1, proposal.optionIndex);
            } else {
                throw new AssertionError("unexpected proposal turn " + game.getTurn());
            }
            assertTrue(game.respondToDiplomacyProposal(false));
            count++;
        }
        return count;
    }

    private static void resources(GameState game) {
        game.selectAction(GameState.Action.RESOURCES);
        assertTrue(game.acceptSelectedAction());
    }

    private static void assertFrame(int tick, Observation expected,
                                    FlashSatelliteAnimation satellite,
                                    SourceBattleTicker ticker, SourceStoppedClipQueue queue) {
        assertEquals("satellite X tick " + tick, expected.x,
                satellite.getSourceX(), 0.0001f);
        assertEquals("satellite Y tick " + tick, expected.y,
                satellite.getSourceY(), 0.0001f);
        assertEquals("display X tick " + tick, expected.displayX,
                satellite.getDisplaySourceX(), 0.0001f);
        assertEquals("display Y tick " + tick, expected.displayY,
                satellite.getDisplaySourceY(), 0.0001f);
        assertEquals("satellite nested frame tick " + tick, expected.nestedFrame,
                satellite.getSourceClipFrameNumber());
        assertEquals("satellite active tick " + tick, expected.active,
                !satellite.isFinished());
        assertEquals("satellite attached tick " + tick, expected.attached,
                satellite.isClipVisible());
        assertEquals("laser alpha tick " + tick, expected.laserAlpha / 100f,
                satellite.getLaserAlpha(), 0.0001f);
        assertEquals("source ticker tick " + tick, expected.tickerRunning,
                ticker.isRunning());
        // EndBattle clears references one tick after allUnitsDone detaches clips.
        assertEquals("source deletion count tick " + tick,
                tick == LAST_TICK ? 0 : expected.deleteCount,
                queue.size());
    }

    private static Observation[] readSource() throws Exception {
        Observation[] frames = new Observation[LAST_TICK + 1];
        try (InputStream stream = InstrumentationRegistry.getInstrumentation()
                .getContext().getAssets().open("source/satellite-seed0-turn28.csv");
             BufferedReader reader = new BufferedReader(
                     new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            String header = reader.readLine();
            assertNotNull(header);
            assertTrue(header.endsWith(",nestedFrame,strokeCount"));
            String line;
            while ((line = reader.readLine()) != null) {
                String[] cells = line.split(",", -1);
                assertEquals("source columns", 27, cells.length);
                int tick = Integer.parseInt(cells[0]);
                assertTrue(tick >= 0 && tick <= LAST_TICK);
                assertEquals("source satellite unit", "satelliteunit1", cells[3]);
                assertNull("duplicate source tick " + tick, frames[tick]);
                frames[tick] = new Observation(cells);
            }
        }
        for (int tick = 0; tick <= LAST_TICK; tick++) {
            assertNotNull("missing source tick " + tick, frames[tick]);
        }
        return frames;
    }

    private static final class Observation {
        final float x;
        final float y;
        final float displayX;
        final float displayY;
        final float laserAlpha;
        final boolean active;
        final boolean attached;
        final boolean tickerRunning;
        final int nestedFrame;
        final int deleteCount;

        Observation(String[] cells) {
            x = Float.parseFloat(cells[8]);
            y = Float.parseFloat(cells[9]);
            displayX = Float.parseFloat(cells[23]);
            displayY = Float.parseFloat(cells[24]);
            laserAlpha = cells[11].isEmpty() ? 0f : Float.parseFloat(cells[11]);
            active = !cells[12].isEmpty();
            deleteCount = Integer.parseInt(cells[15]);
            tickerRunning = Boolean.parseBoolean(cells[16]);
            attached = Boolean.parseBoolean(cells[19]);
            nestedFrame = Integer.parseInt(cells[25]);
        }
    }

    private static void advance(WorldDominationGame app) throws Exception {
        Method update = WorldDominationGame.class.getDeclaredMethod("fixedUpdate", float.class);
        update.setAccessible(true);
        update.invoke(app, 1f / 24f);
    }

    private static void invoke(WorldDominationGame app, String name) throws Exception {
        Method method = WorldDominationGame.class.getDeclaredMethod(name);
        method.setAccessible(true);
        method.invoke(app);
    }

    private static Field field(String name) throws Exception {
        Field result = WorldDominationGame.class.getDeclaredField(name);
        result.setAccessible(true);
        return result;
    }

    /** Records the real native boundary without replacing the production gain or factory. */
    private static final class RecordedMusic implements Music {
        final Music delegate;
        OnCompletionListener listener;
        float pan, volume, startedPan, startedVolume;
        int plays, panWrites, disposals;
        RecordedMusic(Music delegate) { assertNotNull(delegate); this.delegate = delegate; }
        @Override public void play() {
            plays++; startedPan = pan; startedVolume = volume; delegate.play();
        }
        @Override public void pause() { delegate.pause(); }
        @Override public void stop() { delegate.stop(); }
        @Override public boolean isPlaying() { return delegate.isPlaying(); }
        @Override public void setLooping(boolean value) { delegate.setLooping(value); }
        @Override public boolean isLooping() { return delegate.isLooping(); }
        @Override public void setVolume(float value) { volume = value; delegate.setVolume(value); }
        @Override public float getVolume() { return delegate.getVolume(); }
        @Override public void setPan(float value, float gain) {
            panWrites++; pan = value; volume = gain; delegate.setPan(value, gain);
        }
        @Override public void setPosition(float value) { delegate.setPosition(value); }
        @Override public float getPosition() { return delegate.getPosition(); }
        @Override public void dispose() { disposals++; delegate.dispose(); }
        @Override public void setOnCompletionListener(OnCompletionListener value) {
            listener = value;
            delegate.setOnCompletionListener(value == null ? null : ignored -> value.onCompletion(this));
        }
    }
}
