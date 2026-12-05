package com.example.worlddomination.game.audio;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Graphics;
import com.badlogic.gdx.audio.Sound;
import com.badlogic.gdx.math.Rectangle;
import com.example.worlddomination.game.WorldDominationGame;
import com.example.worlddomination.game.persistence.ScorePreferenceBackend;
import com.example.worlddomination.game.simulation.GameSetup;
import com.example.worlddomination.game.ui.SetupScreenLayout;
import org.junit.Test;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.*;

public final class SourceUiActionAudioTest {
    // Independent values from Sub_model.py's action_to_sound_arr. These
    // entries omit _vol; only switches and stock select provide _pan.
    private static final OriginalAudio.Cue[] SOURCE_ACTION_CUES = {
            OriginalAudio.Cue.STARTUP, OriginalAudio.Cue.MONITOR_NOISE, OriginalAudio.Cue.ACTION_SWITCH,
            OriginalAudio.Cue.ACTION_SWITCH_OFF, OriginalAudio.Cue.STOCK_SELECT,
            OriginalAudio.Cue.UNIT_SELECT, OriginalAudio.Cue.CONFIRM_OPEN,
            OriginalAudio.Cue.CONFIRM_CLOSE, OriginalAudio.Cue.ACTION_ACCEPT,
            OriginalAudio.Cue.ACTION_OPEN, OriginalAudio.Cue.ACTION_CLOSE
    };
    private static final float[] SOURCE_PANS = {
            0f, 0f, -.8f, -.8f, .8f, 0f, 0f, 0f, 0f, 0f, 0f
    };

    @Test public void sourceInterfaceActionCuesStartAtFullGainWithRecordedPan() throws Exception {
        Fixture fixture = new Fixture();
        for (int i = 0; i < SOURCE_ACTION_CUES.length; i++) {
            fixture.audio.play(SOURCE_ACTION_CUES[i]);
            fixture.sound.assertVoice(i + 1L, SOURCE_PANS[i], 1f);
        }
        assertEquals(SOURCE_ACTION_CUES.length, fixture.sound.starts);
        fixture.audio.play(OriginalAudio.Cue.WARROCKET);
        fixture.sound.assertVoice(SOURCE_ACTION_CUES.length + 1L, 0f, .8f);
        fixture.audio.loop(OriginalAudio.Cue.WARROCKET);
        fixture.sound.assertVoice(SOURCE_ACTION_CUES.length + 2L, 0f, .8f);
    }

    @Test public void explicitPanMuteAndSourceSoundOptionPreservePerVoiceGain() throws Exception {
        Fixture fixture = new Fixture();
        long chosen = fixture.audio.playInstance(OriginalAudio.Cue.ACTION_SWITCH, .35f);
        fixture.sound.assertVoice(chosen, .35f, 1f);
        long stock = fixture.audio.playInstance(OriginalAudio.Cue.STOCK_SELECT, -.25f);
        fixture.sound.assertVoice(stock, -.25f, 1f);
        fixture.audio.toggleOutputMuted();
        fixture.sound.assertVoice(chosen, .35f, 0f);
        fixture.sound.assertVoice(stock, -.25f, 0f);
        fixture.audio.play(OriginalAudio.Cue.ACTION_SWITCH_OFF);
        long muted = fixture.sound.next;
        fixture.sound.assertVoice(muted, -.8f, 0f);
        fixture.audio.setInstancePan(OriginalAudio.Cue.ACTION_SWITCH_OFF, muted, .6f);
        fixture.sound.assertVoice(muted, .6f, 0f);
        fixture.audio.pause();
        fixture.audio.resume();
        assertEquals(3, fixture.sound.pauses);
        assertEquals(3, fixture.sound.resumes);
        assertFalse(fixture.audio.toggleSound());
        fixture.audio.toggleOutputMuted();
        fixture.sound.assertVoice(chosen, .35f, 1f);
        fixture.sound.assertVoice(stock, -.25f, 1f);
        fixture.sound.assertVoice(muted, .6f, 1f);
        fixture.audio.play(OriginalAudio.Cue.ACTION_ACCEPT);
        assertEquals(3, fixture.sound.starts);
    }

