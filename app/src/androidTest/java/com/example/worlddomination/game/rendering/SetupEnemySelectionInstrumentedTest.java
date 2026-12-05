package com.example.worlddomination.game.rendering;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import com.example.worlddomination.testing.GameActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.audio.Music;
import com.badlogic.gdx.audio.Sound;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.PixmapIO;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.utils.ScreenUtils;
import com.badlogic.gdx.utils.viewport.Viewport;
import com.example.worlddomination.MainActivity;
import com.example.worlddomination.game.WorldDominationGame;
import com.example.worlddomination.game.assets.OriginalFlashAnimationAssets;
import com.example.worlddomination.game.assets.OriginalUiAssets;
import com.example.worlddomination.game.audio.OriginalAudio;
import com.example.worlddomination.game.persistence.GameSaveCodec;
import com.example.worlddomination.game.persistence.GameSaveStore;
import com.example.worlddomination.game.simulation.GameSetup;
import com.example.worlddomination.game.simulation.GameState;
import com.example.worlddomination.game.ui.ConfirmTurnAnimation;
import com.example.worlddomination.game.ui.GameSettingsMenu;
import com.example.worlddomination.game.ui.LeaderMonitorStartup;
import com.example.worlddomination.game.ui.SetupScreenLayout;
import com.example.worlddomination.platform.persistence.AndroidGameSaveStore;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.io.File;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.IntBinaryOperator;
import static com.example.worlddomination.game.rendering.SettingsSaveLoadInstrumentedTest.createStoreDirectory;
import static com.example.worlddomination.game.rendering.SettingsSaveLoadInstrumentedTest.openSettings;
import static com.example.worlddomination.game.rendering.SettingsSaveLoadInstrumentedTest.removeStoreDirectory;
import static com.example.worlddomination.game.rendering.SettingsSaveLoadInstrumentedTest.render;
import static org.junit.Assert.*;

/** Actual setup drawing and viewport-routed carousel/upper-slot touches. */
@RunWith(AndroidJUnit4.class)
public final class SetupEnemySelectionInstrumentedTest {
    private static final int MONITOR_GRID = 8;
    private static final double MAX_MONITOR_ERROR = 20.0;

    @Test public void oneRivalPlaysTwoMonitorsThenStartupWithoutRepeatingAfterLoad() throws Exception {
        assertMatchStartupAudio(1, Arrays.asList("21:MONITOR_NOISE", "33:MONITOR_NOISE", "45:STARTUP"), true);
    }

    @Test public void fourRivalsPlayFiveMonitorsThenStartup() throws Exception {
        assertMatchStartupAudio(4, Arrays.asList("21:MONITOR_NOISE", "33:MONITOR_NOISE", "45:MONITOR_NOISE",
                "57:MONITOR_NOISE", "69:MONITOR_NOISE", "81:STARTUP"), false);
    }

