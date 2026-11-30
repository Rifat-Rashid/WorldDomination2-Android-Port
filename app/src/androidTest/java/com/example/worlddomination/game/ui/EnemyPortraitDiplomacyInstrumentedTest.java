package com.example.worlddomination.game.ui;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.PixmapIO;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.utils.ScreenUtils;
import com.badlogic.gdx.utils.viewport.Viewport;
import com.example.worlddomination.MainActivity;
import com.example.worlddomination.game.WorldDominationGame;
import com.example.worlddomination.game.assets.OriginalFlashAnimationAssets;
import com.example.worlddomination.game.persistence.GameSaveCodec;
import com.example.worlddomination.game.simulation.GameSetup;
import com.example.worlddomination.game.simulation.GameState;
import com.example.worlddomination.testing.GameActivityScenario;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.File;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

@RunWith(AndroidJUnit4.class)
public final class EnemyPortraitDiplomacyInstrumentedTest {
    @Test public void tapsUseDrawnRivalCardsAndRespectGesturesAndOverlays() throws Exception {
        runWithGame(EnemyPortraitDiplomacyInstrumentedTest::checkPortraits);
    }

    @Test public void regardMeterAndPortraitHoverMatchOriginalWithoutSelectingAnAction()
            throws Exception {
        runWithGame(EnemyPortraitDiplomacyInstrumentedTest::checkRivalRegard);
    }

    @FunctionalInterface private interface GameCheck {
        void run(WorldDominationGame view) throws Exception;
    }

    private static void runWithGame(GameCheck check) throws Exception {
        try (GameActivityScenario scenario = GameActivityScenario.launch(MainActivity.class)) {
            CountDownLatch done = new CountDownLatch(1);
            AtomicReference<Throwable> failure = new AtomicReference<>();
            scenario.onActivity(activity -> Gdx.app.postRunnable(() -> {
                try {
                    check.run((WorldDominationGame) activity.getApplicationListener());
                } catch (Throwable error) {
                    failure.set(error);
                } finally {
                    done.countDown();
                }
            }));
            assertTrue("Android GL thread did not finish the portrait input test",
                    done.await(60, TimeUnit.SECONDS));
            if (failure.get() != null) throw new AssertionError("Rival portrait input", failure.get());
        }
    }

