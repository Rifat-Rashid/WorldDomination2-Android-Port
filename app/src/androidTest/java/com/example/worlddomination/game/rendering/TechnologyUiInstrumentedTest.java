package com.example.worlddomination.game.rendering;

import com.example.worlddomination.testing.GameActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.PixmapIO;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.TextureData;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.glutils.FrameBuffer;
import com.badlogic.gdx.graphics.glutils.ShaderProgram;
import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.utils.ScreenUtils;
import com.badlogic.gdx.utils.viewport.Viewport;
import com.example.worlddomination.MainActivity;
import com.example.worlddomination.game.WorldDominationGame;
import com.example.worlddomination.game.assets.OriginalFlashAnimationAssets;
import com.example.worlddomination.game.audio.OriginalAudio;
import com.example.worlddomination.game.simulation.GameSetup;
import com.example.worlddomination.game.simulation.GameState;
import com.example.worlddomination.game.ui.EconomyWarningText;
import com.example.worlddomination.game.ui.SourceActionMenuState;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.io.File;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import static org.junit.Assert.*;

/** Validates the original research compositing through Android's actual GLES renderer. */
@RunWith(AndroidJUnit4.class)
public final class TechnologyUiInstrumentedTest {
    private static final float FIRST_CARD_X = 260.410f;
    private static final float FIRST_CARD_Y = 199.823f;

    @Test public void originalResearchIsClippedWhiteTintedAndTouchAligned() throws Exception {
        withGame(1, (app, game) -> {
            OriginalFlashAnimationAssets art = (OriginalFlashAnimationAssets) field("flashAnimationAssets").get(app);
            Rectangle modal = (Rectangle) field("modal").get(app);
            float scale = modal.width / 365;
            float outsideX = modal.x + modal.width / 2;
            float outsideY = modal.y + modal.height + 8 * scale;
            SpriteBatch batch = (SpriteBatch) field("batch").get(app);
            Object previousShader = batch.getShader();
            Rectangle row = ((Rectangle[]) field("navRows").get(app))[GameState.Action.RESEARCH.ordinal()];
            tap(app, row);
            assertEquals(GameState.Action.RESEARCH, game.getSelectedAction());
            // Both samples use Details chrome, which replaces the map frame.
            Method drawBackdrop = WorldDominationGame.class
                    .getDeclaredMethod("drawPanelsAndMap", boolean.class);
            drawBackdrop.setAccessible(true);
            drawBackdrop.invoke(app, false);
            int outsideBefore = pixel(app, outsideX, outsideY);
            render(app);
            assertEquals("Oversized source backing cannot overwrite the top HUD", outsideBefore,
                    pixel(app, outsideX, outsideY));
            assertSame("Restore the caller's shader", previousShader, batch.getShader());
            assertFalse("Restore scissor state after the menu", Gdx.gl.glIsEnabled(GL20.GL_SCISSOR_TEST));
            // Render the same source clip with scissoring omitted to prove this
            // sample distinguishes an oversized draw from the normal clipped draw.
            FlashCenterUiRenderer center = (FlashCenterUiRenderer) field("centerUiRenderer").get(app);
            int[] researchFrames = (int[]) field("researchFrameIndexes").get(app);
            batch.begin();
            try {
                assertTrue(center.draw(batch, art, modal, FlashCenterUiRenderer.RESEARCH_FRAME,
                        game.getHuman().getReligionCode(), researchFrames, false));
            } finally {
                batch.end();
            }
            assertNotEquals("Unclipped source backing must reach the outside sample",
                    outsideBefore, pixel(app, outsideX, outsideY));
            render(app);
            int white = pixel(app, modal.x + 300 * scale,
                    modal.y + modal.height - 132 * scale);
            int red = white >>> 24 & 255, green = white >>> 16 & 255, blue = white >>> 8 & 255;
            assertTrue("Source white list bar must not remain orange: " + Integer.toHexString(white),
                    red > 180 && green > 180 && blue > 180
                            && Math.abs(red - green) < 12 && Math.abs(green - blue) < 12);
            Vector2 cancel = sourcePoint(app, modal, 255.7f, 394.5f);
            Vector2 accept = sourcePoint(app, modal, 506.7f, 394.5f);
            assertTrue("The empty source Cancel area shows its orange backing",
                    sourceFooterAreaIsBlank(app, modal, 228.2f));
            assertTrue("The empty source Accept area shows its orange backing",
                    sourceFooterAreaIsBlank(app, modal, 479.2f));
            int initialFunds = game.getTurnMoneyMillions();
            java.util.List<String> messages = new java.util.ArrayList<>(game.getMessages());
            tap(app, cancel);
            tap(app, accept);
            assertEquals(GameState.Action.RESEARCH, game.getSelectedAction());
            assertTrue(field("modalOpen").getBoolean(app));
            assertEquals(0, game.getQueuedActionCount());
            assertEquals(initialFunds, game.getTurnMoneyMillions());
            assertEquals(messages, game.getMessages());
            capture(app, "source-technology-original-empty.png");
            String[] choices = (String[]) field("researchChoiceByCard").get(app);
            Rectangle[] cards = (Rectangle[]) field("technologyCards").get(app);
            int available = -1;
            for (int i = 0; i < choices.length; i++)
                if (choices[i] != null && game.isResearchAvailable(choices[i])) { available = i; break; }
            assertTrue(available >= 0);
            String technology = choices[available];
            int cost = game.getTechnologyCost(technology);
            tap(app, cards[available]);
            assertTrue(game.isResearchTechnologySelected(technology));
            capture(app, "source-technology-original-selected.png");
            // The same oracle must reject the old always-visible state in both regions.
            assertFalse("Populated Cancel reveals the authored button",
                    sourceFooterAreaIsBlank(app, modal, 228.2f));
            assertFalse("Populated Accept reveals the authored button",
                    sourceFooterAreaIsBlank(app, modal, 479.2f));
            tap(app, cards[available]);
            render(app);
            assertTrue("Deselecting the last item hides Cancel again",
                    sourceFooterAreaIsBlank(app, modal, 228.2f));
            assertTrue("Deselecting the last item hides Accept again",
                    sourceFooterAreaIsBlank(app, modal, 479.2f));
            tap(app, cards[available]);
            tap(app, cancel);
            assertNull(game.getSelectedAction());
            assertEquals(initialFunds, game.getTurnMoneyMillions());
            tap(app, row);
            tap(app, cards[available]);
            render(app);
            assertSourceResearchFields(app, game, choices, cards, available);
            assertMinifiedSelectedTextRetainsWhiteInk(app);
            int funds = game.getTurnMoneyMillions();
            tap(app, accept);
            assertEquals(GameState.Action.RESEARCH, game.getQueuedAction(0));
            assertEquals(funds - cost, game.getTurnMoneyMillions());
            assertEquals(GL20.GL_NO_ERROR, Gdx.gl.glGetError());
        });
    }

