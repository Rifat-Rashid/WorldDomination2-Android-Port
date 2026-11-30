package com.example.worlddomination.game.rendering;

import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.badlogic.gdx.Gdx;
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
import java.util.List;
import java.util.Map;

import static org.junit.Assert.*;

/** Checks the battle's actor voice and impact at the libGDX playback boundary. */
@RunWith(AndroidJUnit4.class)
public final class SourceSuicideAudioInstrumentedTest {
    private static final String SOURCE_ASSET =
            "original/runtime/audio/9_unit_Suicide explode.wav.mp3.gz";
    private static final int FIRST_SCREAM_PAN_TICK = 271;
    private static final int IMPACT_TICK = 300;
    // Original Unit.updatePan trace for the legal seed-zero attack, in Flash pan units.
    private static final int[] SCREAM_MOVE_PANS = {
            -7, -8, -60, -61, -62, -62, -62, -62, -62, -62, -62, -62,
            -61, -60, -60, -59, -58, -57, -57, -56, -55, -54, -54, -53,
            -52, -51, -51, -50, -49
    };

    @Test public void legalSuicideUsesActorScreamAndOriginalImpactAtPreMovePans()
            throws Exception {
        assertScreamAndImpact(246, false);
    }

    @Test public void enablingSourceSoundDuringDisappearanceStartsScreamOnNextRequest()
            throws Exception {
        assertScreamAndImpact(255, true);
    }

    private static void assertScreamAndImpact(int screamStartTick, boolean startWithSoundDisabled)
            throws Exception {
        SourceBattleCleanupInstrumentedTest.runInGame(app -> {
            GameState game = SourceSuicideDepthsInstrumentedTest.gameReadyForAttack();
            field(WorldDominationGame.class, "game").set(app, game);
            BattlefieldCityRenderer cities = (BattlefieldCityRenderer)
                    field(WorldDominationGame.class, "cityRenderer").get(app);
            cities.reset(game);
            ((SourceBattleRecordClock) field(WorldDominationGame.class,
                    "battleRecordClock").get(app)).reset();

            OriginalAudio audio = (OriginalAudio) field(WorldDominationGame.class,
                    "audio").get(app);
            @SuppressWarnings("unchecked")
            Map<OriginalAudio.Cue, Sound> sounds = (Map<OriginalAudio.Cue, Sound>)
                    field(OriginalAudio.class, "sounds").get(audio);
            assertEquals("source cue asset", SOURCE_ASSET,
                    "original/runtime/audio/" + field(OriginalAudio.Cue.class,
                            "compressedAsset").get(OriginalAudio.Cue.SUICIDE_EXPLODE));
            Method internalPath = OriginalAudio.class.getDeclaredMethod("internalPath",
                    OriginalAudio.Cue.class);
            internalPath.setAccessible(true);
            String packagedAsset = (String) internalPath.invoke(null,
                    OriginalAudio.Cue.SUICIDE_EXPLODE);
            assertEquals("build-preprocessed original MP3",
                    "original/runtime/audio/9_unit_Suicide explode.wav.mp3", packagedAsset);
            assertTrue("packaged original suicide impact audio",
                    Gdx.files.internal(packagedAsset).exists());

            boolean originalSoundEnabled = audio.isSoundEnabled();
            boolean originalOutputMuted = audio.isOutputMuted();
            if (originalSoundEnabled == startWithSoundDisabled) audio.toggleSound();
            if (originalOutputMuted) audio.toggleOutputMuted();
            try (SourceBattleAudioProbe probe = new SourceBattleAudioProbe(audio)) {
                probe.instrument(OriginalAudio.Cue.SUICIDE_SCREAM,
                        "7_unit_Suicide scream.wav", false);
                assertPlayback(app, game, audio, sounds, probe, screamStartTick,
                        startWithSoundDisabled);
            } finally {
                if (audio.isSoundEnabled() != originalSoundEnabled) audio.toggleSound();
                if (audio.isOutputMuted() != originalOutputMuted) audio.toggleOutputMuted();
            }
        });
    }