    private static void checkRivalRegard(WorldDominationGame view) throws Exception {
        // Same unmodified opening state as the independently executed Python phone capture.
        GameSetup setup = new GameSetup(0L);
        assertTrue(setup.toggleOpponent(0));
        GameState game = new GameState(setup);
        assertEquals(50d, game.getPlayerState(1).getRegardTowardExact(0), 0d);
        activateMatch(view, game);
        stableFrame(view);
        assertSame(view, Gdx.input.getInputProcessor());

        Rectangle[] cards = field(view, "portraitCards");
        Rectangle face = cards[0];
        Rectangle meter = new Rectangle();
        RivalPortraitLayout.regardMeterBounds(face, meter);
        Rectangle strip = field(view, "portraitStrip");
        Rectangle header = field(view, "centerHeader");
        SourceRivalRelationship relationship = field(view, "rivalRelationship");
        int[] blankStrip = sample(view, strip, 360, 17);
        int[] restMeter = sample(view, meter, 8, 72);
        byte[] before = GameSaveCodec.encode(game);

        hover(view, face.x + face.width / 2f, face.y + face.height / 2f);
        assertEquals("The living portrait rolls over to the original regard3 label",
                33, relationship.getTextFrame());
        assertNull(game.getSelectedAction());
        hover(view, header.x + 1f, header.y + 1f);
        assertEquals("Rollover exit clears the original strip", 1, relationship.getTextFrame());

        Vector2 meterPress = screen(view, meter.x + meter.width / 2f, meter.y + meter.height / 2f);
        view.touchDown((int) meterPress.x, (int) meterPress.y, 0, 0);
        assertEquals("Holding the meter immediately shows its relationship", 33, relationship.getTextFrame());
        assertNull(game.getSelectedAction());
        view.touchUp((int) meterPress.x, (int) meterPress.y, 0, 0);
        assertEquals("Meter tap starts the mood and leaves it visible on release",
                33, relationship.getTextFrame());
        assertEquals(1, relationship.getPulseFrame(1));
        assertNull("A meter tap does not press Diplomacy", game.getSelectedAction());
        stableFrame(view);
        int[] shownStrip = sample(view, strip, 360, 17);
        assertSourceText(shownStrip, blankStrip);

        Method update = WorldDominationGame.class.getDeclaredMethod("fixedUpdate", float.class);
        update.setAccessible(true);
        double[] luminance = new double[8];
        for (int tick = 1; tick <= 7; tick++) {
            update.invoke(view, 1f / 24f);
            assertEquals("Original highlight frame after tick " + tick,
                    tick < 7 ? tick + 1 : 1, relationship.getPulseFrame(1));
            assertEquals(33, relationship.getTextFrame());
            stableFrame(view);
            luminance[tick] = whitening(sample(view, meter, 8, 72), restMeter);
            if (tick == 3) capture("source-rival-regard-hover.png");
        }
        assertSourcePulse(luminance);

        for (int tick = 8; tick <= 107; tick++) update.invoke(view, 1f / 24f);
        assertEquals("Original 4.5-second tooltip survives tick 107", 33, relationship.getTextFrame());
        update.invoke(view, 1f / 24f);
        assertEquals("Original 4.5-second tooltip expires on tick 108", 1, relationship.getTextFrame());
        stableFrame(view);
        assertArrayEquals("No tooltip ink remains in the authored strip",
                blankStrip, sample(view, strip, 360, 17));
        capture("source-rival-regard-expired.png");
        assertArrayEquals("Hover, meter press and timer leave the canonical state and RNG unchanged",
                before, GameSaveCodec.encode(game));

        tap(view, face);
        assertEquals("Face touch keeps the standard Diplomacy shortcut",
                GameState.Action.DIPLOMACY, game.getSelectedAction());
        assertEquals(1, game.getSelectedTargetPlayer());
        assertEquals("Face touch also exposes its original meter mood",
                33, relationship.getTextFrame());
    }

    private static void assertSourceText(int[] shown, int[] blank) throws Exception {
        int[] sourceShown = oracle("text-open", 360, 17);
        int[] sourceBlank = oracle("text-closed", 360, 17);
        boolean[] sourceInk = greenInk(sourceShown, sourceBlank);
        boolean[] nativeInk = greenInk(shown, blank);
        int sourceCount = 0, nativeCount = 0, nearSource = 0, nearNative = 0;
        for (int index = 0; index < shown.length; index++) {
            int x = index % 360, y = index / 360;
            if (sourceInk[index]) {
                sourceCount++;
                if (inkNear(nativeInk, x, y)) nearNative++;
            }
            if (nativeInk[index]) {
                nativeCount++;
                if (inkNear(sourceInk, x, y)) nearSource++;
            }
        }
        assertTrue("Independent original tooltip contains bright green glyphs", sourceCount > 300);
        assertTrue("Native tooltip contains the source green glyphs: " + nativeCount, nativeCount > 120);
        assertTrue("Source glyph coverage: " + nearNative + "/" + sourceCount,
                nearNative * 10 >= sourceCount * 7);
        assertTrue("Native glyph registration: " + nearSource + "/" + nativeCount,
                nearSource * 10 >= nativeCount * 7);
    }

    private static boolean[] greenInk(int[] open, int[] base) {
        boolean[] ink = new boolean[open.length];
        for (int i = 0; i < open.length; i++) {
            int color = open[i];
            int green = channel(color, 8);
            ink[i] = green >= 100 && green - Math.max(channel(color, 16), channel(color, 0)) >= 40
                    && green - channel(base[i], 8) >= 30;
        }
        return ink;
    }

