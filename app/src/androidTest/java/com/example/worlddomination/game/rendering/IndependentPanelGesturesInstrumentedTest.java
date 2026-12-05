package com.example.worlddomination.game.rendering;

import com.example.worlddomination.testing.GameActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.utils.ScreenUtils;
import com.badlogic.gdx.utils.viewport.Viewport;
import com.example.worlddomination.MainActivity;
import com.example.worlddomination.game.WorldDominationGame;
import com.example.worlddomination.game.audio.OriginalAudio;
import com.example.worlddomination.game.persistence.GameSaveCodec;
import com.example.worlddomination.game.simulation.GameState;
import com.example.worlddomination.game.simulation.WeaponId;
import com.example.worlddomination.game.simulation.GameSetup;
import com.example.worlddomination.game.simulation.ReferenceRandom;
import com.example.worlddomination.game.ui.GameSettingsMenu;
import com.example.worlddomination.game.ui.ScrollPaneState;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.Arrays;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

/** Exercises panel gesture ownership through the real landscape viewport and input callbacks. */
@RunWith(AndroidJUnit4.class)
public final class IndependentPanelGesturesInstrumentedTest {
    @Test public void panelDragsStayIndependentAndNeverActivateRows() throws Exception {
        runPanelMatch((app, game) -> {
            ScrollPaneState navigation = (ScrollPaneState) field("navigationScroll").get(app);
            ScrollPaneState equipment = (ScrollPaneState) field("equipmentScroll").get(app);
            Rectangle left = (Rectangle) field("navViewport").get(app);
            Rectangle right = (Rectangle) field("equipmentViewport").get(app);
            Rectangle map = (Rectangle) field("mapBounds").get(app);
            assertTrue("Navigation content must scroll", navigation.getLimit() > 0f);
            assertTrue("Equipment content must scroll", equipment.getLimit() > 0f);
            assertSourceWheel(app, navigation, equipment, left, right);

            float leftX = left.x + left.width / 2f;
            float rightX = right.x + right.width / 2f;
            float leftY = left.y + left.height * 0.25f;
            float rightY = right.y + right.height * 0.25f;
            float leftTravel = Math.min(70f, left.height * 0.35f);
            float rightTravel = Math.min(70f, right.height * 0.35f);

            assertDiagonalDrag(app, game, navigation, equipment, leftX, leftY);
            assertDiagonalDrag(app, game, equipment, navigation, rightX, rightY);

            // Small movements refresh the sample but must not start scrolling.
            int[] sampleStart = screen(app, leftX, leftY);
            int[] sampleMove = screen(app, leftX, leftY + 1f);
            app.touchDown(sampleStart[0], sampleStart[1], 0, 0);
            float firstY = field("lastPointerY").getFloat(app);
            long firstNanos = field("lastPointerNanos").getLong(app);
            app.touchDragged(sampleMove[0], sampleMove[1], 0);
            assertTrue(field("lastPointerY").getFloat(app) > firstY);
            assertTrue(field("lastPointerNanos").getLong(app) - firstNanos > 0L);
            assertEquals(0f, navigation.getOffset(), 0f);
            app.touchCancelled(sampleMove[0], sampleMove[1], 0, 0);

            // A vertical navigation swipe changes only the navigation offset.
            drag(app, leftX, leftY, leftX, leftY + leftTravel / 2f, leftX,
                    leftY + leftTravel);
            assertTrue(navigation.getOffset() > 0f);
            assertTrue(navigation.hasMotion());
            assertEquals(0f, equipment.getOffset(), 0.01f);
            equipment.endGesture(-600f);
            int[] held = screen(app, leftX, leftY);
            app.touchDown(held[0], held[1], 0, 0);
            assertFalse("Touch stops only the originating panel's fling", navigation.hasMotion());
            assertTrue(equipment.hasMotion());
            app.touchCancelled(held[0], held[1], 0, 0);
            equipment.beginGesture();
            assertIdle(game, app);

            // Once vertical dragging starts, crossing into equipment keeps the origin.
            float oldLeft = navigation.getOffset();
            drag(app, leftX, leftY, leftX, leftY + leftTravel / 2f, rightX,
                    leftY + leftTravel);
            assertTrue(navigation.getOffset() > oldLeft);
            assertEquals(0f, equipment.getOffset(), 0.01f);
            assertIdle(game, app);

            // Equipment swipes, including one ending over the battlefield, stay right-owned.
            drag(app, rightX, rightY, rightX, rightY + rightTravel, rightX,
                    rightY + rightTravel);
            assertTrue(equipment.getOffset() > 0f);
            float oldRight = equipment.getOffset();
            float beforeLeft = navigation.getOffset();
            drag(app, rightX, rightY, rightX, rightY + rightTravel / 2f,
                    map.x + map.width / 2f, rightY + rightTravel);
            assertTrue(equipment.getOffset() > oldRight);
            assertEquals(beforeLeft, navigation.getOffset(), 0.01f);
            assertIdle(game, app);

            // Canceling a pending row tap does not select it; a new tap still works.
            navigation.moveBy(-navigation.getOffset());
            render(app);
            Rectangle firstRow = ((Rectangle[]) field("navRows").get(app))[0];
            float tapX = firstRow.x + firstRow.width / 2f;
            float tapY = firstRow.y + firstRow.height / 2f;
            assertTrue(left.contains(tapX, tapY));
            int[] point = screen(app, tapX, tapY);
            app.touchDown(point[0], point[1], 0, 0);
            app.touchCancelled(point[0], point[1], 0, 0);
            assertIdle(game, app);
            app.touchDown(point[0], point[1], 0, 0);
            assertIdle(game, app);
            app.touchUp(point[0], point[1], 0, 0);
            assertEquals("A deliberate Resources tap must select its own row",
                    GameState.Action.RESOURCES, game.getSelectedAction());
        });
    }