    @Test public void researchCardPressOwnsTheFullGesture() throws Exception {
        withResearchOpen((app, game, modal, cues) -> {
            int funds = game.getTurnMoneyMillions();
            Vector2 firstCard = sourcePoint(app, modal, FIRST_CARD_X, FIRST_CARD_Y);
            // Source phone traces cross the first card, reach tech2, and leave the panel.
            // Exercise the same motion with a release over the now-visible Accept, too.
            Vector2[] destinations = {
                    sourcePoint(app, modal, 299.049f, FIRST_CARD_Y),
                    sourcePoint(app, modal, 272.431f, 247.115f),
                    sourcePoint(app, modal, 506.7f, 394.5f),
                    new Vector2(1f, firstCard.y)
            };
            String[] releaseTargets = {"same card", "another card", "Accept", "outside panel"};
            for (int i = 0; i < destinations.length; i++) {
                String target = releaseTargets[i];
                int priorCues = cues.voices.size();
                press(app, firstCard);
                assertResearchDraft("Press before dragging to " + target, game, funds, true);
                assertEquals("One selection cue on press", priorCues + 1, cues.voices.size());
                if (i == 0) {
                    capture(app, "source-research-card-pressed.png");
                    assertFalse("The authored Accept button is already drawn before release",
                            sourceFooterAreaIsBlank(app, modal, 479.2f));
                }
                drag(app, destinations[i]);
                assertResearchDraft("Drag to " + target, game, funds, true);
                assertEquals("No repeat cue during the drag", priorCues + 1, cues.voices.size());
                release(app, destinations[i]);
                assertResearchDraft("Release over " + target, game, funds, true);
                assertEquals("No repeat cue on release", priorCues + 1, cues.voices.size());
                if (i == destinations.length - 1) {
                    capture(app, "source-research-card-after-drag.png");
                    assertFalse("The authored Accept button stays visible after leaving the panel",
                            sourceFooterAreaIsBlank(app, modal, 479.2f));
                }

                press(app, firstCard);
                assertResearchDraft("Second press deselects immediately", game, funds, false);
                assertEquals("One cue for deselection", priorCues + 2, cues.voices.size());
                release(app, firstCard);
                assertResearchDraft("Release preserves deselection", game, funds, false);
                assertEquals("No cue on deselection release", priorCues + 2, cues.voices.size());
            }

            Rectangle researchRow = ((Rectangle[]) field("navRows").get(app))[GameState.Action.RESEARCH.ordinal()];
            Vector2 navigation = screenCenter(app, researchRow);
            tap(app, firstCard);
            int priorCues = cues.voices.size();
            press(app, sourcePoint(app, modal, 255.7f, 394.5f));
            assertNull("Cancel clears the draft on press", game.getSelectedAction());
            assertTrue(game.getSelectedResearchTechnologies().isEmpty());
            assertEquals(0, game.getQueuedActionCount());
            assertEquals(funds, game.getTurnMoneyMillions());
            assertEquals("Cancel plays one authored footer cue", priorCues + 1, cues.voices.size());
            assertEquals(OriginalAudio.Cue.ACTION_ACCEPT, cues.voices.get(priorCues).cue);
            release(app, navigation);
            assertNull("Cancel release does not reopen Research", game.getSelectedAction());
            assertEquals("Cancel release is silent", priorCues + 1, cues.voices.size());

            tap(app, navigation);
            tap(app, firstCard);
            priorCues = cues.voices.size();
            press(app, sourcePoint(app, modal, 506.7f, 394.5f));
            assertNull("Accept closes Research on press", game.getSelectedAction());
            assertEquals(1, game.getQueuedActionCount());
            assertEquals(GameState.Action.RESEARCH, game.getQueuedAction(0));
            assertEquals(funds - 10, game.getTurnMoneyMillions());
            assertEquals("Accept plays one authored footer cue", priorCues + 1, cues.voices.size());
            assertEquals(OriginalAudio.Cue.ACTION_ACCEPT, cues.voices.get(priorCues).cue);
            release(app, navigation);
            assertNull("Accept release does not reopen Research", game.getSelectedAction());
            assertEquals(1, game.getQueuedActionCount());
            assertEquals(funds - 10, game.getTurnMoneyMillions());
            assertEquals("Accept release is silent", priorCues + 1, cues.voices.size());
        });
    }

