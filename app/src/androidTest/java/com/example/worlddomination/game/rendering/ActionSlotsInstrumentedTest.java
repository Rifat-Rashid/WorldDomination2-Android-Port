package com.example.worlddomination.game.rendering;

import com.example.worlddomination.testing.GameActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.audio.Sound;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.PixmapIO;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.graphics.glutils.FrameBuffer;
import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;
import com.badlogic.gdx.utils.ScreenUtils;
import com.badlogic.gdx.utils.viewport.Viewport;
import com.example.worlddomination.MainActivity;
import com.example.worlddomination.game.WorldDominationGame;
import com.example.worlddomination.game.assets.OriginalFlashAnimationAssets;
import com.example.worlddomination.game.audio.OriginalAudio;
import com.example.worlddomination.game.audio.OriginalAudio.Cue;
import com.example.worlddomination.game.persistence.GameSaveCodec;
import com.example.worlddomination.game.simulation.GameState;
import com.example.worlddomination.game.simulation.GameSetup;
import com.example.worlddomination.game.ui.ActionSlotAnimation;
import com.example.worlddomination.game.ui.ConfirmTurnAnimation;
import com.example.worlddomination.game.ui.GameSettingsMenu;
import com.example.worlddomination.game.ui.ScrollPaneState;
import com.example.worlddomination.game.ui.SourceHelpState;
import com.example.worlddomination.game.ui.SourceActionMenuState;
import com.example.worlddomination.game.ui.SourceRivalRelationship;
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
import static org.junit.Assert.*;

/** Real viewport/touch routing for source empty-tube Skip and fixed-slot cancellation. */
@RunWith(AndroidJUnit4.class)
public final class ActionSlotsInstrumentedTest {
    @Test public void toolbarOnlyActivatesTheButtonWhosePressItReceived() throws Exception {
        SourceBattleCleanupInstrumentedTest.runInGame(app -> {
            GameState game = prepareOpenHatch(app);
            OriginalAudio audio = (OriginalAudio) field("audio").get(app);
            SourceHelpState help = (SourceHelpState) field("helpState").get(app);
            GameSettingsMenu settings = (GameSettingsMenu) field("settingsMenu").get(app);
            boolean initialMute = audio.isOutputMuted();
            for (String name : new String[]{"helpButton", "muteButton", "settingsButton"}) {
                Rectangle button = (Rectangle) field(name).get(app);
                float x = button.x + button.width / 2f;
                Vector2 outside = screenPoint(app, x, button.y - 2f);
                Vector2 inside = screenPoint(app, x, button.y + 2f);
                for (boolean cancel : new boolean[]{false, true}) {
                    Vector2 start = cancel ? inside : outside;
                    app.touchDown((int) start.x, (int) start.y, 0, 0);
                    if (cancel) app.touchCancelled((int) inside.x, (int) inside.y, 0, 0);
                    app.touchUp((int) inside.x, (int) inside.y, 0, 0);
                    assertFalse(name, help.isOpen());
                    assertEquals(name, initialMute, audio.isOutputMuted());
                    assertFalse(name, settings.isOpen());
                }
            }
            Rectangle mute = (Rectangle) field("muteButton").get(app);
            Vector2 inside = screenPoint(app, mute.x + mute.width / 2f, mute.y + 3f);
            Vector2 outside = screenPoint(app, mute.x + mute.width / 2f, mute.y - 4f);
            app.touchDown((int) inside.x, (int) inside.y, 0, 0);
            app.touchDragged((int) outside.x, (int) outside.y, 0);
            app.touchUp((int) inside.x, (int) inside.y, 0, 0);
            assertEquals(!initialMute, audio.isOutputMuted());
            assertEquals(2, game.getQueuedActionCount());
            assertEquals(0, game.getTurn());
        });
    }

    @Test public void turnTubesAndHatchRequireTheSameTargetOnPressAndRelease() throws Exception {
        SourceBattleCleanupInstrumentedTest.runInGame(app -> {
            GameState game = prepareOpenHatch(app);
            Rectangle[] tubes = (Rectangle[]) field("actionSlots").get(app);
            Rectangle hatch = (Rectangle) field("confirmButton").get(app);
            ConfirmTurnAnimation confirm = (ConfirmTurnAnimation) field("confirmTurnAnimation").get(app);
            for (Rectangle target : new Rectangle[]{tubes[0], tubes[1], hatch}) {
                float x = target.x + target.width / 2f;
                Vector2 outside = screenPoint(app, x, target.y - 2f);
                Vector2 inside = screenPoint(app, x, target.y + 2f);
                app.touchDown((int) outside.x, (int) outside.y, 0, 0);
                app.touchUp((int) inside.x, (int) inside.y, 0, 0);
                assertEquals("Releasing into a tube preserves both orders", 2, game.getQueuedActionCount());
                assertFalse("Releasing into the hatch cannot confirm", confirm.isPending());
                app.touchDown((int) inside.x, (int) inside.y, 0, 0);
                app.touchCancelled((int) inside.x, (int) inside.y, 0, 0);
                app.touchUp((int) inside.x, (int) inside.y, 0, 0);
                assertEquals("An interrupted press cannot cancel an order", 2, game.getQueuedActionCount());
                assertFalse(confirm.isPending());
            }
            Vector2 first = screenPoint(app, tubes[0].x + tubes[0].width - 1f, tubes[0].y + 15f);
            Vector2 second = screenPoint(app, tubes[1].x + 1f, tubes[1].y + 15f);
            app.touchDown((int) first.x, (int) first.y, 0, 0);
            app.touchUp((int) second.x, (int) second.y, 0, 0);
            assertEquals(GameState.Action.MASS_MEDIA, game.getQueuedAction(1));
            Rectangle panel = (Rectangle) field("actionPanel").get(app);
            tap(app, tubes[0].x + tubes[0].width / 2f, panel.y + panel.height - 17f);
            assertNull(game.getQueuedAction(0));
            assertEquals(GameState.Action.MASS_MEDIA, game.getQueuedAction(1));
        });
    }

