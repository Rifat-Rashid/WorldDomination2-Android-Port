package com.example.worlddomination.game.assets;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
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
import com.example.worlddomination.MainActivity;
import com.example.worlddomination.game.WorldDominationGame;
import com.example.worlddomination.game.persistence.GameSaveStore;
import com.example.worlddomination.game.ui.BattlefieldCityLayout;
import com.example.worlddomination.game.rendering.SourceActionMenuRenderer;
import com.example.worlddomination.game.simulation.GameState;
import com.example.worlddomination.game.ui.ScrollPaneState;
import com.example.worlddomination.game.ui.SetupScreenLayout;
import com.example.worlddomination.game.ui.TitleMenuLayout;
import com.example.worlddomination.platform.persistence.AndroidGameSaveStore;
import com.example.worlddomination.game.rendering.FlashAnimationTimeline;
import com.example.worlddomination.game.rendering.FlashBattleUnitRenderer;
import com.example.worlddomination.game.rendering.BattleExplosionRenderer;
import com.example.worlddomination.game.simulation.GameSetup;
import com.example.worlddomination.testing.GameActivityScenario;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.File;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

/** Verifies real source portraits are drawable before unrelated Flash art is ready. */
@RunWith(AndroidJUnit4.class)
public final class EarlySetupPortraitsInstrumentedTest {
    @Test
    public void everySourceLeaderPortraitPaintsBeforeFlagDialogAndBattleStages() throws Exception {
        CountDownLatch portraitPublished = new CountDownLatch(1);
        CountDownLatch allowLaterStages = new CountDownLatch(1);
        AtomicReference<OriginalFlashAnimationAssets> owned = new AtomicReference<>();
        try (GameActivityScenario scenario = GameActivityScenario.launch(MainActivity.class)) {
            try {
                onGlThread(scenario, () -> {
                    owned.set(new OriginalFlashAnimationAssets(() -> {
                        portraitPublished.countDown();
                        try {
                            if (!allowLaterStages.await(90, TimeUnit.SECONDS)) {
                                throw new IllegalStateException("Later Flash stages were not released");
                            }
                        } catch (InterruptedException error) {
                            Thread.currentThread().interrupt();
                            throw new IllegalStateException("Flash loader interrupted", error);
                        }
                    }));
                    return null;
                });
                assertTrue("Portrait stage was not published",
                        portraitPublished.await(60, TimeUnit.SECONDS));

                onGlThread(scenario, () -> {
                    OriginalFlashAnimationAssets assets = owned.get();
                    long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(45);
                    while (!assets.areSetupPortraitsLoaded() && System.nanoTime() < deadline) {
                        assets.update();
                        Thread.sleep(10);
                    }
                    assertTrue("Stage-one portrait atlas was not uploaded",
                            assets.areSetupPortraitsLoaded());
                    assertFalse("Flag shapes must remain in the later atlas",
                            assets.areBattlefieldFlagsLoaded());
                    assertFalse("Center dialog art must remain in the later atlas",
                            assets.areCenterUiAssetsLoaded());
                    assertFalse("Full battle atlas must still be pending", assets.isLoaded());

                    FlashAnimationTimeline timeline = assets.getTimeline(
                            OriginalFlashAnimationAssets.LEADER_PORTRAITS_TIMELINE);
                    assertNotNull("Source leader timeline must be published first", timeline);
                    assertEquals("Source setup has 19 leaders", 19, GameSetup.leaders().size());
                    TextureRegion[] portraits = new TextureRegion[GameSetup.leaders().size()];
                    for (GameSetup.Leader leader : GameSetup.leaders()) {
                        FlashAnimationTimeline.Frame frame = timeline.getFrame(
                                leader.portraitFrame - 1);
                        assertNotNull("Missing source frame for " + leader.name, frame);
                        assertEquals("Wrong source portrait for " + leader.name,
                                3150 + leader.id * 2, frame.shapeId);
                        TextureRegion region = assets.getShape(frame.shapeId);
                        assertNotNull("Source portrait not cached early: " + leader.name,
                                region);
                        assertTrue("Portrait texture must survive EGL loss",
                                region.getTexture().isManaged());
                        portraits[leader.id] = region;
                    }
                    for (TextureRegion region : portraits) {
                        assertSame("All selectable portraits share one small GPU page",
                                portraits[0].getTexture(), region.getTexture());
                    }
                    assertTrue("Portrait page must fit within one MiB of RGBA pixels",
                            (long) portraits[0].getTexture().getWidth()
                                    * portraits[0].getTexture().getHeight() * 4 <= 1024 * 1024);
                    assertNotNull("Remove-leader art must share portrait stage",
                            assets.getShape(OriginalFlashAnimationAssets.SETUP_REMOVE_LEADER_SHAPE_ID));
                    assertAllPortraitsPaint(portraits);
                    assertEquals(GL20.GL_NO_ERROR, Gdx.gl.glGetError());
                    return null;
                });

                allowLaterStages.countDown();
                onGlThread(scenario, () -> {
                    OriginalFlashAnimationAssets assets = owned.get();
                    long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(90);
                    while (!(assets.areBattlefieldFlagsLoaded()
                            && assets.areCenterUiAssetsLoaded() && assets.isLoaded())
                            && System.nanoTime() < deadline) {
                        assets.update();
                        Thread.sleep(10);
                    }
                    assertTrue("Flag atlas did not finish", assets.areBattlefieldFlagsLoaded());
                    assertTrue("Dialog atlas did not finish", assets.areCenterUiAssetsLoaded());
                    assertTrue("Battle atlas did not finish", assets.isLoaded());
                    assertNotNull("Portrait must remain cached after later stages",
                            assets.getShape(3158));
                    assertEquals(GL20.GL_NO_ERROR, Gdx.gl.glGetError());
                    return null;
                });
            } finally {
                allowLaterStages.countDown();
                if (owned.get() != null) {
                    onGlThread(scenario, () -> {
                        OriginalFlashAnimationAssets assets = owned.get();
                        assets.dispose();
                        assets.dispose();
                        assertFalse(assets.areSetupPortraitsLoaded());
                        assertFalse(assets.areBattlefieldFlagsLoaded());
                        assertFalse(assets.isLoaded());
                        assertNull(assets.getShape(3158));
                        return null;
                    });
                }
            }
        }
    }