    /** The reference stage is sampled down to a ten-point handset strip. */
    private static boolean inkNear(boolean[] ink, int x, int y) {
        for (int row = Math.max(0, y - 2); row <= Math.min(16, y + 2); row++) {
            for (int col = Math.max(0, x - 3); col <= Math.min(359, x + 3); col++) {
                if (ink[row * 360 + col]) return true;
            }
        }
        return false;
    }

    private static void assertSourcePulse(double[] luminance) throws Exception {
        double sourcePeak = whitening(oracle("pulse-peak", 8, 72), oracle("pulse-rest", 8, 72));
        double nativePeak = luminance[3];
        assertTrue("The source pulse has visible RGB gain", sourcePeak > 24d);
        assertTrue("The native pulse visibly lightens the original meter region: " + nativePeak,
                nativePeak > 7d);
        assertEquals(luminance[1] * 2, luminance[2], nativePeak * .14d);
        assertEquals(luminance[1] * 3, nativePeak, nativePeak * .17d);
        assertEquals(luminance[2], luminance[4], nativePeak * .14d);
        assertEquals(luminance[1], luminance[5], nativePeak * .14d);
        assertEquals(0d, luminance[6], 1d);
        assertEquals(0d, luminance[7], 1d);
    }

    private static double whitening(int[] open, int[] base) {
        long sum = 0;
        for (int i = 0; i < open.length; i++) {
            for (int shift = 0; shift <= 16; shift += 8) {
                sum += Math.max(0, channel(open[i], shift) - channel(base[i], shift));
            }
        }
        return sum / (3d * open.length);
    }

    private static int channel(int color, int shift) { return (color >>> shift) & 255; }

    private static int[] oracle(String asset, int width, int height) throws Exception {
        try (InputStream stream = InstrumentationRegistry.getInstrumentation().getContext()
                .getAssets().open("source-rival-regard/" + asset + ".png")) {
            Bitmap original = BitmapFactory.decodeStream(stream);
            assertNotNull(asset, original);
            try {
                assertEquals(width, original.getWidth());
                assertEquals(height, original.getHeight());
                int[] colors = new int[width * height];
                original.getPixels(colors, 0, width, 0, 0, width, height);
                return colors;
            } finally { original.recycle(); }
        }
    }

    private static int[] sample(WorldDominationGame view, Rectangle area, int width, int height)
            throws Exception {
        Viewport viewport = field(view, "viewport");
        int framebufferWidth = Gdx.graphics.getBackBufferWidth();
        int framebufferHeight = Gdx.graphics.getBackBufferHeight();
        Pixmap pixels = ScreenUtils.getFrameBufferPixmap(0, 0, framebufferWidth, framebufferHeight);
        try {
            int[] result = new int[width * height];
            Vector2 point = new Vector2();
            for (int y = 0; y < height; y++) {
                for (int x = 0; x < width; x++) {
                    point.set(area.x + area.width * (x + .5f) / width,
                            area.y + area.height * (1f - (y + .5f) / height));
                    viewport.project(point);
                    int px = (int) (point.x * framebufferWidth / Gdx.graphics.getWidth());
                    int py = (int) (point.y * framebufferHeight / Gdx.graphics.getHeight());
                    result[y * width + x] = pixels.getPixel(px, py) >>> 8;
                }
            }
            return result;
        } finally { pixels.dispose(); }
    }

    private static void hover(WorldDominationGame view, float x, float y) throws Exception {
        Vector2 point = screen(view, x, y);
        Gdx.input.getInputProcessor().mouseMoved((int) point.x, (int) point.y);
    }

    private static void stableFrame(WorldDominationGame view) throws Exception {
        Field skip = WorldDominationGame.class.getDeclaredField("skipNextFrameDelta");
        skip.setAccessible(true);
        skip.setBoolean(view, true);
        view.render();
    }