    @Test public void leftEdgeOfOpenConfirmKeepsTheSecondOrderAndClosesTheHatch() throws Exception {
        SourceBattleCleanupInstrumentedTest.runInGame(app -> {
            GameState game = prepareOpenHatch(app);
            Rectangle hatch = (Rectangle) field("confirmButton").get(app);
            ConfirmTurnAnimation confirm = (ConfirmTurnAnimation) field("confirmTurnAnimation").get(app);
            capture(app, "source-open-hatch-and-two-orders.png");
            tap(app, hatch.x + 2f, hatch.y + hatch.height / 2f);
            assertEquals("Left bevel belongs to Confirm", 2, game.getQueuedActionCount());
            assertTrue(confirm.isPending());
            advance(app, 20);
            assertEquals(1, game.getTurn());
        });
    }

    private static GameState prepareOpenHatch(WorldDominationGame app) throws Exception {
        GameSetup setup = new GameSetup(1L);
        setup.setDifficulty(1);
        assertTrue(setup.toggleOpponent(0));
        assertTrue(setup.toggleOpponent(1));
        GameState game = new GameState(setup);
        Method activate = WorldDominationGame.class.getDeclaredMethod("activateGame", GameState.class);
        activate.setAccessible(true);
        activate.invoke(app, game);
        queueEconomy(app, game);
        advance(app, 12);
        return game;
    }

    private static Vector2 screenPoint(WorldDominationGame app, float x, float y) throws Exception {
        Vector2 point = ((Viewport) field("viewport").get(app)).project(new Vector2(x, y));
        return point.set(Math.round(point.x), Gdx.graphics.getHeight() - Math.round(point.y));
    }

    // Include adjacent source samples so a runner's physical pixel grid cannot
    // quantize away the sub-one-point change at a small handset resolution.
    private static final float[] ORANGE_REGARD_TRANSITION = {.70f, .71f, .72f, .735f, .75f, .76f, .77f};
    @Test public void tubesOfferSkipKeepSecondActionAndResolveOnlyAcceptedActions() throws Exception {
        try (GameActivityScenario scenario = GameActivityScenario.launch(MainActivity.class)) {
            CountDownLatch done = new CountDownLatch(1);
            AtomicReference<Throwable> failure = new AtomicReference<>();
            scenario.onActivity(activity -> Gdx.app.postRunnable(() -> {
                try {
                    WorldDominationGame app = (WorldDominationGame) Gdx.app.getApplicationListener();
                    invoke(app, "initializeGameplayAssets");
                    awaitCenterArtwork(app);
                    Object splash = field("splashState").get(app);
                    splash.getClass().getMethod("dismiss").invoke(splash);
                    GameSetup setup = new GameSetup(0L);
                    setup.toggleOpponent(0);
                    GameState state = new GameState(setup);
                    field("game").set(app, state); field("modalOpen").setBoolean(app, false);
                    render(app);
                    assertEquals(9, ((Rectangle[]) field("navRows").get(app)).length);

                    tube(app, 1);
                    assertEquals(GameState.Action.SKIP, state.getSelectedAction());
                    assertEquals("skip_action", menu(app).getKey());
                    assertEquals(0, state.getNextActionSlot());
                    assertTrue(field("modalOpen").getBoolean(app));
                    capture(app, "source-skip-action.png");
                    sourceTap(app, 50, 258);
                    assertNull(state.getSelectedAction()); assertEquals(0, state.getQueuedActionCount());

                    queueEconomy(app, state);
                    tube(app, 0);
                    assertNull(state.getQueuedAction(0));
                    assertEquals(GameState.Action.MASS_MEDIA, state.getQueuedAction(1));
                    assertNull(state.getSelectedAction());
                    assertEquals(1, state.getQueuedActionCount());
                    // A queued navigation button also invokes its associated tube cancellation.
                    navigation(app, GameState.Action.MASS_MEDIA);
                    assertNull(state.getQueuedAction(1)); assertEquals(0, state.getQueuedActionCount());

                    queueEconomy(app, state); tube(app, 0); tube(app, 0);
                    assertEquals(GameState.Action.SKIP, state.getSelectedAction());
                    sourceTap(app, 307, 258);
                    assertEquals(GameState.Action.SKIP, state.getQueuedAction(0));
                    assertEquals(GameState.Action.MASS_MEDIA, state.getQueuedAction(1));
                    assertEquals(65, state.getTurnMoneyMillions());
                    invoke(app, "synchronizeTurnControls"); advance(app, 11);
                    ConfirmTurnAnimation confirm = (ConfirmTurnAnimation) field("confirmTurnAnimation").get(app);
                    assertEquals(11, confirm.getFrame());
                    capture(app, "source-fixed-action-slots.png");
                    tap(app, (Rectangle) field("confirmButton").get(app));
                    assertTrue(confirm.isPending()); assertEquals(0, state.getTurn());
                    tube(app, 0);
                    assertEquals(2, state.getQueuedActionCount());
                    advance(app, 20);
                    assertEquals(1, state.getTurn());
                    assertEquals(65, state.getHuman().moneyMillions);
                    assertEquals(85, state.getHuman().religion);
                    assertEquals(0, state.getQueuedActionCount());
                    for (GameState.ActionBuildingEvent event : state.getLastTurnActionBuildings())
                        assertNotEquals(GameState.Action.SKIP, event.action);
                } catch (Throwable error) { failure.set(error); }
                finally { done.countDown(); }
            }));
            assertTrue("Action-slot Android integration timed out", done.await(60, TimeUnit.SECONDS));
            if (failure.get() != null) throw new AssertionError("Source action tubes", failure.get());
        }
    }

