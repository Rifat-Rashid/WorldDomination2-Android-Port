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
            Vector2 sample = viewport.project(new Vector2(face.x + 20.5f * scale, face.y + 16.5f * scale));
            double nextRandom = game.createPresentationRandomCopy().nextDouble();
            assertPlate(sample, 91, 111, 120);
            capture("idle");
            tap(app, viewport, face.x + 150f * scale, row.y + row.height / 2);
            assertEquals(GameState.Action.RESOURCES, game.getSelectedAction());
            render(app);
            assertPlate(sample, 249, 144, 3);
            capture("selected");
            Rectangle accept = (Rectangle) field("modalAccept").get(app);
            tap(app, viewport, accept.x + accept.width / 2, accept.y + accept.height / 2);
            assertEquals(GameState.Action.RESOURCES, game.getQueuedAction(0));
            render(app);
            assertPlate(sample, 8, 193, 40);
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
            assertTrue(scroll.getOffset() > 0);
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
            scale = SourceNavigationButton.fitFace(prepared, face);
            assertPlate(viewport.project(new Vector2(face.x + 20.5f * scale, face.y + 16.5f * scale)),
                    154, 124, 73);
            capture("ready");
        });
    }

    private static void assertPlate(Vector2 screen, int red, int green, int blue) {
        byte[] pixel = ScreenUtils.getFrameBufferPixels((int)screen.x, (int)screen.y, 1, 1, false);
        assertEquals(red, pixel[0] & 255, 6);
        assertEquals(green, pixel[1] & 255, 6);
        assertEquals(blue, pixel[2] & 255, 6);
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