    @Test
    public void coldContinuePresentsAuthoredResearchOnTheFirstReadyFrame() throws Exception {
        verifyColdResearch(true);
    }

    @Test
    public void newMatchPresentsAuthoredResearchBeforeLoadingTheGameplayAtlas() throws Exception {
        verifyColdResearch(false);
    }

    private static void verifyColdResearch(boolean restoreSlot) throws Exception {
        CountDownLatch portraitPrepared = new CountDownLatch(1);
        CountDownLatch allowPortrait = new CountDownLatch(restoreSlot ? 1 : 0);
        CountDownLatch portraitPublished = new CountDownLatch(1);
        CountDownLatch allowGameplayAtlas = new CountDownLatch(1);
        File directory = Files.createTempDirectory(InstrumentationRegistry.getInstrumentation()
                .getTargetContext().getCacheDir().toPath(), "first-research").toFile();
        try (GameActivityScenario scenario = GameActivityScenario.launch(MainActivity.class)) {
            try {
                onGlThread(scenario, () -> {
                    OriginalFlashAnimationAssets assets = new OriginalFlashAnimationAssets(() -> {
                        portraitPrepared.countDown();
                        awaitStage(allowPortrait);
                    }, () -> {
                        portraitPublished.countDown();
                        awaitStage(allowGameplayAtlas);
                    });
                    field(WorldDominationGame.class, "flashAnimationAssets").set(app(), assets);
                    field(WorldDominationGame.class, "battleUnitRenderer").set(app(), new FlashBattleUnitRenderer(assets));
                    field(WorldDominationGame.class, "explosionRenderer").set(app(), new BattleExplosionRenderer(assets));
                    GameSaveStore store = AndroidGameSaveStore.create(directory);
                    if (restoreSlot) {
                        GameSetup setup = new GameSetup(0L);
                        setup.toggleOpponent(0);
                        store.save(2, new GameState(setup));
                    }
                    app().setGameSaveStore(store);
                    return null;
                });

                CountDownLatch launchStage = restoreSlot ? portraitPrepared : portraitPublished;
                assertTrue("Expected launch artwork stage did not finish",
                        launchStage.await(60, TimeUnit.SECONDS));
                onGlThread(scenario, () -> {
                    renderFrame();
                    TitleMenuLayout title = (TitleMenuLayout) value("titleMenu");
                    if (restoreSlot) {
                        tap(title.continueGame);
                        tap(title.slots[1]);
                    } else {
                        tap(title.newGame);
                        renderFrame();
                        SetupScreenLayout setup = (SetupScreenLayout) value("setupLayout");
                        tap(setup.leaderCards[0]);
                        tap(setup.startButton);
                    }
                    assertNotNull(value("game"));
                    renderFrame();
                    assertFalse("Unrelated gameplay artwork is held", artwork().areCenterUiAssetsLoaded());
                    if (restoreSlot) {
                        assertFalse(artwork().areResearchAssetsLoaded());
                        checkPendingResearch();
                        assertRasterDialogsWorkBeforeTheFlashAtlas();
                    }
                    tapAction(GameState.Action.RESEARCH);
                    assertEquals(GameState.Action.RESEARCH, game().getSelectedAction());
                    return null;
                });

                allowPortrait.countDown();
                assertTrue("Research and portraits were not published",
                        portraitPublished.await(60, TimeUnit.SECONDS));
                onGlThread(scenario, () -> {
                    // A single tap already requested Research. This is its first
                    // ready render, with other Flash stages still blocked.
                    renderFrame();
                    assertTrue(artwork().areResearchAssetsLoaded());
                    assertFalse(artwork().areCenterUiAssetsLoaded());
                    assertFalse(artwork().isLoaded());
                    assertEquals(GameState.Action.RESEARCH, game().getSelectedAction());
                    int color = researchListPixel();
                    int red = color >>> 24 & 255, green = color >>> 16 & 255, blue = color >>> 8 & 255;
                    assertTrue("First Research Details frame must include the authored white list bar",
                            red > 180 && Math.abs(red - green) < 12 && Math.abs(green - blue) < 12);
                    tap(((Rectangle[]) value("technologyCards"))[0]);
                    assertNotNull("Displayed source card is immediately usable", game().getSelectedTechnology());
                    assertEquals(GL20.GL_NO_ERROR, Gdx.gl.glGetError());
                    return null;
                });
            } finally {
                allowPortrait.countDown();
                allowGameplayAtlas.countDown();
            }
        } finally {
            File[] files = directory.listFiles();
            if (files != null) {
                for (File file : files) assertTrue(file.delete());
            }
            assertTrue(directory.delete());
        }
    }