    @Test public void planningAndCancelingOrdersKeepThePreviousTurnReportInTheFooter() throws Exception {
        SourceBattleCleanupInstrumentedTest.runInGame(app -> {
            GameSetup setup = new GameSetup(157L);
            setup.setDifficulty(0);
            for (int leader = 1; leader <= 4; leader++) assertTrue(setup.toggleOpponent(leader));
            GameState state = new GameState(setup);
            Method activate = WorldDominationGame.class.getDeclaredMethod("activateGame", GameState.class);
            activate.setAccessible(true);
            activate.invoke(app, state);
            queueEconomy(app, state);
            advance(app, 24);
            tap(app, (Rectangle) field("confirmButton").get(app));
            assertTrue(((ConfirmTurnAnimation) field("confirmTurnAnimation").get(app)).isPending());
            TurnPlaybackSequence playback = (TurnPlaybackSequence) field("turnPlaybackSequence").get(app);
            for (int tick = 0; tick < 2400 && (state.getTurn() == 0 || playback.isBlockingInput()); tick++) {
                advance(app, 1);
            }
            assertEquals(1, state.getTurn());
            assertFalse("Turn playback must finish before planning", playback.isBlockingInput());
            String income = "You GAINED $ 56.000.000 from resources";
            assertFooterReport(app, state, income);
            byte[] settledReport = readReportPixels(app);
            capture(app, "source-turn-report-settled.png");

            navigation(app, GameState.Action.MASS_MEDIA);
            assertTrue(field("modalOpen").getBoolean(app));
            assertFooterReport(app, state, income);
            assertArrayEquals("The prior report is visible while drafting Details",
                    settledReport, readReportPixels(app));
            tap(app, (Rectangle) field("actionMapButton").get(app));
            assertFalse(field("modalOpen").getBoolean(app));
            assertFooterReport(app, state, income);
            assertArrayEquals("The prior report is visible while inspecting Map",
                    settledReport, readReportPixels(app));
            Rectangle messagePanel = (Rectangle) field("messagePanel").get(app);
            // Tap each of the three former console button centers.
            for (int index = 0; index < 3; index++) {
                tap(app, messagePanel.x + 8f + (index + 0.5f) * (messagePanel.width - 18f) / 3f,
                        messagePanel.y + 20f);
            }
            assertFalse(field("modalOpen").getBoolean(app));
            assertEquals(GameState.Action.MASS_MEDIA, state.getSelectedAction());
            assertEquals(0, state.getQueuedActionCount());
            assertArrayEquals("Console taps leave the report and draft in place",
                    settledReport, readReportPixels(app));
            tap(app, (Rectangle) field("actionMapButton").get(app));
            sourceTap(app, 55, 258);
            assertNull(state.getSelectedAction());

            queueEconomy(app, state);
            advance(app, 24);
            assertFooterReport(app, state, income);
            assertArrayEquals(settledReport, readReportPixels(app));
            capture(app, "source-turn-report-orders-queued.png");
            tube(app, 0);
            assertNull(state.getQueuedAction(0));
            assertEquals(GameState.Action.MASS_MEDIA, state.getQueuedAction(1));
            assertFooterReport(app, state, income);

            navigation(app, GameState.Action.RESOURCES);
            tap(app, (Rectangle) field("modalAccept").get(app));
            assertEquals(GameState.Action.RESOURCES, state.getQueuedAction(0));
            navigation(app, GameState.Action.RESOURCES);
            assertNull(state.getQueuedAction(0));
            assertEquals(GameState.Action.MASS_MEDIA, state.getQueuedAction(1));
            assertFooterReport(app, state, income);
            assertArrayEquals(settledReport, readReportPixels(app));
        });
    }

    @Test public void privateBattleKeepsCommittedTubeArtAndBlocksTurnControls() throws Exception {
        SourceBattleCleanupInstrumentedTest.runInGame(app -> {
            GameSetup setup = new GameSetup(157L);
            setup.setDifficulty(0);
            for (int leader = 1; leader <= 4; leader++) assertTrue(setup.toggleOpponent(leader));
            GameState game = new GameState(setup);
            SettingsSaveLoadInstrumentedTest.installMatch(app, game);
            game.selectAction(GameState.Action.PROPAGANDA);
            assertTrue(game.configurePropaganda(1, 4));
            assertTrue(game.acceptSelectedAction());
            game.selectAction(GameState.Action.RESOURCES);
            assertTrue(game.acceptSelectedAction());
            advance(app, 24);
            byte[][] ready = readTurnControlPixels(app);

            ConfirmTurnAnimation confirm = (ConfirmTurnAnimation) field("confirmTurnAnimation").get(app);
            ActionSlotAnimation slots = (ActionSlotAnimation) field("actionSlotAnimation").get(app);
            Rectangle confirmBounds = (Rectangle) field("confirmButton").get(app);
            tap(app, confirmBounds);
            assertEquals(ConfirmTurnAnimation.PRESSED_FRAME, confirm.getFrame());
            advance(app, 19);
            assertTrue("The existing close sequence still delays resolution", confirm.isPending());
            assertEquals(0, game.getTurn());
            assertEquals(0f, slots.getLabelAlpha(0), 0f);
            assertEquals(0f, slots.getLabelAlpha(1), 0f);
            advance(app, 1);
            assertEquals(1, game.getTurn());
            assertFalse(confirm.isPending());
            assertEquals(0, game.getQueuedActionCount());

            TurnPlaybackSequence playback = (TurnPlaybackSequence) field("turnPlaybackSequence").get(app);
            advance(app, 230);
            assertTrue("The seed-157 handset is still in private playback", playback.isBlockingInput());
            capture(app, "source-private-turn-controls.png");
            assertEquals("The first committed tube stays visible during private playback",
                    GameState.Action.PROPAGANDA, slots.getDisplayedAction(0));
            assertEquals(GameState.Action.RESOURCES, slots.getDisplayedAction(1));
            byte[][] shown = readTurnControlPixels(app);
            assertArrayEquals("First tube and green label", ready[0], shown[0]);
            assertArrayEquals("Second tube and green label", ready[1], shown[1]);
            assertArrayEquals("Red confirm face", ready[2], shown[2]);
            byte[] settledState = GameSaveCodec.encode(game);
            tube(app, 0);
            tube(app, 1);
            tap(app, confirmBounds);
            assertArrayEquals("Visible controls remain inert during playback", settledState,
                    GameSaveCodec.encode(game));

            for (int tick = 0; tick < 1500 && playback.isBlockingInput(); tick++) advance(app, 1);
            assertFalse("The completed battle hands the screen back", playback.isBlockingInput());
            assertEquals(GameState.Action.PROPAGANDA, slots.getDisplayedAction(0));
            assertArrayEquals("The return frame still shows the retained red face", ready[2],
                    readTurnControlPixels(app)[2]);
            advance(app, 1);
            assertEquals("The first canonical tick starts the authored shutter close",
                    10, confirm.getFrame());
            assertEquals(10, slots.getFrame(0));
            assertEquals(10, slots.getFrame(1));
            assertEquals(GameState.Action.PROPAGANDA, slots.getDisplayedAction(0));
            assertEquals(GameState.Action.RESOURCES, slots.getDisplayedAction(1));
            navigation(app, GameState.Action.RESOURCES);
            tap(app, (Rectangle) field("modalAccept").get(app));
            assertEquals("The first new order can be queued during return",
                    GameState.Action.RESOURCES, game.getQueuedAction(0));
            advance(app, 1);
            assertEquals(GameState.Action.RESOURCES, slots.getDisplayedAction(0));
            for (int expected = 8; expected >= 1; expected--) {
                advance(app, 1);
                assertEquals("The hatch closes once per canonical tick", expected, confirm.getFrame());
                assertEquals(expected, slots.getFrame(1));
            }
            assertEquals(0f, slots.getLabelAlpha(1), 0f);
            advance(app, 1);
            assertEquals(ActionSlotAnimation.SET_FRAME, slots.getFrame(0));
            assertNull("The unused tube clears into existing idle styling", slots.getDisplayedAction(1));
            assertEquals(ActionSlotAnimation.OPEN_FRAME, slots.getFrame(1));
            assertEquals(ConfirmTurnAnimation.CLOSED_FRAME, confirm.getFrame());
        });
    }

