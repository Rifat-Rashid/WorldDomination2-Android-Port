package com.example.worlddomination.game.rendering;

import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.badlogic.gdx.audio.Sound;
import com.example.worlddomination.game.WorldDominationGame;
import com.example.worlddomination.game.audio.OriginalAudio;
import com.example.worlddomination.game.rendering.SourceBattleAudioProbe.CueVisit;
import com.example.worlddomination.game.rendering.SourceBattleAudioProbe.Voice;
import com.example.worlddomination.game.simulation.GameState;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/** Verifies the legal source submarine turn's owned audio calls, not audible output. */
@RunWith(AndroidJUnit4.class)
public final class SourceBiologicalAudioInstrumentedTest {
    @Test public void legalSubmarineStopsItsLaunchVoiceAtBiologicalImpact()
            throws Exception {
        SourceBattleCleanupInstrumentedTest.runInGame(app -> {
            GameState game = SourceBiologicalPlaybackInstrumentedTest.gameReadyForSubmarine();
            field(WorldDominationGame.class, "game").set(app, game);
            BattlefieldCityRenderer cities = (BattlefieldCityRenderer)
                    field(WorldDominationGame.class, "cityRenderer").get(app);
            cities.reset(game);
            ((SourceBattleRecordClock) field(WorldDominationGame.class,
                    "battleRecordClock").get(app)).reset();

            OriginalAudio audio = (OriginalAudio) field(WorldDominationGame.class,
                    "audio").get(app);
            boolean restoreMuted = !audio.isSoundEnabled();
            if (restoreMuted) audio.toggleSound();
            @SuppressWarnings("unchecked")
            Map<OriginalAudio.Cue, Sound> sounds = (Map<OriginalAudio.Cue, Sound>)
                    field(OriginalAudio.class, "sounds").get(audio);
            try (SourceBattleAudioProbe rocket = new SourceBattleAudioProbe(audio)) {
                rocket.instrument(OriginalAudio.Cue.WARROCKET, "3_unit_Warrocket.wav", false);
                GlobalVoice splash = new GlobalVoice(rocket, 77L);
                GlobalVoice biological = new GlobalVoice(rocket, 88L);
                Sound previousSplash = sounds.put(OriginalAudio.Cue.SUBMARINE_SURFACE, splash.sound());
                Sound previousBiological = sounds.put(OriginalAudio.Cue.EXPLOSION_MEDIUM,
                        biological.sound());
                try {
                    invoke(app, "confirmTurnAndPreparePlayback");
                    assertEquals("legal source submarine turn", 17, game.getTurn());
                    assertTrue("resolved biological payload",
                            game.getLastTurnCombatEvents().get(0).bioload);

                    CueVisit[] expectedRocket = { new CueVisit(
                            OriginalAudio.Cue.WARROCKET, 461, 577, 1) };
                    for (int tick = 1; tick <= 641; tick++) {
                        rocket.tick = tick;
                        advance(app);
                        rocket.assertVisits(expectedRocket, 1f);
                        splash.assertVisit(tick, 423, -1f);
                        biological.assertVisit(tick, 577, -0.46819255f);
                        if (tick >= 461) {
                            Voice launch = rocket.voices.get(0);
                            assertEquals("One pre-move pan per setStep visit only",
                                    Math.min(tick, 513), launch.mixTick);
                            assertEquals("The previous setStep was the preceding tick",
                                    tick == 461 ? -1 : Math.min(tick, 513) - 1,
                                    launch.previousMixTick);
                            rocket.assertMix(0, tick == 461 ? -0.87f : -0.75f, 1f);
                        }
                    }
                    assertTrue("The city impact starts its global cue before killUnit stops the rocket",
                            biological.startOrder < rocket.voices.get(0).stopOrder);
                    rocket.assertRegistryCleared();
                } finally {
                    restore(sounds, OriginalAudio.Cue.SUBMARINE_SURFACE, previousSplash);
                    restore(sounds, OriginalAudio.Cue.EXPLOSION_MEDIUM, previousBiological);
                }
            } finally {
                if (restoreMuted) audio.toggleSound();
            }
        });
    }

    private static final class GlobalVoice {
        private final SourceBattleAudioProbe trace;
        private final long id;
        private int startTick = -1;
        private int stopTick = -1;
        private int startOrder;
        private float pan;

        GlobalVoice(SourceBattleAudioProbe trace, long id) {
            this.trace = trace;
            this.id = id;
        }

        void assertVisit(int tick, int expectedStart, float expectedPan) {
            assertEquals("Global cue start at source tick " + tick,
                    tick < expectedStart ? -1 : expectedStart, startTick);
            if (tick >= expectedStart) assertEquals(expectedPan, pan, 0.00001f);
            assertEquals("Private global cue cleanup at source tick " + tick,
                    tick < 640 ? -1 : 640, stopTick);
        }

        Sound sound() {
            return (Sound) Proxy.newProxyInstance(Sound.class.getClassLoader(),
                    new Class<?>[] {Sound.class}, (proxy, method, args) -> {
                        if ("play".equals(method.getName())) {
                            assertEquals("One source global voice", -1, startTick);
                            assertEquals("Volume, pitch, pan overload", 3, args.length);
                            assertEquals("Original full gain", 1f, (float) args[0], 0f);
                            assertEquals("Original pitch", 1f, (float) args[1], 0f);
                            pan = (float) args[2];
                            startTick = trace.tick;
                            startOrder = trace.order++;
                            return id;
                        }
                        if ("stop".equals(method.getName())) {
                            assertEquals("Only this private voice can stop", id, (long) args[0]);
                            assertEquals("One cleanup stop", -1, stopTick);
                            stopTick = trace.tick;
                        }
                        if (method.getReturnType() == long.class) return 0L;
                        return null;
                    });
        }
    }

    private static void restore(Map<OriginalAudio.Cue, Sound> sounds,
                                OriginalAudio.Cue cue, Sound original) {
        if (original == null) sounds.remove(cue);
        else sounds.put(cue, original);
    }

    private static Field field(Class<?> owner, String name) throws Exception {
        Field result = owner.getDeclaredField(name);
        result.setAccessible(true);
        return result;
    }

    private static void invoke(WorldDominationGame app, String name) throws Exception {
        Method method = WorldDominationGame.class.getDeclaredMethod(name);
        method.setAccessible(true);
        method.invoke(app);
    }

    private static void advance(WorldDominationGame app) throws Exception {
        Method method = WorldDominationGame.class.getDeclaredMethod("fixedUpdate", float.class);
        method.setAccessible(true);
        method.invoke(app, 1f / 24f);
    }
}