    @Test public void navigationTapRequiresTheRowPressedAtTouchDown() throws Exception {
        runPanelMatch((app, game) -> {
            Rectangle[] rows = (Rectangle[]) field("navRows").get(app);
            Rectangle resources = rows[0];
            Rectangle production = rows[1];
            float x = resources.x + resources.width / 2f;
            float beforeGap = resources.y + 1f;
            float afterGap = production.y + production.height - 1f;
            byte[] saved = GameSaveCodec.encode(game);

            assertDiagonalDrag(app, game, (ScrollPaneState) field("navigationScroll").get(app),
                    (ScrollPaneState) field("equipmentScroll").get(app),
                    x, resources.y + resources.height / 2f);

            tapWithMovement(app, x, beforeGap, x, afterGap);
            assertNull("A release on another row must not select Production",
                    game.getSelectedAction());
            tapWithMovement(app, x, (beforeGap + afterGap) / 2f, x, afterGap);
            assertNull("The gap between rows must not capture a tap", game.getSelectedAction());
            tapWithMovement(app, production.x - 2f, afterGap, production.x + 2f, afterGap);
            assertNull("A press outside the panel cannot activate a row on release",
                    game.getSelectedAction());
            assertArrayEquals(saved, GameSaveCodec.encode(game));

            tapWithMovement(app, x, afterGap - 2f, x, afterGap);
            assertEquals("A small movement within the pressed row still selects it",
                    GameState.Action.PRODUCTION, game.getSelectedAction());
        });
    }

    @Test public void equipmentTapRequiresTheStockControlPressedAtTouchDown() throws Exception {
        runPanelMatch((app, game) -> {
            Rectangle[] rows = (Rectangle[]) field("equipmentRows").get(app);
            Rectangle rocket1 = rows[1];
            Rectangle rocket2 = rows[2];
            float x = rocket1.x + rocket1.width / 2f;
            float firstRocketEdge = rocket1.y + 1f;
            float secondRocketEdge = rocket2.y + rocket2.height - 1f;
            byte[] saved = GameSaveCodec.encode(game);
            assertTrue("The release control has an available rocket",
                    game.getAvailableWeaponStock(0, WeaponId.ROCKET1) > 0);

            tapWithMovement(app, x, secondRocketEdge, x, firstRocketEdge);
            assertNull("A release on another stock control must not open Prepared Attack",
                    game.getSelectedAction());
            tapWithMovement(app, x, (firstRocketEdge + secondRocketEdge) / 2f,
                    x, firstRocketEdge);
            assertIdle(game, app);
            assertArrayEquals(saved, GameSaveCodec.encode(game));

            tapWithMovement(app, x, firstRocketEdge + 2f, x, firstRocketEdge);
            assertEquals(GameState.Action.PREPARED_ATTACK, game.getSelectedAction());
            assertEquals(WeaponId.ROCKET1, field("selectedEquipment").get(app));
        });
    }