    private static byte[][] readTurnControlPixels(WorldDominationGame app) throws Exception {
        render(app);
        Viewport viewport = (Viewport) field("viewport").get(app);
        Rectangle[] tubes = (Rectangle[]) field("actionSlots").get(app);
        Rectangle[] controls = {tubes[0], tubes[1], (Rectangle) field("confirmButton").get(app)};
        byte[][] pixels = new byte[controls.length][];
        for (int index = 0; index < controls.length; index++) {
            Rectangle bounds = controls[index];
            Vector2 start = viewport.project(new Vector2(bounds.x, bounds.y));
            Vector2 end = viewport.project(new Vector2(bounds.x + bounds.width, bounds.y + bounds.height));
            int x = Math.round(start.x);
            int y = Math.round(start.y);
            pixels[index] = ScreenUtils.getFrameBufferPixels(x, y, Math.round(end.x) - x,
                    Math.round(end.y) - y, false);
        }
        return pixels;
    }

    private static byte[] readReportPixels(WorldDominationGame app) throws Exception {
        render(app);
        Rectangle bounds = (Rectangle) field("messageViewport").get(app);
        Viewport viewport = (Viewport) field("viewport").get(app);
        Vector2 lower = viewport.project(new Vector2(bounds.x, bounds.y));
        Vector2 upper = viewport.project(new Vector2(bounds.x + bounds.width, bounds.y + bounds.height));
        int left = Math.round(lower.x);
        int bottom = Math.round(lower.y);
        return ScreenUtils.getFrameBufferPixels(left, bottom, Math.round(upper.x) - left,
                Math.round(upper.y) - bottom, false);
    }

    private static void assertFooterReport(WorldDominationGame app, GameState state, String expected)
            throws Exception {
        render(app);
        assertEquals(List.of(expected), state.getMessages());
        assertEquals(expected, field("cachedMessageText").get(app));
    }

    @Test public void actionTubeSoundsMatchSourceCallbacksAndClosingFrames() throws Exception {
        JsonValue trace;
        try (InputStream input = InstrumentationRegistry.getInstrumentation().getContext()
                .getAssets().open("source-action-tube-cues.json")) {
            trace = new JsonReader().parse(input);
        }
        SourceBattleCleanupInstrumentedTest.runInGame(app -> {
            GameSetup setup = new GameSetup(72L);
            setup.setDifficulty(2);
            for (int leader = 0; leader < 4; leader++) assertTrue(setup.toggleOpponent(leader));
            GameState state = new GameState(setup);
            Method activate = WorldDominationGame.class.getDeclaredMethod("activateGame", GameState.class);
            activate.setAccessible(true);
            activate.invoke(app, state);
            render(app);
            try (ActionCueCapture audio = new ActionCueCapture(app)) {
                JsonValue callbacks = trace.get("callbacks");
                tube(app, 0);
                audio.assertStarts(callbacks.get("empty-first"));
                assertEquals(GameState.Action.SKIP, state.getSelectedAction());
                tube(app, 1);
                audio.assertStarts(callbacks.get("empty-while-drafting"));
                sourceTap(app, 307, 258);
                audio.assertStarts(callbacks.get("accept-skip"));
                advance(app, 1);

                tube(app, 0);
                audio.assertStarts(callbacks.get("remove-by-tube"));
                assertNull(state.getQueuedAction(0));
                navigation(app, GameState.Action.RESOURCES);
                tap(app, (Rectangle) field("modalAccept").get(app));
                advance(app, 1);
                audio.starts.clear();
                navigation(app, GameState.Action.RESOURCES);
                audio.assertStarts(callbacks.get("remove-by-left-panel"));
                assertNull(state.getQueuedAction(0));

                queueEconomy(app, state);
                advance(app, 12);
                ActionSlotAnimation slots = (ActionSlotAnimation) field("actionSlotAnimation").get(app);
                assertEquals(ActionSlotAnimation.SET_FRAME, slots.getFrame(0));
                assertEquals(ActionSlotAnimation.SET_FRAME, slots.getFrame(1));
                audio.starts.clear();
                tap(app, (Rectangle) field("confirmButton").get(app));
                assertTrue(audio.starts.isEmpty());
                JsonValue closing = trace.get("closing");
                int soundFrame = closing.getInt("frame");
                int closeCues = 0;
                for (int tick = 0; tick < 12; tick++) {
                    int previousFirst = slots.getFrame(0);
                    int previousSecond = slots.getFrame(1);
                    advance(app, 1);
                    boolean crossed = (previousFirst > soundFrame && slots.getFrame(0) == soundFrame)
                            || (previousSecond > soundFrame && slots.getFrame(1) == soundFrame);
                    if (crossed) {
                        audio.assertStarts(closing.get("sounds"));
                        closeCues++;
                    } else assertTrue("Silence between authored tube cues at tick " + tick, audio.starts.isEmpty());
                }
                assertEquals("Both tubes crossed the closing cue", 2, closeCues);
                assertEquals("The pre-turn interval is still running", 0, state.getTurn());
            }
        });
    }

    private static final class ActionCueCapture implements AutoCloseable {
        final List<String> starts = new ArrayList<>();
        private final OriginalAudio audio;
        private final boolean effectsWereEnabled;
        private final Map<Cue, Sound> cache;
        private final Map<Cue, Sound> realSounds = new EnumMap<>(Cue.class);
        private long voiceId;