    @Test public void researchCardRightEdgeMatchesSource() throws Exception {
        withResearchOpen((app, game, modal, cues) -> {
            int funds = game.getTurnMoneyMillions();
            // Python at 1194x552 maps (501, 174) to this point, inside tech1's right
            // edge at 328.76875. The old 111-point Android box ended at 325.05.
            Vector2 sourceEdge = sourcePoint(app, modal, 327.383f, FIRST_CARD_Y);
            Vector2 outsideEdge = sourcePoint(app, modal, 331f, FIRST_CARD_Y);
            press(app, sourceEdge);
            assertResearchDraft("Authored right edge selects tech1 on press", game, funds, true);
            assertEquals("Right edge emits one selection cue", 1, cues.voices.size());
            capture(app, "source-research-card-right-edge.png");
            release(app, sourceEdge);
            assertResearchDraft("Right-edge release keeps the existing draft", game, funds, true);
            assertEquals("Right-edge release is silent", 1, cues.voices.size());
            press(app, sourceEdge);
            assertResearchDraft("The same right edge deselects tech1 on a new press", game, funds, false);
            release(app, sourceEdge);
            assertEquals("Right-edge deselection emits one cue", 2, cues.voices.size());

            press(app, outsideEdge);
            assertResearchDraft("Press just outside the authored right edge", game, funds, false);
            drag(app, sourceEdge);
            release(app, sourceEdge);
            assertResearchDraft("Arriving at the card on release cannot select it", game, funds, false);
            assertEquals("The gesture started outside the card and is silent", 2, cues.voices.size());
        });
    }