    private static void checkPendingResearch() throws Exception {
        renderFrame();
        int underlyingMap = researchListPixel();
        tapAction(GameState.Action.RESEARCH);
        renderFrame();
        assertEquals(GameState.Action.RESEARCH, game().getSelectedAction());
        assertEquals("The original map stays visible during loading",
                underlyingMap, researchListPixel());

        Rectangle mapSwitch = (Rectangle) value("actionMapButton");
        tap(mapSwitch);
        assertFalse("MAP can withdraw pending Details", (boolean) value("modalOpen"));
        tap(mapSwitch);
        assertTrue("DETAILS restores the request", (boolean) value("modalOpen"));
        tap(((Rectangle[]) value("technologyCards"))[0]);
        assertNull("An invisible card cannot select research", game().getSelectedTechnology());
        app().keyDown(Input.Keys.BACK);
        assertNull("Back cancels pending Research", game().getSelectedAction());
    }

    private static void assertRasterDialogsWorkBeforeTheFlashAtlas() throws Exception {
        tapAction(GameState.Action.MASS_MEDIA);
        renderFrame();
        SourceActionMenuRenderer renderer = (SourceActionMenuRenderer) value("sourceActionMenuRenderer");
        assertEquals("religion-" + game().getHuman().getReligionCode(),
                field(SourceActionMenuRenderer.class, "key").get(renderer));
        tapAction(GameState.Action.PROPAGANDA);
        renderFrame();
        Rectangle map = (Rectangle) value("mapBounds");
        tap(BattlefieldCityLayout.x(map, 1, 0), BattlefieldCityLayout.y(map, 1, 0));
        renderFrame();
        assertEquals("propaganda2", field(SourceActionMenuRenderer.class, "key").get(renderer));
        assertFalse(artwork().areCenterUiAssetsLoaded());
    }