    @Test public void realHudTapsArmOnceAndValidConfirmSettlesStartupAndResolvesOrders() throws Exception {
        SourceBattleCleanupInstrumentedTest.runInGame(app -> {
            SetupScreenLayout setup = selectStartupRivals(app, 4);
            tap(app, setup.startButton);
            GameState state = (GameState) field("game").get(app);
            assertNotNull(state);
            Rectangle[] cards = (Rectangle[]) field("portraitCards").get(app);
            int[][] live = new int[cards.length][];
            try (Frame initial = frame(app)) {
                for (int slot = 0; slot < cards.length; slot++) live[slot] = monitorGrid(initial, app, cards[slot]);
            }

            LeaderMonitorStartup monitors = (LeaderMonitorStartup) field("leaderMonitorStartup").get(app);
            ConfirmTurnAnimation confirm = (ConfirmTurnAnimation) field("confirmTurnAnimation").get(app);
            Rectangle confirmButton = (Rectangle) field("confirmButton").get(app);
            Method fixedUpdate = WorldDominationGame.class.getDeclaredMethod("fixedUpdate", float.class);
            fixedUpdate.setAccessible(true);
            Map<OriginalAudio.Cue, Sound> sounds = loadedSounds((OriginalAudio) field("audio").get(app));
            Map<OriginalAudio.Cue, Sound> originals = new EnumMap<>(OriginalAudio.Cue.class);
            List<String> cues = new ArrayList<>();
            int[] tick = {0};
            int[] settled = {-1, -1, -1, -1};
            try {
                for (OriginalAudio.Cue cue : new OriginalAudio.Cue[]{OriginalAudio.Cue.MONITOR_NOISE, OriginalAudio.Cue.STARTUP}) {
                    Sound recorder = (Sound) Proxy.newProxyInstance(Sound.class.getClassLoader(),
                            new Class<?>[]{Sound.class}, (proxy, method, args) -> {
                                if (!method.getName().equals("play")) return null;
                                cues.add(tick[0] + ":" + cue.name());
                                return (long) cues.size();
                            });
                    originals.put(cue, sounds.put(cue, recorder));
                }

                assertEquals(ConfirmTurnAnimation.CLOSED_FRAME, confirm.getFrame());
                tap(app, confirmButton);
                assertFalse(confirm.isPending());
                assertArrayEquals("Closed Confirm leaves the HUD timer unarmed", settled, monitorTiles(monitors));
                assertEquals(0, state.getQueuedActionCount());
                assertEquals(0, state.getTurn());

                advanceTo(app, fixedUpdate, tick, 1);
                assertArrayEquals(settled, monitorTiles(monitors));
                Rectangle[] rows = (Rectangle[]) field("navRows").get(app);
                tap(app, rows[GameState.Action.RESOURCES.ordinal()]);
                assertEquals(GameState.Action.RESOURCES, state.getSelectedAction());
                assertArrayEquals("Resources opens the static sequence on the input tick",
                        new int[]{0, 0, 1, 2}, monitorTiles(monitors));
                tap(app, (Rectangle) field("modalAccept").get(app));
                assertEquals(GameState.Action.RESOURCES, state.getQueuedAction(0));

                advanceTo(app, fixedUpdate, tick, 5);
                int[] inProgress = monitorTiles(monitors);
                Rectangle[] tubes = (Rectangle[]) field("actionSlots").get(app);
                tap(app, tubes[1]);
                assertEquals(GameState.Action.SKIP, state.getSelectedAction());
                assertArrayEquals("Another valid action does not reset the running monitor frames",
                        inProgress, monitorTiles(monitors));
                Rectangle overlay = SourceActionMenuRenderer.fit((Rectangle) field("modal").get(app), new Rectangle());
                // The authored Skip dialog's Accept button is centered at (307, 258) in the 365 x 275 source panel.
                tap(app, new Rectangle(overlay.x + 307f * overlay.width / 365f - 1f,
                        overlay.y + overlay.height * (1f - 258f / 275f) - 1f, 2f, 2f));
                assertEquals(GameState.Action.SKIP, state.getQueuedAction(1));
                assertEquals(2, state.getQueuedActionCount());

                advanceTo(app, fixedUpdate, tick, 12);
                assertTrue("No monitor cue before the first input-started interval", cues.isEmpty());
                advanceTo(app, fixedUpdate, tick, 13);
                List<String> firstCue = Arrays.asList("13:MONITOR_NOISE");
                assertEquals("The first noise is twelve ticks after Resources", firstCue, cues);
                advanceTo(app, fixedUpdate, tick, 17);
                assertEquals(ConfirmTurnAnimation.OPEN_FRAME, confirm.getFrame());
                for (int tile : monitorTiles(monitors)) assertTrue("Each monitor is still running", tile >= 0);

                tap(app, confirmButton);
                assertTrue("Two real orders make the open Confirm hatch close", confirm.isPending());
                assertEquals("Confirm starts before canonical resolution", 0, state.getTurn());
                assertEquals(2, state.getQueuedActionCount());
                assertArrayEquals("Confirm settles all four monitors on the touch", settled, monitorTiles(monitors));
                try (Frame afterConfirm = frame(app)) {
                    for (int slot = 0; slot < cards.length; slot++) {
                        assertArrayEquals("Confirm restores the live portrait in slot " + (slot + 1),
                                live[slot], monitorGrid(afterConfirm, app, cards[slot]));
                    }
                }

                advanceTo(app, fixedUpdate, tick, 100);
                assertEquals("Confirm suppresses remaining television noise and startup", firstCue, cues);
                assertEquals("Only one turn resolves", 1, state.getTurn());
                assertEquals(0, state.getQueuedActionCount());
                assertEquals(Arrays.asList(GameState.Action.RESOURCES, GameState.Action.SKIP),
                        state.getHuman().getLastTurnActions());
            } finally {
                for (Map.Entry<OriginalAudio.Cue, Sound> original : originals.entrySet()) {
                    if (original.getValue() == null) sounds.remove(original.getKey());
                    else sounds.put(original.getKey(), original.getValue());
                }
            }
        });
    }

    private static void advanceTo(WorldDominationGame app, Method update, int[] tick, int target) throws Exception {
        while (tick[0] < target) {
            tick[0]++;
            update.invoke(app, 1f / 24f);
        }
    }

    private static int[] monitorTiles(LeaderMonitorStartup monitors) {
        return new int[]{monitors.staticTile(0), monitors.staticTile(1), monitors.staticTile(2), monitors.staticTile(3)};
    }