    @Test public void lockedResearchCardWarnsOnPressAndRetainsDraft() throws Exception {
        withResearchOpen((app, game, modal, cues) -> {
            int funds = game.getTurnMoneyMillions();
            Vector2 firstCard = sourcePoint(app, modal, FIRST_CARD_X, FIRST_CARD_Y);
            Vector2 lockedCard = sourcePoint(app, modal, 382f, 224f);
            Vector2 ok = sourcePoint(app, modal, 383.512f, 295.201f);
            SourceActionMenuState menu = (SourceActionMenuState) field("sourceActionMenu").get(app);
            tap(app, firstCard);
            assertResearchDraft("Draft before locked card press", game, funds, true);
            int priorCues = cues.voices.size();

            press(app, lockedCard);
            assertTrue("The locked card opens its warning on press", menu.isEconomyWarning(game));
            assertEquals(EconomyWarningText.RESEARCH_SPECIAL, menu.getError());
            assertResearchDraft("Locked press retains the draft", game, funds, true);
            assertEquals("Locked press emits one tech cue", priorCues + 1, cues.voices.size());
            capture(app, "source-research-card-locked-press.png");
            drag(app, ok);
            release(app, ok);
            assertTrue("Release over OK cannot dismiss the warning it just opened",
                    menu.isEconomyWarning(game));
            assertEquals("Releasing the locked press is silent", priorCues + 1, cues.voices.size());
            tap(app, firstCard);
            assertTrue("A card behind the warning cannot handle presses", menu.isEconomyWarning(game));
            assertResearchDraft("Obscured card keeps its selection", game, funds, true);
            assertEquals("The obscured card is silent", priorCues + 1, cues.voices.size());
            press(app, ok);
            assertFalse("A separate OK press dismisses the warning", menu.isEconomyWarning(game));
            assertResearchDraft("OK restores the original draft", game, funds, true);
            assertEquals("OK press is silent", priorCues + 1, cues.voices.size());
            capture(app, "source-research-card-warning-dismissed.png");
            release(app, firstCard);
            assertResearchDraft("OK release cannot retarget the restored card", game, funds, true);
            assertEquals("OK release is silent", priorCues + 1, cues.voices.size());
        });
    }

    private interface ResearchCheck {
        void run(WorldDominationGame app, GameState game, Rectangle modal, SourceBattleAudioProbe cues)
                throws Exception;
    }

    private static void withResearchOpen(ResearchCheck check) throws Exception {
        withGame(4, (app, game) -> {
            assertEquals("Normal-difficulty source fixture starts with 65 million", 65, game.getTurnMoneyMillions());
            tap(app, ((Rectangle[]) field("navRows").get(app))[GameState.Action.RESEARCH.ordinal()]);
            render(app);
            assertEquals(GameState.Action.RESEARCH, game.getSelectedAction());
            assertTrue(field("modalOpen").getBoolean(app));
            OriginalAudio audio = (OriginalAudio) field("audio").get(app);
            boolean restoreDisabled = !audio.isSoundEnabled();
            if (restoreDisabled) audio.toggleSound();
            try (SourceBattleAudioProbe cues = new SourceBattleAudioProbe(audio)) {
                cues.instrumentOneShot(OriginalAudio.Cue.UNIT_SELECT, "59_interface_select unit bleep.wav");
                cues.instrumentOneShot(OriginalAudio.Cue.ACTION_ACCEPT, "64_interface_Accept action bleep.wav");
                check.run(app, game, (Rectangle) field("modal").get(app), cues);
            } finally {
                if (restoreDisabled) audio.toggleSound();
            }
        });
    }

    private interface GameCheck {
        void run(WorldDominationGame app, GameState game) throws Exception;
    }

    private static void withGame(int opponentCount, GameCheck check) throws Exception {
        try (GameActivityScenario scenario = GameActivityScenario.launch(MainActivity.class)) {
            CountDownLatch done = new CountDownLatch(1);
            AtomicReference<Throwable> failure = new AtomicReference<>();
            scenario.onActivity(activity -> Gdx.app.postRunnable(() -> {
                try {
                    WorldDominationGame app = (WorldDominationGame) Gdx.app.getApplicationListener();
                    check.run(app, prepareGame(app, opponentCount));
                } catch (Throwable error) { failure.set(error); }
                finally { done.countDown(); }
            }));
            assertTrue("Research UI timed out", done.await(60, TimeUnit.SECONDS));
            if (failure.get() != null) throw new AssertionError("Research UI", failure.get());
        }
    }

    private static GameState prepareGame(WorldDominationGame app, int opponentCount) throws Exception {
        invoke(app, "initializeGameplayAssets");
        OriginalFlashAnimationAssets art = (OriginalFlashAnimationAssets) field("flashAnimationAssets").get(app);
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(30);
        while (!art.areCenterUiAssetsLoaded() && System.nanoTime() < deadline) {
            art.update();
            Thread.sleep(10);
        }
        assertTrue("Load the original research artwork", art.areCenterUiAssetsLoaded());
        assertTrue("Research cards are ready to handle input", art.areResearchAssetsLoaded());
        Object splash = field("splashState").get(app);
        splash.getClass().getMethod("dismiss").invoke(splash);
        GameSetup setup = new GameSetup(0L);
        for (int leader = 0; leader < opponentCount; leader++) setup.toggleOpponent(leader);
        GameState game = new GameState(setup);
        field("game").set(app, game);
        field("modalOpen").setBoolean(app, false);
        render(app);
        return game;
    }

