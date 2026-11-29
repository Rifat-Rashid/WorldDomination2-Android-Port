package com.example.worlddomination.game.rendering;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.PixmapIO;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.utils.ScreenUtils;
import com.badlogic.gdx.utils.viewport.Viewport;
import com.example.worlddomination.MainActivity;
import com.example.worlddomination.game.WorldDominationGame;
import com.example.worlddomination.game.assets.OriginalFlashAnimationAssets;
import com.example.worlddomination.game.simulation.GameSetup;
import com.example.worlddomination.game.simulation.GameState;
import com.example.worlddomination.game.ui.SplashScreenState;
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
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

@RunWith(AndroidJUnit4.class)
public final class SourceRivalCeasefireInstrumentedTest {
    // Opaque white on source shape 3108 transformed by WD_colors, with source opacity.
    private static final int[][] SOURCE_TINTS = {
            {38, 188, 255, 255}, {255, 0, 0, 191}, {255, 198, 0, 255},
            {255, 255, 0, 191}, {0, 255, 0, 191}
    };

    @Test public void authoredCeasefireBadgesFollowAcceptedTermsAndPeerOrder() throws Exception {
        try (GameActivityScenario scenario = GameActivityScenario.launch(MainActivity.class)) {
            CountDownLatch done = new CountDownLatch(1);
            AtomicReference<Throwable> failure = new AtomicReference<>();
            scenario.onActivity(activity -> Gdx.app.postRunnable(() -> {
                WorldDominationGame app = (WorldDominationGame) activity.getApplicationListener();
                try {
                    checkCeasefire(app);
                } catch (Throwable error) {
                    cleanFailedDrawing(app, error);
                    failure.set(error);
                } finally {
                    done.countDown();
                }
            }));
            assertTrue("Ceasefire badge Android test timed out", done.await(90, TimeUnit.SECONDS));
            if (failure.get() != null) throw new AssertionError("Ceasefire badge HUD", failure.get());
        }
    }

    private static void checkCeasefire(WorldDominationGame app) throws Exception {
        GameSetup setup = new GameSetup(11L);
        setup.setDifficulty(0);
        for (int leader : new int[]{5, 9, 13, 18}) assertTrue(setup.toggleOpponent(leader));
        GameState game = new GameState(setup);
        assertEquals(3, game.getHuman().getPlayerColor());
        ((SplashScreenState) member("splashState").get(app)).dismiss();
        Method activate = WorldDominationGame.class.getDeclaredMethod("activateGame", GameState.class);
        activate.setAccessible(true);
        activate.invoke(app, game);
        awaitArtwork(app);
        render(app);
        Rectangle[] cards = (Rectangle[]) member("portraitCards").get(app);
        Viewport viewport = (Viewport) member("viewport").get(app);
        Rectangle strip = (Rectangle) member("portraitStrip").get(app);
        assertEquals(2, ((int[]) member("portraitPlayerIds").get(app))[1]);

        // The recovered seed-11 Easy campaign receives and accepts rival 2's option 4.
        // The matching source phone captures retain the icon at zero turns, during turn 7.
        Pixmap before = null;
        try {
            for (int turn = 1; turn <= 8; turn++) {
                if (turn == 2) {
                    GameState.DiplomacyProposal proposal = game.getPendingHumanDiplomacyProposal();
                    assertNotNull(proposal);
                    assertEquals(2, proposal.proposerId);
                    assertEquals(4, proposal.optionIndex);
                    assertTrue(game.respondToDiplomacyProposal(true));
                }
                game.selectAction(GameState.Action.RESOURCES);
                assertTrue(game.acceptSelectedAction());
                game.selectAction(GameState.Action.MASS_MEDIA);
                assertTrue(game.acceptSelectedAction());
                game.confirmTurn();
                boolean active = turn >= 2 && turn <= 7;
                assertEquals(turn, game.getTurn());
                assertEquals(active, game.getHuman().hasCeasefireWith(2));
                assertEquals(active ? 7 - turn : 0, game.getHuman().getCeasefireTurnsWith(2));
                render(app);
                if (turn == 1) {
                    before = screen();
                } else if (turn == 2 || turn == 7 || turn == 8) {
                    Pixmap current = screen();
                    try {
                        // Sample the center spine of shape 3108 and an empty corner of its crop.
                        Vector2 spine = lowerBadgePoint(viewport, cards[1], strip, 49.1f, 54.4f);
                        Vector2 empty = lowerBadgePoint(viewport, cards[1], strip, 39.35f, 46.3f);
                        assertEquals("A transparent corner retains its portrait on turn " + turn,
                                pixel(before, empty), pixel(current, empty));
                        if (active) {
                            assertStroke(before, current, spine, SOURCE_TINTS[2]);
                            // The lower arc must still show above the header strip.
                            Vector2 rim = lowerBadgePoint(viewport, cards[1], strip, 49.1f, 63.9f);
                            assertStroke(before, current, rim, SOURCE_TINTS[2]);
                        } else {
                            assertEquals("The original portrait returns after expiry",
                                    pixel(before, spine), pixel(current, spine));
                        }
                        save(current, "source-rival-ceasefire-turn-" + turn + ".png");
                    } finally {
                        current.dispose();
                    }
                }
            }
        } finally {
            if (before != null) before.dispose();
        }

        // A controlled display probe sets the same active terms on both parties. Insert
        // them in the opposite order to prove the display follows the source player scan.
        Pixmap noPeers = screen();
        try {
            agree(game, 1, 4);
            agree(game, 1, 2);
            agree(game, 1, 3);
            render(app);
            Pixmap peers = screen();
            try {
                assertStroke(noPeers, peers, stagePoint(viewport, cards[0], 9.42f, 9.40f),
                        SOURCE_TINTS[game.getPlayerState(2).getPlayerColor() - 1]);
                assertStroke(noPeers, peers, stagePoint(viewport, cards[0], 30.17f, 9.40f),
                        SOURCE_TINTS[game.getPlayerState(3).getPlayerColor() - 1]);
                assertStroke(noPeers, peers, stagePoint(viewport, cards[0], 50.92f, 9.40f),
                        SOURCE_TINTS[game.getPlayerState(4).getPlayerColor() - 1]);
                save(peers, "source-rival-ceasefire-peers.png");
            } finally {
                peers.dispose();
            }
        } finally {
            noPeers.dispose();
        }
    }