    @Test public void freshFourRivalMonitorsMatchIndependentPhoneFrames() throws Exception {
        SourceBattleCleanupInstrumentedTest.runInGame(app -> {
            SetupScreenLayout setup = selectStartupRivals(app, 4);
            tap(app, setup.startButton);
            assertNotNull(field("game").get(app));

            Rectangle[] cards = (Rectangle[]) field("portraitCards").get(app);
            Method fixedUpdate = WorldDominationGame.class.getDeclaredMethod("fixedUpdate", float.class);
            fixedUpdate.setAccessible(true);
            int[] targets = {8, 9, 33, 44, 45, 57, 69};
            int[] settledCounts = {4, 0, 1, 1, 2, 3, 4};
            int[][] livePortraits = new int[cards.length][];
            int tick = 0;
            for (int index = 0; index < targets.length; index++) {
                while (tick < targets[index]) {
                    fixedUpdate.invoke(app, 1f / 24f);
                    tick++;
                }
                String suffix = tick < 10 ? "0" + tick : Integer.toString(tick);
                Bitmap oracle;
                try (InputStream stream = InstrumentationRegistry.getInstrumentation().getContext().getAssets()
                        .open("leader-monitor/4-rival-phone-portraits-t" + suffix + ".png")) {
                    oracle = BitmapFactory.decodeStream(stream);
                }
                assertNotNull("Independent phone capture t" + suffix, oracle);
                int[] bars = null;
                try (Frame actual = frame(app)) {
                    actual.save("leader-monitor-startup-t" + suffix + ".png");
                    for (int slot = 0; slot < cards.length; slot++) {
                        String location = "Tick " + tick + ", monitor " + (slot + 1);
                        // The phone crop comes from a separate, 1194 x 552 Android-sized source capture.
                        int[] source = interiorGrid(oracle::getPixel, 72 + 112 * slot, 7, 57, 61);
                        int[] observed = monitorGrid(actual, app, cards[slot]);
                        if (slot < settledCounts[index]) {
                            // The pre-existing Android face crop is slightly wider than the stage crop.
                            double error = rgbError(meanRgb(source), meanRgb(observed));
                            assertTrue(location + " face color error " + error, error < MAX_MONITOR_ERROR);
                            if (tick == 8) livePortraits[slot] = observed;
                            else assertArrayEquals(location + " returns to its initial live portrait",
                                    livePortraits[slot], observed);
                        } else {
                            double error = rgbError(source, observed);
                            assertTrue(location + " static or test-bar error " + error, error < MAX_MONITOR_ERROR);
                            if (tick == 9) {
                                double alwaysLiveError = rgbError(source, livePortraits[slot]);
                                assertTrue(location + " rejects an always-live monitor " + alwaysLiveError,
                                        alwaysLiveError > MAX_MONITOR_ERROR + 8.0);
                            }
                            if (tick == 44 && slot == 3) bars = source;
                        }
                    }
                } finally {
                    oracle.recycle();
                }
                if (bars != null) assertMissingMonitorDiffers(app, cards[3], bars);
            }
        });
    }

    private static int[] monitorGrid(Frame frame, WorldDominationGame app, Rectangle card) throws Exception {
        // Normalize the 61 x 65 stage crop inside the registered portrait well before sampling it.
        float height = Math.min(card.height - 6f, (card.width - 10f) * 65f / 61f);
        float width = height * 61f / 65f;
        Rectangle portrait = new Rectangle(card.x + (card.width - width) / 2f,
                card.y + (card.height - height) / 2f, width, height);
        int[] bounds = screenBounds(app, portrait);
        return interiorGrid((x, y) -> frame.pixels.getPixel(x, y) >>> 8,
                bounds[0], bounds[1], bounds[2] - bounds[0], bounds[3] - bounds[1]);
    }

    private static int[] interiorGrid(IntBinaryOperator pixel, int x, int y, int width, int height) {
        int[] grid = new int[MONITOR_GRID * MONITOR_GRID * 3];
        int index = 0;
        for (int row = 0; row < MONITOR_GRID; row++) {
            int top = sampleEdge(y, height, row), bottom = sampleEdge(y, height, row + 1);
            for (int col = 0; col < MONITOR_GRID; col++) {
                int left = sampleEdge(x, width, col), right = sampleEdge(x, width, col + 1);
                int count = (right - left) * (bottom - top);
                assertTrue("Interior sample is nonempty", count > 0);
                int red = 0, green = 0, blue = 0;
                for (int py = top; py < bottom; py++) {
                    for (int px = left; px < right; px++) {
                        int rgb = pixel.applyAsInt(px, py);
                        red += (rgb >>> 16) & 255;
                        green += (rgb >>> 8) & 255;
                        blue += rgb & 255;
                    }
                }
                grid[index++] = red / count;
                grid[index++] = green / count;
                grid[index++] = blue / count;
            }
        }
        return grid;
    }

    private static int sampleEdge(int start, int length, int edge) {
        return start + Math.round(length * (.15f + .70f * edge / MONITOR_GRID));
    }

    private static int[] meanRgb(int[] grid) {
        int[] rgb = new int[3];
        for (int i = 0; i < grid.length; i++) rgb[i % 3] += grid[i];
        for (int i = 0; i < rgb.length; i++) rgb[i] /= grid.length / 3;
        return rgb;
    }

