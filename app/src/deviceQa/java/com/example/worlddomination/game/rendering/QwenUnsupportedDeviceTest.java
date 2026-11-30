package com.example.worlddomination.game.rendering;

import android.os.Build;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.filters.SdkSuppress;

import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.utils.ScreenUtils;
import com.badlogic.gdx.utils.viewport.Viewport;
import com.example.worlddomination.game.WorldDominationGame;
import com.example.worlddomination.game.ai.LocalOpponentRuntime;
import com.example.worlddomination.game.persistence.GameSaveCodec;
import com.example.worlddomination.game.simulation.GameSetup;
import com.example.worlddomination.game.simulation.GameState;
import com.example.worlddomination.game.ui.GameSettingsMenu;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

import static com.example.worlddomination.game.rendering.SettingsSaveLoadInstrumentedTest.capture;
import static com.example.worlddomination.game.rendering.SettingsSaveLoadInstrumentedTest.game;
import static com.example.worlddomination.game.rendering.SettingsSaveLoadInstrumentedTest.installMatch;
import static com.example.worlddomination.game.rendering.SettingsSaveLoadInstrumentedTest.newMatch;
import static com.example.worlddomination.game.rendering.SettingsSaveLoadInstrumentedTest.openSettings;
import static com.example.worlddomination.game.rendering.SettingsSaveLoadInstrumentedTest.queue;
import static com.example.worlddomination.game.rendering.SettingsSaveLoadInstrumentedTest.tap;
import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/** Run explicitly with no model installed. The fallback case requires Android 12L or earlier. */
@RunWith(AndroidJUnit4.class)
public final class QwenUnsupportedDeviceTest {
    @Test
    public void settingsOmitsTheQwenCardWhenRuntimeDoesNotSupportIt() throws Exception {
        SourceBattleCleanupInstrumentedTest.runInGame(app -> {
            installMatch(app, newMatch());
            GameSettingsMenu menu = openSettings(app);
            Field runtimeField = WorldDominationGame.class.getDeclaredField("localOpponentRuntime");
            runtimeField.setAccessible(true);
            LocalOpponentRuntime runtime = (LocalOpponentRuntime) runtimeField.get(app);
            Field snapshotField = runtime.getClass().getDeclaredField("status");
            snapshotField.setAccessible(true);
            LocalOpponentRuntime.Snapshot original = runtime.snapshot();
            try {
                snapshotField.set(runtime, new LocalOpponentRuntime.Snapshot(true, false,
                        LocalOpponentRuntime.Stage.OFF, -1f, "", ""));
                capture(app, "settings-qwen-supported.png");
                assertTrue(menu.showsQwenControls());
                assertQwenSwatch(app, menu, 0x37, 0x54, 0x66);

                snapshotField.set(runtime, new LocalOpponentRuntime.Snapshot(false, false,
                        LocalOpponentRuntime.Stage.UNSUPPORTED, -1f, "Unsupported CPU", ""));
                capture(app, "settings-qwen-hidden.png");
                assertFalse(menu.showsQwenControls());
                assertQwenSwatch(app, menu, 0x10, 0x1c, 0x24);
            } finally {
                snapshotField.set(runtime, original);
            }
        });
    }

    @Test
    @SdkSuppress(maxSdkVersion = 32)
    public void hiddenQwenControlsLeaveNormalOpponentTurnAvailable() throws Exception {
        assertTrue(Build.VERSION.SDK_INT < 33);
        SourceBattleCleanupInstrumentedTest.runInGame(app -> {
            installMatch(app, newMatch());
            GameSettingsMenu menu = openSettings(app);
            assertFalse(menu.getLocalModel().supported);
            assertEquals(LocalOpponentRuntime.Stage.UNSUPPORTED, menu.getLocalModel().stage);
            assertTrue(menu.getLocalModel().detail.contains("Android 13"));
            assertFalse(menu.showsQwenControls());
            assertFalse(menu.canRetryQwen());
            tap(app, menu.qwen);
            assertFalse(menu.getLocalModel().requested);
            capture(app, "qwen-unsupported.png");
            tap(app, menu.close);

            GameSetup setup = new GameSetup(24L);
            assertTrue(setup.toggleOpponent(0));
            GameState match = new GameState(setup);
            queue(match, GameState.Action.RESOURCES);
            queue(match, GameState.Action.SKIP);
            GameState baseline = GameSaveCodec.decode(GameSaveCodec.encode(match));
            baseline.confirmTurn();
            installMatch(app, match);
            Method confirm = WorldDominationGame.class.getDeclaredMethod("confirmTurnAndPreparePlayback");
            confirm.setAccessible(true);
            confirm.invoke(app);
            assertFalse(game(app).isOpponentPlanningPending());
            assertArrayEquals(GameSaveCodec.encode(baseline), GameSaveCodec.encode(game(app)));
        });
    }

    private static void assertQwenSwatch(WorldDominationGame app, GameSettingsMenu menu,
                                         int red, int green, int blue) throws Exception {
        Field field = WorldDominationGame.class.getDeclaredField("viewport");
        field.setAccessible(true);
        Viewport viewport = (Viewport) field.get(app);
        // Sample a flat area clear of the status text, switch and rounded corners.
        Vector2 pixel = viewport.project(new Vector2(menu.qwen.x + menu.qwen.width * .80f,
                menu.qwen.y + menu.qwen.height * .60f));
        byte[] rgba = ScreenUtils.getFrameBufferPixels(Math.round(pixel.x), Math.round(pixel.y),
                1, 1, false);
        assertEquals("Control red channel", red, rgba[0] & 255);
        assertEquals("Control green channel", green, rgba[1] & 255);
        assertEquals("Control blue channel", blue, rgba[2] & 255);
    }
}