    @Test public void privatePlaybackAllowsMuteAndPanelScrollWhileOrdersStayBlocked() throws Exception {
        SourceBattleCleanupInstrumentedTest.runInGame(app -> {
            GameSetup setup = new GameSetup(0L);
            assertTrue(setup.toggleOpponent(0));
            assertTrue(setup.toggleOpponent(1));
            GameState game = new GameState(setup);
            SettingsSaveLoadInstrumentedTest.installMatch(app, game);
            game.selectAction(GameState.Action.RESOURCES);
            assertTrue(game.acceptSelectedAction());
            game.selectAction(GameState.Action.MASS_MEDIA);
            assertTrue(game.acceptSelectedAction());

            Method tick = WorldDominationGame.class.getDeclaredMethod("fixedUpdate", float.class);
            tick.setAccessible(true);
            for (int frame = 0; frame < 24; frame++) tick.invoke(app, 1f / 24f);
            SettingsSaveLoadInstrumentedTest.tap(app, (Rectangle) field("confirmButton").get(app));
            for (int frame = 0; frame < 48; frame++) tick.invoke(app, 1f / 24f);
            TurnPlaybackSequence playback = (TurnPlaybackSequence) field("turnPlaybackSequence").get(app);
            assertEquals(1, game.getTurn());
            assertTrue(playback.isBlockingInput());
            byte[] checkpoint = GameSaveCodec.encode(game);
            double canonical = game.createPresentationRandomCopy().nextDouble();
            ReferenceRandom privateRandom = (ReferenceRandom) field("battlePresentationRandom").get(app);
            assertNotNull(privateRandom);
            double privateNext = privateRandom.copy().nextDouble();
            SourceBattleTicker ticker = (SourceBattleTicker) field("battleTicker").get(app);
            long frame = ticker.getFrameCount();

            OriginalAudio audio = (OriginalAudio) field("audio").get(app);
            Rectangle mute = (Rectangle) field("muteButton").get(app);
            boolean initiallyMuted = audio.isOutputMuted();
            byte[] originalLabel = pixels(app, mute);
            SettingsSaveLoadInstrumentedTest.tap(app, mute);
            assertEquals(!initiallyMuted, audio.isOutputMuted());
            assertFalse(Arrays.equals(originalLabel, pixels(app, mute)));
            SettingsSaveLoadInstrumentedTest.tap(app, mute);
            assertEquals(initiallyMuted, audio.isOutputMuted());
            assertArrayEquals(originalLabel, pixels(app, mute));
            SettingsSaveLoadInstrumentedTest.tap(app, (Rectangle) field("settingsButton").get(app));
            assertFalse(((GameSettingsMenu) field("settingsMenu").get(app)).isOpen());

            ScrollPaneState navigation = (ScrollPaneState) field("navigationScroll").get(app);
            ScrollPaneState equipment = (ScrollPaneState) field("equipmentScroll").get(app);
            Rectangle left = (Rectangle) field("navViewport").get(app);
            Rectangle right = (Rectangle) field("equipmentViewport").get(app);
            assertTrue(navigation.getLimit() > 0f);
            assertTrue(equipment.getLimit() > 0f);
            assertSourceWheel(app, navigation, equipment, left, right);
            float leftX = left.x + left.width / 2f;
            float leftY = left.y + left.height / 3f;
            float rightX = right.x + right.width / 2f;
            float rightY = right.y + right.height / 3f;
            assertDiagonalDrag(app, game, navigation, equipment, leftX, leftY);
            assertDiagonalDrag(app, game, equipment, navigation, rightX, rightY);
            tapWithMovement(app, leftX, leftY, leftX, leftY + 6f);
            assertEquals("Sub-threshold movement leaves navigation still", 0f, navigation.getOffset(), 0f);
            tapWithMovement(app, rightX, rightY, rightX, rightY + 6f);
            assertEquals("Sub-threshold movement leaves equipment still", 0f, equipment.getOffset(), 0f);
            drag(app, leftX, leftY, leftX, leftY + 11f, rightX, leftY + 40f);
            float leftOffset = navigation.getOffset();
            assertTrue("Navigation scroll stays left-owned across the battlefield", leftOffset > 0f);
            assertEquals(0f, equipment.getOffset(), 0f);
            drag(app, rightX, rightY, rightX, rightY + 24f, rightX, rightY + 48f);
            assertTrue(equipment.getOffset() > 0f);
            assertEquals(leftOffset, navigation.getOffset(), 0f);

            navigation.moveBy(-navigation.getOffset());
            equipment.moveBy(-equipment.getOffset());
            render(app);
            Rectangle resources = ((Rectangle[]) field("navRows").get(app))[0];
            Rectangle stock = ((Rectangle[]) field("equipmentRows").get(app))[1];
            assertTrue(left.contains(resources.x + resources.width / 2f, resources.y + resources.height / 2f));
            assertTrue(right.contains(stock.x + stock.width / 2f, stock.y + stock.height / 2f));
            SettingsSaveLoadInstrumentedTest.tap(app, resources);
            SettingsSaveLoadInstrumentedTest.tap(app, stock);
            assertNull(game.getSelectedAction());
            assertEquals(frame, ticker.getFrameCount());
            assertEquals(privateNext, privateRandom.copy().nextDouble(), 0d);
            assertEquals(canonical, game.createPresentationRandomCopy().nextDouble(), 0d);
            assertArrayEquals(checkpoint, GameSaveCodec.encode(game));

            // A panel tap begun behind the barrier cannot become an order after handoff.
            int[] held = screen(app, resources.x + resources.width / 2f, resources.y + resources.height / 2f);
            app.touchDown(held[0], held[1], 0, 0);
            for (int remaining = 1500; remaining > 0 && playback.isBlockingInput(); remaining--) {
                tick.invoke(app, 1f / 24f);
            }
            assertFalse(playback.isBlockingInput());
            app.touchUp(held[0], held[1], 0, 0);
            assertNull(game.getSelectedAction());
            assertArrayEquals(checkpoint, GameSaveCodec.encode(game));
            SettingsSaveLoadInstrumentedTest.tap(app, resources);
            assertEquals(GameState.Action.RESOURCES, game.getSelectedAction());
        });
    }