    private static double rgbError(int[] reference, int[] actual) {
        int total = 0;
        for (int i = 0; i < reference.length; i++) total += Math.abs(reference[i] - actual[i]);
        return (double) total / reference.length;
    }

    private static void assertMissingMonitorDiffers(WorldDominationGame app, Rectangle card, int[] bars) throws Exception {
        OriginalUiAssets assets = (OriginalUiAssets) field("uiAssets").get(app);
        Field atlas = OriginalUiAssets.class.getDeclaredField("monitorStatic");
        atlas.setAccessible(true);
        TextureRegion[][] slots = (TextureRegion[][]) atlas.get(assets);
        TextureRegion[] original = slots[3];
        Pixmap pixels = new Pixmap(61, 65, Pixmap.Format.RGBA8888);
        Texture clear;
        try {
            pixels.setColor(0f, 0f, 0f, 0f);
            pixels.fill();
            clear = new Texture(pixels);
        } finally {
            pixels.dispose();
        }
        try {
            slots[3] = new TextureRegion[original.length];
            Arrays.fill(slots[3], new TextureRegion(clear));
            try (Frame missing = frame(app)) {
                missing.save("leader-monitor-startup-t44-missing-layer.png");
                double error = rgbError(bars, monitorGrid(missing, app, card));
                assertTrue("Tick 44 rejects missing fourth-monitor test bars " + error,
                        error > MAX_MONITOR_ERROR + 8.0);
            }
        } finally {
            slots[3] = original;
            clear.dispose();
        }
    }

    private static SetupScreenLayout selectStartupRivals(WorldDominationGame app, int rivalCount) throws Exception {
        render(app);
        assertNull(field("game").get(app));
        SetupScreenLayout layout = (SetupScreenLayout) field("setupLayout").get(app);
        GameSetup setup = (GameSetup) field("setup").get(app);
        for (int rival = 0; rival < rivalCount; rival++) tap(app, layout.leaderCards[rival]);
        assertEquals(rivalCount, setup.getSelectedOpponentIds().size());
        return layout;
    }

    private static void assertMatchStartupAudio(int rivalCount, List<String> expected, boolean reload) throws Exception {
        // The fixture preloads the artwork on GL and leaves the live setup without creating a match.
        SourceBattleCleanupInstrumentedTest.runInGame(app -> {
            SetupScreenLayout layout = selectStartupRivals(app, rivalCount);
            OriginalAudio audio = (OriginalAudio) field("audio").get(app);
            Map<OriginalAudio.Cue, Sound> sounds = loadedSounds(audio);
            Map<OriginalAudio.Cue, Sound> originals = new EnumMap<>(OriginalAudio.Cue.class);
            List<String> played = new ArrayList<>();
            int[] tick = {0};
            try {
                for (OriginalAudio.Cue cue : OriginalAudio.Cue.values()) {
                    // Also provision the new monitor cue if the production sound cache loads it lazily.
                    if (!sounds.containsKey(cue) && !cue.name().equals("MONITOR_NOISE")) continue;
                    originals.put(cue, sounds.put(cue, (Sound) Proxy.newProxyInstance(Sound.class.getClassLoader(),
                            new Class<?>[]{Sound.class}, (proxy, method, args) -> {
                                if (method.getName().equals("loop")) {
                                    throw new AssertionError("Unexpected startup loop for " + cue);
                                }
                                if (!method.getName().equals("play")) return null;
                                assertEquals("Gain, pitch, and pan reach the sound backend", 3, args.length);
                                assertTrue("Positive gain for " + cue, (Float) args[0] > 0f);
                                played.add(tick[0] + ":" + cue.name());
                                return (long) played.size();
                            })));
                }

                tap(app, layout.startButton);
                GameState started = (GameState) field("game").get(app);
                assertNotNull("The Setup Start touch creates the match", started);
                GameState.PlayerState[] nations = started.getPlayers();
                for (int player = 0; player < nations.length; player++) {
                    assertEquals("Occupied nation " + player, player <= rivalCount, nations[player].alive);
                }
                byte[] checkpoint = GameSaveCodec.encode(started);
                render(app);
                assertTrue("Setup Start and the first zero-time draw are silent: " + played, played.isEmpty());
                Method fixedUpdate = WorldDominationGame.class.getDeclaredMethod("fixedUpdate", float.class);
                fixedUpdate.setAccessible(true);
                advanceStartupTicks(app, fixedUpdate, tick);
                assertEquals("Source monitor sounds and startup use exact elapsed match ticks", expected, played);
                assertSame("Presentation keeps the active match", started, field("game").get(app));
                assertArrayEquals("Startup presentation leaves the canonical checkpoint alone",
                        checkpoint, GameSaveCodec.encode(started));
                if (reload) assertNoStartupAudioAfterLoad(app, fixedUpdate, tick, played, checkpoint);
            } finally {
                for (Map.Entry<OriginalAudio.Cue, Sound> original : originals.entrySet()) {
                    if (original.getValue() == null) sounds.remove(original.getKey());
                    else sounds.put(original.getKey(), original.getValue());
                }
            }
        });
    }