        @SuppressWarnings("unchecked")
        ActionCueCapture(WorldDominationGame app) throws Exception {
            audio = (OriginalAudio) field("audio").get(app);
            effectsWereEnabled = audio.isSoundEnabled();
            if (!effectsWereEnabled) audio.toggleSound();
            Field sounds = OriginalAudio.class.getDeclaredField("sounds");
            sounds.setAccessible(true);
            cache = (Map<Cue, Sound>) sounds.get(audio);
            Field assetName = Cue.class.getDeclaredField("compressedAsset");
            assetName.setAccessible(true);
            for (Cue cue : new Cue[]{Cue.ACTION_OPEN, Cue.ACTION_CLOSE,
                    Cue.ACTION_SWITCH_OFF, Cue.ACTION_ACCEPT}) {
                String file = (String) assetName.get(cue);
                String linkage = file.substring(file.indexOf('_') + 1, file.length() - ".mp3.gz".length());
                Sound recorder = (Sound) Proxy.newProxyInstance(Sound.class.getClassLoader(),
                        new Class<?>[]{Sound.class}, (proxy, method, args) -> {
                            if ("play".equals(method.getName())) {
                                starts.add(linkage);
                                return ++voiceId;
                            }
                            return null;
                        });
                realSounds.put(cue, cache.put(cue, recorder));
            }
        }

        void assertStarts(JsonValue expected) {
            assertEquals(expected.name, Arrays.asList(expected.asStringArray()), starts);
            starts.clear();
        }

        @Override public void close() {
            realSounds.forEach((cue, sound) -> {
                if (sound == null) cache.remove(cue);
                else cache.put(cue, sound);
            });
            if (!effectsWereEnabled) audio.toggleSound();
        }
    }

    @Test public void economyMenusRouteTouchesReserveBudgetsAndRefundTheirOwnSlots() throws Exception {
        try (GameActivityScenario scenario = GameActivityScenario.launch(MainActivity.class)) {
            CountDownLatch done = new CountDownLatch(1);
            AtomicReference<Throwable> failure = new AtomicReference<>();
            scenario.onActivity(activity -> Gdx.app.postRunnable(() -> {
                try {
                    WorldDominationGame app = (WorldDominationGame) Gdx.app.getApplicationListener();
                    invoke(app, "initializeGameplayAssets");
                    awaitCenterArtwork(app);
                    Object splash = field("splashState").get(app);
                    splash.getClass().getMethod("dismiss").invoke(splash);
                    GameSetup setup = new GameSetup(0L); setup.toggleOpponent(0);
                    GameState state = new GameState(setup);
                    field("game").set(app, state); field("modalOpen").setBoolean(app, false);
                    int funds = state.getTurnMoneyMillions();
                    assertEquals(65, funds);

                    navigation(app, GameState.Action.RESOURCES);
                    capture(app, "source-resources.png");
                    tap(app, (Rectangle) field("modalCancel").get(app));
                    assertNull(state.getSelectedAction()); assertEquals(0, state.getQueuedActionCount());
                    navigation(app, GameState.Action.RESOURCES);
                    tap(app, (Rectangle) field("modalAccept").get(app));
                    assertEquals(GameState.Action.RESOURCES, state.getQueuedAction(0));
                    assertEquals(funds, state.getTurnMoneyMillions()); tube(app, 0);

                    navigation(app, GameState.Action.PRODUCTION);
                    tap(app, (Rectangle) field("productionAccept").get(app));
                    assertEquals(0, state.getQueuedActionCount());
                    assertEquals(GameState.Action.PRODUCTION, state.getSelectedAction());
                    Rectangle modal = (Rectangle) field("modal").get(app);
                    Rectangle start = com.example.worlddomination.game.ui.ProductionScreenLayout
                            .setHandleBounds(5, 0, modal, new Rectangle());
                    Rectangle end = com.example.worlddomination.game.ui.ProductionScreenLayout
                            .setHandleBounds(5, 61, modal, new Rectangle());
                    drag(app, start.x + start.width / 2, start.y + start.height / 2,
                            end.x + end.width / 2, end.y + end.height / 2);
                    assertEquals(60, state.getProductionPercent("soldier"));
                    assertEquals(39, state.getSelectedProductionTotalBudgetMillions());
                    capture(app, "source-production.png");
                    tap(app, (Rectangle) field("productionAccept").get(app));
                    assertEquals(GameState.Action.PRODUCTION, state.getQueuedAction(0));
                    assertEquals(funds - 39, state.getTurnMoneyMillions());

                    navigation(app, GameState.Action.RESEARCH);
                    render(app);
                    String[] choices = (String[]) field("researchChoiceByCard").get(app);
                    Rectangle[] cards = (Rectangle[]) field("technologyCards").get(app);
                    int available = -1;
                    for (int index = 0; index < choices.length; index++)
                        if (choices[index] != null && state.isResearchAvailable(choices[index])) {
                            available = index; break;
                        }
                    assertTrue("At least one source technology is affordable", available >= 0);
                    String technology = choices[available];
                    int cost = state.getTechnologyCost(technology);
                    tap(app, cards[available]); assertTrue(state.isResearchTechnologySelected(technology));
                    tap(app, cards[available]); assertFalse(state.isResearchTechnologySelected(technology));
                    tap(app, cards[available]); assertEquals(cost, state.getSelectedResearchCostMillions());
                    capture(app, "source-technology.png");
                    tap(app, (Rectangle) field("technologyAccept").get(app));
                    assertEquals(GameState.Action.RESEARCH, state.getQueuedAction(1));
                    assertEquals(funds - 39 - cost, state.getTurnMoneyMillions());
                    tube(app, 0);
                    assertEquals(funds - cost, state.getTurnMoneyMillions());
                    assertNull(state.getQueuedAction(0));
                    assertEquals(GameState.Action.RESEARCH, state.getQueuedAction(1));
                    tube(app, 1);
                    assertEquals(funds, state.getTurnMoneyMillions());
                    assertEquals(0, state.getQueuedActionCount());
                } catch (Throwable error) { failure.set(error); }
                finally { done.countDown(); }
            }));
            assertTrue("Economy menu Android integration timed out", done.await(60, TimeUnit.SECONDS));
            if (failure.get() != null) throw new AssertionError("Source economy menus", failure.get());
        }
    }