    private static void assertDiagonalDrag(WorldDominationGame app, GameState game,
                                           ScrollPaneState origin, ScrollPaneState other,
                                           float x, float y) throws Exception {
        float oldOffset = origin.getOffset();
        float untouched = other.getOffset();
        int[] down = screen(app, x, y);
        int[] diagonal = screen(app, x + 18f, y + 12f);
        app.touchDown(down[0], down[1], 0, Input.Buttons.LEFT);
        assertIdle(game, app);
        app.touchDragged(diagonal[0], diagonal[1], 0);
        assertEquals("A horizontal-dominant drag still uses its vertical delta",
                Math.min(origin.getLimit(), oldOffset + 12f), origin.getOffset(), 1f);
        assertEquals(untouched, other.getOffset(), 0f);
        app.touchUp(diagonal[0], diagonal[1], 0, Input.Buttons.LEFT);
        assertIdle(game, app);
        assertTrue("Release keeps the sampled drag velocity", origin.hasMotion());
        origin.moveBy(oldOffset - origin.getOffset());
    }

    private static void assertSourceWheel(WorldDominationGame app, ScrollPaneState navigation,
                                          ScrollPaneState equipment, Rectangle left, Rectangle right)
            throws Exception {
        navigation.endGesture(-200f);
        equipment.endGesture(-200f);
        wheel(app, left, 1f);
        assertEquals("A navigation notch follows the source's 48 logical points",
                Math.min(48f, navigation.getLimit()), navigation.getOffset(), 0f);
        assertEquals(0f, equipment.getOffset(), 0f);
        assertFalse(navigation.hasMotion());
        assertTrue(equipment.hasMotion());
        wheel(app, right, 1f);
        assertEquals(Math.min(48f, navigation.getLimit()), navigation.getOffset(), 0f);
        assertEquals("An equipment notch uses the same 48 logical points",
                Math.min(48f, equipment.getLimit()), equipment.getOffset(), 0f);
        assertFalse(equipment.hasMotion());
        navigation.moveBy(-navigation.getOffset());
        equipment.moveBy(-equipment.getOffset());
    }

    private static void wheel(WorldDominationGame app, Rectangle pane, float amount) throws Exception {
        int[] cursor = screen(app, pane.x + pane.width / 2f, pane.y + pane.height / 2f);
        Input original = Gdx.input;
        try {
            // Place the mouse over the panel without changing the actual input
            // callback, viewport conversion or gesture owner under test.
            Gdx.input = (Input) Proxy.newProxyInstance(Input.class.getClassLoader(),
                    new Class<?>[]{Input.class}, (proxy, method, arguments) -> {
                        if (arguments == null) {
                            if ("getX".equals(method.getName())) return cursor[0];
                            if ("getY".equals(method.getName())) return cursor[1];
                        }
                        return method.invoke(original, arguments);
                    });
            assertTrue(app.scrolled(0f, amount));
        } finally {
            Gdx.input = original;
        }
    }