    @Test public void setupControlsEmitOriginalCuesAndToggleOnlyMusic() throws Exception {
        WorldDominationGame view = new WorldDominationGame(new ScorePreferenceBackend() {
            @Override public long getLong(String key, long fallback) { return fallback; }
            @Override public void putLong(String key, long value) { }
            @Override public void flush() { }
        });
        GameSetup setup = new GameSetup(0L);
        readField(WorldDominationGame.class, "setup").set(view, setup);
        SetupScreenLayout layout = (SetupScreenLayout) readField(WorldDominationGame.class,
                "setupLayout").get(view);
        layout.update(1194, 552, 44, 0, 44, 21);
        OriginalAudio audio = (OriginalAudio) readField(WorldDominationGame.class, "audio").get(view);
        FakeSound difficulty = new FakeSound(), accept = new FakeSound(), remove = new FakeSound();
        Map<OriginalAudio.Cue, Sound> cache = soundCache(audio);
        cache.put(OriginalAudio.Cue.ACTION_SWITCH, difficulty.proxy);
        cache.put(OriginalAudio.Cue.ACTION_ACCEPT, accept.proxy);
        cache.put(OriginalAudio.Cue.STOCK_SELECT, remove.proxy);
        Method activate = WorldDominationGame.class.getDeclaredMethod("activateSetupAt",
                float.class, float.class);
        activate.setAccessible(true);

        Graphics previous = Gdx.graphics;
        Gdx.graphics = (Graphics) Proxy.newProxyInstance(Graphics.class.getClassLoader(),
                new Class<?>[]{Graphics.class}, (self, method, args) -> null);
        try {
            assertTrue(audio.isMusicEnabled());
            tapSetup(activate, view, layout.musicSwitch);
            assertFalse(audio.isMusicEnabled());
            assertTrue(audio.isSoundEnabled());
            assertFalse(audio.isOutputMuted());
            tapSetup(activate, view, layout.difficultyButtons[2]);
            tapSetup(activate, view, layout.colorSwatches[1]);
            tapSetup(activate, view, layout.buildingButtons[4]);
            assertEquals(2, setup.getDifficulty());
            assertEquals(2, setup.getPlayerColor());
            assertEquals(5, setup.getStartingBuilding());
            difficulty.assertVoice(1, -.8f, 1f);

            tapSetup(activate, view, layout.opponentSlots[0]);
            assertTrue(setup.getSelectedOpponentIds().isEmpty());
            for (int i = 0; i < 5; i++) tapSetup(activate, view, layout.leaderCards[i]);
            tapSetup(activate, view, layout.leaderCards[0]);
            assertEquals(List.of(0, 1, 2, 3), setup.getSelectedOpponentIds());
            tapSetup(activate, view, layout.opponentSlots[0]);
            assertEquals(List.of(1, 2, 3), setup.getSelectedOpponentIds());
            tapSetup(activate, view, layout.leaderNext);
            tapSetup(activate, view, layout.leaderPrevious);
            assertEquals(1, difficulty.starts);
            assertEquals(8, accept.starts);
            for (long id = 1; id <= accept.starts; id++) accept.assertVoice(id, 0f, 1f);
            assertEquals(2, remove.starts);
            remove.assertVoice(1, .8f, 1f);
            remove.assertVoice(2, .8f, 1f);

            audio.toggleSound();
            tapSetup(activate, view, layout.difficultyButtons[0]);
            assertEquals(1, difficulty.starts);
            tapSetup(activate, view, layout.musicSwitch);
            assertTrue(audio.isMusicEnabled());
            assertFalse(audio.isSoundEnabled());
        } finally {
            Gdx.graphics = previous;
        }
    }

    private static void tapSetup(Method activate, WorldDominationGame view, Rectangle button)
            throws Exception {
        activate.invoke(view, button.x + button.width / 2f, button.y + button.height / 2f);
    }

    private static Field readField(Class<?> owner, String name) throws Exception {
        Field field = owner.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }

    @SuppressWarnings("unchecked")
    private static Map<OriginalAudio.Cue, Sound> soundCache(OriginalAudio audio) throws Exception {
        return (Map<OriginalAudio.Cue, Sound>) readField(OriginalAudio.class, "sounds").get(audio);
    }

    private static final class Fixture {
        final OriginalAudio audio = new OriginalAudio();
        final FakeSound sound = new FakeSound();

        Fixture() throws Exception {
            Map<OriginalAudio.Cue, Sound> sounds = soundCache(audio);
            for (OriginalAudio.Cue cue : SOURCE_ACTION_CUES) sounds.put(cue, sound.proxy);
            sounds.put(OriginalAudio.Cue.WARROCKET, sound.proxy);
        }
    }

    private static final class FakeSound {
        final Map<Long, float[]> voices = new HashMap<>();
        int starts, pauses, resumes;
        long next;
        final Sound proxy = (Sound) Proxy.newProxyInstance(Sound.class.getClassLoader(),
                new Class<?>[]{Sound.class}, (self, method, args) -> {
                    switch (method.getName()) {
                        case "play":
                        case "loop":
                            starts++;
                            voices.put(++next, new float[]{(Float) args[2], (Float) args[0]});
                            return next;
                        case "setPan":
                            float[] voice = voices.get((Long) args[0]);
                            if (voice != null) {
                                voice[0] = (Float) args[1];
                                voice[1] = (Float) args[2];
                            }
                            return null;
                        case "pause": pauses++; return null;
                        case "resume": resumes++; return null;
                        default: return null;
                    }
                });

        void assertVoice(long id, float pan, float volume) {
            float[] voice = voices.get(id);
            assertNotNull("Missing voice " + id, voice);
            assertEquals(pan, voice[0], 0f);
            assertEquals(volume, voice[1], 0f);
        }
    }
}