    private static void advanceStartupTicks(WorldDominationGame app, Method fixedUpdate, int[] tick) throws Exception {
        // Drive the same 24 Hz update as render, with no elapsed time on the drawing frames.
        for (tick[0] = 1; tick[0] <= 105; tick[0]++) {
            fixedUpdate.invoke(app, 1f / 24f);
            render(app);
        }
    }

    private static void assertNoStartupAudioAfterLoad(WorldDominationGame app, Method fixedUpdate,
                                                      int[] tick, List<String> played, byte[] checkpoint) throws Exception {
        File directory = createStoreDirectory();
        GameSaveStore previous = (GameSaveStore) field("gameSaveStore").get(app);
        try {
            GameSaveStore store = AndroidGameSaveStore.create(directory);
            app.setGameSaveStore(store);
            GameSettingsMenu menu = openSettings(app);
            tap(app, menu.save);
            assertTrue("Saved the real match into the isolated slot", store.hasSave(1));
            assertArrayEquals(checkpoint, GameSaveCodec.encode(store.load(1)));
            tap(app, menu.load);
            assertTrue(menu.isConfirmingLoad());

            played.clear();
            tick[0] = 0;
            Object before = field("game").get(app);
            tap(app, menu.confirm);
            GameState restored = (GameState) field("game").get(app);
            assertNotSame("Load replaces the running match", before, restored);
            assertEquals("Loaded turn 0.", menu.getStatus());
            tap(app, menu.close);
            assertFalse(menu.isOpen());
            advanceStartupTicks(app, fixedUpdate, tick);
            assertEquals("Only the normal load confirmation plays", Arrays.asList("0:ACTION_ACCEPT"), played);
            GameState expected = GameSaveCodec.decode(checkpoint);
            expected.cancelSelection();
            assertArrayEquals("Presentation leaves the restored checkpoint alone",
                    GameSaveCodec.encode(expected), GameSaveCodec.encode(restored));
        } finally {
            app.setGameSaveStore(previous);
            removeStoreDirectory(directory);
        }
    }

    @Test public void setupSwitchTogglesThemeAndTouchesPlayOriginalCues() throws Exception {
        try (GameActivityScenario scenario = GameActivityScenario.launch(MainActivity.class)) {
            CountDownLatch done = new CountDownLatch(1);
            AtomicReference<Throwable> failure = new AtomicReference<>();
            scenario.onActivity(activity -> Gdx.app.postRunnable(() -> {
                try {
                    WorldDominationGame app = (WorldDominationGame) Gdx.app.getApplicationListener();
                    awaitSetup(app);
                    GameSetup setup = new GameSetup(0L);
                    field("setup").set(app, setup);
                    SetupScreenLayout layout = (SetupScreenLayout) field("setupLayout").get(app);
                    OriginalAudio audio = (OriginalAudio) field("audio").get(app);
                    assertTrue(audio.isMusicEnabled());
                    assertTrue(theme(audio).isPlaying());

                    try (Frame enabled = frame(app)) {
                        tap(app, layout.musicSwitch);
                        assertFalse(audio.isMusicEnabled());
                        assertNull(theme(audio));
                        assertTrue(audio.isSoundEnabled());
                        assertFalse(audio.isOutputMuted());
                        try (Frame disabled = frame(app)) {
                            assertTrue("The switch moves to the authored OFF frame",
                                    difference(enabled, disabled, app, layout.musicSwitch) > 1d);
                            disabled.save("source-setup-music-off.png");
                        }
                        tap(app, layout.musicSwitch);
                        assertTrue(audio.isMusicEnabled());
                        assertTrue(theme(audio).isPlaying());
                        try (Frame restored = frame(app)) {
                            assertEquals("The next tap restores the authored switch frame",
                                    0d, difference(enabled, restored, app, layout.musicSwitch), 0d);
                            restored.save("source-setup-music-on.png");
                        }
                    }

                    List<OriginalAudio.Cue> played = new ArrayList<>();
                    Map<OriginalAudio.Cue, Sound> sounds = loadedSounds(audio);
                    OriginalAudio.Cue[] cues = {OriginalAudio.Cue.ACTION_SWITCH,
                            OriginalAudio.Cue.ACTION_ACCEPT, OriginalAudio.Cue.STOCK_SELECT};
                    Sound[] originals = new Sound[cues.length];
                    try {
                        for (int i = 0; i < cues.length; i++) {
                            OriginalAudio.Cue cue = cues[i];
                            Sound original = sounds.get(cue);
                            assertNotNull("Loaded Android sound " + cue, original);
                            originals[i] = original;
                            sounds.put(cue, (Sound) Proxy.newProxyInstance(Sound.class.getClassLoader(),
                                    new Class<?>[]{Sound.class}, (proxy, method, args) -> {
                                        Object result = method.invoke(original, args);
                                        if (method.getName().equals("play")) {
                                            assertTrue("Positive gain sent to Android", (Float) args[0] > 0f);
                                            assertTrue("Android accepted " + cue, (Long) result >= 0L);
                                            played.add(cue);
                                        }
                                        return result;
                                    }));
                        }
                        tap(app, layout.difficultyButtons[2]);
                        tap(app, layout.leaderCards[0]);
                        tap(app, layout.opponentSlots[0]);
                        assertEquals(Arrays.asList(cues), played);
                        assertEquals(2, setup.getDifficulty());
                        assertTrue(setup.getSelectedOpponentIds().isEmpty());
                    } finally {
                        for (int i = 0; i < originals.length; i++) {
                            if (originals[i] != null) sounds.put(cues[i], originals[i]);
                        }
                    }
                } catch (Throwable error) { failure.set(error); }
                finally { done.countDown(); }
            }));
            assertTrue("Setup audio test timed out", done.await(90, TimeUnit.SECONDS));
            if (failure.get() != null) throw new AssertionError("Source setup audio", failure.get());
        }
    }