    private static void checkPortraits(WorldDominationGame view) throws Exception {
        GameSetup setup = new GameSetup(17L);
        assertTrue(setup.toggleOpponent(9));
        assertTrue(setup.toggleOpponent(14));
        GameState game = new GameState(setup);
        activateMatch(view, game);
        view.render();

        Rectangle[] cards = field(view, "portraitCards");
        assertOriginalEmptyWells(view, cards);
        capture("source-two-rivals-and-empty-wells.png");
        SourceActionMenuState actionMenu = field(view, "sourceActionMenu");

        tap(view, field(view, "settingsButton"));
        GameSettingsMenu settings = field(view, "settingsMenu");
        assertTrue(settings.isOpen());
        tap(view, cards[1]);
        assertNull(game.getSelectedAction());
        tap(view, settings.close);
        assertFalse(settings.isOpen());

        float x = cards[1].x + cards[1].width / 2f;
        float y = cards[1].y + cards[1].height / 2f;
        Vector2 start = screen(view, x, y);
        Vector2 drag = screen(view, x + 30f, y);
        view.touchDown((int) start.x, (int) start.y, 0, 0);
        view.touchDragged((int) drag.x, (int) drag.y, 0);
        view.touchUp((int) start.x, (int) start.y, 0, 0);
        assertNull(game.getSelectedAction());

        int previousTarget = game.getSelectedTargetPlayer();
        tap(view, cards[2]);
        assertEquals("Source empty well opens generic Diplomacy",
                GameState.Action.DIPLOMACY, game.getSelectedAction());
        assertFalse("Empty well leaves the leader unselected", actionMenu.hasLeader());
        assertEquals(previousTarget, game.getSelectedTargetPlayer());
        assertFalse("Generic Diplomacy cannot queue terms without a leader", actionMenu.canAcceptFromMap(game));

        tap(view, cards[1]);
        assertEquals(GameState.Action.DIPLOMACY, game.getSelectedAction());
        assertTrue(actionMenu.hasLeader());
        assertEquals(2, game.getSelectedTargetPlayer());
        assertEquals(14, game.getPlayerState(game.getSelectedTargetPlayer()).getLeaderId());
        tap(view, cards[3]);
        assertTrue(actionMenu.hasLeader());
        assertEquals("The second empty well preserves the current target", 2,
                game.getSelectedTargetPlayer());

        assertTrue((boolean) field(view, "modalOpen"));
        tap(view, field(view, "actionMapButton"));
        assertFalse((boolean) field(view, "modalOpen"));
        tap(view, cards[0]);
        assertEquals(1, game.getSelectedTargetPlayer());
        assertFalse("Retargeting the same action keeps the map open", (boolean) field(view, "modalOpen"));

        tap(view, field(view, "helpButton"));
        SourceHelpState help = field(view, "helpState");
        assertTrue(help.isOpen());
        tap(view, cards[0]);
        assertFalse(help.isOpen());
        assertEquals(GameState.Action.DIPLOMACY, game.getSelectedAction());
        assertTrue(actionMenu.hasLeader());
        assertEquals(1, game.getSelectedTargetPlayer());

        assertTrue(view.keyDown(Input.Keys.BACK));
        assertTrue(game.submitDiplomacyProposal(1, 0, 3));
        tap(view, cards[1]);
        assertNull(game.getSelectedAction());
        assertNotNull(game.getPendingHumanDiplomacyProposal());
    }

    private static void activateMatch(WorldDominationGame view, GameState game) throws Exception {
        SplashScreenState splash = field(view, "splashState");
        splash.dismiss();
        Method activateGame = WorldDominationGame.class.getDeclaredMethod("activateGame", GameState.class);
        activateGame.setAccessible(true);
        activateGame.invoke(view, game);
        awaitPortraitArtwork(view);
    }

