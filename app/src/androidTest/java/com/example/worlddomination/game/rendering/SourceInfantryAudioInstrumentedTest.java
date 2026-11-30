package com.example.worlddomination.game.rendering;

import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.audio.Sound;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.utils.viewport.Viewport;
import com.example.worlddomination.game.WorldDominationGame;
import com.example.worlddomination.game.audio.FiniteRepeatSound;
import com.example.worlddomination.game.audio.OriginalAudio;
import com.example.worlddomination.game.audio.SoundHandleOwner;
import com.example.worlddomination.game.simulation.GameState;
import com.example.worlddomination.game.simulation.ReferenceRandom;
import com.example.worlddomination.platform.audio.SourceAndroidSound;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import static com.example.worlddomination.game.audio.OriginalAudio.Cue.SEAL_CHOPPER;
import static com.example.worlddomination.game.audio.OriginalAudio.Cue.SEAL_GUN;
import static com.example.worlddomination.game.audio.OriginalAudio.Cue.SEAL_RUNNING;
import static com.example.worlddomination.game.audio.OriginalAudio.Cue.SOLDIER_GUN;
import static com.example.worlddomination.game.audio.OriginalAudio.Cue.SOLDIER_MOTORBOAT;
import static com.example.worlddomination.game.audio.OriginalAudio.Cue.SOLDIER_RUNNING;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public final class SourceInfantryAudioInstrumentedTest {
    // The source starts each clip at center and full gain, then updates only that Unit's voice.
    private static final CueVisit[] SOLDIER = {
            new CueVisit(SOLDIER_MOTORBOAT, 158, 216, 999),
            new CueVisit(SOLDIER_RUNNING, 215, 291, 999),
            new CueVisit(SOLDIER_RUNNING, 226, 303, 999),
            new CueVisit(SOLDIER_RUNNING, 237, 288, 999),
            new CueVisit(SOLDIER_GUN, 288, 442, 11),
            new CueVisit(SOLDIER_GUN, 291, 442, 11),
            new CueVisit(SOLDIER_GUN, 303, 442, 11)
    };
    private static final CueVisit[] APACHE = {
            new CueVisit(SEAL_CHOPPER, 234, 292, 999),
            new CueVisit(SEAL_RUNNING, 291, 364, 999),
            new CueVisit(SEAL_CHOPPER, 292, 462, 2),
            new CueVisit(SEAL_RUNNING, 302, 370, 999),
            new CueVisit(SEAL_RUNNING, 313, 354, 999),
            new CueVisit(SEAL_GUN, 354, 525, 5),
            new CueVisit(SEAL_GUN, 364, 525, 5),
            new CueVisit(SEAL_GUN, 370, 525, 5)
    };

    @Test public void legalSoldierBoatAndRifleFollowSourceAudioVisits() throws Exception {
        SourceBattleCleanupInstrumentedTest.runInGame(app -> checkBattle(app, false));
    }

    @Test public void legalApacheAndMarinesFollowSourceAudioVisits() throws Exception {
        SourceBattleCleanupInstrumentedTest.runInGame(app -> checkBattle(app, true));
    }

    private static void checkBattle(WorldDominationGame app, boolean apache) throws Exception {
        GameState game = legalTurn(apache);
        SettingsSaveLoadInstrumentedTest.installMatch(app, game);
        OriginalAudio audio = (OriginalAudio) field(WorldDominationGame.class, "audio").get(app);
        boolean soundWasEnabled = audio.isSoundEnabled();
        boolean wasMuted = audio.isOutputMuted();
        if (!soundWasEnabled) audio.toggleSound();
        if (wasMuted) audio.toggleOutputMuted();
        @SuppressWarnings("unchecked")
        Map<OriginalAudio.Cue, Sound> sounds = (Map<OriginalAudio.Cue, Sound>)
                field(OriginalAudio.class, "sounds").get(audio);
        Map<OriginalAudio.Cue, Sound> originals = new EnumMap<>(OriginalAudio.Cue.class);
        Probe probe = new Probe();
        SourceAndroidSound nativeBoat = null;
        try {
            if (apache) {
                instrument(sounds, originals, probe, SEAL_CHOPPER, "17_unit_seal chopper.wav", false);
                instrument(sounds, originals, probe, SEAL_RUNNING, "15_unit_seal running.wav", false);
                instrument(sounds, originals, probe, SEAL_GUN, "16_unit_seal gun.wav", false);
                muteFromToolbar(app);
                assertTrue("The real toolbar starts this playback output-muted", audio.isOutputMuted());
                assertTrue("Toolbar mute preserves source Sound requests", audio.isSoundEnabled());
            } else {
                nativeBoat = instrument(sounds, originals, probe, SOLDIER_MOTORBOAT,
                        "13_unit_Soldier Motorboat loop.wav", true);
                instrument(sounds, originals, probe, SOLDIER_RUNNING, "12_unit_Soldier running.wav", false);
                instrument(sounds, originals, probe, SOLDIER_GUN, "14_unit_Soldier gun.wav", false);
            }

            Method confirm = WorldDominationGame.class.getDeclaredMethod("confirmTurnAndPreparePlayback");
            confirm.setAccessible(true);
            confirm.invoke(app);
            assertEquals(apache ? 3 : 1, game.getTurn());
            double simulationNext = game.createPresentationRandomCopy().nextDouble();
            ReferenceRandom random = (ReferenceRandom)
                    field(WorldDominationGame.class, "battlePresentationRandom").get(app);
            TurnPlaybackSequence playback = (TurnPlaybackSequence)
                    field(WorldDominationGame.class, "turnPlaybackSequence").get(app);
            Method update = WorldDominationGame.class.getDeclaredMethod("fixedUpdate", float.class);
            update.setAccessible(true);
            CueVisit[] expected = apache ? APACHE : SOLDIER;
            int lastTick = apache ? 525 : 442;
            int expectedStarts = 0;
            for (int tick = 0; tick <= lastTick; tick++) {
                probe.tick = tick;
                if (tick > 0) update.invoke(app, 1f / 24f);
                while (expectedStarts < expected.length && expected[expectedStarts].start == tick) {
                    expectedStarts++;
                }
                assertEquals("Source start count after tick " + tick, expectedStarts, probe.voices.size());
                assertVisits(probe, expected, apache);
                if (apache) assertApacheMix(probe, game, random, audio);
                else assertSoldierMix(probe, nativeBoat);
                if (tick == lastTick - 1) {
                    assertEquals(TurnPlaybackSequence.Phase.CLEANUP_HANDOFF, playback.getPhase());
                }
            }
            assertEquals(TurnPlaybackSequence.Phase.IDLE, playback.getPhase());
            assertEquals("Playback leaves gameplay RNG independent", simulationNext,
                    game.createPresentationRandomCopy().nextDouble(), 0d);
            assertReplacementOrder(probe, expected, lastTick);
            List<?> formations = (List<?>) field(OriginalAudio.class, "infantryFormations").get(audio);
            assertTrue("Battle handoff releases the formation audio owner", formations.isEmpty());
            Object registry = field(OriginalAudio.class, "soundVoices").get(audio);
            for (Object retained : (List<?>) field(registry.getClass(), "voices").get(registry)) {
                Object sample = field(retained.getClass(), "sound").get(retained);
                for (OriginalAudio.Cue cue : originals.keySet()) {
                    assertNotSame("Battle handoff unregisters " + cue, sounds.get(cue), sample);
                }
            }
            boolean muteAfterBattle = audio.isOutputMuted();
            assertEquals(!muteAfterBattle, audio.toggleOutputMuted());
            assertEquals(muteAfterBattle, audio.toggleOutputMuted());
            if (nativeBoat != null) {
                assertFalse("The real motorboat handle was removed at unload",
                        nativeBoat.isVoiceRetained(probe.voices.get(0).handle));
            }
        } finally {
            for (Map.Entry<OriginalAudio.Cue, Sound> original : originals.entrySet()) {
                sounds.put(original.getKey(), original.getValue());
            }
            if (audio.isSoundEnabled() != soundWasEnabled) audio.toggleSound();
            if (audio.isOutputMuted() != wasMuted) audio.toggleOutputMuted();
        }
    }

    private static void assertVisits(Probe probe, CueVisit[] expected, boolean apache) {
        for (int i = 0; i < probe.voices.size(); i++) {
            Voice voice = probe.voices.get(i);
            CueVisit source = expected[i];
            String at = source.cue + " voice " + i + " at tick " + probe.tick;
            assertEquals(at + " asset", source.cue, voice.cue);
            assertEquals(at + " start visit", source.start, voice.start);
            assertEquals(at + " finite plays", source.plays, voice.plays);
            assertEquals(at + " pitch", 1f, voice.pitch, 0f);
            assertEquals(at + " initial pan", 0f, voice.initialPan, 0f);
            assertEquals(at + " initial gain", apache && i == 0 ? 0f : 1f, voice.initialVolume, 0f);
            assertEquals(at + " stop visit", probe.tick < source.stop ? -1 : source.stop, voice.stop);
        }
    }

    private static void assertReplacementOrder(Probe probe, CueVisit[] expected, int lastTick) {
        for (int i = 0; i < expected.length; i++) {
            for (int j = i + 1; j < expected.length; j++) {
                if (expected[i].stop != expected[j].start || expected[i].stop == lastTick) continue;
                assertTrue("The old voice stops before its replacement starts",
                        probe.voices.get(i).stopOrder < probe.voices.get(j).startOrder);
            }
        }
    }

    private static void assertSoldierMix(Probe probe, SourceAndroidSound nativeBoat) throws Exception {
        switch (probe.tick) {
            case 158:
                probe.assertMix(0, .03f, 1f);
                assertNativeMotorboat(nativeBoat, probe.voices.get(0).handle);
                break;
            case 159: probe.assertMix(0, .02f, 1f); break;
            case 215:
                probe.assertMix(0, -.54f, 1f);
                probe.assertMix(1, 0f, 1f);
                break;
            case 216: probe.assertMix(1, -.59f, 1f); break;
            case 227: probe.assertMix(2, -.59f, 1f); break;
            case 238: probe.assertMix(3, -.59f, 1f); break;
            case 288: probe.assertMix(4, -.87f, 1f); break;
            case 291: probe.assertMix(5, -1f, 1f); break;
            case 303: probe.assertMix(6, -1f, 1f); break;
            case 441:
                probe.assertMix(4, -.87f, 1f);
                probe.assertMix(5, -1f, 1f);
                probe.assertMix(6, -1f, 1f);
                break;
            default: break;
        }
    }

    private static void assertApacheMix(Probe probe, GameState game, ReferenceRandom random,
            OriginalAudio audio) {
        switch (probe.tick) {
            case 153:
                assertEquals(.30190311621935595, random.copy().nextDouble(), 0d);
                break;
            case 154:
                assertEquals("Output mute preserves the source Mass Media choice draw",
                        .7347509912186152, random.copy().nextDouble(), 0d);
                break;
            case 234:
                probe.assertMix(0, -.01f, 0f);
                toggleMutePreservingRandom(audio, game, random, false);
                probe.assertMix(0, -.01f, 1f);
                break;
            case 291: probe.assertMix(1, 0f, 1f); break;
            case 292:
                probe.assertMix(1, -.55f, 1f);
                probe.assertMix(2, 0f, 1f);
                break;
            case 303: probe.assertMix(3, -.55f, 1f); break;
            case 314: probe.assertMix(4, -.60f, 1f); break;
            case 334: probe.assertMix(2, 0f, 1f); break;
            case 335: probe.assertMix(2, -.47f, 1f); break;
            case 336:
                probe.assertMix(2, -.49f, .98f);
                Voice outbound = probe.voices.get(2);
                assertEquals("The fade writes before the new pan on the same visit", 336, outbound.previousMixTick);
                assertEquals(-.47f, outbound.previousPan, .0001f);
                assertEquals(.98f, outbound.previousVolume, .0001f);
                toggleMutePreservingRandom(audio, game, random, true);
                probe.assertMix(2, -.49f, 0f);
                break;
            case 337:
                probe.assertMix(2, -.50f, 0f);
                toggleMutePreservingRandom(audio, game, random, false);
                probe.assertMix(2, -.50f, .96f);
                break;
            case 354:
                probe.assertMix(2, -.76f, .62f);
                probe.assertMix(5, -.88f, 1f);
                break;
            case 364: probe.assertMix(6, -1f, 1f); break;
            case 370: probe.assertMix(7, -1f, 1f); break;
            case 384: probe.assertMix(2, -1f, .02f); break;
            case 385:
            case 461:
                probe.assertMix(2, -1f, 0f);
                break;
            case 524:
                probe.assertMix(5, -.88f, 1f);
                probe.assertMix(6, -1f, 1f);
                probe.assertMix(7, -1f, 1f);
                break;
            default: break;
        }
    }

    private static void toggleMutePreservingRandom(OriginalAudio audio, GameState game,
            ReferenceRandom random, boolean muted) {
        double nextCanonical = game.createPresentationRandomCopy().nextDouble();
        double nextPrivate = random.copy().nextDouble();
        assertEquals(muted, audio.toggleOutputMuted());
        assertTrue("Output mute keeps the source sound option enabled", audio.isSoundEnabled());
        assertEquals(nextCanonical, game.createPresentationRandomCopy().nextDouble(), 0d);
        assertEquals(nextPrivate, random.copy().nextDouble(), 0d);
    }

    private static GameState legalTurn(boolean apache) throws Exception {
        Method setup = apache
                ? ApacheTurnPlaybackInstrumentedTest.class.getDeclaredMethod("prepareThirdTurn", int.class)
                : SourceInfantryDepthsInstrumentedTest.class.getDeclaredMethod(
                        "legalBattle", int.class, int.class, int.class);
        setup.setAccessible(true);
        return (GameState) (apache ? setup.invoke(null, 0) : setup.invoke(null, 2, 1, 0));
    }

    private static void muteFromToolbar(WorldDominationGame app) throws Exception {
        field(WorldDominationGame.class, "skipNextFrameDelta").setBoolean(app, true);
        app.render();
        Rectangle button = (Rectangle) field(WorldDominationGame.class, "muteButton").get(app);
        Viewport viewport = (Viewport) field(WorldDominationGame.class, "viewport").get(app);
        Vector2 point = viewport.project(new Vector2(button.x + button.width / 2f,
                button.y + button.height / 2f));
        int x = Math.round(point.x);
        int y = Gdx.graphics.getHeight() - Math.round(point.y);
        app.touchDown(x, y, 0, 0);
        app.touchUp(x, y, 0, 0);
    }

    private static SourceAndroidSound instrument(Map<OriginalAudio.Cue, Sound> sounds,
            Map<OriginalAudio.Cue, Sound> originals, Probe probe, OriginalAudio.Cue cue,
            String sourceName, boolean real) throws Exception {
        String asset = sourceName + ".mp3";
        assertEquals(asset + ".gz", field(OriginalAudio.Cue.class, "compressedAsset").get(cue));
        assertTrue("Packaged original " + asset, Gdx.files.internal("original/runtime/audio/" + asset).exists());
        Sound original = sounds.get(cue);
        assertTrue("Original sample uses SourceAndroidSound: " + cue, original instanceof SourceAndroidSound);
        SourceAndroidSound nativeSound = real ? (SourceAndroidSound) original : null;
        if (nativeSound != null) awaitLoaded(nativeSound);
        originals.put(cue, sounds.put(cue, probe.sample(cue, nativeSound)));
        return nativeSound;
    }

    private static void awaitLoaded(SourceAndroidSound sound) throws Exception {
        Field loaded = field(SourceAndroidSound.class, "loaded");
        Field failed = field(SourceAndroidSound.class, "loadFailed");
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (System.nanoTime() < deadline) {
            synchronized (sound) {
                if (loaded.getBoolean(sound)) return;
                assertFalse("Original motorboat MP3 failed to decode", failed.getBoolean(sound));
            }
            Thread.sleep(10L);
        }
        fail("Original motorboat MP3 was still loading after 10 seconds");
    }

    private static void assertNativeMotorboat(SourceAndroidSound sound, long id) throws Exception {
        synchronized (sound) {
            Map<?, ?> voices = (Map<?, ?>) field(SourceAndroidSound.class, "voices").get(sound);
            Object voice = voices.get(id);
            assertNotNull("Motorboat owns an Android voice", voice);
            assertTrue("Android SoundPool accepted a real stream",
                    field(voice.getClass(), "streamId").getInt(voice) > 0);
            assertEquals("999 source plays map to 998 native repeats",
                    998, field(voice.getClass(), "repeats").getInt(voice));
            assertEquals(.03f, field(voice.getClass(), "pan").getFloat(voice), .0001f);
            assertEquals(1f, field(voice.getClass(), "volume").getFloat(voice), 0f);
        }
    }

    private static Field field(Class<?> owner, String name) throws Exception {
        return SourceBattleCleanupInstrumentedTest.field(owner, name);
    }

    private static final class CueVisit {
        final OriginalAudio.Cue cue;
        final int start, stop, plays;

        CueVisit(OriginalAudio.Cue cue, int start, int stop, int plays) {
            this.cue = cue;
            this.start = start;
            this.stop = stop;
            this.plays = plays;
        }
    }

    private static final class Voice {
        final OriginalAudio.Cue cue;
        final int start, plays, startOrder;
        final long handle;
        final float initialVolume, initialPan, pitch;
        float volume, pan;
        float previousVolume, previousPan;
        int mixTick = -1;
        int previousMixTick = -1;
        int stop = -1;
        int stopOrder = -1;

        Voice(OriginalAudio.Cue cue, long handle, int tick, int order, Object[] args) {
            this.cue = cue;
            this.handle = handle;
            start = tick;
            startOrder = order;
            volume = initialVolume = (float) args[0];
            pitch = (float) args[1];
            pan = initialPan = (float) args[2];
            plays = (int) args[3];
        }

        void setMix(int tick, float nextPan, float nextVolume) {
            previousPan = pan;
            previousVolume = volume;
            previousMixTick = mixTick;
            mixTick = tick;
            pan = nextPan;
            volume = nextVolume;
        }
    }

    private static final class Probe {
        final List<Voice> voices = new ArrayList<>();
        int tick, order;

        Sound sample(OriginalAudio.Cue cue, SourceAndroidSound actual) {
            Map<Long, Voice> active = new HashMap<>();
            return (Sound) Proxy.newProxyInstance(FiniteRepeatSound.class.getClassLoader(),
                    new Class<?>[]{FiniteRepeatSound.class, SoundHandleOwner.class},
                    (proxy, method, args) -> {
                        String call = method.getName();
                        if ("playFinite".equals(call)) {
                            long id = actual == null ? voices.size() + 1L : (long) method.invoke(actual, args);
                            assertTrue("Accepted finite playback for " + cue, id > 0);
                            Voice voice = new Voice(cue, id, tick, order++, args);
                            voices.add(voice);
                            active.put(id, voice);
                            return id;
                        }
                        if ("play".equals(call) || "loop".equals(call)) {
                            throw new AssertionError("Expected original finite playback for " + cue);
                        }
                        if ("isVoiceRetained".equals(call)) return active.containsKey((long) args[0]);
                        if ("stop".equals(call) || "setPan".equals(call) || "setVolume".equals(call)) {
                            assertTrue("Operate on one voice of " + cue, args != null && args.length > 0);
                            long id = (long) args[0];
                            Voice voice = active.get(id);
                            assertNotNull("A stopped or unknown voice received " + call + ": " + cue, voice);
                            if ("stop".equals(call)) {
                                active.remove(id);
                                voice.stop = tick;
                                voice.stopOrder = order++;
                            } else if ("setPan".equals(call)) {
                                voice.setMix(tick, (float) args[1], (float) args[2]);
                            } else {
                                voice.setMix(tick, voice.pan, (float) args[1]);
                            }
                        }
                        return actual == null ? null : method.invoke(actual, args);
                    });
        }

        void assertMix(int index, float pan, float volume) {
            Voice voice = voices.get(index);
            assertEquals("Voice " + index + " source pan at tick " + tick, pan, voice.pan, .0001f);
            assertEquals("Voice " + index + " source gain at tick " + tick, volume, voice.volume, .0001f);
        }
    }
}