    private static void assertResearchDraft(String event, GameState game, int funds, boolean rocketSelected) {
        assertEquals(event, GameState.Action.RESEARCH, game.getSelectedAction());
        assertEquals(event, rocketSelected ? List.of("rocket2") : List.of(), game.getSelectedResearchTechnologies());
        assertEquals(event, rocketSelected ? 10 : 0, game.getSelectedResearchCostMillions());
        assertEquals(event, funds, game.getTurnMoneyMillions());
        assertEquals(event, 0, game.getQueuedActionCount());
    }

    private static void assertSourceResearchFields(WorldDominationGame app, GameState game,
                                                   String[] choices, Rectangle[] cards,
                                                   int first) throws Exception {
        Rectangle modal = (Rectangle) field("modal").get(app);
        // Independent Python callback captures, measured on its 800x600 stage.
        assertInk(app, modal, 334.45f, 277, 431, 291, true, 337, 279, 424, 289);
        assertInk(app, modal, 500, 278, 558, 291, true, 508, 280, 557, 287);
        assertInk(app, modal, 400, 360, 558, 373, false, 436, 362, 557, 370);

        tap(app, cards[first]);
        int warhead = -1;
        for (int i = 0; i < choices.length; i++) {
            if ("warhead2".equals(choices[i])) warhead = i;
        }
        assertTrue("Seeded source warhead is available", warhead >= 0);
        tap(app, cards[warhead]);
        render(app);
        // The original seed-zero stage colors only Warhead (25 meg) green.
        assertTrue("Selected warhead row", containsResearchInk(app, modal, 456, 198, 490, 210, 0x00ff00));
        assertFalse("Unselected Seals row", containsResearchInk(app, modal, 226, 304, 262, 316, 0x00ff00));
        assertTrue("Affordable, locked carrier still has a black price",
                containsResearchInk(app, modal, 356, 248, 414, 255, 0x000000));
        assertInk(app, modal, 334.45f, 277, 431, 290, true, 336, 279, 405, 289);
        assertInk(app, modal, 334.45f, 290, 431, 303, true, 337, 291, 363, 301);
        assertInk(app, modal, 500, 278, 558, 291, true, 508, 280, 557, 287);
        assertNoWhiteInk(app, modal, 500, 291, 558, 303);
        capture(app, "source-technology-wrapped-name.png");

        for (int i = 0; i < choices.length; i++) {
            if (choices[i] != null && game.isResearchAvailable(choices[i])
                    && game.getTechnologyCost(choices[i]) == 10
                    && !game.isResearchTechnologySelected(choices[i])) tap(app, cards[i]);
        }
        assertEquals("Six affordable source choices", 60, game.getSelectedResearchCostMillions());
        render(app);
        assertNoWhiteInk(app, modal, 334.45f, 350, 431, 357);
        // Costs remain one row per selected technology, independently of name wrapping.
        assertInk(app, modal, 500, 338, 558, 351, true, 508, 340, 557, 347);
        capture(app, "source-technology-six-selected.png");
        assertTrue("Selected rocket quote turns source red when the draft exhausts funds",
                containsResearchInk(app, modal, 264, 177, 325, 188, 0xcc0000));
        for (int i = 0; i < choices.length; i++) {
            if (choices[i] != null && game.isResearchTechnologySelected(choices[i])) tap(app, cards[i]);
        }
        tap(app, cards[first]);
        assertEquals(10, game.getSelectedResearchCostMillions());
    }

    private static Vector2 sourcePoint(WorldDominationGame app, Rectangle modal, float x, float y)
            throws Exception {
        return ((Viewport) field("viewport").get(app)).project(new Vector2(
                modal.x + (x - 205f) * modal.width / 365f,
                modal.y + modal.height - (y - 135f) * modal.height / 275f));
    }

