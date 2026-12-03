package com.example.worlddomination.game.rendering;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.Base64;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.PixmapIO;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.glutils.FrameBuffer;
import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.utils.ScreenUtils;
import com.example.worlddomination.game.WorldDominationGame;
import com.example.worlddomination.game.simulation.GameState;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.lang.reflect.Method;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.GZIPInputStream;

import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public final class SourceInfantryCityHitInstrumentedTest {
    private static final int CITY = 5; // Player 1's city 0 in both legal source turns.
    private static final int STAGE_WIDTH = 800;
    private static final int STAGE_HEIGHT = 600;
    private static final int CROP_WIDTH = 62;
    private static final int CROP_HEIGHT = 52;
    private static final int CROP_BOTTOM = STAGE_HEIGHT - 286;

    @Test public void legalSoldierHitsMatchTheIndependentCityInk() throws Exception {
        verify(false, 288, 383, 442);
    }

    @Test public void legalMarinesHitOnlyTheTargetCityAndClear() throws Exception {
        verify(true, 354, 433, 525);
    }

    private static void verify(boolean apache, int firstShot, int lastClear, int handoff)
            throws Exception {
        SourceBattleCleanupInstrumentedTest.runInGame(app ->
                SourceBiologicalPlaybackInstrumentedTest.withSourceSound(app, ignored -> {
            GameState game = legalTurn(apache);
            SettingsSaveLoadInstrumentedTest.installMatch(app, game);
            Method confirm = WorldDominationGame.class.getDeclaredMethod("confirmTurnAndPreparePlayback");
            confirm.setAccessible(true);
            confirm.invoke(app);
            assertEquals(apache ? 3 : 1, game.getTurn());
            assertEquals("chr", game.getPlayerState(1).getReligionCode());
            BattlefieldCityRenderer cities = (BattlefieldCityRenderer) SourceBattleCleanupInstrumentedTest
                    .field(WorldDominationGame.class, "cityRenderer").get(app);
            TurnPlaybackSequence playback = (TurnPlaybackSequence) SourceBattleCleanupInstrumentedTest
                    .field(WorldDominationGame.class, "turnPlaybackSequence").get(app);
            Method advance = WorldDominationGame.class.getDeclaredMethod("fixedUpdate", float.class);
            advance.setAccessible(true);

            int pictureTick = firstShot + 3; // Frame 5 holds shape 1285.
            int backdropFrame = -1;
            byte[] withoutInk = null;
            byte[] oracle = null;
            SpriteBatch batch = new SpriteBatch();
            FrameBuffer buffer = null;
            Texture independentShape = null;
            try {
                batch.setProjectionMatrix(new Matrix4().setToOrtho2D(0, 0, STAGE_WIDTH, STAGE_HEIGHT));
                buffer = new FrameBuffer(Pixmap.Format.RGBA8888, STAGE_WIDTH, STAGE_HEIGHT, false);
                independentShape = decodeShape1285();
                for (int tick = 0; tick < handoff; tick++) {
                    if (tick > 0) advance.invoke(app, 1f / 24f);
                    // The source enters its empty stop frame every 16 visits even if
                    // someone keeps firing. Another visit can then restart it.
                    int frame = tick < firstShot || tick >= lastClear
                            ? 1 : (tick - firstShot + 1) % 16 + 1;
                    assertFrames(cities, tick, frame);
                    if (tick == firstShot - 1) {
                        backdropFrame = cities.getSourceCityFrame(CITY);
                        assertEquals(100, cities.getSourceCityAlpha(CITY));
                        withoutInk = paintCity(buffer, batch, game, cities, null);
                        oracle = paintCity(buffer, batch, game, cities, independentShape);
                        assertTrue("The original decoded bitmap must change city pixels",
                                differentRgbPixels(oracle, withoutInk, 2) > 30);
                    }
                    if (tick == pictureTick) {
                        assertEquals(backdropFrame, cities.getSourceCityFrame(CITY));
                        assertEquals(100, cities.getSourceCityAlpha(CITY));
                        byte[] actual = paintCity(buffer, batch, game, cities, null);
                        String evidence = "source-city-hit-" + (apache ? "soldier2" : "soldier1")
                                + "-t" + tick;
                        SourceBattleCleanupInstrumentedTest.capture(app, evidence + "-battlefield.png");
                        saveCrop(evidence + "-actual.png", actual);
                        saveCrop(evidence + "-oracle.png", oracle);
                        saveCrop(evidence + "-without.png", withoutInk);
                        assertEquals("Original registered frame 5 ink over the same city backdrop",
                                0, differentRgbPixels(oracle, actual, 2));
                        assertTrue("Removing the hit layer must change the rendered pixels",
                                differentRgbPixels(actual, withoutInk, 2) > 30);
                    }
                    if (tick == firstShot + 15) {
                        assertEquals(backdropFrame, cities.getSourceCityFrame(CITY));
                        assertEquals("The first authored stop frame restores the idle city",
                                0, differentRgbPixels(withoutInk,
                                        paintCity(buffer, batch, game, cities, null), 2));
                    }
                }
                assertEquals(TurnPlaybackSequence.Phase.CLEANUP_HANDOFF, playback.getPhase());
                if (!apache) {
                    // The legal scene already returned to frame 1. Inject one private
                    // callback here to prove the handoff discards a still-active clip.
                    cities.playSourceCityGunfire(CITY);
                    cities.tickSourceCities(game);
                    assertFrames(cities, handoff - 1, 2);
                }
                advance.invoke(app, 1f / 24f);
                assertEquals(TurnPlaybackSequence.Phase.IDLE, playback.getPhase());
                assertFalse("Handoff discards the private city timeline", cities.isBattleActive());
                assertFrames(cities, handoff, 1);
                advance.invoke(app, 1f / 24f);
                assertFrames(cities, handoff + 1, 1);
            } finally {
                if (independentShape != null) independentShape.dispose();
                if (buffer != null) buffer.dispose();
                batch.dispose();
            }
        }));
    }

    private static void assertFrames(BattlefieldCityRenderer cities, int tick, int frame) {
        for (int address = 0; address < 25; address++) {
            assertEquals("City " + address + " bulletHoles frame at tick " + tick,
                    address == CITY ? frame : 1, cities.getSourceCityBulletHolesFrame(address));
        }
    }

    private static GameState legalTurn(boolean apache) throws Exception {
        Method setup = apache
                ? ApacheTurnPlaybackInstrumentedTest.class.getDeclaredMethod("prepareThirdTurn", int.class)
                : SourceInfantryDepthsInstrumentedTest.class.getDeclaredMethod(
                        "legalBattle", int.class, int.class, int.class);
        setup.setAccessible(true);
        return (GameState) (apache ? setup.invoke(null, 0) : setup.invoke(null, 2, 1, 0));
    }

    private static byte[] paintCity(FrameBuffer buffer, SpriteBatch batch, GameState game,
            BattlefieldCityRenderer cities, Texture ink) {
        buffer.begin();
        try {
            Gdx.gl.glClearColor(.16f, .23f, .27f, 1f);
            Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT);
            batch.begin();
            try {
                cities.drawCityBody(batch, new Rectangle(0, 0, STAGE_WIDTH, STAGE_HEIGHT), game, null, CITY);
                if (ink != null) drawRegisteredInk(batch, ink);
            } finally {
                batch.end();
            }
            return ScreenUtils.getFrameBufferPixels(0, CROP_BOTTOM, CROP_WIDTH, CROP_HEIGHT, true);
        } finally {
            buffer.end();
        }
    }

    private static void drawRegisteredInk(SpriteBatch batch, Texture ink) {
        float[] quad = new float[20];
        float color = batch.getPackedColor();
        // Shape 1285 is an unscaled bitmap in the sprite. Its SVG registration
        // is (-8.05,-11). The actual city5 child has a signed, nearly 180? affine.
        putCorner(quad, 0, -8.05f, 24f, 0f, 1f, color);
        putCorner(quad, 5, -8.05f, -11f, 0f, 0f, color);
        putCorner(quad, 10, 26.95f, -11f, 1f, 0f, color);
        putCorner(quad, 15, 26.95f, 24f, 1f, 1f, color);
        batch.draw(ink, quad, 0, quad.length);
    }

    private static void putCorner(float[] quad, int index, float x, float y,
            float u, float v, float color) {
        quad[index] = 37.72f - .8f * x + .00001220703125f * y;
        quad[index + 1] = STAGE_HEIGHT - (264.4f - .80001220703125f * y);
        quad[index + 2] = color;
        quad[index + 3] = u;
        quad[index + 4] = v;
    }

    private static Texture decodeShape1285() throws Exception {
        String source;
        try (InputStream input = new GZIPInputStream(Gdx.files.internal(
                "original/runtime/shapes/1285.svgz").read());
             ByteArrayOutputStream bytes = new ByteArrayOutputStream()) {
            byte[] block = new byte[2048];
            int length;
            while ((length = input.read(block)) >= 0) bytes.write(block, 0, length);
            source = new String(bytes.toByteArray(), StandardCharsets.UTF_8);
        }
        Matcher match = Pattern.compile("data:image/webp;base64,([^\"]+)").matcher(source);
        assertTrue("The original frame 5 shape contains a bitmap", match.find());
        byte[] webp = Base64.decode(match.group(1), Base64.DEFAULT);
        assertFalse("The source bitmap is the only fill", match.find());
        Bitmap bitmap = BitmapFactory.decodeByteArray(webp, 0, webp.length);
        assertNotNull(bitmap);
        Pixmap pixels = new Pixmap(35, 35, Pixmap.Format.RGBA8888);
        try {
            assertEquals(35, bitmap.getWidth());
            assertEquals(35, bitmap.getHeight());
            ByteBuffer rgba = pixels.getPixels();
            for (int row = 0; row < 35; row++) {
                for (int column = 0; column < 35; column++) {
                    int argb = bitmap.getPixel(column, row);
                    rgba.put((byte) (argb >>> 16)).put((byte) (argb >>> 8))
                            .put((byte) argb).put((byte) (argb >>> 24));
                }
            }
            rgba.position(0);
            Texture texture = new Texture(pixels);
            texture.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
            return texture;
        } finally {
            pixels.dispose();
            bitmap.recycle();
        }
    }

    private static int differentRgbPixels(byte[] first, byte[] second, int tolerance) {
        assertEquals(first.length, second.length);
        int count = 0;
        for (int i = 0; i < first.length; i += 4) {
            for (int channel = 0; channel < 3; channel++) {
                if (Math.abs((first[i + channel] & 255) - (second[i + channel] & 255)) > tolerance) {
                    count++;
                    break;
                }
            }
        }
        return count;
    }

    private static void saveCrop(String name, byte[] rgba) {
        File directory = InstrumentationRegistry.getInstrumentation().getTargetContext()
                .getExternalFilesDir("beta-ui-evidence");
        assertNotNull(directory);
        Pixmap image = new Pixmap(CROP_WIDTH, CROP_HEIGHT, Pixmap.Format.RGBA8888);
        try {
            image.getPixels().put(rgba).position(0);
            PixmapIO.writePNG(Gdx.files.absolute(new File(directory, name).getAbsolutePath()),
                    image, -1, false);
        } finally {
            image.dispose();
        }
    }
}
