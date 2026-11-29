package com.example.worlddomination.game.ui;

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
import com.example.worlddomination.game.simulation.GameSetup;
import com.example.worlddomination.game.simulation.GameState;
import com.example.worlddomination.testing.GameActivityScenario;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.File;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

@RunWith(AndroidJUnit4.class)
public final class EnemyPortraitDiplomacyInstrumentedTest {
    @Test public void tapsUseDrawnRivalCardsAndRespectGesturesAndOverlays() throws Exception {
        try (GameActivityScenario scenario = GameActivityScenario.launch(MainActivity.class)) {
            CountDownLatch done = new CountDownLatch(1);
            AtomicReference<Throwable> failure = new AtomicReference<>();
            scenario.onActivity(activity -> Gdx.app.postRunnable(() -> {
                try {
                    checkPortraits((WorldDominationGame) activity.getApplicationListener());
                } catch (Throwable error) {
                    failure.set(error);
                } finally {
                    done.countDown();
                }
            }));
            assertTrue("Android GL thread did not finish the portrait tap test", done.await(60, TimeUnit.SECONDS));
            if (failure.get() != null) throw new AssertionError("Enemy portrait tap routing", failure.get());
        }
    }

    private static void checkPortraits(WorldDominationGame view) throws Exception {
        GameSetup setup = new GameSetup(17L);
        assertTrue(setup.toggleOpponent(9));
        assertTrue(setup.toggleOpponent(14));
        GameState game = new GameState(setup);
        SplashScreenState splash = field(view, "splashState");
        splash.dismiss();
        Method activateGame = WorldDominationGame.class.getDeclaredMethod("activateGame", GameState.class);
        activateGame.setAccessible(true);
        activateGame.invoke(view, game);
        awaitPortraitArtwork(view);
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