    private static byte[] pixels(WorldDominationGame app, Rectangle bounds) throws Exception {
        render(app);
        Viewport viewport = (Viewport) field("viewport").get(app);
        Vector2 lower = viewport.project(new Vector2(bounds.x, bounds.y));
        Vector2 upper = viewport.project(new Vector2(bounds.x + bounds.width, bounds.y + bounds.height));
        int x = Math.round(lower.x), y = Math.round(lower.y);
        Pixmap image = ScreenUtils.getFrameBufferPixmap(x, y, Math.round(upper.x) - x, Math.round(upper.y) - y);
        try {
            byte[] result = new byte[image.getPixels().remaining()];
            image.getPixels().get(result);
            return result;
        } finally {
            image.dispose();
        }
    }

    private interface PanelCheck {
        void run(WorldDominationGame app, GameState game) throws Exception;
    }

    private static void runPanelMatch(PanelCheck check) throws Exception {
        try (GameActivityScenario scenario = GameActivityScenario.launch(MainActivity.class)) {
            CountDownLatch done = new CountDownLatch(1);
            AtomicReference<Throwable> failure = new AtomicReference<>();
            scenario.onActivity(activity -> Gdx.app.postRunnable(() -> {
                try {
                    WorldDominationGame app = (WorldDominationGame) Gdx.app.getApplicationListener();
                    Method initialize = app.getClass().getDeclaredMethod("initializeGameplayAssets");
                    initialize.setAccessible(true);
                    initialize.invoke(app);
                    GameSetup setup = new GameSetup(17L);
                    for (int leader = 0; leader < 4; leader++) setup.toggleOpponent(leader);
                    GameState game = new GameState(setup, 17L);
                    field("game").set(app, game);
                    ((BattlefieldCityRenderer) field("cityRenderer").get(app)).reset(game);
                    Object splash = field("splashState").get(app);
                    splash.getClass().getMethod("dismiss").invoke(splash);
                    render(app);
                    check.run(app, game);
                } catch (Throwable error) {
                    failure.set(error);
                } finally {
                    done.countDown();
                }
            }));
            assertTrue("Panel gesture integration timed out", done.await(60, TimeUnit.SECONDS));
            if (failure.get() != null) throw new AssertionError("Panel gesture integration", failure.get());
        }
    }

    private static void tapWithMovement(WorldDominationGame app, float startX, float startY,
                                        float endX, float endY) throws Exception {
        int[] start = screen(app, startX, startY);
        int[] end = screen(app, endX, endY);
        app.touchDown(start[0], start[1], 0, 0);
        app.touchDragged(end[0], end[1], 0);
        app.touchUp(end[0], end[1], 0, 0);
    }

    private static void drag(WorldDominationGame app, float startX, float startY,
                             float middleX, float middleY, float endX, float endY)
            throws Exception {
        int[] start = screen(app, startX, startY);
        int[] middle = screen(app, middleX, middleY);
        int[] end = screen(app, endX, endY);
        app.touchDown(start[0], start[1], 0, 0);
        app.touchDragged(middle[0], middle[1], 0);
        app.touchDragged(end[0], end[1], 0);
        app.touchUp(end[0], end[1], 0, 0);
    }

    private static int[] screen(WorldDominationGame app, float x, float y) throws Exception {
        Viewport viewport = (Viewport) field("viewport").get(app);
        Vector2 point = viewport.project(new Vector2(x, y));
        return new int[]{Math.round(point.x), Gdx.graphics.getHeight() - Math.round(point.y)};
    }

    private static void assertIdle(GameState game, WorldDominationGame app) throws Exception {
        assertNull(game.getSelectedAction());
        assertEquals(0, game.getQueuedActionCount());
        assertEquals(-1, game.getSelectedIsland());
        assertEquals(-1, game.getSelectedMapCityOwner());
        assertNull(field("selectedEquipment").get(app));
    }

    private static Field field(String name) throws Exception {
        Field result = WorldDominationGame.class.getDeclaredField(name);
        result.setAccessible(true);
        return result;
    }

    private static void render(WorldDominationGame app) throws Exception {
        field("skipNextFrameDelta").setBoolean(app, true);
        app.render();
    }
}
