package com.example.worlddomination.game.rendering;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.InputProcessor;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.utils.ScreenUtils;
import com.badlogic.gdx.utils.viewport.Viewport;
import com.example.worlddomination.game.WorldDominationGame;
import com.example.worlddomination.game.assets.OriginalCityAssets;
import com.example.worlddomination.game.audio.OriginalAudio;
import com.example.worlddomination.game.persistence.GameSaveCodec;
import com.example.worlddomination.game.simulation.CityState;
import com.example.worlddomination.game.simulation.GameSetup;
import com.example.worlddomination.game.simulation.GameState;
import com.example.worlddomination.game.simulation.WeaponId;
import com.example.worlddomination.game.ui.BattlefieldCityLayout;
import com.example.worlddomination.game.ui.SourceActionInstruction;
import com.example.worlddomination.game.ui.SourceRivalRelationship;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;

import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public final class SourceCityPopulationPopupInstrumentedTest {
    // These 800 x 600 Python stage coordinates cover the independent source crop.
    private static final int SOURCE_LEFT = 344;
    private static final int SOURCE_TOP = 312;
    private static final int CROP_WIDTH = 31;
    private static final int CROP_HEIGHT = 18;
    private static final int HUMAN_CITY = 0;
    private static final int RIVAL_CITY = BattlefieldCityLayout.CITIES_PER_PLAYER;

    @Test public void livingHumanCityTouchAndHoverMatchOriginalPopup() throws Exception {
        SourceBattleCleanupInstrumentedTest.runInGame(app -> {
            GameState game = match(app);
            assertEquals("Population rendered in the source capture", 58,
                    game.getHuman().getCity(HUMAN_CITY).populationMillions);
            byte[] originalState = GameSaveCodec.encode(game);
            assertEquals(-1, popup(app));
            int[] originalPixels = readPopupCrop(app);
            InputProcessor input = Gdx.input.getInputProcessor();
            assertSame(app, input);
            Vector2 city = cityPoint(app, game, HUMAN_CITY);
            Vector2 blank = blankPoint(app, game);

            int cx = Math.round(city.x), cy = Math.round(city.y);
            input.touchDown(cx, cy, 0, 0);
            assertEquals("A stationary finger shows the original rollover immediately", HUMAN_CITY, popup(app));
            input.touchDragged(Math.round(blank.x), Math.round(blank.y), 0);
            assertEquals("Dragging off the city rolls out", -1, popup(app));
            input.touchDragged(cx, cy, 0);
            assertEquals("Dragging back over the city rolls in again", HUMAN_CITY, popup(app));
            input.touchCancelled(cx, cy, 0, 0);
            assertEquals("A cancelled touch dismisses the popup", -1, popup(app));
            tap(input, city);
            assertEquals("Touch release retains the population popup", HUMAN_CITY, popup(app));
            int[] activePixels = readPopupCrop(app);
            compareWithSource(activePixels, originalPixels);
            AssertionError missingGlyphs = assertThrows(AssertionError.class, () ->
                    compareWithSource(oracle("without-digits"), oracle("closed")));
            assertTrue(missingGlyphs.getMessage().contains("Native digit"));
            SourceBattleCleanupInstrumentedTest.capture(app, "source-city-population-popup-open.png");
            tap(input, city);
            assertEquals("A second tap on the same city retains the popup", HUMAN_CITY, popup(app));

            tap(input, blank);
            assertEquals("Tapping away clears the popup", -1, popup(app));
            assertArrayEquals(originalPixels, readPopupCrop(app));
            SourceBattleCleanupInstrumentedTest.capture(app, "source-city-population-popup-cleared.png");

            hover(input, city);
            assertEquals("A desktop or stylus rollover follows Flash", HUMAN_CITY, popup(app));
            assertArrayEquals(activePixels, readPopupCrop(app));
            SourceRivalRelationship mood = (SourceRivalRelationship) field("rivalRelationship").get(app);
            Rectangle firstRival = ((Rectangle[]) field("portraitCards").get(app))[0];
            Vector2 face = screen(app, firstRival.x + firstRival.width / 2f, firstRival.y + firstRival.height / 2f);
            hover(input, face);
            assertEquals("Moving to a rival closes the city readout", -1, popup(app));
            assertTrue("The same movement opens the rival's mood", mood.getTextFrame() >= SourceRivalRelationship.FIRST_MOOD_FRAME);
            hover(input, city);
            assertEquals(SourceRivalRelationship.BLANK_TEXT_FRAME, mood.getTextFrame());
            assertEquals(HUMAN_CITY, popup(app));
            hover(input, blank);
            assertEquals("Leaving the city clears the popup", -1, popup(app));
            assertArrayEquals(originalPixels, readPopupCrop(app));

            assertArrayEquals("City inspection leaves the saved simulation and RNG untouched",
                    originalState, GameSaveCodec.encode(game));
            assertNull(game.getSelectedAction());
            assertEquals(-1, game.getSelectedMapCityOwner());
            assertEquals(-1, game.getSelectedMapCityIndex());
            assertFalse(game.hasSelectedActionCityTarget());
        });
    }

    @Test public void rivalRuinsAndBattleDoNotShowPopulation() throws Exception {
        SourceBattleCleanupInstrumentedTest.runInGame(app -> {
            GameState game = match(app);
            InputProcessor input = Gdx.input.getInputProcessor();
            Vector2 rival = cityPoint(app, game, RIVAL_CITY);
            assertTrue(game.getPlayerState(1).getCity(0).populationMillions > 0);
            byte[] originalState = GameSaveCodec.encode(game);
            hover(input, rival);
            assertEquals("A rival hover never gets the human popup", -1, popup(app));
            assertArrayEquals(originalState, GameSaveCodec.encode(game));
            tap(input, rival);
            assertEquals("A rival touch never gets the human popup", -1, popup(app));

            CityState own = game.getHuman().getCity(HUMAN_CITY);
            Method setPopulation = CityState.class.getDeclaredMethod("setPopulationMillions", int.class);
            setPopulation.setAccessible(true);
            setPopulation.invoke(own, 0);
            renderer(app).reset(game);
            Vector2 ruins = cityPoint(app, game, HUMAN_CITY);
            assertTrue("The zero-population city is still shown as hittable ruins",
                    own.getArtworkFrame() > 9);
            tap(input, ruins);
            hover(input, ruins);
            assertEquals("The city's ruins never show population zero", -1, popup(app));

            setPopulation.invoke(own, 58);
            renderer(app).reset(game);
            game.selectAction(GameState.Action.RESOURCES);
            assertTrue(game.acceptSelectedAction());
            game.selectAction(GameState.Action.SKIP);
            assertTrue(game.acceptSelectedAction());
            Vector2 living = cityPoint(app, game, HUMAN_CITY);
            tap(input, living);
            assertEquals(HUMAN_CITY, popup(app));
            TurnPlaybackSequence playback = (TurnPlaybackSequence) field("turnPlaybackSequence").get(app);
            game.confirmTurn();
            Method preparePlayback = WorldDominationGame.class.getDeclaredMethod("prepareTurnPlayback");
            preparePlayback.setAccessible(true);
            preparePlayback.invoke(app);
            assertEquals("Battle setup clears the idle popup", -1, popup(app));
            for (int label = 0; label < 10 && playback.isWaitingForActionLabels(); label++) {
                playback.advance(TurnPlaybackSequence.ACTION_LABEL_INTERVAL_SECONDS);
            }
            assertEquals(TurnPlaybackSequence.Phase.BATTLE, playback.getPhase());
            byte[] preBattleInput = GameSaveCodec.encode(game);
            tap(input, living);
            hover(input, living);
            assertEquals("A battle clears and suppresses the population popup", -1, popup(app));
            assertArrayEquals("Blocked city input does not alter the simulation",
                    preBattleInput, GameSaveCodec.encode(game));
        });
    }

    @Test public void destroyedHumanCitySoundsAndWarnsOnIdlePress() throws Exception {
        SourceBattleCleanupInstrumentedTest.runInGame(app -> {
            // Original Hard seed 101: Warheads + Resources twice, declining the intervening demand.
            GameState game = ruinCampaign(101L, 2);
            game.selectAction(GameState.Action.PRODUCTION);
            assertTrue(game.configureProductionSlider("warhead", 100));
            confirmWithResources(game);
            assertEquals(40, game.getHuman().getCity(0).populationMillions);
            GameState.DiplomacyProposal proposal = game.getPendingHumanDiplomacyProposal();
            assertNotNull(proposal);
            assertEquals(4, proposal.proposerId);
            assertEquals(4, proposal.optionIndex);
            assertTrue(game.respondToDiplomacyProposal(false));
            game.selectAction(GameState.Action.PRODUCTION);
            assertTrue(game.configureProductionSlider("warhead", 100));
            confirmWithResources(game);

            assertEquals(2, game.getTurn());
            assertIdleRuinPress(app, game, HUMAN_CITY, 12, SourceActionInstruction.OWN_CITY);
        });
    }

    @Test public void destroyedRivalCitySoundsOnIdlePressWithoutSelectingIt() throws Exception {
        SourceBattleCleanupInstrumentedTest.runInGame(app -> {
            // Original Easy seed 92: produce stock, then launch twice at the first rival city.
            GameState game = ruinCampaign(92L, 0);
            game.selectAction(GameState.Action.PRODUCTION);
            assertTrue(game.configureProductionSlider("rockets", 30));
            assertTrue(game.configureProductionSlider("warhead", 30));
            assertTrue(game.configureProductionSlider("defense", 40));
            confirmWithResources(game);
            game.selectAction(GameState.Action.PREPARED_ATTACK);
            assertTrue(game.configurePreparedCarrier(WeaponId.ROCKET2));
            confirmWithResources(game);
            game.selectAction(GameState.Action.PREPARED_ATTACK);
            assertTrue(game.configurePreparedLaunch(1, 0, WeaponId.WARHEAD2));
            confirmWithResources(game);
            game.selectAction(GameState.Action.PREPARED_ATTACK);
            assertTrue(game.configurePreparedCarrier(WeaponId.ROCKET1));
            assertTrue(game.acceptSelectedAction());
            game.selectAction(GameState.Action.DEFENSE);
            assertTrue(game.configureDefense(WeaponId.ANTI_AIR));
            assertTrue(game.acceptSelectedAction());
            game.confirmTurn();
            assertEquals(12, game.getPlayerState(1).getCity(0).populationMillions);
            game.selectAction(GameState.Action.PREPARED_ATTACK);
            assertTrue(game.configurePreparedLaunch(1, 0, WeaponId.WARHEAD1));
            confirmWithResources(game);

            assertEquals(5, game.getTurn());
            assertIdleRuinPress(app, game, RIVAL_CITY, 10, null);
        });
    }

    private static GameState ruinCampaign(long seed, int difficulty) {
        GameSetup setup = new GameSetup(seed);
        setup.setDifficulty(difficulty);
        for (int rival = 0; rival < 4; rival++) assertTrue(setup.toggleOpponent(rival));
        return new GameState(setup);
    }

    private static void confirmWithResources(GameState game) {
        assertTrue(game.acceptSelectedAction());
        game.selectAction(GameState.Action.RESOURCES);
        assertTrue(game.acceptSelectedAction());
        game.confirmTurn();
    }

    private static void assertIdleRuinPress(WorldDominationGame app, GameState game, int address,
                                            int ruinFrame, String warning) throws Exception {
        GameState.PlayerState owner = game.getPlayerState(address / BattlefieldCityLayout.CITIES_PER_PLAYER);
        CityState city = owner.getCity(address % BattlefieldCityLayout.CITIES_PER_PLAYER);
        assertTrue("The city owner is still alive", owner.alive);
        assertEquals(0, city.populationMillions);
        assertEquals("Settled source ruin frame", ruinFrame, city.getArtworkFrame());
        assertNull(game.getPendingHumanDiplomacyProposal());
        assertEquals(0, game.getQueuedActionCount());
        assertNull(game.getSelectedAction());
        assertEquals(-1, game.getSelectedMapCityOwner());
        assertEquals(-1, game.getSelectedMapCityIndex());
        showMatch(app, game);

        SourceActionInstruction instruction =
                (SourceActionInstruction) field("sourceActionInstruction").get(app);
        instruction.clear();
        byte[] checkpoint = GameSaveCodec.encode(game);
        Vector2 point = cityPoint(app, game, address);
        int x = Math.round(point.x), y = Math.round(point.y);
        InputProcessor input = Gdx.input.getInputProcessor();
        assertSame(app, input);
        OriginalAudio audio = (OriginalAudio) field("audio").get(app);
        boolean restoreDisabled = !audio.isSoundEnabled();
        if (restoreDisabled) audio.toggleSound();
        try (SourceBattleAudioProbe cues = new SourceBattleAudioProbe(audio)) {
            cues.instrumentOneShot(OriginalAudio.Cue.UNIT_SELECT, "59_interface_select unit bleep.wav");
            hover(input, point);
            assertEquals("Ruins rollover is silent", 0, cues.voices.size());
            assertEquals("Ruins never show a population popup", -1, popup(app));
            assertNull(instruction.getText());

            input.touchDown(x, y, 0, 0);
            assertEquals("Ruins play the city cue once on finger-down", 1, cues.voices.size());
            assertEquals(OriginalAudio.Cue.UNIT_SELECT, cues.voices.get(0).cue);
            assertEquals(warning, instruction.getText());
            assertEquals(-1, popup(app));
            assertArrayEquals("Press does not select ruins or queue an order",
                    checkpoint, GameSaveCodec.encode(game));

            input.touchUp(x, y, 0, 0);
            assertEquals("Release is silent", 1, cues.voices.size());
            assertEquals(warning, instruction.getText());
            assertEquals(-1, popup(app));
            assertArrayEquals("Release leaves the settled match unchanged",
                    checkpoint, GameSaveCodec.encode(game));
        } finally {
            if (restoreDisabled) audio.toggleSound();
        }
    }

    private static GameState match(WorldDominationGame app) throws Exception {
        GameSetup setup = new GameSetup(0L);
        assertTrue(setup.toggleOpponent(0));
        GameState game = new GameState(setup);
        showMatch(app, game);
        return game;
    }

    private static void showMatch(WorldDominationGame app, GameState game) throws Exception {
        field("game").set(app, game);
        renderer(app).reset(game);
        drawStableFrame(app);
    }

    private static void compareWithSource(int[] actualOpen, int[] actualClosed) throws Exception {
        int[] sourceOpen = oracle("open");
        int[] sourceClosed = oracle("closed");
        boolean[] sourceInk = new boolean[sourceOpen.length];
        boolean[] actualInk = new boolean[sourceOpen.length];
        int panelPixels = 0;
        int panelMatches = 0;
        for (int y = 2; y <= 15; y++) {
            for (int x = 2; x <= 28; x++) {
                int i = y * CROP_WIDTH + x;
                if (difference(sourceOpen[i], sourceClosed[i]) >= 28 && lightPanel(sourceOpen[i])) {
                    panelPixels++;
                    if (difference(actualOpen[i], actualClosed[i]) >= 20 && lightPanel(actualOpen[i])) {
                        panelMatches++;
                    }
                }
                if (x >= 8 && x <= 23 && y >= 4 && y <= 14) {
                    sourceInk[i] = difference(sourceOpen[i], sourceClosed[i]) >= 20
                            && darkInk(sourceOpen[i]);
                    actualInk[i] = difference(actualOpen[i], actualClosed[i]) >= 20
                            && darkInk(actualOpen[i]);
                }
            }
        }
        assertTrue("Source fixture has a substantial original panel: " + panelPixels, panelPixels > 250);
        assertTrue("The open native panel must occupy the authored crop: "
                + panelMatches + "/" + panelPixels, panelMatches * 10 >= panelPixels * 6);

        assertGlyph(sourceInk, actualInk, 8, 14, "5");
        assertGlyph(sourceInk, actualInk, 15, 23, "8");
    }

    /** One reference-stage pixel of tolerance allows different GPU sample locations. */
    private static void assertGlyph(boolean[] source, boolean[] actual, int fromX, int toX, String digit) {
        int sourceCount = 0, actualCount = 0, matchedSource = 0, matchedActual = 0;
        for (int y = 4; y <= 14; y++) {
            for (int x = fromX; x <= toX; x++) {
                int index = y * CROP_WIDTH + x;
                if (source[index]) {
                    sourceCount++;
                    if (neighborInk(actual, x, y)) matchedSource++;
                }
                if (actual[index]) {
                    actualCount++;
                    if (neighborInk(source, x, y)) matchedActual++;
                }
            }
        }
        assertTrue("Original digit " + digit + " must have ink", sourceCount >= 10);
        assertTrue("Native digit " + digit + " must have ink", actualCount >= 8);
        assertTrue("Native digit " + digit + " covers source ink " + matchedSource + "/" + sourceCount,
                matchedSource * 10 >= sourceCount * 6);
        assertTrue("Native digit " + digit + " stays registered to source ink " + matchedActual + "/" + actualCount,
                matchedActual * 10 >= actualCount * 6);
    }

    private static boolean neighborInk(boolean[] mask, int x, int y) {
        for (int dy = -1; dy <= 1; dy++) {
            for (int dx = -1; dx <= 1; dx++) {
                if (mask[(y + dy) * CROP_WIDTH + x + dx]) return true;
            }
        }
        return false;
    }

    private static boolean lightPanel(int pixel) {
        return red(pixel) >= 158 && green(pixel) >= 140 && blue(pixel) >= 130;
    }

    private static boolean darkInk(int pixel) {
        int r = red(pixel), g = green(pixel), b = blue(pixel);
        int max = Math.max(r, Math.max(g, b)), min = Math.min(r, Math.min(g, b));
        return max <= 110 && max - min <= 25;
    }

    private static int difference(int a, int b) {
        return Math.max(Math.abs(red(a) - red(b)), Math.max(Math.abs(green(a) - green(b)),
                Math.abs(blue(a) - blue(b))));
    }

    private static int red(int pixel) { return (pixel >>> 16) & 255; }
    private static int green(int pixel) { return (pixel >>> 8) & 255; }
    private static int blue(int pixel) { return pixel & 255; }

    private static int[] oracle(String name) throws Exception {
        try (InputStream stream = InstrumentationRegistry.getInstrumentation().getContext()
                .getAssets().open("source-city-population-popup/" + name + ".png")) {
            Bitmap bitmap = BitmapFactory.decodeStream(stream);
            assertNotNull(bitmap);
            try {
                assertEquals(CROP_WIDTH, bitmap.getWidth());
                assertEquals(CROP_HEIGHT, bitmap.getHeight());
                int[] pixels = new int[CROP_WIDTH * CROP_HEIGHT];
                bitmap.getPixels(pixels, 0, CROP_WIDTH, 0, 0, CROP_WIDTH, CROP_HEIGHT);
                return pixels;
            } finally {
                bitmap.recycle();
            }
        }
    }

    private static int[] readPopupCrop(WorldDominationGame app) throws Exception {
        drawStableFrame(app);
        Rectangle map = map(app);
        Viewport viewport = (Viewport) field("viewport").get(app);
        int width = Gdx.graphics.getBackBufferWidth();
        int height = Gdx.graphics.getBackBufferHeight();
        Pixmap framebuffer = ScreenUtils.getFrameBufferPixmap(0, 0, width, height);
        int[] result = new int[CROP_WIDTH * CROP_HEIGHT];
        try {
            for (int y = 0; y < CROP_HEIGHT; y++) {
                for (int x = 0; x < CROP_WIDTH; x++) {
                    float sourceX = (SOURCE_LEFT + x + .5f - 205f) / .46f;
                    float sourceY = (SOURCE_TOP + y + .5f - 135f) / .46f;
                    Vector2 point = viewport.project(new Vector2(
                            BattlefieldCityLayout.sourceX(map, sourceX, 0),
                            BattlefieldCityLayout.sourceY(map, sourceY)));
                    int px = (int) (point.x * width / Gdx.graphics.getWidth());
                    int py = (int) (point.y * height / Gdx.graphics.getHeight());
                    result[y * CROP_WIDTH + x] = framebuffer.getPixel(px, py) >>> 8;
                }
            }
            return result;
        } finally {
            framebuffer.dispose();
        }
    }

    private static void drawStableFrame(WorldDominationGame app) throws Exception {
        field("skipNextFrameDelta").setBoolean(app, true);
        app.render();
    }

    private static Vector2 cityPoint(WorldDominationGame app, GameState game, int address) throws Exception {
        int player = address / BattlefieldCityLayout.CITIES_PER_PLAYER;
        int cityIndex = address % BattlefieldCityLayout.CITIES_PER_PLAYER;
        CityState city = game.getPlayerState(player).getCity(cityIndex);
        OriginalCityAssets assets = (OriginalCityAssets) field("cityAssets").get(app);
        OriginalCityAssets.Frame frame = assets.getFrame(
                game.getPlayerState(player).getReligionCode(), city.getArtworkFrame());
        assertNotNull(frame);
        Rectangle map = map(app);
        Rectangle cityBounds = new Rectangle();
        CitySpriteHitGeometry.setBounds(cityBounds, map, player, cityIndex, frame.offsetX,
                frame.offsetY, frame.region.getRegionWidth(), frame.region.getRegionHeight(),
                assets.getArtworkScale());
        float x = cityBounds.x + cityBounds.width / 2f;
        float y = cityBounds.y + cityBounds.height / 2f;
        assertEquals("Touch the displayed city, including ruins", address,
                renderer(app).hitTest(x, y, map, game));
        return screen(app, x, y);
    }

    private static Vector2 blankPoint(WorldDominationGame app, GameState game) throws Exception {
        Rectangle map = map(app);
        float x = map.x + map.width / 2f;
        float y = map.y + map.height * .9f;
        assertEquals("Clear water between the upper islands", -1,
                renderer(app).hitTest(x, y, map, game));
        return screen(app, x, y);
    }

    private static Vector2 screen(WorldDominationGame app, float x, float y) throws Exception {
        Viewport viewport = (Viewport) field("viewport").get(app);
        Vector2 point = viewport.project(new Vector2(x, y));
        point.y = Gdx.graphics.getHeight() - point.y;
        return point;
    }

    private static void tap(InputProcessor input, Vector2 point) {
        int x = Math.round(point.x), y = Math.round(point.y);
        input.touchDown(x, y, 0, 0);
        input.touchUp(x, y, 0, 0);
    }

    private static void hover(InputProcessor input, Vector2 point) {
        input.mouseMoved(Math.round(point.x), Math.round(point.y));
    }

    private static int popup(WorldDominationGame app) throws Exception {
        return field("populationPopupCity").getInt(app);
    }

    private static Rectangle map(WorldDominationGame app) throws Exception {
        return (Rectangle) field("mapBounds").get(app);
    }

    private static BattlefieldCityRenderer renderer(WorldDominationGame app) throws Exception {
        return (BattlefieldCityRenderer) field("cityRenderer").get(app);
    }

    private static Field field(String name) throws Exception {
        return SourceBattleCleanupInstrumentedTest.field(WorldDominationGame.class, name);
    }
}