    private static void agree(GameState game, int first, int second) throws Exception {
        Field turns = GameState.PlayerState.class.getDeclaredField("ceasefireTurns");
        turns.setAccessible(true);
        ((int[]) turns.get(game.getPlayerState(first)))[second] = 4;
        ((int[]) turns.get(game.getPlayerState(second)))[first] = 4;
    }

    private static Vector2 lowerBadgePoint(Viewport viewport, Rectangle card, Rectangle strip,
                                          float x, float y) {
        float scale = Math.min((card.width - 10f) / 61f, (card.height - 6f) / 65f);
        float bottom = Math.max(card.y + (card.height - 65f * scale) / 2f,
                strip.y + strip.height - scale);
        return viewport.project(new Vector2(card.x + card.width / 2f + (x - 30.5f) * scale,
                bottom + (65f - y) * scale));
    }

    private static Vector2 stagePoint(Viewport viewport, Rectangle card, float x, float y) {
        float scale = Math.min((card.width - 10f) / 61f, (card.height - 6f) / 65f);
        return viewport.project(new Vector2(card.x + card.width / 2f + (x - 30.5f) * scale,
                card.y + card.height / 2f + (32.5f - y) * scale));
    }

    private static int pixel(Pixmap image, Vector2 point) {
        return image.getPixel(Math.round(point.x), image.getHeight() - 1 - Math.round(point.y));
    }

    private static void assertStroke(Pixmap before, Pixmap after, Vector2 point, int[] tint) {
        int closest = Integer.MAX_VALUE;
        int changed = 0;
        for (int dy = -1; dy <= 1; dy++) {
            for (int dx = -1; dx <= 1; dx++) {
                Vector2 sample = new Vector2(point.x + dx, point.y + dy);
                int old = pixel(before, sample);
                int actual = pixel(after, sample);
                int expectedDistance = 0;
                int change = 0;
                for (int channel = 0; channel < 3; channel++) {
                    int shift = 24 - channel * 8;
                    int base = old >>> shift & 255;
                    int result = actual >>> shift & 255;
                    int target = (tint[channel] * tint[3] + base * (255 - tint[3])) / 255;
                    expectedDistance += Math.abs(target - result);
                    change += Math.abs(base - result);
                }
                closest = Math.min(closest, expectedDistance);
                if (change > 35) changed++;
            }
        }
        assertTrue("Source tinted vector must alter the portrait near " + point, changed >= 2);
        assertTrue("Source tint distance " + closest + " at " + point, closest <= 38);
    }

    private static void awaitArtwork(WorldDominationGame app) throws Exception {
        OriginalFlashAnimationAssets assets = (OriginalFlashAnimationAssets)
                member("flashAnimationAssets").get(app);
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(40);
        while (!assets.areCenterUiAssetsLoaded() && System.nanoTime() < deadline) {
            assets.update();
            Thread.sleep(10);
        }
        assertTrue("The early gameplay artwork must be ready", assets.areCenterUiAssetsLoaded());
    }

    private static Field member(String name) throws Exception {
        Field field = WorldDominationGame.class.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }

    private static void cleanFailedDrawing(WorldDominationGame app, Throwable failure) {
        try {
            SpriteBatch batch = (SpriteBatch) member("batch").get(app);
            if (batch != null && batch.isDrawing()) batch.end();
        } catch (Throwable cleanup) {
            failure.addSuppressed(cleanup);
        }
    }
    private static void render(WorldDominationGame app) throws Exception {
        member("skipNextFrameDelta").setBoolean(app, true);
        app.render();
    }

    private static Pixmap screen() {
        int width = Gdx.graphics.getBackBufferWidth();
        int height = Gdx.graphics.getBackBufferHeight();
        Pixmap image = new Pixmap(width, height, Pixmap.Format.RGBA8888);
        image.getPixels().put(ScreenUtils.getFrameBufferPixels(0, 0, width, height, true));
        return image;
    }

    private static void save(Pixmap image, String name) {
        File directory = InstrumentationRegistry.getInstrumentation().getTargetContext()
                .getExternalFilesDir("beta-ui-evidence");
        assertNotNull(directory);
        PixmapIO.writePNG(Gdx.files.absolute(new File(directory, name).getAbsolutePath()), image);
    }
}