    private static void assertPlayback(WorldDominationGame app, GameState game,
                                       OriginalAudio audio, Map<OriginalAudio.Cue, Sound> sounds,
                                       SourceBattleAudioProbe scream, int screamStartTick,
                                       boolean startWithSoundDisabled) throws Exception {
        final int[] plays = {0};
        final int[] playedAt = {-1};
        final int[] playOrder = {-1};
        final int[] stoppedAt = {-1};
        final int[] argumentCount = {-1};
        final float[] values = {Float.NaN, Float.NaN, Float.NaN};
        Sound probe = (Sound) Proxy.newProxyInstance(Sound.class.getClassLoader(),
                new Class<?>[] {Sound.class}, (proxy, method, args) -> {
                    if ("play".equals(method.getName())) {
                        plays[0]++;
                        playedAt[0] = scream.tick;
                        playOrder[0] = scream.order++;
                        argumentCount[0] = args == null ? 0 : args.length;
                        if (argumentCount[0] == 3) {
                            values[0] = ((Number) args[0]).floatValue();
                            values[1] = ((Number) args[1]).floatValue();
                            values[2] = ((Number) args[2]).floatValue();
                        }
                        return 77L;
                    }
                    if ("stop".equals(method.getName()) && args != null && args.length == 1) {
                        assertEquals(77L, ((Number) args[0]).longValue());
                        assertEquals("impact handle is released only once", -1, stoppedAt[0]);
                        stoppedAt[0] = scream.tick;
                    }
                    if (method.getReturnType() == long.class) return 0L;
                    return null;
                });
        Sound original = sounds.put(OriginalAudio.Cue.SUICIDE_EXPLODE, probe);
        try {
            invoke(app, "confirmTurnAndPreparePlayback");
            assertEquals("legal source attack turn", 4, game.getTurn());
            CueVisit[] expectedScreams = {
                    new CueVisit(OriginalAudio.Cue.SUICIDE_SCREAM,
                            screamStartTick, IMPACT_TICK, 1)
            };
            for (int tick = 1; tick <= 363; tick++) {
                scream.tick = tick;
                if (startWithSoundDisabled && tick == screamStartTick) {
                    assertTrue(audio.toggleSound());
                    assertTrue("enabling sound alone leaves playback to the next source visit",
                            scream.voices.isEmpty());
                }
                advance(app);
                scream.assertVisits(expectedScreams, 1f);
                if (tick >= screamStartTick) assertScreamPan(scream);
                if (tick < IMPACT_TICK) {
                    assertEquals("no suicide impact sound before source tick 300",
                            0, plays[0]);
                } else {
                    assertEquals("one suicide impact sound through source cleanup",
                            1, plays[0]);
                }
                if (tick == IMPACT_TICK) {
                    assertTrue("source impact begins before killUnit stops actor scream",
                            playOrder[0] < scream.voices.get(0).stopOrder);
                    @SuppressWarnings("unchecked")
                    List<FlashSuicideBomberAnimation> animations =
                            (List<FlashSuicideBomberAnimation>) field(
                                    WorldDominationGame.class,
                                    "suicideBomberAnimations").get(app);
                    assertEquals(1, animations.size());
                    FlashSuicideBomberAnimation.Actor explosion =
                            animations.get(0).getActor(2);
                    assertEquals("source pre-move explosion clip X", 206f,
                            explosion.renderX, 0.02f);
                    assertEquals("logical position advanced after killUnit", 209f,
                            explosion.sourceX, 0.02f);
                }
            }
            assertEquals("impact invoked on source tick", IMPACT_TICK, playedAt[0]);
            assertEquals("libGDX volume, pitch, pan overload", 3, argumentCount[0]);
            assertEquals("original default gain", 1f, values[0], 0f);
            assertEquals("private battle releases the impact at handoff", 363, stoppedAt[0]);
            assertEquals("source pitch", 1f, values[1], 0f);
            assertEquals("source getPanBy_x on pre-move X=206", -0.485f,
                    values[2], 0.00001f);
            assertNotEquals("post-move X=209 would use wrong pan", -0.4775f,
                    values[2], 0.00001f);
            scream.assertRegistryCleared();
        } finally {
            if (original == null) sounds.remove(OriginalAudio.Cue.SUICIDE_EXPLODE);
            else sounds.put(OriginalAudio.Cue.SUICIDE_EXPLODE, original);
        }
    }

    private static void assertScreamPan(SourceBattleAudioProbe scream) {
        Voice voice = scream.voices.get(0);
        int tick = scream.tick;
        if (tick < FIRST_SCREAM_PAN_TICK) {
            assertEquals("hidden actor has not updated mixer pan at tick " + tick,
                    -1, voice.mixTick);
            scream.assertMix(0, 0f, 1f);
            return;
        }
        int lastMovingTick = Math.min(tick, IMPACT_TICK - 1);
        assertEquals("last moving mixer update at tick " + tick, lastMovingTick, voice.mixTick);
        assertEquals("one update per moving tick " + tick,
                lastMovingTick == FIRST_SCREAM_PAN_TICK ? -1 : lastMovingTick - 1,
                voice.previousMixTick);
        scream.assertMix(0, SCREAM_MOVE_PANS[lastMovingTick - FIRST_SCREAM_PAN_TICK] / 100f, 1f);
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
