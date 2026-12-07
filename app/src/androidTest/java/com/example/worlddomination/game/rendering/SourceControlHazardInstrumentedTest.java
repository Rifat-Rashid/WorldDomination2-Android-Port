package com.example.worlddomination.game.rendering;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.PixmapIO;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.glutils.FrameBuffer;
import com.badlogic.gdx.graphics.glutils.ShaderProgram;
import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.utils.viewport.Viewport;
import com.badlogic.gdx.utils.ScreenUtils;
import com.example.worlddomination.game.WorldDominationGame;
import com.example.worlddomination.game.assets.OriginalFlashAnimationAssets;
import com.example.worlddomination.game.simulation.GameSetup;
import com.example.worlddomination.game.simulation.GameState;
import com.example.worlddomination.game.simulation.WeaponId;
import com.example.worlddomination.game.ui.EquipmentCatalog;
import com.example.worlddomination.game.ui.ScrollPaneState;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.File;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;

import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public final class SourceControlHazardInstrumentedTest {
    private static final int ORACLE_WIDTH = 192;
    private static final int ORACLE_HEIGHT = 28;

    @Test public void originalGlyphsKeepBothActionPositionsAndTheStockColorPulse() throws Exception {
        SourceBattleCleanupInstrumentedTest.runInGame(app -> {
            OriginalFlashAnimationAssets assets = (OriginalFlashAnimationAssets) field("flashAnimationAssets").get(app);
            SourceControlHazard hazard = new SourceControlHazard();
            SpriteBatch batch = new SpriteBatch();
            FrameBuffer buffer = new FrameBuffer(Pixmap.Format.RGBA8888, ORACLE_WIDTH, ORACLE_HEIGHT, false);
            batch.setProjectionMatrix(new Matrix4().setToOrtho2D(0, 0, ORACLE_WIDTH, ORACLE_HEIGHT));
            try {
                for (int frame : new int[]{2, 16, 44}) {
                    while (hazard.frame() != frame) hazard.tick();
                    String name = "control-hazard-frame-" + frame + ".png";
                    Pixmap expected;
                    try (InputStream input = InstrumentationRegistry.getInstrumentation().getContext()
                            .getAssets().open("parity/" + name)) {
                        byte[] bytes = input.readAllBytes();
                        expected = new Pixmap(bytes, 0, bytes.length);
                    }
                    Pixmap actual = new Pixmap(ORACLE_WIDTH, ORACLE_HEIGHT, Pixmap.Format.RGBA8888);
                    try {
                        buffer.begin();
                        try {
                            Gdx.gl.glClearColor(18f / 255f, 30f / 255f, 35f / 255f, 1f);
                            Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT);
                            batch.begin();
                            ShaderProgram oldShader = batch.getShader();
                            batch.setColor(Color.MAGENTA);
                            float oldColor = batch.getPackedColor();
                            assertTrue("Original source glyph and timeline loaded", hazard.begin(batch, assets));
                            hazard.drawAction(batch, new Rectangle(0f, 0f, 135f, 28f));
                            hazard.drawStock(batch, 160f, 28f, 26f);
                            hazard.end(batch);
                            assertSame(oldShader, batch.getShader());
                            assertEquals(oldColor, batch.getPackedColor(), 0f);
                            batch.end();
                            actual.getPixels().put(ScreenUtils.getFrameBufferPixels(
                                    0, 0, ORACLE_WIDTH, ORACLE_HEIGHT, true));
                        } finally { buffer.end(); }
                        assertOracleRegion(expected, actual, 8, 38, frame, "left action");
                        assertOracleRegion(expected, actual, 100, 129, frame, "right action");
                        assertOracleRegion(expected, actual, 162, 191, frame, "stock");
                        saveEvidence(actual, "source-" + name);
                    } finally {
                        expected.dispose();
                        actual.dispose();
                    }
                }
            } finally {
                buffer.dispose();
                batch.dispose();
                hazard.dispose();
            }
        });
    }

    @Test public void realTurnFreezesTheMarkersThroughPlaybackAndRestartsTheirCycle() throws Exception {
        SourceBattleCleanupInstrumentedTest.runInGame(app -> {
            GameSetup setup = new GameSetup(7L);
            setup.setDifficulty(2);
            for (int rival = 0; rival < 4; rival++) assertTrue(setup.toggleOpponent(rival));
            GameState game = new GameState(setup);
            for (int turn = 1; turn <= 20; turn++) {
                while (game.getPendingHumanDiplomacyProposal() != null) {
                    assertTrue(game.respondToDiplomacyProposal(false));
                }
                game.selectAction(GameState.Action.RESOURCES);
                assertTrue(game.acceptSelectedAction());
                game.selectAction(GameState.Action.MASS_MEDIA);
                assertTrue(game.acceptSelectedAction());
                if (turn < 20) game.confirmTurn();
            }
            assertEquals(19, game.getTurn());
            assertFalse(game.getHuman().isBioloaded());
            field("game").set(app, game);
            ((BattlefieldCityRenderer) field("cityRenderer").get(app)).reset(game);
            ((BattlefieldFlagRenderer) field("flagRenderer").get(app)).reset();
            SourceControlHazard hazard = (SourceControlHazard) field("controlHazard").get(app);
            Method tick = method("fixedUpdate", float.class);
            for (int i = 0; i < 4; i++) tick.invoke(app, 1f / 24f);
            assertTrue(hazard.frame() > 2);
            method("confirmTurnAndPreparePlayback").invoke(app);
            assertEquals(2, hazard.frame());
            assertEquals(20, game.getTurn());
            assertTrue(game.isHumanActionControlBioloaded(GameState.Action.DIPLOMACY));
            assertTrue(game.isWeaponBioloaded(0, WeaponId.WARHEAD1));
            assertTrue(game.isWeaponBioloaded(0, WeaponId.SOLDIER1));
            TurnPlaybackSequence playback = (TurnPlaybackSequence) field("turnPlaybackSequence").get(app);
            int battleTicks = 0;
            while (playback.isBlockingInput() && battleTicks < 2400) {
                tick.invoke(app, 1f / 24f);
                assertEquals(battleTicks + " private battle tick", 2, hazard.frame());
                battleTicks++;
            }
            assertEquals(TurnPlaybackSequence.Phase.IDLE, playback.getPhase());
            assertTrue(battleTicks > 0);
            for (int i = 0; i < 14; i++) tick.invoke(app, 1f / 24f);
            assertEquals(16, hazard.frame());
            Rectangle stock = showLockedControls(app);
            assertLiveControlMarkers(app, game, stock);
            capture(app, "source-control-hazard-phone.png");
            for (int i = 0; i < 29; i++) tick.invoke(app, 1f / 24f);
            assertEquals(2, hazard.frame());
        });
    }

    private static Rectangle showLockedControls(WorldDominationGame app) throws Exception {
        still(app);
        ScrollPaneState navigation = (ScrollPaneState) field("navigationScroll").get(app);
        Rectangle navPanel = (Rectangle) field("navViewport").get(app);
        Rectangle row = ((Rectangle[]) field("navRows").get(app))[GameState.Action.DIPLOMACY.ordinal()];
        navigation.moveBy(navPanel.y + navPanel.height / 2f - (row.y + row.height / 2f));
        int stock = EquipmentCatalog.rowIndex(WeaponId.WARHEAD1);
        assertTrue(stock >= 0);
        Rectangle counter = ((Rectangle[]) field("equipmentRows").get(app))[stock];
        Rectangle equipment = (Rectangle) field("equipmentViewport").get(app);
        ScrollPaneState stockScroll = (ScrollPaneState) field("equipmentScroll").get(app);
        stockScroll.moveBy(equipment.y + equipment.height / 2f - (counter.y + counter.height / 2f));
        still(app);
        assertTrue(navPanel.overlaps(row));
        assertTrue(equipment.overlaps(counter));
        return counter;
    }

    private static void assertLiveControlMarkers(WorldDominationGame app, GameState game,
                                                 Rectangle stock) throws Exception {
        Rectangle nav = ((Rectangle[]) field("navRows").get(app))[GameState.Action.DIPLOMACY.ordinal()];
        float height = Math.min(19f, stock.height - 5f);
        float counter = stock.x + stock.width - height * 62f / 26f - 5f;
        float middle = nav.y + nav.height / 2f;
        Rectangle face = new Rectangle();
        SourceNavigationButton.fitFace(nav, face);
        Viewport viewport = (Viewport) field("viewport").get(app);
        Vector2[] centers = {
                new Vector2(face.x + face.width * 21.95f / 135f, middle),
                new Vector2(face.x + face.width * 114.45f / 135f, middle),
                new Vector2(counter + height * 15.5f / 26f, stock.y + stock.height / 2f)
        };
        byte[][] active = new byte[centers.length][];
        for (int i = 0; i < centers.length; i++) {
            active[i] = controlPixels(viewport, centers[i], i == 2 ? 9f : 17f);
        }
        // Negative control: render the identical HUD with only hazard art unbound.
        Field bound = GameState.PlayerState.class.getDeclaredField("bioloaded");
        bound.setAccessible(true);
        bound.setBoolean(game.getHuman(), false);
        try {
            still(app);
            for (int i = 0; i < centers.length; i++) {
                byte[] hidden = controlPixels(viewport, centers[i], i == 2 ? 9f : 17f);
                int brighter = 0;
                for (int pixel = 0; pixel < hidden.length; pixel += 4) {
                    int green = active[i][pixel + 1] & 255;
                    if (green - (hidden[pixel + 1] & 255) >= 35) brighter++;
                }
                int minimum = Math.max(2, Math.round(hidden.length / 4 * 0.04f));
                assertTrue("Live control " + i + " retains " + brighter + " glyph pixels", brighter >= minimum);
            }
        } finally { bound.setBoolean(game.getHuman(), true); }
    }

    private static byte[] controlPixels(Viewport viewport, Vector2 center, float radius) {
        Vector2 lower = viewport.project(new Vector2(center.x - radius, center.y - radius));
        Vector2 upper = viewport.project(new Vector2(center.x + radius, center.y + radius));
        int x = Math.round(lower.x), y = Math.round(lower.y);
        return ScreenUtils.getFrameBufferPixels(x, y,
                Math.round(upper.x) - x, Math.round(upper.y) - y, false);
    }

    private static void still(WorldDominationGame app) throws Exception {
        field("skipNextFrameDelta").setBoolean(app, true);
        app.render();
    }

    private static void capture(WorldDominationGame app, String name) throws Exception {
        still(app);
        int width = Gdx.graphics.getBackBufferWidth(), height = Gdx.graphics.getBackBufferHeight();
        Pixmap image = new Pixmap(width, height, Pixmap.Format.RGBA8888);
        try {
            image.getPixels().put(ScreenUtils.getFrameBufferPixels(0, 0, width, height, true));
            saveEvidence(image, name);
        } finally { image.dispose(); }
    }

    private static void assertOracleRegion(Pixmap expected, Pixmap actual,
                                           int left, int right, int frame, String label) {
        int error = 0, missingGlyphError = 0;
        int background = Color.rgba8888(18f / 255f, 30f / 255f, 35f / 255f, 1f);
        for (int y = 0; y < ORACLE_HEIGHT; y++) {
            for (int x = left; x < right; x++) {
                int reference = expected.getPixel(x, y);
                error += distance(reference, actual.getPixel(x, y));
                missingGlyphError += distance(reference, background);
            }
        }
        assertTrue("Independent reference contains " + label, missingGlyphError > 1000);
        assertTrue(frame + " " + label + " color error " + error
                        + " vs missing glyph " + missingGlyphError,
                error * 3 < missingGlyphError);
    }

    private static int distance(int a, int b) {
        return Math.abs((a >>> 24) - (b >>> 24))
                + Math.abs(((a >>> 16) & 255) - ((b >>> 16) & 255))
                + Math.abs(((a >>> 8) & 255) - ((b >>> 8) & 255));
    }

    private static Field field(String name) throws Exception {
        Field field = WorldDominationGame.class.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }

    private static Method method(String name, Class<?>... arguments) throws Exception {
        Method method = WorldDominationGame.class.getDeclaredMethod(name, arguments);
        method.setAccessible(true);
        return method;
    }

    private static void saveEvidence(Pixmap image, String name) {
        File folder = InstrumentationRegistry.getInstrumentation().getTargetContext()
                .getExternalFilesDir("beta-ui-evidence");
        assertNotNull(folder);
        PixmapIO.writePNG(Gdx.files.absolute(new File(folder, name).getAbsolutePath()), image);
    }
}
