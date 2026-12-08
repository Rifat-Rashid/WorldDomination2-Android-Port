package com.example.worlddomination.game.rendering;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.util.Base64;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.PixmapIO;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.graphics.glutils.FrameBuffer;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.utils.ScreenUtils;
import com.badlogic.gdx.utils.viewport.Viewport;
import com.example.worlddomination.game.WorldDominationGame;
import com.example.worlddomination.game.simulation.GameSetup;
import com.example.worlddomination.game.simulation.GameState;
import com.example.worlddomination.game.simulation.WeaponId;
import com.example.worlddomination.game.ui.ScrollPaneState;
import java.io.File;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.Scanner;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.GZIPInputStream;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public final class SourceNavigationButtonInstrumentedTest {
    @Test public void allFourFramesMatchOriginalPlateAndSwitch() throws Exception {
        Bitmap sheet;
        try (InputStream input = asset("original/ui/navigation-buttons.png")) {
            sheet = BitmapFactory.decodeStream(input);
        }
        assertEquals(187, sheet.getWidth());
        assertEquals(152, sheet.getHeight());
        int[] plates = {4580, 4582, 4584, 4580};
        int[] switches = {3097, 3099, 3101, 3097};
        for (int state = 0; state < 4; state++) {
            Bitmap expected = Bitmap.createBitmap(187, 38, Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(expected);
            // Independent source decode, relative to stage (9,136); switch depth precedes scrn.
            Bitmap plate = sourceShape(plates[state]), lever = sourceShape(switches[state]);
            canvas.drawBitmap(lever, 132f, 0f, null);
            canvas.drawBitmap(plate, 0f, 1f, null);
            if (state == 3) {
                Paint glow = new Paint();
                glow.setAlpha(102);
                Bitmap orange = sourceShape(4582);
                canvas.drawBitmap(orange, 0f, 1f, glow);
                orange.recycle();
            }
            int missingLeverPixels = 0;
            for (int y = 0; y < 38; y++) {
                for (int x = 0; x < 187; x++) {
                    int original = expected.getPixel(x, y), actual = sheet.getPixel(x, state * 38 + y);
                    assertEquals(Color.alpha(original), Color.alpha(actual), 2);
                    // Compare premultiplied RGB to include anti-aliased edges and translucent shadows.
                    for (int shift = 0; shift <= 16; shift += 8) {
                        int a = (actual >> shift & 255) * Color.alpha(actual) / 255;
                        int b = (original >> shift & 255) * Color.alpha(original) / 255;
                        assertEquals(b, a, 3);
                    }
                    if (x >= plate.getWidth() && Color.alpha(actual) > 200) missingLeverPixels++;
                }
            }
            assertTrue("Omitting the switch loses opaque hardware in each frame", missingLeverPixels > 180);
            plate.recycle();
            lever.recycle();
            expected.recycle();
        }
        sheet.recycle();
    }

    private static InputStream asset(String name) throws Exception {
        return InstrumentationRegistry.getInstrumentation().getTargetContext().getAssets().open(name);
    }

    private static Bitmap sourceShape(int id) throws Exception {
        try (Scanner scanner = new Scanner(new GZIPInputStream(asset(
                "original/runtime/shapes/" + id + ".svgz")), StandardCharsets.UTF_8.name())) {
            String xml = scanner.useDelimiter("\\A").next();
            Matcher image = Pattern.compile("data:image/webp;base64,([^\"]+)").matcher(xml);
            assertTrue(image.find());
            byte[] data = Base64.decode(image.group(1), Base64.DEFAULT);
            assertFalse("Full rectangular single-bitmap fill", image.find());
            return BitmapFactory.decodeByteArray(data, 0, data.length);
        }
    }

    @Test public void touchSelectsAndQueuesTheRenderedControl() throws Exception {
        SourceBattleCleanupInstrumentedTest.runInGame(app -> {
            GameSetup setup = new GameSetup(0L);
            setup.setDifficulty(1);
            assertTrue(setup.toggleOpponent(0));
            assertTrue(setup.toggleOpponent(1));
            GameState game = new GameState(setup);
            field("game").set(app, game);
            field("modalOpen").setBoolean(app, false);
            ((BattlefieldCityRenderer) field("cityRenderer").get(app)).reset(game);
            render(app);
            Viewport viewport = (Viewport) field("viewport").get(app);
            Rectangle row = ((Rectangle[]) field("navRows").get(app))[0];
            Rectangle face = new Rectangle();
            float scale = SourceNavigationButton.fitFace(row, face);
            double nextRandom = game.createPresentationRandomCopy().nextDouble();
            assertPlate(viewport, face, 0);
            capture("idle");
            tap(app, viewport, face.x + 150f * scale, row.y + row.height / 2);
            assertEquals(GameState.Action.RESOURCES, game.getSelectedAction());
            render(app);
            assertPlate(viewport, face, 1);
            capture("selected");
            Rectangle accept = (Rectangle) field("modalAccept").get(app);
            tap(app, viewport, accept.x + accept.width / 2, accept.y + accept.height / 2);
            assertEquals(GameState.Action.RESOURCES, game.getQueuedAction(0));
            render(app);
            assertPlate(viewport, face, 2);
            capture("queued");
            assertEquals(nextRandom, game.createPresentationRandomCopy().nextDouble(), 0d);

            // Only change the navigation offset. Even a partly visible lever shadow must be clipped.
            Rectangle clip = (Rectangle) field("navViewport").get(app);
            Vector2 above = viewport.project(new Vector2(clip.x, clip.y + clip.height));
            int x = (int)Math.ceil(above.x), y = (int)Math.ceil(above.y) + 1;
            int width = Math.round(row.width * viewport.getScreenWidth() / viewport.getWorldWidth());
            byte[] before = ScreenUtils.getFrameBufferPixels(x, y, width, 4, false);
            ScrollPaneState scroll = (ScrollPaneState) field("navigationScroll").get(app);
            scroll.moveBy(20f);
            assertEquals(Math.min(20f, scroll.getLimit()), scroll.getOffset(), 0f);
            if (scroll.getLimit() == 0) {
                Rectangle[] rows = (Rectangle[]) field("navRows").get(app);
                Rectangle last = rows[rows.length - 1];
                assertTrue("Last control fits vertically", last.y >= clip.y
                        && last.y + last.height <= clip.y + clip.height);
                assertEquals(clip.x, last.x, 0f);
                assertEquals(clip.width, last.width, 0f);
            }
            render(app);
            assertArrayEquals(before, ScreenUtils.getFrameBufferPixels(x, y, width, 4, false));

            // Resolve a real preparation alongside the queued Resources order.
            GameState.WeaponState carrier = game.getHuman().getWeapons().get(WeaponId.ROCKET1);
            carrier.active = true;
            carrier.inStock = 1;
            game.selectAction(GameState.Action.PREPARED_ATTACK);
            assertTrue(game.configurePreparedCarrier(WeaponId.ROCKET1));
            assertTrue(game.acceptSelectedAction());
            game.confirmTurn();
            assertEquals(WeaponId.ROCKET1, game.getPreparedCarrierName(0));
            scroll.moveBy(scroll.getLimit());
            render(app);
            Rectangle prepared = ((Rectangle[]) field("navRows").get(app))[GameState.Action.PREPARED_ATTACK.ordinal()];
            SourceNavigationButton.fitFace(prepared, face);
            assertPlate(viewport, face, 3);
            capture("ready");
        });
    }

    private static void assertPlate(Viewport viewport, Rectangle face, int frame) throws Exception {
        Vector2 lower = viewport.project(new Vector2(face.x, face.y));
        Vector2 upper = viewport.project(new Vector2(face.x + face.width, face.y + face.height));
        float sx = (upper.x - lower.x) / 135f, sy = (upper.y - lower.y) / 28f;
        // Compare a full strip of opaque lower bevel, clear of even PREPARED ATTACK's lettering.
        int x = (int)Math.ceil(lower.x + 15 * sx), y = (int)Math.ceil(lower.y + 4.5f * sy);
        int width = (int)Math.floor(lower.x + 120 * sx) - x;
        int height = (int)Math.floor(lower.y + 8 * sy) - y;
        assertTrue("Bevel sample must cover physical pixels", width > 0 && height > 0);
        byte[] actual = ScreenUtils.getFrameBufferPixels(x, y, width, height, false);
        // Rasterize the known frame at the same physical pixel centers as the live HUD.
        // Using the device sampler also preserves its GLES texture-coordinate precision.
        FrameBuffer reference = new FrameBuffer(Pixmap.Format.RGBA8888,
                Gdx.graphics.getBackBufferWidth(), Gdx.graphics.getBackBufferHeight(), false);
        Texture sheet = new Texture(Gdx.files.internal("original/ui/navigation-buttons.png"));
        sheet.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
        SpriteBatch batch = new SpriteBatch();
        try {
            reference.begin();
            viewport.apply();
            Gdx.gl.glClearColor(0f, 0f, 0f, 0f);
            Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT);
            batch.setProjectionMatrix(viewport.getCamera().combined);
            float scale = face.width / 135f;
            batch.begin();
            batch.draw(new TextureRegion(sheet, 0, frame * 38, 187, 38), face.x,
                    face.y - 9f * scale, 187f * scale, 38f * scale);
            batch.end();
            byte[] expected = ScreenUtils.getFrameBufferPixels(x, y, width, height, false);
            for (int p = 0; p < actual.length; p += 4) {
                assertEquals(255, expected[p + 3] & 255);
                for (int c = 0; c < 3; c++) {
                    assertEquals(expected[p + c] & 255, actual[p + c] & 255, 6);
                }
            }
        } finally {
            reference.end();
            viewport.apply();
            batch.dispose();
            sheet.dispose();
            reference.dispose();
        }
    }

    private static void tap(WorldDominationGame app, Viewport viewport, float x, float y) {
        Vector2 point = viewport.project(new Vector2(x, y));
        int sx = Math.round(point.x), sy = Gdx.graphics.getHeight() - Math.round(point.y);
        app.touchDown(sx, sy, 0, 0);
        app.touchUp(sx, sy, 0, 0);
    }

    private static void render(WorldDominationGame app) throws Exception {
        field("skipNextFrameDelta").setBoolean(app, true);
        app.render();
    }

    private static Field field(String name) throws Exception {
        return SourceBattleCleanupInstrumentedTest.field(WorldDominationGame.class, name);
    }

    private static void capture(String state) {
        File dir = InstrumentationRegistry.getInstrumentation().getTargetContext()
                .getExternalFilesDir("beta-ui-evidence");
        assertNotNull(dir);
        int width = Gdx.graphics.getBackBufferWidth(), height = Gdx.graphics.getBackBufferHeight();
        Pixmap image = new Pixmap(width, height, Pixmap.Format.RGBA8888);
        try {
            image.getPixels().put(ScreenUtils.getFrameBufferPixels(0, 0, width, height, true)).position(0);
            PixmapIO.writePNG(Gdx.files.absolute(new File(dir, "navigation-" + state + ".png").getPath()), image);
        } finally { image.dispose(); }
    }
}