    private static void awaitCenterArtwork(WorldDominationGame app) throws Exception {
        com.example.worlddomination.game.assets.OriginalFlashAnimationAssets artwork =
                (com.example.worlddomination.game.assets.OriginalFlashAnimationAssets)
                        field("flashAnimationAssets").get(app);
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(30);
        while (!artwork.areCenterUiAssetsLoaded() && System.nanoTime() < deadline) {
            artwork.update();
            Thread.sleep(10);
        }
        assertTrue("Original center-screen artwork must be loaded", artwork.areCenterUiAssetsLoaded());
        assertNotNull("Original source center-screen timeline must exist", artwork.getCenterUiTimeline());
    }

    private static void drag(WorldDominationGame app, float x1, float y1, float x2, float y2)
            throws Exception {
        Viewport viewport = (Viewport) field("viewport").get(app);
        Vector2 start = viewport.project(new Vector2(x1, y1));
        Vector2 end = viewport.project(new Vector2(x2, y2));
        int sx = Math.round(start.x), sy = Gdx.graphics.getHeight() - Math.round(start.y);
        int ex = Math.round(end.x), ey = Gdx.graphics.getHeight() - Math.round(end.y);
        app.touchDown(sx, sy, 0, 0); app.touchDragged(ex, ey, 0); app.touchUp(ex, ey, 0, 0);
    }

    @Test public void rivalStatusMeterTracksSourceRegardAfterARealTurn() throws Exception {
        JsonValue source;
        try (InputStream input = InstrumentationRegistry.getInstrumentation().getContext()
                .getAssets().open("source-rival-status-seed1.json")) {
            source = new JsonReader().parse(input);
        }
        SourceBattleCleanupInstrumentedTest.runInGame(app -> {
            GameSetup setup = new GameSetup(source.getLong("seed"));
            setup.setDifficulty(source.getInt("difficulty"));
            for (int leader = 0; leader < 4; leader++) assertTrue(setup.toggleOpponent(leader));
            GameState state = new GameState(setup);
            Method activate = WorldDominationGame.class.getDeclaredMethod("activateGame", GameState.class);
            activate.setAccessible(true);
            activate.invoke(app, state);

            assertRivalStatus(app, state, source, "initial");
            int[] before = sampleOrangeMeterTransition(app, source);
            queueEconomy(app, state);
            advance(app, 24);
            tap(app, (Rectangle) field("confirmButton").get(app));
            assertTrue(((ConfirmTurnAnimation) field("confirmTurnAnimation").get(app)).isPending());
            advance(app, 20);
            assertEquals(1, state.getTurn());
            assertRivalStatus(app, state, source, "settled");
            int[] after = sampleOrangeMeterTransition(app, source);
            int greatestIncrease = 0;
            for (int index = 0; index < ORANGE_REGARD_TRANSITION.length; index++) {
                greatestIncrease = Math.max(greatestIncrease, after[index] - before[index]);
            }
            assertTrue("Source regard grows from 70 to 77 inside the fitted transition band: "
                    + greatestIncrease, greatestIncrease > 140);
            int filledControl = ORANGE_REGARD_TRANSITION.length;
            int emptyControl = filledControl + 1;
            assertEquals("Already filled control is unchanged", before[filledControl],
                    after[filledControl], 12);
            assertEquals("Still-empty control is unchanged", before[emptyControl],
                    after[emptyControl], 12);
            capture(app, "source-rival-status-turn1.png");

            GameSetup oneOpponent = new GameSetup(0L);
            assertTrue(oneOpponent.toggleOpponent(4));
            GameState oneRival = new GameState(oneOpponent);
            activate.invoke(app, oneRival);
            assertOneRivalMeterArtwork(app, oneRival);
        });
    }

    private static void assertOneRivalMeterArtwork(WorldDominationGame app, GameState game)
            throws Exception {
        capture(app, "source-rival-empty-meters.png");
        Rectangle[] cards = (Rectangle[]) field("portraitCards").get(app);
        int[] ids = (int[]) field("portraitPlayerIds").get(app);
        assertArrayEquals(new int[]{1, -1, -1, -1}, ids);
        Viewport viewport = (Viewport) field("viewport").get(app);
        Pixmap pixels = ScreenUtils.getFrameBufferPixmap(0, 0, Gdx.graphics.getBackBufferWidth(),
                Gdx.graphics.getBackBufferHeight());
        try {
            // Source stage crop rows 12 through 25 after constructing the seed-0,
            // one-rival phone HUD. The occupied band's backing is exposed, while
            // each empty well retains its full authored white meter mask.
            float[][] original = {
                    {72f, 90f, 94f}, {158f, 169f, 172f}, {160f, 171f, 174f}, {137f, 149f, 153f}
            };
            for (int slot = 0; slot < cards.length; slot++) {
                Rectangle meter = sourceMeterBounds(cards[slot]);
                Vector2 lower = viewport.project(new Vector2(meter.x,
                        meter.y + meter.height * (1f - 26f / 72f)));
                Vector2 upper = viewport.project(new Vector2(meter.x + meter.width,
                        meter.y + meter.height * (1f - 12f / 72f)));
                float[] rgb = new float[3];
                int samples = 0;
                for (int y = (int) Math.ceil(lower.y - .5f); y < upper.y - .5f; y++) {
                    for (int x = (int) Math.ceil(lower.x - .5f); x < upper.x - .5f; x++) {
                        int rgba = pixels.getPixel(x, y);
                        rgb[0] += rgba >>> 24 & 255;
                        rgb[1] += rgba >>> 16 & 255;
                        rgb[2] += rgba >>> 8 & 255;
                        samples++;
                    }
                }
                assertTrue("The phone meter band covers physical pixels", samples > 0);
                for (int channel = 0; channel < rgb.length; channel++) rgb[channel] /= samples;
                assertArrayEquals("Source meter backing and fill for slot " + (slot + 1),
                        original[slot], rgb, 30f);
            }
        } finally {
            pixels.dispose();
        }
        tap(app, sourceMeterBounds(cards[1]));
        assertNull("An empty well's painted meter has no action", game.getSelectedAction());
        SourceRivalRelationship relationship = (SourceRivalRelationship) field("rivalRelationship").get(app);
        assertEquals("An empty meter has no relationship rollover",
                SourceRivalRelationship.BLANK_TEXT_FRAME, relationship.getTextFrame());
        assertRivalMeterBatching(app, game, cards);
    }

