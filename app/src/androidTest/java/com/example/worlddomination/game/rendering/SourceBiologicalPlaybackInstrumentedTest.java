package com.example.worlddomination.game.rendering;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.audio.Sound;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.PixmapIO;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.glutils.FrameBuffer;
import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;
import com.badlogic.gdx.utils.ScreenUtils;
import com.badlogic.gdx.utils.viewport.Viewport;
import com.example.worlddomination.game.WorldDominationGame;
import com.example.worlddomination.game.audio.OriginalAudio;
import com.example.worlddomination.game.persistence.GameSaveCodec;
import com.example.worlddomination.game.simulation.CityState;
import com.example.worlddomination.game.simulation.GameSetup;
import com.example.worlddomination.game.simulation.GameState;
import com.example.worlddomination.game.simulation.WeaponId;
import com.example.worlddomination.game.simulation.ReferenceRandom;
import com.example.worlddomination.game.ui.BattlefieldCityLayout;
import com.example.worlddomination.game.ui.ScrollPaneState;
import com.example.worlddomination.game.ui.TurnActionDisplay;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.BufferedReader;
import java.io.File;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

/** Legal source turn 17, including source private RNG and biological callback timing. */
@RunWith(AndroidJUnit4.class)
public final class SourceBiologicalPlaybackInstrumentedTest {
    private static final int CITY = 7;
    private static final int LAST_TICK = 641;

    @Test public void originalParkedSubmarineInkSurvivesTheBattlefieldLayers() throws Exception {
        Bitmap source;
        try (InputStream stream = InstrumentationRegistry.getInstrumentation().getContext()
                .getAssets().open("source-parked-submarine-alpha.png")) {
            source = BitmapFactory.decodeStream(stream);
        }
        assertNotNull(source);
        try {
            SourceBattleCleanupInstrumentedTest.runInGame(app -> {
                GameSetup setup = new GameSetup(157L);
                setup.setDifficulty(0);
                for (int rival = 1; rival <= 4; rival++) assertTrue(setup.toggleOpponent(rival));
                GameState game = new GameState(setup);
                Method activate = WorldDominationGame.class.getDeclaredMethod("activateGame", GameState.class);
                activate.setAccessible(true);
                activate.invoke(app, game);
                field(WorldDominationGame.class, "skipNextFrameDelta").setBoolean(app, true);
                app.render();
                byte[] before = GameSaveCodec.encode(game);
                BattlefieldDisplayState display = (BattlefieldDisplayState)
                        field(WorldDominationGame.class, "battlefieldDisplay").get(app);
                SourceDisplayList<BattlefieldDisplayState.Item> clips = display.clips();
                List<SourceDisplayList.Entry<BattlefieldDisplayState.Item>> sites = new ArrayList<>();
                for (int i = 0; i < clips.size(); i++) {
                    SourceDisplayList.Entry<BattlefieldDisplayState.Item> entry = clips.entryAt(i);
                    if (entry.getValue().name.startsWith("sub_")) sites.add(entry);
                }
                assertEquals(10, sites.size());

                SpriteBatch worldBatch = (SpriteBatch) field(WorldDominationGame.class, "batch").get(app);
                int beforeVisibleFrame = worldBatch.totalRenderCalls;
                SourceBattleCleanupInstrumentedTest.capture(app, "source-parked-submarines.png");
                int visibleCalls = worldBatch.totalRenderCalls - beforeVisibleFrame;
                int width = Gdx.graphics.getBackBufferWidth();
                int height = Gdx.graphics.getBackBufferHeight();
                byte[] actual = ScreenUtils.getFrameBufferPixels(0, 0, width, height, true);
                for (SourceDisplayList.Entry<BattlefieldDisplayState.Item> site : sites) clips.remove(site);
                try {
                    int beforeHiddenFrame = worldBatch.totalRenderCalls;
                    SourceBattleCleanupInstrumentedTest.capture(app, "source-parked-submarines-hidden.png");
                    int hiddenCalls = worldBatch.totalRenderCalls - beforeHiddenFrame;
                    android.util.Log.i("WD2PARKED_HULL_BATCH", "visible=" + visibleCalls
                            + " hidden=" + hiddenCalls + " delta=" + (visibleCalls - hiddenCalls));
                    assertTrue("The parked sites should share a batch, added calls: "
                            + (visibleCalls - hiddenCalls), visibleCalls - hiddenCalls <= 4);
                    byte[] without = ScreenUtils.getFrameBufferPixels(0, 0, width, height, true);
                    assertFalse("Source hull ink survives normal terrain and city composition",
                            java.util.Arrays.equals(actual, without));
                } finally {
                    for (SourceDisplayList.Entry<BattlefieldDisplayState.Item> site : sites) {
                        clips.attach(site.getValue(), site.getDepth());
                    }
                }
                field(WorldDominationGame.class, "skipNextFrameDelta").setBoolean(app, true);
                app.render();
                assertArrayEquals("Only the parked hulls changed in the negative control", actual,
                        ScreenUtils.getFrameBufferPixels(0, 0, width, height, true));
                assertParkedRegistration(app, sites, source);
                assertArrayEquals("Parked hulls never mutate settled state or RNG",
                        before, GameSaveCodec.encode(game));
            });
        } finally {
            source.recycle();
        }
    }

    private static void assertParkedRegistration(WorldDominationGame app,
            List<SourceDisplayList.Entry<BattlefieldDisplayState.Item>> sites, Bitmap source) throws Exception {
        FlashBattleUnitRenderer renderer = (FlashBattleUnitRenderer)
                field(WorldDominationGame.class, "battleUnitRenderer").get(app);
        FrameBuffer buffer = new FrameBuffer(Pixmap.Format.RGBA8888, 800, 600, false);
        SpriteBatch batch = new SpriteBatch();
        try {
            batch.setProjectionMatrix(new Matrix4().setToOrtho2D(0, 0, 800, 600));
            batch.setBlendFunctionSeparate(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA,
                    GL20.GL_ONE, GL20.GL_ONE_MINUS_SRC_ALPHA);
            assertParkedAlpha(buffer, batch, renderer, sites, source);
        } finally {
            batch.dispose();
            buffer.dispose();
        }
    }