    private static boolean containsResearchInk(WorldDominationGame app, Rectangle modal,
                                               int left, int top, int right, int bottom, int rgb)
            throws Exception {
        Vector2 a = sourcePoint(app, modal, left, top);
        Vector2 b = sourcePoint(app, modal, right, bottom);
        int x = (int) Math.ceil(a.x), y = (int) Math.ceil(b.y);
        Pixmap pixels = ScreenUtils.getFrameBufferPixmap(x, y,
                Math.max(1, (int) b.x - x), Math.max(1, (int) a.y - y));
        // At 640x320 the price glyphs have fractional coverage throughout.
        // Check the ink composited over its authored orange header or navy card.
        int background = rgb == 0x00ff00 ? 0x00243c : 0xff7800;
        int bgRed = background >>> 16, bgGreen = background >>> 8 & 255, bgBlue = background & 255;
        try {
            for (int py = 0; py < pixels.getHeight(); py++) {
                for (int px = 0; px < pixels.getWidth(); px++) {
                    int pixel = pixels.getPixel(px, py);
                    float coverage = ((pixel >>> 16 & 255) - bgGreen)
                            / (float) ((rgb >>> 8 & 255) - bgGreen);
                    float expectedRed = bgRed + coverage * ((rgb >>> 16) - bgRed);
                    float expectedBlue = bgBlue + coverage * ((rgb & 255) - bgBlue);
                    if (coverage >= .3f && coverage <= 1.02f
                            && Math.abs((pixel >>> 24) - expectedRed) < 12
                            && Math.abs((pixel >>> 8 & 255) - expectedBlue) < 12) return true;
                }
            }
            return false;
        } finally {
            pixels.dispose();
        }
    }

    private static boolean sourceFooterAreaIsBlank(WorldDominationGame app, Rectangle modal,
                                                   float buttonLeft) throws Exception {
        // Independent Python phone captures show solid #ff7800 in both inset areas
        // before selection and no orange pixels there after the buttons appear.
        Vector2 topLeft = sourcePoint(app, modal, buttonLeft + 6f, 387f);
        Vector2 bottomRight = sourcePoint(app, modal, buttonLeft + 49f, 402f);
        int x = (int) Math.ceil(topLeft.x), y = (int) Math.ceil(bottomRight.y);
        int width = (int) Math.floor(bottomRight.x) - x;
        int height = (int) Math.floor(topLeft.y) - y;
        Pixmap pixels = ScreenUtils.getFrameBufferPixmap(x, y, width, height);
        int orange = 0;
        try {
            for (int py = 0; py < height; py++) {
                for (int px = 0; px < width; px++) {
                    int color = pixels.getPixel(px, py);
                    int red = color >>> 24 & 255, green = color >>> 16 & 255, blue = color >>> 8 & 255;
                    if (red >= 180 && green >= 60 && green <= 190 && blue <= 70
                            && red > green * 1.2f) orange++;
                }
            }
        } finally {
            pixels.dispose();
        }
        return orange >= width * height * 0.95f;
    }

    private static int[] inkBounds(WorldDominationGame app, Rectangle modal,
                                    float left, float top, float right, float bottom,
                                    boolean white) throws Exception {
        Vector2 a = sourcePoint(app, modal, left, top);
        Vector2 b = sourcePoint(app, modal, right, bottom);
        int x = (int) Math.ceil(a.x), y = (int) Math.ceil(b.y);
        int width = (int) Math.floor(b.x) - x, height = (int) Math.floor(a.y) - y;
        Pixmap pixels = ScreenUtils.getFrameBufferPixmap(x, y, width, height);
        // The total's ROI includes the navy area above its white strip. Subtract
        // the captured empty menu so that backing pixels cannot count as glyphs.
        File directory = InstrumentationRegistry.getInstrumentation().getTargetContext()
                .getExternalFilesDir("beta-ui-evidence");
        Pixmap empty = white ? null : new Pixmap(Gdx.files.absolute(
                new File(directory, "source-technology-original-empty.png").getAbsolutePath()));
        int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, maxX = -1, maxY = -1;
        try {
            for (int py = 0; py < height; py++) for (int px = 0; px < width; px++) {
                int color = pixels.getPixel(px, py);
                int red = color >>> 24 & 255, green = color >>> 16 & 255, blue = color >>> 8 & 255;
                boolean ink = white ? red > 90 && green > 90 && blue > 90
                        : red < 180 && blue > red + 10;
                if (ink && empty != null) {
                    int background = empty.getPixel(x + px, empty.getHeight() - 1 - y - py);
                    int difference = Math.abs(red - (background >>> 24 & 255))
                            + Math.abs(green - (background >>> 16 & 255))
                            + Math.abs(blue - (background >>> 8 & 255));
                    ink = difference > 30;
                }
                if (ink) {
                    minX = Math.min(minX, x + px); maxX = Math.max(maxX, x + px + 1);
                    minY = Math.min(minY, y + py); maxY = Math.max(maxY, y + py + 1);
                }
            }
        } finally {
            pixels.dispose();
            if (empty != null) empty.dispose();
        }
        return maxX < 0 ? null : new int[]{minX, maxY, maxX, minY};
    }