    private static void assertRivalMeterBatching(WorldDominationGame app, GameState game, Rectangle[] cards)
            throws Exception {
        OriginalFlashAnimationAssets assets = (OriginalFlashAnimationAssets) field("flashAnimationAssets").get(app);
        TextureRegion backing = assets.getShape(OriginalFlashAnimationAssets.PORTRAIT_INSTRUCTION_PANEL_SHAPE_ID);
        GameState.PlayerState opponent = game.getPlayerState(1);
        TextureRegion strip = assets.getRivalCountryStrip(opponent.getPlayerColor());
        TextureRegion mask = assets.getRivalRegardMask();
        assertNotNull(backing);
        assertNotNull(strip);
        assertNotNull(mask);
        assertNull(assets.getRivalCountryStrip(0));
        assertTrue(opponent.getRegardTowardExact(0) > 0d);
        // Packing may put all three regions on one page. Count the actual texture
        // transitions for a single occupied well and the remaining empty wells.
        int groupedCalls = 1 + textureSwitch(backing, strip) + textureSwitch(strip, mask);
        int alternatingCalls = groupedCalls
                + (cards.length - 1) * (textureSwitch(mask, backing) + textureSwitch(backing, mask));
        SpriteBatch batch = (SpriteBatch) field("batch").get(app);
        Matrix4 projection = new Matrix4(batch.getProjectionMatrix());
        Matrix4 transform = new Matrix4(batch.getTransformMatrix());
        float packedColor = batch.getPackedColor();
        FrameBuffer buffer = new FrameBuffer(Pixmap.Format.RGBA8888, 512, 96, false);
        try {
            Rectangle header = (Rectangle) field("centerHeader").get(app);
            batch.setProjectionMatrix(new Matrix4().setToOrtho2D(header.x, header.y, header.width, header.height));
            batch.setTransformMatrix(new Matrix4());
            batch.setColor(.6f, .7f, .8f, .9f);
            byte[] grouped = rasterizeRivalMeters(app, buffer, batch, gameApp -> invoke(gameApp, "drawPortraitMeters"));
            assertEquals("Grouped draw submits the backings before the strips and masks",
                    groupedCalls, batch.renderCalls);

            SourceRivalStatusRenderer interleaved = new SourceRivalStatusRenderer();
            TextureRegion crop = new TextureRegion();
            byte[] alternating = rasterizeRivalMeters(app, buffer, batch, gameApp -> {
                for (int slot = 0; slot < cards.length; slot++) {
                    Rectangle meter = sourceMeterBounds(cards[slot]);
                    crop.setRegion(backing, 95 + 93 * slot, 45, 8, 72);
                    float previous = batch.getPackedColor();
                    batch.setColor(1f, 1f, 1f, 1f);
                    batch.draw(crop, meter.x, meter.y, meter.width, meter.height);
                    batch.setPackedColor(previous);
                    interleaved.draw(batch, assets, cards[slot], slot + 1,
                            slot == 0 ? opponent.getPlayerColor() : 0,
                            slot == 0 ? opponent.getRegardTowardExact(0) : 100d, 0f);
                }
            });
            assertEquals("Alternating backings and fills switches pages for each empty well",
                    alternatingCalls, batch.renderCalls);
            assertArrayEquals("Grouping disjoint wells preserves their rendered pixels", alternating, grouped);
        } finally {
            batch.setProjectionMatrix(projection);
            batch.setTransformMatrix(transform);
            batch.setPackedColor(packedColor);
            buffer.dispose();
            ((Viewport) field("viewport").get(app)).apply();
        }
    }

    private static int textureSwitch(TextureRegion current, TextureRegion next) {
        return current.getTexture() == next.getTexture() ? 0 : 1;
    }