    @Test public void selectedRivalsDimOnlyTheirCardsAndUpperIconsRemoveThem() throws Exception {
        try (GameActivityScenario scenario = GameActivityScenario.launch(MainActivity.class)) {
            CountDownLatch done = new CountDownLatch(1);
            AtomicReference<Throwable> failure = new AtomicReference<>();
            scenario.onActivity(activity -> Gdx.app.postRunnable(() -> {
                try {
                    WorldDominationGame app = (WorldDominationGame) Gdx.app.getApplicationListener();
                    OriginalFlashAnimationAssets artwork = awaitSetup(app);
                    assertNotNull("Original red removal shape must load", artwork.getShape(
                            OriginalFlashAnimationAssets.SETUP_REMOVE_LEADER_SHAPE_ID));
                    GameSetup setup = new GameSetup(0L);
                    field("setup").set(app, setup);
                    field("game").set(app, null);
                    field("setupLeaderListStart").setInt(app, 0);
                    field("modalOpen").setBoolean(app, false);
                    SetupScreenLayout layout = (SetupScreenLayout) field("setupLayout").get(app);

                    try (Frame baseline = frame(app)) {
                        tap(app, layout.leaderCards[0]);
                        tap(app, layout.leaderCards[4]);
                        assertEquals(Arrays.asList(0, 4), setup.getSelectedOpponentIds());
                        try (Frame selected = frame(app)) {
                            assertTrue("First chosen portrait should be visibly dimmer",
                                    difference(baseline, selected, app, layout.leaderCards[0]) > 10);
                            assertTrue("First chosen portrait should lose substantial brightness",
                                    luminance(selected, app, layout.leaderCards[0])
                                            < luminance(baseline, app, layout.leaderCards[0]) * 0.8);
                            assertTrue("Second chosen portrait should be visibly dimmer",
                                    difference(baseline, selected, app, layout.leaderCards[4]) > 10);
                            assertTrue("Second chosen portrait should lose substantial brightness",
                                    luminance(selected, app, layout.leaderCards[4])
                                            < luminance(baseline, app, layout.leaderCards[4]) * 0.8);
                            assertTrue("Unselected portrait must remain unchanged",
                                    difference(baseline, selected, app, layout.leaderCards[1]) < 2);
                            for (int slot = 0; slot < 2; slot++) {
                                int before = redPixels(baseline, app, layout.opponentRemoveIcons[slot]);
                                int after = redPixels(selected, app, layout.opponentRemoveIcons[slot]);
                                assertTrue("Original red X must appear on occupied slot " + slot,
                                        after > before + 3);
                            }
                            selected.save("source-enemies-selected.png");
                        }
                        tap(app, layout.leaderCards[0]);
                        tap(app, layout.leaderCards[4]);
                        assertEquals("A second carousel tap must not remove a rival",
                                Arrays.asList(0, 4), setup.getSelectedOpponentIds());
                        tap(app, layout.opponentRemoveIcons[0]);
                        assertEquals("Remaining rival shifts to the first upper slot",
                                Arrays.asList(4), setup.getSelectedOpponentIds());
                        try (Frame removed = frame(app)) {
                            assertTrue("Removed carousel portrait returns to baseline",
                                    difference(baseline, removed, app, layout.leaderCards[0]) < 2);
                            assertTrue("Remaining portrait stays dimmed",
                                    difference(baseline, removed, app, layout.leaderCards[4]) > 10);
                            removed.save("source-enemy-removed.png");
                        }
                        tap(app, layout.opponentRemoveIcons[0]);
                        assertTrue(setup.getSelectedOpponentIds().isEmpty());
                        try (Frame restored = frame(app)) {
                            assertTrue("Both restored portrait images match their baseline",
                                    difference(baseline, restored, app, layout.leaderCards[0]) < 2
                                            && difference(baseline, restored, app, layout.leaderCards[4]) < 2);
                        }
                    }

                    // Route actual pointer coordinates through both requested world sizes.
                    Viewport viewport = (Viewport) field("viewport").get(app);
                    float oldWidth = viewport.getWorldWidth(), oldHeight = viewport.getWorldHeight();
                    try {
                        for (float[] size : new float[][]{{800,600},{1194,552}}) {
                            viewport.setWorldSize(size[0], size[1]);
                            viewport.apply();
                            layout.update(size[0], size[1], 0, 0, 0, 0);
                            for (int removedIndex = 0; removedIndex < 4; removedIndex++) {
                                for (int i = 0; i < 4; i++) {
                                    tap(app, layout.leaderCards[i]);
                                    assertEquals(i + 1, setup.getSelectedOpponentIds().size());
                                }
                                java.util.List<Integer> expected = new java.util.ArrayList<>(
                                        setup.getSelectedOpponentIds());
                                expected.remove(removedIndex);
                                tap(app, layout.opponentRemoveIcons[removedIndex]);
                                assertEquals("actual icon hit compacts selection", expected,
                                        setup.getSelectedOpponentIds());
                                while (!setup.getSelectedOpponentIds().isEmpty())
                                    tap(app, layout.opponentRemoveIcons[0]);
                                assertTrue(setup.getSelectedOpponentIds().isEmpty());
                            }
                        }
                    } finally {
                        viewport.setWorldSize(oldWidth, oldHeight);
                        viewport.apply();
                        layout.update(oldWidth, oldHeight, 0, 0, 0, 0);
                    }

                    tap(app, layout.leaderPrevious);
                    assertEquals("Previous wraps to the final source leader", 18,
                            field("setupLeaderListStart").getInt(app));
                    try (Frame lastBaseline = frame(app)) {
                        tap(app, layout.leaderCards[0]);
                        assertEquals(Arrays.asList(18), setup.getSelectedOpponentIds());
                        try (Frame lastSelected = frame(app)) {
                            assertTrue("Wrapped source portrait should dim",
                                    difference(lastBaseline, lastSelected, app, layout.leaderCards[0]) > 10);
                            assertTrue("Wrapped source portrait should lose substantial brightness",
                                    luminance(lastSelected, app, layout.leaderCards[0])
                                            < luminance(lastBaseline, app, layout.leaderCards[0]) * 0.8);
                            lastSelected.save("source-last-enemy-selected.png");
                        }
                        tap(app, layout.opponentRemoveIcons[0]);
                        assertTrue(setup.getSelectedOpponentIds().isEmpty());
                        try (Frame lastRemoved = frame(app)) {
                            assertTrue("Wrapped source portrait returns to baseline",
                                    difference(lastBaseline, lastRemoved, app, layout.leaderCards[0]) < 2);
                        }
                    }
                    assertNull("Setup interaction must not instantiate a match", field("game").get(app));
                    assertEquals("Rendering must leave the sprite batch white", Color.WHITE,
                            ((SpriteBatch) field("batch").get(app)).getColor());
                    assertEquals("No GL errors after setup rendering", GL20.GL_NO_ERROR,
                            Gdx.gl.glGetError());
                } catch (Throwable error) { failure.set(error); }
                finally { done.countDown(); }
            }));
            assertTrue("Enemy selection Android test timed out", done.await(90, TimeUnit.SECONDS));
            if (failure.get() != null) throw new AssertionError("Source enemy selection", failure.get());
        }
    }