    private static void assertInk(WorldDominationGame app, Rectangle modal,
                                  float left, float top, float right, float bottom, boolean white,
                                  float inkLeft, float inkTop, float inkRight, float inkBottom)
            throws Exception {
        int[] actual = inkBounds(app, modal, left, top, right, bottom, white);
        assertNotNull("Source field contains visible glyphs", actual);
        Vector2 a = sourcePoint(app, modal, inkLeft, inkTop);
        Vector2 b = sourcePoint(app, modal, inkRight, inkBottom);
        Vector2 unit = sourcePoint(app, modal, inkLeft + 2, inkTop + 2);
        float toleranceX = Math.max(2f, Math.abs(unit.x - a.x));
        float toleranceY = Math.max(2f, Math.abs(unit.y - a.y));
        assertEquals("Source ink left", a.x, actual[0], toleranceX);
        assertEquals("Source ink top", a.y, actual[1], toleranceY);
        assertEquals("Source ink right", b.x, actual[2], toleranceX);
        assertEquals("Source ink bottom", b.y, actual[3], toleranceY);
    }

    private static void assertNoWhiteInk(WorldDominationGame app, Rectangle modal,
                                         float left, float top, float right, float bottom)
            throws Exception {
        assertNull("Source field discards lines beyond its visible count",
                inkBounds(app, modal, left, top, right, bottom, true));
    }

    /** The source's selected row is light on navy even at a 640x320 back buffer. */
    private static void assertMinifiedSelectedTextRetainsWhiteInk(WorldDominationGame app)
            throws Exception {
        BitmapFont font = (BitmapFont) field("font").get(app);
        Texture texture = font.getRegion().getTexture();
        assertTrue("Source UI font must survive Android GL context recreation",
                texture.isManaged());
        float oldScaleX = font.getScaleX();
        float oldScaleY = font.getScaleY();
        Color oldColor = new Color(font.getColor());
        boolean oldIntegerPositions = font.usesIntegerPositions();
        SpriteBatch batch = new SpriteBatch();
        FrameBuffer buffer = new FrameBuffer(Pixmap.Format.RGBA8888, 256, 64, false);
        ShaderProgram alphaOnly = new ShaderProgram(
                "attribute vec4 a_position; attribute vec4 a_color; attribute vec2 a_texCoord0;"
                        + "uniform mat4 u_projTrans; varying vec4 v_color; varying vec2 v_texCoords;"
                        + "void main(){v_color=a_color;v_color.a*=255.0/254.0;"
                        + "v_texCoords=a_texCoord0;gl_Position=u_projTrans*a_position;}",
                "#ifdef GL_ES\nprecision mediump float;\n#endif\n"
                        + "varying vec4 v_color; varying vec2 v_texCoords;"
                        + "uniform sampler2D u_texture;"
                        + "void main(){float coverage=texture2D(u_texture,v_texCoords).a;"
                        + "gl_FragColor=vec4(v_color.rgb,coverage*v_color.a);}");
        try {
            assertTrue("Alpha-only source glyph oracle compiles: " + alphaOnly.getLog(),
                    alphaOnly.isCompiled());
            batch.setProjectionMatrix(new Matrix4().setToOrtho2D(0, 0, 256, 64));
            // Seven rendered pixels approximate the source row at the CI 640x320 size.
            font.getData().setScale(7f / 18f);
            font.setColor(Color.WHITE);
            font.setUseIntegerPositions(false);
            int ordinaryPeak = renderTextPeak(buffer, batch, font, null);
            int alphaOnlyPeak = renderTextPeak(buffer, batch, font, alphaOnly);
            assertTrue("Alpha-only glyph oracle must contain visible ink: " + alphaOnlyPeak,
                    alphaOnlyPeak >= 150);
            assertTrue("Mipped glyph RGB must retain source-white ink; normal="
                            + ordinaryPeak + ", alpha-only=" + alphaOnlyPeak,
                    ordinaryPeak >= alphaOnlyPeak - 12);
            assertOriginalCoverage(texture);
            texture.load(texture.getTextureData());
            assertEquals("Managed reload preserves the corrected glyph pixels", ordinaryPeak,
                    renderTextPeak(buffer, batch, font, null));
        } finally {
            font.getData().setScale(oldScaleX, oldScaleY);
            font.setColor(oldColor);
            font.setUseIntegerPositions(oldIntegerPositions);
            alphaOnly.dispose();
            buffer.dispose();
            batch.dispose();
            Gdx.gl.glViewport(0, 0, Gdx.graphics.getBackBufferWidth(),
                    Gdx.graphics.getBackBufferHeight());
        }
    }