    private static byte[] rasterizeRivalMeters(WorldDominationGame app, FrameBuffer buffer, SpriteBatch batch,
                                                SourceBattleCleanupInstrumentedTest.GameCheck draw) throws Exception {
        float packedColor = batch.getPackedColor();
        buffer.begin();
        try {
            Gdx.gl.glClearColor(.12f, .18f, .22f, 1f);
            Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT);
            batch.begin();
            draw.run(app);
            batch.end();
            assertEquals("Drawing the meter restores the incoming batch tint", packedColor, batch.getPackedColor(), 0f);
            return ScreenUtils.getFrameBufferPixels(0, 0, buffer.getWidth(), buffer.getHeight(), false);
        } finally {
            if (batch.isDrawing()) batch.end();
            buffer.end();
        }
    }

    private static void assertRivalStatus(WorldDominationGame app, GameState state,
                                          JsonValue source, String stage) throws Exception {
        render(app);
        Rectangle[] cards = (Rectangle[]) field("portraitCards").get(app);
        int[] ids = (int[]) field("portraitPlayerIds").get(app);
        Viewport viewport = (Viewport) field("viewport").get(app);
        Pixmap pixmap = ScreenUtils.getFrameBufferPixmap(0, 0, Gdx.graphics.getBackBufferWidth(),
                Gdx.graphics.getBackBufferHeight());
        try {
            for (JsonValue rival : source.get(stage)) {
                int playerId = rival.getInt("player");
                int slot = playerId - 1;
                assertEquals(playerId, ids[slot]);
                double regard = state.getPlayerState(playerId).getRegardTowardExact(0);
                assertEquals("Rival's regard toward the human", rival.getDouble("regard"), regard, 0.00001);
                Rectangle card = cards[slot];
                Vector2 inside = projectSourceMeter(viewport, card, source, rival, 0.20f);
                Vector2 above = projectSourceMeter(viewport, card, source, rival, 0.90f);
                int inner = rgbSum(pixmap.getPixel((int) inside.x, (int) inside.y));
                int outer = rgbSum(pixmap.getPixel((int) above.x, (int) above.y));
                assertTrue(stage + " regard mask for player " + playerId + ": " + inner + " vs " + outer,
                        inner > outer + 145);
            }
        } finally {
            pixmap.dispose();
        }
    }

    private static int[] sampleOrangeMeterTransition(WorldDominationGame app, JsonValue source)
            throws Exception {
        Rectangle orange = ((Rectangle[]) field("portraitCards").get(app))[1];
        Viewport viewport = (Viewport) field("viewport").get(app);
        JsonValue rival = source.get("initial").get(1);
        int[] values = new int[ORANGE_REGARD_TRANSITION.length + 2];
        Pixmap pixels = ScreenUtils.getFrameBufferPixmap(0, 0,
                Gdx.graphics.getBackBufferWidth(), Gdx.graphics.getBackBufferHeight());
        try {
            for (int index = 0; index < ORANGE_REGARD_TRANSITION.length; index++) {
                Vector2 point = projectSourceMeter(viewport, orange, source, rival,
                        ORANGE_REGARD_TRANSITION[index]);
                values[index] = rgbSum(pixels.getPixel((int) point.x, (int) point.y));
            }
            Vector2 filled = projectSourceMeter(viewport, orange, source, rival, .20f);
            Vector2 empty = projectSourceMeter(viewport, orange, source, rival, .90f);
            values[ORANGE_REGARD_TRANSITION.length] = rgbSum(
                    pixels.getPixel((int) filled.x, (int) filled.y));
            values[ORANGE_REGARD_TRANSITION.length + 1] = rgbSum(
                    pixels.getPixel((int) empty.x, (int) empty.y));
            return values;
        } finally {
            pixels.dispose();
        }
    }

    private static Vector2 projectSourceMeter(Viewport viewport, Rectangle card, JsonValue source,
                                              JsonValue rival, float fraction) {
        Rectangle fitted = sourceMeterBounds(card);
        float xInCrop = rival.getFloat("meterLeft")
                + rival.getFloat("meterXScale") * source.getFloat("maskWidth") / 2f;
        float yInCrop = rival.getFloat("meterBase") - 16f
                - fraction * source.getFloat("maskHeight");
        return viewport.project(new Vector2(fitted.x + fitted.width * xInCrop / 8f,
                fitted.y + fitted.height * (1f - yInCrop / 72f)));
    }

    private static Rectangle sourceMeterBounds(Rectangle card) {
        // LandscapeUI.patch source (278 + 93 * slot, 16, 8, 72) fits the
        // stage into the authored meter well without stretching its height.
        int wellHeight = Math.max(1, Math.round(card.height) - 15);
        float scale = Math.min(3f / 8f, wellHeight / 72f);
        int fittedWidth = Math.max(1, (int) Math.rint(8f * scale));
        int fittedHeight = Math.max(1, (int) Math.rint(72f * scale));
        float left = card.x + card.width - 6f - fittedWidth / 2;
        float top = card.y + card.height - 8f - wellHeight / 2 + fittedHeight / 2;
        return new Rectangle(left, top - fittedHeight, fittedWidth, fittedHeight);
    }

    private static int rgbSum(int rgba) {
        return (rgba >>> 24 & 255) + (rgba >>> 16 & 255) + (rgba >>> 8 & 255);
    }

    private static void queueEconomy(WorldDominationGame app, GameState state) throws Exception {
        navigation(app, GameState.Action.RESOURCES);
        tap(app, (Rectangle) field("modalAccept").get(app));
        assertEquals(GameState.Action.RESOURCES, state.getQueuedAction(0));
        navigation(app, GameState.Action.MASS_MEDIA);
        sourceTap(app, 307, 258);
        assertEquals(GameState.Action.MASS_MEDIA, state.getQueuedAction(1));
    }
    private static SourceActionMenuState menu(WorldDominationGame app) throws Exception {
        return (SourceActionMenuState) field("sourceActionMenu").get(app);
    }
    private static void navigation(WorldDominationGame app, GameState.Action action) throws Exception {
        ScrollPaneState scroll = (ScrollPaneState) field("navigationScroll").get(app);
        scroll.moveBy(-scroll.getOffset()); render(app);
        Rectangle viewport = (Rectangle) field("navViewport").get(app);
        Rectangle row = ((Rectangle[]) field("navRows").get(app))[action.ordinal()];
        scroll.moveBy(viewport.y + viewport.height / 2 - (row.y + row.height / 2)); render(app);
        tap(app, ((Rectangle[]) field("navRows").get(app))[action.ordinal()]);
    }
    private static void tube(WorldDominationGame app, int slot) throws Exception {
        tap(app, ((Rectangle[]) field("actionSlots").get(app))[slot]);
    }
    private static void sourceTap(WorldDominationGame app, float x, float y) throws Exception {
        Rectangle fit = SourceActionMenuRenderer.fit((Rectangle) field("modal").get(app), new Rectangle());
        tap(app, fit.x + x * fit.width / 365, fit.y + fit.height - y * fit.height / 275);
    }
    private static void tap(WorldDominationGame app, Rectangle bounds) throws Exception {
        tap(app, bounds.x + bounds.width / 2, bounds.y + bounds.height / 2);
    }
    private static void tap(WorldDominationGame app, float x, float y) throws Exception {
        Vector2 position = ((Viewport) field("viewport").get(app)).project(new Vector2(x, y));
        int sx = Math.round(position.x), sy = Gdx.graphics.getHeight() - Math.round(position.y);
        app.touchDown(sx, sy, 0, 0); app.touchUp(sx, sy, 0, 0);
    }
    private static Field field(String name) throws Exception {
        Field field = WorldDominationGame.class.getDeclaredField(name); field.setAccessible(true); return field;
    }
    private static void invoke(WorldDominationGame app, String name) throws Exception {
        Method method = WorldDominationGame.class.getDeclaredMethod(name); method.setAccessible(true); method.invoke(app);
    }
    private static void advance(WorldDominationGame app, int ticks) throws Exception {
        Method method = WorldDominationGame.class.getDeclaredMethod("fixedUpdate", float.class); method.setAccessible(true);
        for (int tick = 0; tick < ticks; tick++) method.invoke(app, 1f / 24f);
    }
    private static void render(WorldDominationGame app) throws Exception {
        field("skipNextFrameDelta").setBoolean(app, true); app.render();
    }
    private static void capture(WorldDominationGame app, String name) throws Exception {
        render(app);
        int width = Gdx.graphics.getBackBufferWidth(), height = Gdx.graphics.getBackBufferHeight();
        Pixmap pixmap = new Pixmap(width, height, Pixmap.Format.RGBA8888);
        pixmap.getPixels().put(ScreenUtils.getFrameBufferPixels(0, 0, width, height, true));
        File directory = InstrumentationRegistry.getInstrumentation().getTargetContext().getExternalFilesDir("beta-ui-evidence");
        assertNotNull(directory);
        try { PixmapIO.writePNG(Gdx.files.absolute(new File(directory, name).getAbsolutePath()), pixmap); }
        finally { pixmap.dispose(); }
    }
}