    private static void assertParkedAlpha(FrameBuffer buffer, SpriteBatch batch,
            FlashBattleUnitRenderer renderer,
            List<SourceDisplayList.Entry<BattlefieldDisplayState.Item>> sites, Bitmap source) {
        Rectangle map = new Rectangle(0, 0, 800, 600);
        buffer.begin();
        try {
            Gdx.gl.glClearColor(0f, 0f, 0f, 0f);
            Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT);
            batch.begin();
            for (SourceDisplayList.Entry<BattlefieldDisplayState.Item> site : sites) {
                renderer.drawSubmarineSite(batch, map, (SourceSubmarineSite) site.getValue().owner);
            }
            batch.end();
            Pixmap image = ScreenUtils.getFrameBufferPixmap(0, 0, 800, 600);
            try {
                assertParkedSitePixels(sites, source, image);
            } finally {
                image.dispose();
            }
        } finally {
            buffer.end();
        }
    }

    private static void assertParkedSitePixels(
            List<SourceDisplayList.Entry<BattlefieldDisplayState.Item>> sites, Bitmap source, Pixmap image) {
        int width = 61;
        int height = 43;
        int[] expected = new int[width * height];
        int[] painted = new int[width * height];
        for (SourceDisplayList.Entry<BattlefieldDisplayState.Item> entry : sites) {
            SourceSubmarineSite hull = (SourceSubmarineSite) entry.getValue().owner;
            // Bounds include the full source leaf art plus the registration tolerance.
            int left = (int) Math.floor(hull.getSite().tx) + 38;
            int top = (int) Math.floor(hull.getSite().ty) + 19;
            source.getPixels(expected, 0, width, left, top, width, height);
            int matches = 0;
            int sourceInk = 0;
            for (int y = 0; y < height; y++) {
                for (int x = 0; x < width; x++) {
                    int rgba = image.getPixel(left + x, 599 - top - y);
                    painted[y * width + x] = rgba << 24;
                }
            }
            for (int y = 0; y < height; y++) {
                for (int x = 0; x < width; x++) {
                    if ((expected[y * width + x] >>> 24) < 2) continue;
                    sourceInk++;
                    if (alphaNear(painted, width, height, x, y, 2)) matches++;
                }
            }
            assertTrue(entry.getValue().name + " source pixels " + matches + "/" + sourceInk,
                    sourceInk > 0 && matches * 10 >= sourceInk * 6);
        }
    }

    @Test public void legalSubmarinePreparationPaintsTheOwnHullAndCleansItsSourceSplash()
            throws Exception {
        SourceBattleCleanupInstrumentedTest.runInGame(app -> withSourceSound(app, ignored -> {
            GameState game = gameReadyToPrepareSubmarine();
            field(WorldDominationGame.class, "game").set(app, game);
            BattlefieldCityRenderer cities = (BattlefieldCityRenderer)
                    field(WorldDominationGame.class, "cityRenderer").get(app);
            cities.reset(game);

            OriginalAudio audio = (OriginalAudio) field(WorldDominationGame.class, "audio").get(app);
            @SuppressWarnings("unchecked")
            Map<OriginalAudio.Cue, Sound> sounds = (Map<OriginalAudio.Cue, Sound>)
                    field(OriginalAudio.class, "sounds").get(audio);
            int[] tick = {0};
            int[] splashVisits = {-1, -1};
            Sound splash = (Sound) Proxy.newProxyInstance(Sound.class.getClassLoader(),
                    new Class<?>[]{Sound.class}, (proxy, method, args) -> {
                        if ("play".equals(method.getName())) {
                            assertEquals("One global splash", -1, splashVisits[0]);
                            splashVisits[0] = tick[0];
                            assertEquals(1f, (float) args[0], 0f);
                            assertEquals(1f, (float) args[1], 0f);
                            assertEquals(-1f, (float) args[2], 0f);
                            return 43L;
                        }
                        if ("stop".equals(method.getName())) {
                            assertEquals(43L, (long) args[0]);
                            assertEquals("One private handoff cleanup", -1, splashVisits[1]);
                            splashVisits[1] = tick[0];
                        }
                        if (method.getReturnType() == long.class) return 0L;
                        return null;
                    });
            Sound previous = sounds.put(OriginalAudio.Cue.SUBMARINE_SURFACE, splash);
            FrameBuffer buffer = new FrameBuffer(Pixmap.Format.RGBA8888, 800, 600, false);
            SpriteBatch batch = new SpriteBatch();
            try {
                invoke(app, "confirmTurnAndPreparePlayback");
                assertEquals("legal source preparation turn", 16, game.getTurn());
                assertEquals(WeaponId.SUB, game.getHuman().getPreparedCarrierName());
                assertTrue("No projectile was fabricated for the preparation",
                        game.getLastTurnCombatEvents().stream()
                                .noneMatch(FlashBattleRoutes::supportsSubmarineRocketStrike));
                byte[] afterResolution = GameSaveCodec.encode(game);
                BattlefieldDisplayState display = (BattlefieldDisplayState)
                        field(WorldDominationGame.class, "battlefieldDisplay").get(app);
                SourceDisplayList.Entry<BattlefieldDisplayState.Item> site = display.clips().atDepth(269);
                assertEquals("sub_0_1", site.getValue().name);
                // Use reflection to let this same regression run on the control APK.
                Object hull = "SUBMARINE_PREPARATION_SITE".equals(site.getValue().kind.name())
                        ? site.getValue().owner : null;
                if (hull != null) {
                    FlashAnimationTimeline.Layer layer =
                            (FlashAnimationTimeline.Layer) invoke(hull, "getSite");
                    assertEquals(286.4f, layer.tx, .0001f);
                    assertEquals(103.55f, layer.ty, .0001f);
                }
                FlashBattleUnitRenderer renderer = (FlashBattleUnitRenderer)
                        field(WorldDominationGame.class, "battleUnitRenderer").get(app);
                batch.setProjectionMatrix(new Matrix4().setToOrtho2D(0, 0, 800, 600));
                batch.setBlendFunctionSeparate(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA,
                        GL20.GL_ONE, GL20.GL_ONE_MINUS_SRC_ALPHA);

                for (tick[0] = 0; tick[0] <= 483; tick[0]++) {
                    int now = tick[0];
                    if (now != 0) advance(app);
                    assertEquals("Source splash activation at tick " + now,
                            now < 195 ? -1 : 195, splashVisits[0]);
                    if (now >= 195) assertNotNull("Own authored preparation hull", hull);
                    if (hull == null) continue;
                    int body = now < 195 || now >= 260 ? 0 : now - 194;
                    assertEquals("Independent body frame at tick " + now, body, invoke(hull, "getBodyFrameIndex"));
                    assertEquals("Independent tint frame at tick " + now, body % 65, invoke(hull, "getTintFrameIndex"));
                    FlashColorTransform tint = (FlashColorTransform) invoke(hull, "getTint");
                    if (now < 195) assertNull("Ready hull uses its authored parked tint", tint);
                    else assertEquals("Retain the green attacker tint", 1f, tint.greenAdd, 0f);
                    if (now == 0 || now == 195 || now == 231 || now == 259 || now == 260) {
                        assertPreparationPixels(now, buffer, batch, renderer, hull);
                    }
                    if (now == 231) SourceBattleCleanupInstrumentedTest.capture(
                            app, "source-submarine-preparation-crest.png");
                }
                assertEquals("Source endBattle releases the splash", 482, splashVisits[1]);
                assertFalse("Canonical parent does not retain a private preparation animation",
                        site.isAttached());
                assertArrayEquals("Preparation presentation preserves the settled state and RNG",
                        afterResolution, GameSaveCodec.encode(game));
            } finally {
                batch.dispose();
                buffer.dispose();
                if (previous == null) sounds.remove(OriginalAudio.Cue.SUBMARINE_SURFACE);
                else sounds.put(OriginalAudio.Cue.SUBMARINE_SURFACE, previous);
            }
        }));
    }

    private static void assertPreparationPixels(int tick, FrameBuffer buffer, SpriteBatch batch,
                                                FlashBattleUnitRenderer renderer,
                                                Object hull) throws Exception {
        final int width = 114, height = 74, left = 278, top = 116;
        int[] source;
        try (InputStream stream = InstrumentationRegistry.getInstrumentation().getContext()
                .getAssets().open("source-submarine-preparation/t" + tick + ".png")) {
            Bitmap bitmap = BitmapFactory.decodeStream(stream);
            assertNotNull(bitmap);
            try {
                assertEquals(width, bitmap.getWidth());
                assertEquals(height, bitmap.getHeight());
                source = new int[width * height];
                bitmap.getPixels(source, 0, width, 0, 0, width, height);
            } finally {
                bitmap.recycle();
            }
        }

        int[] hidden = preparationAlpha(buffer, batch, renderer, null, width, height, left, top);
        for (int pixel : hidden) assertEquals("Hidden control has no hull pixels", 0, pixel);
        int[] actual = preparationAlpha(buffer, batch, renderer, hull, width, height, left, top);
        int threshold = tick == 231 ? 24 : tick == 195 ? 10 : 2;
        int sourcePixels = 0, nativePixels = 0, foundSource = 0, foundNative = 0;
        for (int index = 0; index < source.length; index++) {
            int x = index % width, y = index / width;
            if ((source[index] >>> 24) >= threshold) {
                sourcePixels++;
                if (alphaNear(actual, width, height, x, y, threshold)) foundSource++;
            }
            if ((actual[index] >>> 24) >= threshold) {
                nativePixels++;
                if (alphaNear(source, width, height, x, y, threshold)) foundNative++;
            }
        }
        assertTrue("Source hull has registered alpha at tick " + tick, sourcePixels > 0);
        assertTrue("Native hull must have source coverage at tick " + tick + " ("
                        + foundSource + "/" + sourcePixels + ")",
                nativePixels > 0 && foundSource * 10 >= sourcePixels * 6);
        assertTrue("Native hull stays inside the original registration at tick " + tick + " ("
                        + foundNative + "/" + nativePixels + ")",
                foundNative * 10 >= nativePixels * 6);
        if (tick == 231) {
            assertTrue("The native crest keeps the source green tint", greenInk(actual) > 50);
        }
    }

    private static int[] preparationAlpha(FrameBuffer buffer, SpriteBatch batch,
                                          FlashBattleUnitRenderer renderer,
                                          Object hull,
                                          int width, int height, int left, int top) throws Exception {
        buffer.begin();
        try {
            Gdx.gl.glClearColor(0f, 0f, 0f, 0f);
            Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT);
            batch.begin();
            if (hull != null) renderer.getClass().getMethod("drawSubmarineSite",
                    SpriteBatch.class, Rectangle.class, hull.getClass()).invoke(
                            renderer, batch, new Rectangle(0, 0, 800, 600), hull);
            batch.end();
            Pixmap image = ScreenUtils.getFrameBufferPixmap(left, 600 - top - height, width, height);
            try {
                int[] result = new int[width * height];
                for (int y = 0; y < height; y++) {
                    for (int x = 0; x < width; x++) {
                        int rgba = image.getPixel(x, height - 1 - y);
                        result[y * width + x] = (rgba << 24) | (rgba >>> 8);
                    }
                }
                return result;
            } finally {
                image.dispose();
            }
        } finally {
            buffer.end();
        }
    }

    private static Object invoke(Object target, String method) throws Exception {
        return target.getClass().getMethod(method).invoke(target);
    }

    private static boolean alphaNear(int[] pixels, int width, int height,
                                     int x, int y, int threshold) {
        for (int row = Math.max(y - 2, 0); row <= Math.min(y + 2, height - 1); row++) {
            for (int column = Math.max(x - 2, 0); column <= Math.min(x + 2, width - 1); column++) {
                if ((pixels[row * width + column] >>> 24) >= threshold) return true;
            }
        }
        return false;
    }

    private static int greenInk(int[] pixels) {
        int count = 0;
        for (int pixel : pixels) {
            int r = (pixel >>> 16) & 255, g = (pixel >>> 8) & 255, b = pixel & 255;
            if ((pixel >>> 24) > 12 && g > r + 24 && g > b + 24) count++;
        }
        return count;
    }

    @Test public void legalSubmarineBattleMatchesSourceThroughCanonicalHandoff()
            throws Exception {
        Row[] ticks = onePerTick("source-bio-sub-ticks.csv", LAST_TICK);
        Row[] units = namedUnit("source-bio-sub-units.csv", LAST_TICK, "unit1");
        List<Row>[] clouds = rowsByTick("source-bio-sub-clouds.csv", LAST_TICK);
        List<Row>[] smoke = rowsByTick("source-bio-sub-smoke.csv", LAST_TICK);
        List<Row>[] roles = rowsByTick("source-bio-sub-root-roles.csv", LAST_TICK);
        SourceBattleCleanupInstrumentedTest.runInGame(app -> withSourceSound(app, ignored -> {
            GameState game = gameReadyForSubmarine();
            field(WorldDominationGame.class, "game").set(app, game);
            BattlefieldCityRenderer cities = (BattlefieldCityRenderer)
                    field(WorldDominationGame.class, "cityRenderer").get(app);
            cities.reset(game);
            ((SourceBattleRecordClock) field(WorldDominationGame.class,
                    "battleRecordClock").get(app)).reset();
            invoke(app, "confirmTurnAndPreparePlayback");
            assertEquals("legal source turn", 17, game.getTurn());
            assertEquals("resolved source casualties", 43,
                    game.getLastTurnCombatEvents().get(0).casualtiesMillions);
            assertTrue(game.getLastTurnCombatEvents().get(0).bioload);

            @SuppressWarnings("unchecked")
            List<SourceRocketDisplayDepths> bindings = (List<SourceRocketDisplayDepths>)
                    field(WorldDominationGame.class, "sourceRocketBindings").get(app);
            assertEquals("one source submarine projectile", 1, bindings.size());
            SourceRocketDisplayDepths.Binding binding = bindings.get(0).binding();
            SourceRocketPlayback core = binding.animation.getSourcePlayback();
            assertNotNull(core);
            assertEquals("source direct clip parameter", 5, binding.sourceParameter);
            ReferenceRandom privateRandom = (ReferenceRandom)
                    field(WorldDominationGame.class, "battlePresentationRandom").get(app);
            assertNotNull(privateRandom);
            TurnPlaybackSequence playback = (TurnPlaybackSequence)
                    field(WorldDominationGame.class, "turnPlaybackSequence").get(app);
            BattlefieldDisplayState display = (BattlefieldDisplayState)
                    field(WorldDominationGame.class, "battlefieldDisplay").get(app);
            SourceDisplayList.Entry<BattlefieldDisplayState.Item> launchSite = display.clips().atDepth(261);
            SourceSubmarineSite parked = (SourceSubmarineSite) launchSite.getValue().owner;
            assertNull("Fresh private launch site has its authored tint", parked.getTint());
            assertTick(0, ticks[0], units[0], clouds[0], smoke[0], roles[0],
                    game, cities, binding, core, privateRandom, playback);
            TurnActionDisplay caption = (TurnActionDisplay)
                    field(WorldDominationGame.class, "turnActionDisplay").get(app);
            for (int tick = 1; tick <= LAST_TICK; tick++) {
                advance(app);
                if (tick == 39) {
                    assertEquals(GameState.Action.RESOURCES, caption.getAction());
                    assertEquals("The interval fires after the host's fade tick", 0f, caption.getAlpha(), 0f);
                }
                if (tick == 40) assertEquals(0.2f, caption.getAlpha(), 0f);
                if (tick == 234) assertEquals(GameState.Action.DIPLOMACY, caption.getAction());
                if (tick == 235) assertNull("The first moving Unit clears the caption", caption.getAction());
                if (tick == 466) assertRocketInFrontOfHull(app, binding);
                if (tick == 422) assertNull("Awaiting the source launch callback", parked.getTint());
                if (tick == 510) {
                    assertSame(launchSite, display.clips().atDepth(261));
                    assertEquals(0, parked.getBodyFrameIndex());
                    assertEquals("Sunk hull retains the attacker's green tint", 1f,
                            parked.getTint().greenAdd, 0f);
                    List<?> launches = (List<?>) field(WorldDominationGame.class,
                            "submarineBattleAnimations").get(app);
                    assertTrue("The active launch has returned to parked art", launches.isEmpty());
                }
                assertTick(tick, ticks[tick], units[tick], clouds[tick], smoke[tick],
                        roles[tick], game, cities, binding, core, privateRandom, playback);
            }
            assertFalse(launchSite.isAttached());
            SourceSubmarineSite canonical = (SourceSubmarineSite) display.clips().atDepth(261).getValue().owner;
            assertNull("Canonical hull reverts to the original tint at handoff", canonical.getTint());
        }));
    }

    @Test public void legalSubmarineIdleAndNextConfirmKeepCanonicalCloudsAbsent()
            throws Exception {
        JSONObject fixture;
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                InstrumentationRegistry.getInstrumentation().getContext().getAssets()
                        .open("source-bio-sub-idle-handoff.json"), StandardCharsets.UTF_8))) {
            StringBuilder text = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) text.append(line);
            fixture = new JSONObject(text.toString());
        }
        assertEquals("source-bio-sub-idle-handoff-v1", fixture.getString("schema"));
        assertEquals(17, fixture.getJSONArray("schedule").length());
        assertEquals("resources", fixture.getJSONArray("nextActions").getString(0));
        assertEquals("religion", fixture.getJSONArray("nextActions").getString(1));
        SourceBattleCleanupInstrumentedTest.runInGame(app -> withSourceSound(app, ignored -> {
            GameState game = gameReadyForSubmarine();
            field(WorldDominationGame.class, "game").set(app, game);
            BattlefieldCityRenderer cities = (BattlefieldCityRenderer)
                    field(WorldDominationGame.class, "cityRenderer").get(app);
            cities.reset(game);
            ((SourceBattleRecordClock) field(WorldDominationGame.class,
                    "battleRecordClock").get(app)).reset();
            assertFalse(game.getPlayerState(1).isBioloaded());
            byte[] beforeContamination = captureRivalBadge(app, null);
            invoke(app, "confirmTurnAndPreparePlayback");
            assertEquals(17, game.getTurn());
            assertEquals(43, game.getLastTurnCombatEvents().get(0).casualtiesMillions);
            assertTrue(game.getLastTurnCombatEvents().get(0).bioload);
            for (int tick = 1; tick <= LAST_TICK; tick++) advance(app);
            TurnPlaybackSequence sequence = (TurnPlaybackSequence)
                    field(WorldDominationGame.class, "turnPlaybackSequence").get(app);
            assertEquals(TurnPlaybackSequence.Phase.IDLE, sequence.getPhase());
            assertTrue("Source rival remains affected after the scene clears", game.getPlayerState(1).isBioloaded());
            byte[] active = captureRivalBadge(app, "source-rival-contamination-active.png");
            assertTrue("Original contamination badge must add lime-colored pixels to the rival card",
                    newLimePixels(beforeContamination, active) >= 30);
            JSONArray samples = fixture.getJSONArray("idleSamples");
            JSONObject invariant = fixture.getJSONObject("idleInvariant");
            assertEquals("source observed every idle tick", 120, fixture.getInt("verifiedIdleTicks"));
            int anchor = 0;
            for (int idleTick = 1; idleTick <= fixture.getInt("verifiedIdleTicks"); idleTick++) {
                if (idleTick > 1) advance(app);
                assertCanonicalIdle(invariant, game, cities);
                assertEquals("idle playback phase at " + idleTick,
                        TurnPlaybackSequence.Phase.IDLE, sequence.getPhase());
                if (anchor < samples.length()
                        && samples.getJSONObject(anchor).getInt("idleTick") == idleTick) {
                    assertCanonicalIdle(samples.getJSONObject(anchor), game, cities);
                    anchor++;
                }
            }
            assertEquals("all source anchors visited", samples.length(), anchor);
            rejectDiplomacy(game);
            resources(game);
            game.selectAction(GameState.Action.MASS_MEDIA);
            assertTrue(game.acceptSelectedAction());
            invoke(app, "confirmTurnAndPreparePlayback");
            assertEquals(18, game.getTurn());
            assertFalse("The next turn clears the prior rival status", game.getPlayerState(1).isBioloaded());
            byte[] cleared = captureRivalBadge(app, "source-rival-contamination-cleared.png");
            assertEquals("The icon clears from the actual portrait", 0,
                    newLimePixels(beforeContamination, cleared));
            JSONObject next = fixture.getJSONObject("nextConfirm");
            assertCanonicalIdle(next.getJSONObject("canonical"), game, cities);
            assertTrue("next isolated city state active", cities.isBattleActive());
            ReferenceRandom nextRandom = (ReferenceRandom) field(WorldDominationGame.class,
                    "battlePresentationRandom").get(app);
            assertNotNull(nextRandom);
            assertEquals("next private battle RNG", next.getDouble("nextBattleRngNext"),
                    nextRandom.copy().nextDouble(), 0d);
            GameState.BattleCitySnapshot snapshot = game.getBattlePresentationCity(1, 2);
            assertEquals(next.getBoolean("nextBattleBioloaded"), snapshot.bioloaded);
            assertEquals(next.getBoolean("nextBattleFlag"), snapshot.bioloadInBattle);
            assertEquals(next.getInt("nextBattleCloudCount"), cities.getSourceCloudCount(CITY));
            assertFalse("next isolated city has no attached source cloud",
                    cities.isSourceCloudAttached(CITY));
            assertEquals(next.getJSONObject("nextBattleImage").getInt("frame"),
                    cities.getSourceCityFrame(CITY));
        }));
    }

    @Test public void incomingContaminationKeepsTheLockAndOriginalFooter() throws Exception {
        JsonValue capture;
        try (InputStream stream = InstrumentationRegistry.getInstrumentation().getContext()
                .getAssets().open("parity/source-incoming-contamination-report.json")) {
            capture = new JsonReader().parse(stream);
        }
        SourceBattleCleanupInstrumentedTest.runInGame(app -> withSourceSound(app, ignored -> {
            GameSetup setup = new GameSetup(capture.getLong("seed"));
            setup.setDifficulty(capture.getInt("difficulty"));
            for (JsonValue rival : capture.get("roster")) {
                assertTrue(setup.toggleOpponent(rival.asInt()));
            }
            GameState game = new GameState(setup);
            for (JsonValue turn : capture.get("turns")) {
                rejectDiplomacy(game);
                resources(game);
                game.selectAction(GameState.Action.MASS_MEDIA);
                assertTrue(game.acceptSelectedAction());
                if (turn.next != null) game.confirmTurn();
            }
            assertEquals(19, game.getTurn());
            assertFalse(game.getHuman().isBioloaded());
            field(WorldDominationGame.class, "game").set(app, game);
            BattlefieldCityRenderer cities = (BattlefieldCityRenderer)
                    field(WorldDominationGame.class, "cityRenderer").get(app);
            cities.reset(game);
            ((BattlefieldFlagRenderer) field(WorldDominationGame.class, "flagRenderer").get(app)).reset();

            GameState.Action action = GameState.Action.valueOf(capture.getString("disabledAction"));
            renderStill(app);
            ScrollPaneState scroll = (ScrollPaneState) field(WorldDominationGame.class,
                    "navigationScroll").get(app);
            Rectangle panel = (Rectangle) field(WorldDominationGame.class, "navViewport").get(app);
            Rectangle row = ((Rectangle[]) field(WorldDominationGame.class, "navRows").get(app))[action.ordinal()];
            scroll.moveBy(panel.y + panel.height / 2f - (row.y + row.height / 2f));
            renderStill(app);
            assertTrue("Diplomacy row must be visible", panel.contains(row.x + 11f, row.y + row.height / 2f));
            Viewport viewport = (Viewport) field(WorldDominationGame.class, "viewport").get(app);
            byte[] unlocked = readLeftLockMarker(row, viewport);

            invoke(app, "confirmTurnAndPreparePlayback");
            TurnPlaybackSequence playback = (TurnPlaybackSequence)
                    field(WorldDominationGame.class, "turnPlaybackSequence").get(app);
            assertEquals(20, game.getTurn());
            assertIncomingCityCloudPlayback(app, game, cities, playback);
            assertTrue("The original locked control remains disabled", game.isHumanActionControlBioloaded(action));
            // Wait for the bright authored phase before sampling the actual row.
            for (int tick = 0; tick < 14; tick++) advance(app);
            renderStill(app);
            byte[] locked = readLeftLockMarker(row, viewport);
            int changed = newLimePixels(unlocked, locked);
            int sampledPixels = locked.length / 4;
            int minimum = Math.max(2, Math.round(sampledPixels * 0.025f));
            assertTrue("Contamination marker changes " + changed + " of " + sampledPixels + " pixels",
                    changed >= minimum);

            String footer = (String) field(WorldDominationGame.class, "cachedMessageText").get(app);
            assertFalse(footer, footer.contains("contaminated nation"));
            for (JsonValue report : capture.get("finalReports")) {
                assertTrue("Missing source footer line: " + report.asString(), footer.contains(report.asString()));
            }
            captureEvidence("source-incoming-contamination-footer.png");

            Vector2 position = viewport.project(new Vector2(row.x + row.width / 2f,
                    row.y + row.height / 2f));
            int x = Math.round(position.x);
            int y = Gdx.graphics.getHeight() - Math.round(position.y);
            assertFalse("Final replay is outside battle input lock", playback.isBlockingInput());
            app.touchDown(x, y, 0, 0);
            app.touchUp(x, y, 0, 0);
            assertNull("Blocked Diplomacy tap cannot select an action", game.getSelectedAction());
        }));
    }

    @Test public void repeatSubmarineKeepsCloudCallbacksDuringLethalCitySeek() throws Exception {
        SourceBattleCleanupInstrumentedTest.runInGame(app -> withSourceSound(app, ignored -> {
            GameState game = gameReadyForSubmarine();
            game.confirmTurn();
            CityState target = game.getPlayerState(1).getCity(2);
            assertEquals(17, game.getTurn());
            assertEquals("Seven million survive the first launch", 7, target.populationMillions);

            rejectDiplomacy(game);
            produce(game, "bioload");
            resources(game);
            game.confirmTurn();

            rejectDiplomacy(game);
            game.selectAction(GameState.Action.PREPARED_ATTACK);
            assertTrue(game.configurePreparedCarrier(WeaponId.SUB));
            assertTrue(game.acceptSelectedAction());
            resources(game);
            game.confirmTurn();

            rejectDiplomacy(game);
            assertEquals(19, game.getTurn());
            assertEquals("The second launch can still target this city", 7, target.populationMillions);
            game.selectAction(GameState.Action.PREPARED_ATTACK);
            assertTrue(game.configurePreparedLaunch(1, 2, WeaponId.BIOLOAD3));
            assertTrue(game.acceptSelectedAction());
            resources(game);

            field(WorldDominationGame.class, "game").set(app, game);
            BattlefieldCityRenderer cities = (BattlefieldCityRenderer)
                    field(WorldDominationGame.class, "cityRenderer").get(app);
            cities.reset(game);
            invoke(app, "confirmTurnAndPreparePlayback");
            assertEquals(20, game.getTurn());
            assertEquals("The second strike destroys the target city", 0, target.populationMillions);
            assertTrue("Outgoing sub carrying bioload3 lands in player 1 city 2",
                    game.getLastTurnCombatEvents().stream().anyMatch(event ->
                            event.type == GameState.CombatEventType.STRIKE_IMPACT
                            && event.attackerPlayerId == 0 && event.defenderPlayerId == 1
                            && event.cityIndex == 2 && event.weaponName == WeaponId.SUB
                            && event.payloadName == WeaponId.BIOLOAD3 && event.bioload
                            && event.casualtiesMillions == 7));

            ReferenceRandom random = (ReferenceRandom) field(WorldDominationGame.class,
                    "battlePresentationRandom").get(app);
            TurnPlaybackSequence playback = (TurnPlaybackSequence)
                    field(WorldDominationGame.class, "turnPlaybackSequence").get(app);
            BioloadCloudAnimation cohort = null;
            // Python SetupMenu trace of the repeat strike. The fatal forward seek keeps
            // the same occupied container even when its parent reaches zero painted alpha.
            for (int tick = 0; tick <= 600; tick++) {
                if (tick > 0) advance(app);
                String at = "outgoing city at tick " + tick;
                assertTrue(at + " still on the isolated parent", cities.isBattleActive());
                assertEquals(at + " artwork", tick < 546 ? 1 : 10, cities.getSourceCityFrame(CITY));
                boolean hit = tick >= 538;
                assertEquals(at + " attached cloud container", hit, cities.isSourceCloudAttached(CITY));
                assertEquals(at + " retained cloud children", hit ? 17 : 0, cities.getSourceCloudCount(CITY));
                if (!hit) continue;

                assertEquals(at + " cloud depth", 30, cities.getSourceCloudDepth(CITY));
                assertEquals(at + " dust depth", 31, cities.getCityDustDepth(CITY));
                assertEquals(at + " dust name", 51749, cities.getCityDustName(CITY));
                if (tick == 538) cohort = cities.getSourceCloudCohort(CITY, 0);
                assertSame(at + " original cohort", cohort, cities.getSourceCloudCohort(CITY, 0));
                switch (tick) {
                    case 538:
                        assertEquals(at + " impact alpha", 85, cities.getSourceCityAlpha(CITY));
                        assertCloudPose(at, cohort, 0, 11, -1, 30);
                        assertCloudPose(at, cohort, 16, 2, -2, 44);
                        break;
                    case 539:
                        assertCloudPose(at, cohort, 0, 11.3, -3, 29);
                        break;
                    case 546:
                        assertEquals(at + " raw death-seek alpha", -5, cities.getSourceCityAlpha(CITY));
                        assertCloudPose(at, cohort, 0, 11, -17, 22);
                        break;
                    case 553:
                        assertEquals(at + " restored alpha", 100, cities.getSourceCityAlpha(CITY));
                        assertCloudPose(at, cohort, 0, 9.5, -31, 15);
                        assertEquals(at + " private RNG", 0.5971496034867149, random.copy().nextDouble(), 0d);
                        renderStill(app);
                        captureEvidence("source-outgoing-contamination-dead-city.png");
                        break;
                    case 600:
                        assertCloudPose(at, cohort, 0, 8.6, -64, 17);
                        break;
                    default:
                        break;
                }
            }
            assertEquals(TurnPlaybackSequence.Phase.CLEANUP_HANDOFF, playback.getPhase());
            advance(app);
            assertEquals(TurnPlaybackSequence.Phase.IDLE, playback.getPhase());
            assertFalse("Handoff discards the isolated city", cities.isBattleActive());
            assertFalse(cities.isSourceCloudAttached(CITY));
            assertEquals(0, cities.getSourceCloudCount(CITY));
            assertFalse("Canonical contamination stays temporary", target.bioloaded);
            assertTrue("The canonical city retains the resolved battle flag", target.bioloadInBattle);
            assertEquals("Private callbacks do not consume canonical RNG",
                    0.916257034056247, game.createPresentationRandomCopy().nextDouble(), 0d);
        }));
    }

    private static void assertIncomingCityCloudPlayback(WorldDominationGame app, GameState game,
            BattlefieldCityRenderer cities, TurnPlaybackSequence playback) throws Exception {
        int address = 0;
        CityState canonical = game.getHuman().getCity(address);
        assertEquals("The incoming submarine kills the last 28M inhabitants", 0,
                canonical.populationMillions);
        assertTrue("The resolved incoming strike is player 4's sub carrying bioload2",
                game.getLastTurnCombatEvents().stream().anyMatch(event ->
                        event.type == GameState.CombatEventType.STRIKE_IMPACT
                        && event.attackerPlayerId == 4 && event.defenderPlayerId == 0
                        && event.cityIndex == address && event.weaponName == WeaponId.SUB
                        && event.payloadName == WeaponId.BIOLOAD2 && event.bioload
                        && event.casualtiesMillions == 28));
        ReferenceRandom random = (ReferenceRandom) field(WorldDominationGame.class,
                "battlePresentationRandom").get(app);

        // Python SetupMenu trace, seed 7 Hard turn 20. The outer city image seeks from
        // frame 2 to the death artwork on frame 11 without replacing either dynamic child.
        for (int tick = 0; tick <= 665; tick++) {
            if (tick > 0) advance(app);
            String at = "incoming city at tick " + tick;
            assertTrue(at + " still on the isolated parent", cities.isBattleActive());
            assertEquals(at + " outer artwork", tick < 565 ? 2 : 11,
                    cities.getSourceCityFrame(address));
            boolean hit = tick >= 557;
            assertEquals(at + " isolated contamination", hit, cities.isSourceCityBioloaded(address));
            assertEquals(at + " attached cloud container", hit, cities.isSourceCloudAttached(address));
            assertEquals(at + " retained cloud children", hit ? 17 : 0,
                    cities.getSourceCloudCount(address));
            if (hit) {
                assertEquals(at + " cloud container depth", 28, cities.getSourceCloudDepth(address));
                assertEquals(at + " dust depth", 29, cities.getCityDustDepth(address));
                assertEquals(at + " dust name", 78697, cities.getCityDustName(address));
            }
            switch (tick) {
                case 556:
                    assertEquals(at + " pre-impact alpha", 100, cities.getSourceCityAlpha(address));
                    assertEquals(at + " private RNG", 0.7633085327717163,
                            random.copy().nextDouble(), 0d);
                    break;
                case 557:
                    assertEquals(at + " impact alpha", 85, cities.getSourceCityAlpha(address));
                    assertIncomingCloud(at, cities, 0, 0, -16, 39);
                    assertIncomingCloud(at, cities, 16, 14, -14, 46);
                    break;
                case 558:
                    assertIncomingCloud(at, cities, 0, 0.3, -18, 38);
                    break;
                case 565:
                    assertEquals(at + " raw death-seek alpha", -5, cities.getSourceCityAlpha(address));
                    assertIncomingCloud(at, cities, 0, -1.8, -32, 31);
                    break;
                case 566:
                    assertEquals(at + " fade-in alpha", 10, cities.getSourceCityAlpha(address));
                    assertIncomingCloud(at, cities, 0, -2.1, -34, 30);
                    break;
                case 572:
                    assertEquals(at + " restored alpha", 100, cities.getSourceCityAlpha(address));
                    assertEquals(at + " private RNG after a cloud respawn", 0.8740737493728828,
                            random.copy().nextDouble(), 0d);
                    renderStill(app);
                    captureEvidence("source-incoming-contamination-dead-city.png");
                    break;
                case 618:
                    assertIncomingCloud(at, cities, 0, 22, -11, 48);
                    break;
                case 665:
                    assertIncomingCloud(at, cities, 0, 9.9, -11, 23);
                    break;
                default:
                    break;
            }
        }
        assertEquals(TurnPlaybackSequence.Phase.CLEANUP_HANDOFF, playback.getPhase());
        advance(app);
        assertEquals(TurnPlaybackSequence.Phase.IDLE, playback.getPhase());
        assertFalse("Handoff discards the isolated city", cities.isBattleActive());
        assertFalse("The cloud container does not survive the isolated parent",
                cities.isSourceCloudAttached(address));
        assertEquals("The private children do not enter canonical state", 0,
                cities.getSourceCloudCount(address));
        assertFalse("The canonical city never receives the temporary cloud", canonical.bioloaded);
        assertTrue("The canonical city retains the resolved battle flag", canonical.bioloadInBattle);
        assertEquals("Private cloud callbacks do not consume canonical RNG",
                0.1954158653977348, game.createPresentationRandomCopy().nextDouble(), 0d);
    }

    private static void assertIncomingCloud(String at, BattlefieldCityRenderer cities,
            int index, double x, double y, double alpha) {
        assertCloudPose(at, cities.getSourceCloudCohort(0, 0), index, x, y, alpha);
    }

    private static void assertCloudPose(String at, BioloadCloudAnimation cloud, int index,
            double x, double y, double alpha) {
        String child = at + " cloud " + index;
        assertEquals(child + " x", x, cloud.getSourceX(index), 1e-9);
        assertEquals(child + " y", y, cloud.getSourceY(index), 1e-9);
        assertEquals(child + " alpha", alpha, cloud.getSourceAlpha(index), 1e-9);
    }

    private static void assertRocketInFrontOfHull(WorldDominationGame app,
                                                   SourceRocketDisplayDepths.Binding rocket) throws Exception {
        BattlefieldDisplayState display = (BattlefieldDisplayState)
                field(WorldDominationGame.class, "battlefieldDisplay").get(app);
        SourceDisplayList<BattlefieldDisplayState.Item> clips = display.clips();
        SourceDisplayList.Entry<BattlefieldDisplayState.Item> hull = clips.atDepth(261);
        assertEquals("sub_1_2", hull.getValue().name);
        assertTrue(rocket.body().getDepth() > hull.getDepth());

        // Python's independently rendered hull/rocket composites differ around
        // (100, 333) at this tick, in both 800- and 1194-wide handset cameras.
        Rectangle map = (Rectangle) field(WorldDominationGame.class, "mapBounds").get(app);
        Viewport viewport = (Viewport) field(WorldDominationGame.class, "viewport").get(app);
        Vector2 low = viewport.project(new Vector2(BattlefieldCityLayout.sourceX(map, 95, 1),
                BattlefieldCityLayout.sourceY(map, 361)));
        Vector2 high = viewport.project(new Vector2(BattlefieldCityLayout.sourceX(map, 108, 1),
                BattlefieldCityLayout.sourceY(map, 312)));
        int x = (int) Math.floor(low.x), y = (int) Math.floor(low.y);
        int width = (int) Math.ceil(high.x) - x, height = (int) Math.ceil(high.y) - y;
        renderStill(app);
        byte[] original = ScreenUtils.getFrameBufferPixels(x, y, width, height, false);
        captureEvidence("source-submarine-hull-behind-rocket.png");
        int sourceDepth = hull.getDepth();
        clips.swapDepths(hull, display.nextDepth());
        try {
            renderStill(app);
            byte[] reversed = ScreenUtils.getFrameBufferPixels(x, y, width, height, false);
            assertFalse("Drawing the hull last must cover part of the launched rocket",
                    java.util.Arrays.equals(original, reversed));
        } finally {
            clips.swapDepths(hull, sourceDepth);
        }
    }

    private static void renderStill(WorldDominationGame app) throws Exception {
        field(WorldDominationGame.class, "skipNextFrameDelta").setBoolean(app, true);
        app.render();
    }

    private static byte[] readLeftLockMarker(Rectangle row, Viewport viewport) {
        float center = row.y + row.height / 2f;
        float xCenter = row.x + row.width * 21.95f / 135f;
        Vector2 lower = viewport.project(new Vector2(xCenter - 17f, center - 12f));
        Vector2 upper = viewport.project(new Vector2(xCenter + 17f, center + 12f));
        int x = Math.round(lower.x), y = Math.round(lower.y);
        return ScreenUtils.getFrameBufferPixels(x, y,
                Math.round(upper.x) - x, Math.round(upper.y) - y, false);
    }

    private static byte[] captureRivalBadge(WorldDominationGame app, String evidence) throws Exception {
        renderStill(app);
        Rectangle card = ((Rectangle[]) field(WorldDominationGame.class, "portraitCards").get(app))[0];
        assertEquals(1, ((int[]) field(WorldDominationGame.class, "portraitPlayerIds").get(app))[0]);
        Viewport viewport = (Viewport) field(WorldDominationGame.class, "viewport").get(app);
        float scale = Math.min((card.width - 10f) / 61f, (card.height - 6f) / 65f);
        float left = card.x + (card.width - 61f * scale) / 2f;
        Vector2 lowerLeft = viewport.project(new Vector2(left, card.y + 3f));
        Vector2 upperRight = viewport.project(new Vector2(left + 23f * scale,
                card.y + 3f + 24f * scale));
        int x = Math.round(lowerLeft.x), y = Math.round(lowerLeft.y);
        if (evidence != null) captureEvidence(evidence);
        return ScreenUtils.getFrameBufferPixels(x, y, Math.round(upperRight.x) - x,
                Math.round(upperRight.y) - y, false);
    }

    private static void captureEvidence(String evidence) {
        int width = Gdx.graphics.getBackBufferWidth();
        int height = Gdx.graphics.getBackBufferHeight();
        Pixmap screenshot = new Pixmap(width, height, Pixmap.Format.RGBA8888);
        try {
            screenshot.getPixels().put(ScreenUtils.getFrameBufferPixels(0, 0, width, height, true));
            File directory = InstrumentationRegistry.getInstrumentation().getTargetContext()
                    .getExternalFilesDir("beta-ui-evidence");
            assertNotNull(directory);
            PixmapIO.writePNG(Gdx.files.absolute(new File(directory, evidence).getAbsolutePath()), screenshot);
        } finally {
            screenshot.dispose();
        }
    }

    private static int newLimePixels(byte[] baseline, byte[] after) {
        assertEquals(baseline.length, after.length);
        int changed = 0;
        for (int i = 0; i < after.length; i += 4) {
            int red = after[i] & 255, green = after[i + 1] & 255, blue = after[i + 2] & 255;
            int oldGreen = baseline[i + 1] & 255;
            if (green >= 150 && green - red >= 35 && green - blue >= 80
                    && green - oldGreen >= 30) changed++;
        }
        return changed;
    }

    private static void assertCanonicalIdle(JSONObject expected, GameState game,
                                             BattlefieldCityRenderer cities) throws Exception {
        CityState city = game.getPlayerState(1).getCity(2);
        assertEquals(expected.getBoolean("bioloaded"), city.bioloaded);
        assertEquals(expected.getBoolean("bioload_in_battle"), city.bioloadInBattle);
        assertEquals(expected.getBoolean("targetPlayerBioloaded"),
                game.getPlayerState(1).isBioloaded());
        assertEquals(expected.getInt("cloudCount"), canonicalCloudCount(cities));
        assertEquals("source model image frame", expected.getInt("modelImageFrame"),
                canonicalCity(cities).getFrameNumber());
        assertEquals("canonical RNG next", expected.getDouble("rngNext"),
                game.createPresentationRandomCopy().nextDouble(), 0d);
        Object clouds = field(BattlefieldCityRenderer.class, "bioloadCloudRenderer").get(cities);
        Object canonical = field(clouds.getClass(), "canonicalState").get(clouds);
        boolean[] attached = (boolean[]) field(canonical.getClass(), "sourceAttached").get(canonical);
        List<?> cohorts = (List<?>) field(canonical.getClass(), "retainedClouds").get(canonical);
        assertEquals("canonical source attachment", !expected.isNull("sceneCloudContainer"),
                attached[CITY]);
        assertEquals("canonical retained source cloud children", expected.getInt("cloudCount"),
                ((List<?>) cohorts.get(CITY)).size() * BioloadCloudAnimation.CLOUD_COUNT);
        if (!cities.isBattleActive()) {
            assertEquals("canonical source cloud count", 0, cities.getSourceCloudCount(CITY));
            assertFalse("canonical source cloud detached", cities.isSourceCloudAttached(CITY));
        }
    }

    static void withSourceSound(WorldDominationGame app,
                                SourceBattleCleanupInstrumentedTest.GameCheck check) throws Exception {
        OriginalAudio audio = (OriginalAudio) field(WorldDominationGame.class, "audio").get(app);
        boolean restoreMuted = !audio.isSoundEnabled();
        if (restoreMuted) audio.toggleSound();
        try {
            check.run(app);
        } finally {
            if (restoreMuted) audio.toggleSound();
        }
    }

    private static void assertTick(int tick, Row source, Row unit,
                                   List<Row> cloudRows, List<Row> smokeRows,
                                   List<Row> roleRows, GameState game,
                                   BattlefieldCityRenderer cities,
                                   SourceRocketDisplayDepths.Binding binding,
                                   SourceRocketPlayback core,
                                   ReferenceRandom privateRandom,
                                   TurnPlaybackSequence playback) {
        assertNotNull("source tick " + tick, source);
        CityState canonical = game.getPlayerState(1).getCity(2);
        assertEquals("canonical city cloud flag at " + tick,
                source.bool("canonicalBioloaded"), canonical.bioloaded);
        assertEquals("canonical retained battle flag at " + tick,
                source.bool("canonicalBattleFlag"), canonical.bioloadInBattle);
        assertEquals("canonical city never owns cloud children at " + tick,
                source.integer("canonicalCloudCount"), canonicalCloudCount(cities));
        assertEquals("canonical city frame stays resolved at " + tick,
                source.integer("canonicalModelImageFrame"),
                canonicalCity(cities).getFrameNumber());
        assertEquals("canonical city has no shrink callback at " + tick,
                100, canonicalCity(cities).getSourceAlpha());
        assertEquals("canonical presentation RNG at " + tick,
                source.number("canonicalRngNext"),
                game.createPresentationRandomCopy().nextDouble(), 0d);
        if (source.has("canonicalTargetPlayerBioloaded")) {
            assertEquals("temporary player hazard at " + tick,
                    source.bool("canonicalTargetPlayerBioloaded"),
                    game.getPlayerState(1).isBioloaded());
        }

        if (tick < 640) {
            assertTrue("isolated battle active at " + tick, cities.isBattleActive());
            assertEquals("isolated city artwork at " + tick,
                    source.integer("isolatedImageFrame"), cities.getSourceCityFrame(CITY));
            assertEquals("isolated city raw alpha at " + tick,
                    source.number("isolatedImageAlpha"),
                    cities.getSourceCityAlpha(CITY), 0.001d);
            assertEquals("isolated city cloud model flag at " + tick,
                    source.bool("isolatedBioloaded"),
                    cities.isSourceCityBioloaded(CITY));
            assertEquals("retained cloud children at " + tick,
                    source.integer("isolatedCloudCount"),
                    cities.getSourceCloudCount(CITY));
        } else {
            assertFalse("battle city bundle discarded at " + tick,
                    cities.isBattleActive());
            assertEquals("canonical image restored at " + tick,
                    source.integer("canonicalModelImageFrame"),
                    cities.getSourceCityFrame(CITY));
            assertEquals("canonical city has no source cloud at " + tick,
                    0, cities.getSourceCloudCount(CITY));
            assertFalse(cities.isSourceCloudAttached(CITY));
        }
        if (source.has("isolatedRngNext")) {
            assertEquals("held private battle RNG at " + tick,
                    source.number("isolatedRngNext"),
                    privateRandom.copy().nextDouble(), 0d);
        }

        if (unit != null) {
            String label = "unit1 at " + tick;
            assertFalse("active source wrapper " + label, core.isRemoved());
            assertEquals("action " + label, unit.text("action"), core.getAction());
            assertEquals("logical X " + label, unit.number("curX"), core.getX(), 0.02d);
            assertEquals("logical Y " + label, unit.number("curY"), core.getY(), 0.02d);
            assertEquals("render X " + label, unit.number("mcX"), core.getRenderX(), 0.02d);
            assertEquals("render Y " + label, unit.number("mcY"), core.getRenderY(), 0.02d);
            assertEquals("frame " + label, unit.integer("mcFrame"), core.getSourceFrame());
            assertEquals("body membership " + label,
                    unit.bool("mcRootAttached"), core.isBodyAttached());
            assertEquals("horizontal step " + label,
                    unit.number("xStep"), core.getXStep(), 0.02d);
            assertEquals("vertical step " + label,
                    unit.number("yStep"), core.getYStep(), 0.02d);
            assertEquals("ellipse angle " + label,
                    unit.number("ellipseAngle"), core.getEllipseAngle(), 0.02d);
            assertEquals("trail children " + label,
                    unit.integer("attachedTrailChildren"), core.getAttachedTrailCount());
        } else if (tick >= 578) {
            assertTrue("unit wrapper removed after dying callback at " + tick,
                    core.isRemoved());
        }
        for (Row row : smokeRows) assertSmoke(tick, row, binding, core);
        for (Row row : roleRows) assertRole(tick, row, binding);
        if (tick >= 577 && tick < 640) assertClouds(tick, cloudRows, cities);
        if (tick == 577) {
            assertTrue("source cloud born on impact", cities.isSourceCloudAttached(CITY));
            assertEquals(30, cities.getSourceCloudDepth(CITY));
        }
        if (tick == 585) {
            assertFalse("frame seek detaches cloud container", cities.isSourceCloudAttached(CITY));
            assertEquals("source retains orphan child references", 17,
                    cities.getSourceCloudCount(CITY));
        }
        if (tick == 640 || tick == 641) {
            assertEquals("source battle handoff", TurnPlaybackSequence.Phase.IDLE,
                    playback.getPhase());
            assertFalse("stopped explosion absent after parent handoff",
                    binding.explosion().isAttached());
        }
    }

    private static void assertClouds(int tick, List<Row> rows,
                                     BattlefieldCityRenderer cities) {
        assertEquals("17 source children at " + tick, 17, rows.size());
        BioloadCloudAnimation field = cities.getSourceCloudCohort(CITY, 0);
        for (Row row : rows) {
            int index = row.integer("index");
            String label = "tick " + tick + " cloud " + index;
            assertEquals(label + " child depth", index, row.integer("depth"));
            assertEquals(label + " parent attachment", row.bool("rootAttached"),
                    cities.isSourceCloudAttached(CITY));
            assertEquals(label + " x", row.number("x"), field.getSourceX(index), 1e-9);
            assertEquals(label + " y", row.number("y"), field.getSourceY(index), 1e-9);
            assertEquals(label + " alpha", row.number("alpha"),
                    field.getSourceAlpha(index), 1e-9);
            assertEquals(label + " x scale", row.number("xscale"),
                    field.getSourceScalePercent(index), 1e-8);
            assertEquals(label + " y scale", row.number("yscale"),
                    field.getSourceScalePercent(index), 1e-8);
            assertEquals(label + " alpha decay", row.integer("alphaDecay"),
                    field.getSourceAlphaDecay(index));
            assertEquals(label + " size decay", row.integer("sizeDecay"),
                    field.getSourceSizeDecay(index));
            assertEquals(label + " horizontal offset", row.integer("horizontalOffset"),
                    field.getSourceHorizontalTicks(index));
            assertEquals(label + " horizontal direction",
                    row.integer("horizontalMultiplier"),
                    field.getSourceHorizontalDirection(index));
        }
    }

    private static void assertSmoke(int tick, Row row,
                                    SourceRocketDisplayDepths.Binding binding,
                                    SourceRocketPlayback core) {
        String name = row.text("name");
        int slot = Integer.parseInt(name.substring(name.lastIndexOf("trail") + 5));
        String label = "tick " + tick + " smoke " + slot;
        assertTrue(label, core.isTrailCreated(slot));
        assertEquals(label + " x", row.number("x"), core.getTrailX(slot), 0.02d);
        assertEquals(label + " y", row.number("y"), core.getTrailY(slot), 0.02d);
        assertEquals(label + " alpha", row.number("alpha"),
                core.getTrailAlpha(slot), 0.02d);
        SourceDisplayList.Entry<BattlefieldDisplayState.Item> entry = binding.smoke(slot);
        assertNotNull(label + " entry", entry);
        assertEquals(label + " depth", row.integer("depth"), entry.getDepth());
        assertEquals(label + " attachment", row.bool("rootAttached"),
                entry.isAttached());
    }

    private static void assertRole(int tick, Row row,
                                   SourceRocketDisplayDepths.Binding binding) {
        String role = row.text("role");
        if ("tint".equals(role)) return; // Nested in the source body, not a root entry.
        SourceDisplayList.Entry<BattlefieldDisplayState.Item> entry =
                "body".equals(role) ? binding.body()
                : "dot".equals(role) ? binding.dot()
                : "explosion".equals(role) ? binding.explosion() : null;
        assertNotNull("tick " + tick + " " + role + " source role", entry);
        if (tick == 640) return; // Source's isolated parent survives in held probe state.
        assertEquals("tick " + tick + " " + role + " depth",
                row.integer("depth"), entry.getDepth());
        assertEquals("tick " + tick + " " + role + " attachment",
                row.bool("rootAttached"), entry.isAttached());
        if ("explosion".equals(role) && row.bool("rootAttached")) {
            assertEquals("source effect autoplay at " + tick,
                    row.integer("frame") - 1, binding.getExplosionFrameIndex());
        }
    }

    /** Source-reachable setup through 16 legal turns; the final launch is queued. */
    static GameState gameReadyForSubmarine() {
        GameState game = gameReadyToPrepareSubmarine();
        game.confirmTurn();
        rejectDiplomacy(game);
        assertEquals(16, game.getTurn());
        assertEquals(WeaponId.SUB, game.getHuman().getPreparedCarrierName());
        game.selectAction(GameState.Action.PREPARED_ATTACK);
        assertTrue(game.configurePreparedLaunch(1, 2, WeaponId.BIOLOAD3));
        assertTrue(game.acceptSelectedAction());
        resources(game);
        assertEquals(2, game.getQueuedActionCount());
        return game;
    }

    static GameState gameReadyToPrepareSubmarine() {
        GameSetup setup = new GameSetup(0L);
        setup.setDifficulty(1);
        assertTrue(setup.toggleOpponent(0));
        assertTrue(setup.toggleOpponent(1));
        GameState game = new GameState(setup);
        for (String group : new String[]{"rocket", "warhead", "bioload", "soldier"}) {
            for (int level = 2; level <= 4; level++) {
                rejectDiplomacy(game);
                research(game, group + level); resources(game); game.confirmTurn();
            }
        }
        rejectDiplomacy(game);
        research(game, "sub"); resources(game); game.confirmTurn();
        rejectDiplomacy(game);
        produce(game, "special"); resources(game); game.confirmTurn();
        rejectDiplomacy(game);
        produce(game, "bioload"); resources(game); game.confirmTurn();
        rejectDiplomacy(game);
        game.selectAction(GameState.Action.PREPARED_ATTACK);
        assertTrue(game.configurePreparedCarrier(WeaponId.SUB));
        assertTrue(game.acceptSelectedAction());
        resources(game);
        return game;
    }

    private static void rejectDiplomacy(GameState game) {
        while (game.getPendingHumanDiplomacyProposal() != null)
            assertTrue(game.respondToDiplomacyProposal(false));
    }

    private static void research(GameState game, String technology) {
        game.selectAction(GameState.Action.RESEARCH);
        assertTrue(game.selectResearchTechnology(technology));
        assertTrue(game.acceptSelectedAction());
    }

    private static void produce(GameState game, String category) {
        game.selectAction(GameState.Action.PRODUCTION);
        assertTrue(game.configureProduction(category, 100));
        assertTrue(game.acceptSelectedAction());
    }

    private static void resources(GameState game) {
        game.selectAction(GameState.Action.RESOURCES);
        assertTrue(game.acceptSelectedAction());
    }

    private static void advance(WorldDominationGame app) throws Exception {
        Method method = WorldDominationGame.class.getDeclaredMethod("fixedUpdate", float.class);
        method.setAccessible(true);
        method.invoke(app, 1f / 24f);
    }

    private static void invoke(WorldDominationGame app, String name) throws Exception {
        Method method = WorldDominationGame.class.getDeclaredMethod(name);
        method.setAccessible(true);
        method.invoke(app);
    }

    private static Field field(Class<?> owner, String name) throws Exception {
        Field field = owner.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }

    private static CityShrinkSequence canonicalCity(BattlefieldCityRenderer cities) {
        try {
            Object state = field(BattlefieldCityRenderer.class, "canonicalState").get(cities);
            CityShrinkSequence[] sequences = (CityShrinkSequence[])
                    field(state.getClass(), "citySequences").get(state);
            return sequences[CITY];
        } catch (Exception error) {
            throw new AssertionError("canonical city bundle", error);
        }
    }

    private static int canonicalCloudCount(BattlefieldCityRenderer cities) {
        try {
            Object clouds = field(BattlefieldCityRenderer.class,
                    "bioloadCloudRenderer").get(cities);
            Object state = field(clouds.getClass(), "canonicalState").get(clouds);
            Object[] fields = (Object[]) field(state.getClass(), "cityClouds").get(state);
            return fields[CITY] == null ? 0 : BioloadCloudAnimation.CLOUD_COUNT;
        } catch (Exception error) {
            throw new AssertionError("canonical cloud bundle", error);
        }
    }

    private static Row[] onePerTick(String file, int lastTick) throws Exception {
        Row[] rows = new Row[lastTick + 1];
        for (Row row : read(file)) rows[row.integer("tick")] = row;
        for (int tick = 0; tick <= lastTick; tick++) assertNotNull(file + " tick " + tick, rows[tick]);
        return rows;
    }

    private static Row[] namedUnit(String file, int lastTick, String unitName)
            throws Exception {
        Row[] rows = new Row[lastTick + 1];
        for (Row row : read(file)) {
            if (unitName.equals(row.text("unitName"))) rows[row.integer("tick")] = row;
        }
        return rows;
    }

    @SuppressWarnings("unchecked")
    private static List<Row>[] rowsByTick(String file, int lastTick) throws Exception {
        List<Row>[] result = new List[lastTick + 1];
        for (int tick = 0; tick <= lastTick; tick++) result[tick] = new ArrayList<>();
        for (Row row : read(file)) result[row.integer("tick")].add(row);
        return result;
    }

    private static List<Row> read(String file) throws Exception {
        List<Row> rows = new ArrayList<>();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                InstrumentationRegistry.getInstrumentation().getContext().getAssets().open(file),
                StandardCharsets.UTF_8))) {
            String headerLine = reader.readLine();
            assertNotNull(file + " header", headerLine);
            List<String> headers = parseCsv(headerLine);
            String line;
            while ((line = reader.readLine()) != null) {
                List<String> values = parseCsv(line);
                assertEquals(file + " CSV columns", headers.size(), values.size());
                Map<String, String> cells = new HashMap<>();
                for (int index = 0; index < headers.size(); index++)
                    cells.put(headers.get(index), values.get(index));
                rows.add(new Row(cells));
            }
        }
        return rows;
    }

    /** RFC 4180 field quoting, including escaped quotes in fixture JSON columns. */
    private static List<String> parseCsv(String line) {
        List<String> fields = new ArrayList<>();
        StringBuilder field = new StringBuilder();
        boolean quoted = false;
        for (int index = 0; index < line.length(); index++) {
            char ch = line.charAt(index);
            if (ch == '"') {
                if (quoted && index + 1 < line.length() && line.charAt(index + 1) == '"') {
                    field.append('"'); index++;
                } else quoted = !quoted;
            } else if (ch == ',' && !quoted) {
                fields.add(field.toString()); field.setLength(0);
            } else field.append(ch);
        }
        fields.add(field.toString());
        assertFalse("unterminated quoted CSV field", quoted);
        return fields;
    }

    private static final class Row {
        private final Map<String, String> values;
        Row(Map<String, String> values) { this.values = values; }
        String text(String key) { return values.get(key); }
        boolean has(String key) { return values.containsKey(key) && !values.get(key).isEmpty(); }
        boolean bool(String key) { return "True".equals(text(key)); }
        int integer(String key) { return (int) Double.parseDouble(text(key)); }
        double number(String key) { return Double.parseDouble(text(key)); }
    }
}