    private static void assertOriginalCoverage(Texture texture) {
        TextureData data = texture.getTextureData();
        data.prepare();
        Pixmap prepared = data.consumePixmap();
        Pixmap original = new Pixmap(Gdx.files.internal("original/ui/fonts/resource-arial-48.png"));
        try {
            assertEquals(original.getWidth(), prepared.getWidth());
            assertEquals(original.getHeight(), prepared.getHeight());
            for (int y = 0; y < original.getHeight(); y++) {
                for (int x = 0; x < original.getWidth(); x++) {
                    assertEquals("Glyph alpha must remain byte-identical to the packaged source",
                            original.getPixel(x, y) & 255, prepared.getPixel(x, y) & 255);
                }
            }
        } finally {
            original.dispose();
            prepared.dispose();
        }
    }

    private static int renderTextPeak(FrameBuffer buffer, SpriteBatch batch,
                                      BitmapFont font, ShaderProgram shader) {
        buffer.begin();
        try {
            Gdx.gl.glClearColor(0f, 36f / 255f, 60f / 255f, 1f);
            Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT);
            batch.setShader(shader);
            batch.begin();
            font.draw(batch, "ROCKET (25 MEG)  10.000.000", 8.25f, 35.5f);
            batch.end();
            byte[] pixels = ScreenUtils.getFrameBufferPixels(0, 0, 256, 64, true);
            int peak = 0;
            for (int index = 0; index < pixels.length; index += 4)
                peak = Math.max(peak, pixels[index] & 255);
            return peak;
        } finally {
            if (batch.isDrawing()) batch.end();
            buffer.end();
        }
    }
    private static void tap(WorldDominationGame app, Rectangle bounds) throws Exception {
        tap(app, screenCenter(app, bounds));
    }

    private static Vector2 screenCenter(WorldDominationGame app, Rectangle bounds) throws Exception {
        return ((Viewport) field("viewport").get(app))
                .project(new Vector2(bounds.x + bounds.width / 2, bounds.y + bounds.height / 2));
    }

    private static void tap(WorldDominationGame app, Vector2 screen) {
        press(app, screen);
        release(app, screen);
    }

    private static void press(WorldDominationGame app, Vector2 screen) {
        app.touchDown(Math.round(screen.x), touchY(screen), 0, 0);
    }

    private static void drag(WorldDominationGame app, Vector2 screen) {
        app.touchDragged(Math.round(screen.x), touchY(screen), 0);
    }

    private static void release(WorldDominationGame app, Vector2 screen) {
        app.touchUp(Math.round(screen.x), touchY(screen), 0, 0);
    }

    private static int touchY(Vector2 screen) {
        return Gdx.graphics.getHeight() - Math.round(screen.y);
    }
    private static int pixel(WorldDominationGame app, float x, float y) throws Exception {
        Vector2 screen = ((Viewport) field("viewport").get(app)).project(new Vector2(x, y));
        Pixmap image = ScreenUtils.getFrameBufferPixmap(Math.round(screen.x), Math.round(screen.y), 1, 1);
        try { return image.getPixel(0, 0); } finally { image.dispose(); }
    }
    private static Field field(String name) throws Exception {
        Field field = WorldDominationGame.class.getDeclaredField(name); field.setAccessible(true); return field;
    }
    private static void invoke(WorldDominationGame app, String name) throws Exception {
        Method method = WorldDominationGame.class.getDeclaredMethod(name); method.setAccessible(true); method.invoke(app);
    }
    private static void render(WorldDominationGame app) throws Exception {
        field("skipNextFrameDelta").setBoolean(app, true); app.render();
    }
    private static void capture(WorldDominationGame app, String name) throws Exception {
        render(app);
        int width = Gdx.graphics.getBackBufferWidth(), height = Gdx.graphics.getBackBufferHeight();
        Pixmap image = new Pixmap(width, height, Pixmap.Format.RGBA8888);
        image.getPixels().put(ScreenUtils.getFrameBufferPixels(0, 0, width, height, true));
        File directory = InstrumentationRegistry.getInstrumentation().getTargetContext().getExternalFilesDir("beta-ui-evidence");
        assertNotNull(directory);
        try { PixmapIO.writePNG(Gdx.files.absolute(new File(directory, name).getAbsolutePath()), image); }
        finally { image.dispose(); }
    }
}