    private static OriginalFlashAnimationAssets awaitSetup(WorldDominationGame app) throws Exception {
        invoke(app, "startFlashAssetLoading");
        OriginalFlashAnimationAssets artwork =
                (OriginalFlashAnimationAssets) field("flashAnimationAssets").get(app);
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(30);
        while (!artwork.areSetupPortraitsLoaded() && System.nanoTime() < deadline) {
            artwork.update();
            Thread.sleep(10);
        }
        assertTrue("Original setup portraits must load", artwork.areSetupPortraitsLoaded());
        Object splash = field("splashState").get(app);
        splash.getClass().getMethod("dismiss").invoke(splash);
        return artwork;
    }

    private static Music theme(OriginalAudio audio) throws Exception {
        Field field = OriginalAudio.class.getDeclaredField("theme");
        field.setAccessible(true);
        return (Music) field.get(audio);
    }

    @SuppressWarnings("unchecked")
    private static Map<OriginalAudio.Cue, Sound> loadedSounds(OriginalAudio audio) throws Exception {
        Field field = OriginalAudio.class.getDeclaredField("sounds");
        field.setAccessible(true);
        return (Map<OriginalAudio.Cue, Sound>) field.get(audio);
    }

    private static Field field(String name) throws Exception {
        Field result = WorldDominationGame.class.getDeclaredField(name);
        result.setAccessible(true);
        return result;
    }