    private static void awaitPortraitArtwork(WorldDominationGame view) throws Exception {
        OriginalFlashAnimationAssets assets = field(view, "flashAnimationAssets");
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(30);
        while (!assets.areCenterUiAssetsLoaded() && System.nanoTime() < deadline) {
            assets.update();
            Thread.sleep(10);
        }
        assertTrue("Early portrait artwork must be loaded", assets.areCenterUiAssetsLoaded());
    }

    private static void assertOriginalEmptyWells(WorldDominationGame view, Rectangle[] cards)
            throws Exception {
        Rectangle header = field(view, "centerHeader");
        float step = Math.min(84f, (header.width - 16f) / 4f);
        float start = header.x + header.width / 2f - 2f * step;
        int[] players = field(view, "portraitPlayerIds");
        assertEquals("The original header keeps four wells", 4, cards.length);
        for (int slot = 0; slot < cards.length; slot++) {
            assertEquals("Stable authored slot " + slot, start + slot * step, cards[slot].x, .001f);
            assertEquals(step - 3, cards[slot].width, .001f);
            assertEquals(slot < 2 ? slot + 1 : -1, players[slot]);
        }
        // The original empty slot's visible crop comes from the underlying HUD bitmap.
        int[][] sourceColors = {{62, 77, 80}, {32, 40, 42}, {5, 5, 5}};
        float[] sourceRows = {10f, 31f, 51f};
        Viewport viewport = field(view, "viewport");
        Rectangle empty = cards[2];
        float scale = Math.min((empty.width - 10f) / 61f, (empty.height - 6f) / 65f);
        for (int row = 0; row < sourceRows.length; row++) {
            Vector2 point = viewport.project(new Vector2(empty.x + empty.width / 2f,
                    empty.y + empty.height / 2f + (32.5f - sourceRows[row]) * scale));
            byte[] pixel = ScreenUtils.getFrameBufferPixels(Math.round(point.x), Math.round(point.y),
                    1, 1, false);
            int distance = 0;
            for (int channel = 0; channel < 3; channel++) {
                distance += Math.abs((pixel[channel] & 255) - sourceColors[row][channel]);
            }
            assertTrue("Original empty-well shade at row " + row + " has distance " + distance,
                    distance <= 37);
        }
    }

    private static void capture(String name) {
        int width = Gdx.graphics.getBackBufferWidth();
        int height = Gdx.graphics.getBackBufferHeight();
        Pixmap image = new Pixmap(width, height, Pixmap.Format.RGBA8888);
        try {
            image.getPixels().put(ScreenUtils.getFrameBufferPixels(0, 0, width, height, true));
            File dir = InstrumentationRegistry.getInstrumentation().getTargetContext()
                    .getExternalFilesDir("beta-ui-evidence");
            assertNotNull(dir);
            PixmapIO.writePNG(Gdx.files.absolute(new File(dir, name).getAbsolutePath()), image);
        } finally { image.dispose(); }
    }

    private static void tap(WorldDominationGame view, Rectangle bounds) throws Exception {
        Vector2 point = screen(view, bounds.x + bounds.width / 2f, bounds.y + bounds.height / 2f);
        view.touchDown((int) point.x, (int) point.y, 0, 0);
        view.touchUp((int) point.x, (int) point.y, 0, 0);
    }

    private static Vector2 screen(WorldDominationGame view, float x, float y) throws Exception {
        Viewport viewport = field(view, "viewport");
        Vector2 point = viewport.project(new Vector2(x, y));
        return point.set(Math.round(point.x), Gdx.graphics.getHeight() - Math.round(point.y));
    }

    @SuppressWarnings("unchecked")
    private static <T> T field(WorldDominationGame view, String name) throws Exception {
        Field field = WorldDominationGame.class.getDeclaredField(name);
        field.setAccessible(true);
        return (T) field.get(view);
    }
}