    private static void awaitStage(CountDownLatch release) {
        try {
            if (!release.await(90, TimeUnit.SECONDS)) {
                throw new IllegalStateException("Test did not release the Flash loader");
            }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
    }

    private static WorldDominationGame app() {
        return (WorldDominationGame) Gdx.app.getApplicationListener();
    }

    private static OriginalFlashAnimationAssets artwork() throws Exception {
        return (OriginalFlashAnimationAssets) value("flashAnimationAssets");
    }

    private static GameState game() throws Exception {
        return (GameState) value("game");
    }

    private static Field field(Class<?> owner, String name) throws Exception {
        Field field = owner.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }

    private static Object value(String name) throws Exception {
        return field(WorldDominationGame.class, name).get(app());
    }

    private static void renderFrame() throws Exception {
        field(WorldDominationGame.class, "skipNextFrameDelta").setBoolean(app(), true);
        app().render();
    }

    private static void tapAction(GameState.Action action) throws Exception {
        Rectangle row = ((Rectangle[]) value("navRows"))[action.ordinal()];
        Rectangle viewport = (Rectangle) value("navViewport");
        ScrollPaneState scroll = (ScrollPaneState) value("navigationScroll");
        scroll.moveBy(viewport.y + viewport.height / 2 - (row.y + row.height / 2));
        renderFrame();
        tap(row);
    }

    private static void tap(Rectangle bounds) throws Exception {
        tap(bounds.x + bounds.width / 2, bounds.y + bounds.height / 2);
    }

    private static void tap(float x, float y) throws Exception {
        Vector2 screen = ((Viewport) value("viewport")).project(new Vector2(x, y));
        int screenX = Math.round(screen.x), screenY = Gdx.graphics.getHeight() - Math.round(screen.y);
        app().touchDown(screenX, screenY, 0, 0);
        app().touchUp(screenX, screenY, 0, 0);
    }

    private static int researchListPixel() throws Exception {
        Rectangle modal = (Rectangle) value("modal");
        Vector2 position = ((Viewport) value("viewport")).project(new Vector2(
                modal.x + modal.width * 300f / 365,
                modal.y + modal.height * (1f - 132f / 275)));
        Pixmap pixel = ScreenUtils.getFrameBufferPixmap(
                Math.round(position.x), Math.round(position.y), 1, 1);
        try { return pixel.getPixel(0, 0); }
        finally { pixel.dispose(); }
    }

    private static void assertAllPortraitsPaint(TextureRegion[] regions) {
        FrameBuffer buffer = new FrameBuffer(Pixmap.Format.RGBA8888, 512, 96, false);
        SpriteBatch batch = new SpriteBatch();
        try {
            batch.setProjectionMatrix(new Matrix4().setToOrtho2D(0, 0, 512, 96));
            buffer.begin();
            try {
                Gdx.gl.glClearColor(0, 0, 0, 0);
                Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT);
                batch.begin();
                for (int index = 0; index < regions.length; index++) {
                    batch.draw(regions[index], 4 + index * 26, 20, 20, 52);
                }
                batch.end();
                Pixmap pixels = ScreenUtils.getFrameBufferPixmap(0, 0, 512, 96);
                try {
                    for (int index = 0; index < regions.length; index++) {
                        int painted = 0;
                        for (int y = 0; y < pixels.getHeight(); y++) {
                            for (int x = 4 + index * 26; x < 24 + index * 26; x++) {
                                if ((pixels.getPixel(x, y) & 0xff) != 0) painted++;
                            }
                        }
                        assertTrue("Original leader " + index + " rendered blank", painted > 10);
                    }
                    File directory = InstrumentationRegistry.getInstrumentation()
                            .getTargetContext().getExternalFilesDir("beta-ui-evidence");
                    assertNotNull("Screenshot evidence directory unavailable", directory);
                    PixmapIO.writePNG(Gdx.files.absolute(new File(directory,
                            "early-setup-all-19-portraits.png").getAbsolutePath()), pixels);
                } finally {
                    pixels.dispose();
                }
            } finally {
                if (batch.isDrawing()) batch.end();
                buffer.end();
            }
        } finally {
            batch.dispose();
            buffer.dispose();
        }
    }

    private static <T> T onGlThread(GameActivityScenario scenario, Callable<T> work)
            throws Exception {
        CountDownLatch done = new CountDownLatch(1);
        AtomicReference<T> result = new AtomicReference<>();
        AtomicReference<Throwable> failure = new AtomicReference<>();
        scenario.onActivity(activity -> Gdx.app.postRunnable(() -> {
            try {
                result.set(work.call());
            } catch (Throwable error) {
                failure.set(error);
            } finally {
                done.countDown();
            }
        }));
        assertTrue("Early portrait GL work timed out", done.await(120, TimeUnit.SECONDS));
        if (failure.get() != null) throw new AssertionError("Early portrait GL work", failure.get());
        return result.get();
    }
}