    private static void invoke(WorldDominationGame app, String name) throws Exception {
        Method method = WorldDominationGame.class.getDeclaredMethod(name);
        method.setAccessible(true);
        method.invoke(app);
    }

    private static void tap(WorldDominationGame app, Rectangle bounds) throws Exception {
        Vector2 point = ((Viewport) field("viewport").get(app)).project(new Vector2(
                bounds.x + bounds.width / 2f, bounds.y + bounds.height / 2f));
        int x = Math.round(point.x), y = Gdx.graphics.getHeight() - Math.round(point.y);
        app.touchDown(x, y, 0, 0);
        app.touchUp(x, y, 0, 0);
    }

    private static Frame frame(WorldDominationGame app) throws Exception {
        field("skipNextFrameDelta").setBoolean(app, true);
        app.render();
        int width = Gdx.graphics.getBackBufferWidth();
        int height = Gdx.graphics.getBackBufferHeight();
        Pixmap pixels = new Pixmap(width, height, Pixmap.Format.RGBA8888);
        pixels.getPixels().put(ScreenUtils.getFrameBufferPixels(0, 0, width, height, true));
        return new Frame(pixels);
    }

    private static int[] screenBounds(WorldDominationGame app, Rectangle bounds) throws Exception {
        Viewport viewport = (Viewport) field("viewport").get(app);
        Vector2 lower = viewport.project(new Vector2(bounds.x, bounds.y));
        Vector2 upper = viewport.project(new Vector2(bounds.x + bounds.width,
                bounds.y + bounds.height));
        return new int[]{Math.round(lower.x), Gdx.graphics.getHeight() - Math.round(upper.y),
                Math.round(upper.x), Gdx.graphics.getHeight() - Math.round(lower.y)};
    }

    private static double difference(Frame before, Frame after, WorldDominationGame app,
                                     Rectangle card) throws Exception {
        int[] area = screenBounds(app, card);
        int insetX = Math.max(2, (area[2] - area[0]) / 8);
        int insetY = Math.max(2, (area[3] - area[1]) / 8);
        long total = 0;
        int samples = 0;
        for (int y = area[1] + insetY; y < area[3] - insetY; y += 2) {
            for (int x = area[0] + insetX; x < area[2] - insetX; x += 2) {
                int a = before.pixels.getPixel(x, y), b = after.pixels.getPixel(x, y);
                total += Math.abs((a >>> 24) - (b >>> 24));
                total += Math.abs(((a >>> 16) & 255) - ((b >>> 16) & 255));
                total += Math.abs(((a >>> 8) & 255) - ((b >>> 8) & 255));
                samples += 3;
            }
        }
        assertTrue("Portrait image sampling area must be nonempty", samples > 0);
        return (double) total / samples;
    }

    private static int redPixels(Frame frame, WorldDominationGame app, Rectangle icon)
            throws Exception {
        int[] area = screenBounds(app, icon);
        int red = 0;
        for (int y = area[1]; y < area[3]; y++) {
            for (int x = area[0]; x < area[2]; x++) {
                int pixel = frame.pixels.getPixel(x, y);
                int r = pixel >>> 24, g = (pixel >>> 16) & 255, b = (pixel >>> 8) & 255;
                if (r > 90 && r > g * 1.5f && r > b * 1.3f) red++;
            }
        }
        return red;
    }

    private static double luminance(Frame frame, WorldDominationGame app, Rectangle card)
            throws Exception {
        int[] area = screenBounds(app, card);
        int insetX = Math.max(2, (area[2] - area[0]) / 8);
        int insetY = Math.max(2, (area[3] - area[1]) / 8);
        double total = 0;
        int samples = 0;
        for (int y = area[1] + insetY; y < area[3] - insetY; y += 2) {
            for (int x = area[0] + insetX; x < area[2] - insetX; x += 2) {
                int pixel = frame.pixels.getPixel(x, y);
                total += 0.2126 * (pixel >>> 24)
                        + 0.7152 * ((pixel >>> 16) & 255)
                        + 0.0722 * ((pixel >>> 8) & 255);
                samples++;
            }
        }
        assertTrue("Portrait brightness sampling area must be nonempty", samples > 0);
        return total / samples;
    }

    private static final class Frame implements AutoCloseable {
        final Pixmap pixels;
        Frame(Pixmap pixels) { this.pixels = pixels; }
        void save(String name) {
            File directory = InstrumentationRegistry.getInstrumentation().getTargetContext()
                    .getExternalFilesDir("beta-ui-evidence");
            assertNotNull(directory);
            PixmapIO.writePNG(Gdx.files.absolute(new File(directory, name).getAbsolutePath()), pixels);
        }
        @Override public void close() { pixels.dispose(); }
    }
}
