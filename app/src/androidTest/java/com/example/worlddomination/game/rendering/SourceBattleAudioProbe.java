package com.example.worlddomination.game.rendering;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.audio.Sound;
import com.example.worlddomination.game.audio.FiniteRepeatSound;
import com.example.worlddomination.game.audio.OriginalAudio;
import com.example.worlddomination.game.audio.SoundHandleOwner;
import com.example.worlddomination.platform.audio.SourceAndroidSound;

import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import static org.junit.Assert.*;

/** Records actual battle dispatch, optionally forwarding a sample to Android SoundPool. */
final class SourceBattleAudioProbe implements AutoCloseable {
    private final OriginalAudio audio;
    private final Map<OriginalAudio.Cue, Sound> sounds;
    private final Map<OriginalAudio.Cue, Sound> originals = new EnumMap<>(OriginalAudio.Cue.class);

    @SuppressWarnings("unchecked")
    SourceBattleAudioProbe(OriginalAudio audio) throws Exception {
        this.audio = audio;
        sounds = (Map<OriginalAudio.Cue, Sound>) field(OriginalAudio.class, "sounds").get(audio);
    }

    SourceAndroidSound instrument(OriginalAudio.Cue cue, String sourceName, boolean real)
            throws Exception {
        return instrument(cue, sourceName, real, true);
    }

    void instrumentOneShot(OriginalAudio.Cue cue, String sourceName) throws Exception {
        instrument(cue, sourceName, false, false);
    }

    void instrumentNativeOneShot(OriginalAudio.Cue cue, String sourceName) throws Exception {
        instrument(cue, sourceName, true, false);
    }

    private SourceAndroidSound instrument(OriginalAudio.Cue cue, String sourceName,
                                          boolean real, boolean finite) throws Exception {
        String asset = sourceName + ".mp3";
        assertEquals(asset + ".gz", field(OriginalAudio.Cue.class, "compressedAsset").get(cue));
        assertTrue("Packaged original " + asset,
                Gdx.files.internal("original/runtime/audio/" + asset).exists());
        Sound original = sounds.get(cue);
        assertTrue("Original sample uses SourceAndroidSound: " + cue, original instanceof SourceAndroidSound);
        SourceAndroidSound nativeSound = real ? (SourceAndroidSound) original : null;
        if (nativeSound != null) awaitLoaded(nativeSound, cue);
        originals.put(cue, sounds.put(cue, sample(cue, nativeSound, finite)));
        return nativeSound;
    }

    void assertVisits(CueVisit[] expected, float firstGain) {
        int expectedStarts = 0;
        while (expectedStarts < expected.length && expected[expectedStarts].start <= tick) {
            expectedStarts++;
        }
        assertEquals("Source start count after tick " + tick, expectedStarts, voices.size());
        for (int i = 0; i < voices.size(); i++) {
            Voice voice = voices.get(i);
            CueVisit source = expected[i];
            String at = source.cue + " voice " + i + " at tick " + tick;
            assertEquals(at + " asset", source.cue, voice.cue);
            assertEquals(at + " start visit", source.start, voice.start);
            assertEquals(at + " finite plays", source.plays, voice.plays);
            assertEquals(at + " pitch", 1f, voice.pitch, 0f);
            assertEquals(at + " initial pan", 0f, voice.initialPan, 0f);
            assertEquals(at + " initial gain", i == 0 ? firstGain : 1f, voice.initialVolume, 0f);
            assertEquals(at + " stop visit", tick < source.stop ? -1 : source.stop, voice.stop);
        }
    }

    void assertReplacementOrder(CueVisit[] expected) {
        for (int i = 0; i < expected.length; i++) {
            for (int j = i + 1; j < expected.length; j++) {
                if (expected[i].stop != expected[j].start) continue;
                assertTrue("The old voice stops before its replacement starts",
                        voices.get(i).stopOrder < voices.get(j).startOrder);
            }
        }
    }

    void assertRegistryCleared() throws Exception {
        List<?> formations = (List<?>) field(OriginalAudio.class, "unitFormations").get(audio);
        assertTrue("Battle handoff releases the formation audio owner", formations.isEmpty());
        Object registry = field(OriginalAudio.class, "soundVoices").get(audio);
        for (Object retained : (List<?>) field(registry.getClass(), "voices").get(registry)) {
            Object sample = field(retained.getClass(), "sound").get(retained);
            for (OriginalAudio.Cue cue : originals.keySet()) {
                assertNotSame("Battle handoff unregisters " + cue, sounds.get(cue), sample);
            }
        }
    }

    void assertNativeVoice(SourceAndroidSound sound, int index, int repeats, float pan, float volume)
            throws Exception {
        synchronized (sound) {
            Map<?, ?> retained = (Map<?, ?>) field(SourceAndroidSound.class, "voices").get(sound);
            Object voice = retained.get(voices.get(index).handle);
            assertNotNull("The original sample owns an Android voice", voice);
            assertTrue("Android SoundPool accepted a real stream",
                    field(voice.getClass(), "streamId").getInt(voice) > 0);
            assertEquals("Finite source plays map to native repeats",
                    repeats, field(voice.getClass(), "repeats").getInt(voice));
            assertEquals(pan, field(voice.getClass(), "pan").getFloat(voice), .0001f);
            assertEquals(volume, field(voice.getClass(), "volume").getFloat(voice), .0001f);
        }
    }

    @Override public void close() {
        for (Map.Entry<OriginalAudio.Cue, Sound> original : originals.entrySet()) {
            sounds.put(original.getKey(), original.getValue());
        }
    }

    private static void awaitLoaded(SourceAndroidSound sound, OriginalAudio.Cue cue) throws Exception {
        Field loaded = field(SourceAndroidSound.class, "loaded");
        Field failed = field(SourceAndroidSound.class, "loadFailed");
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (System.nanoTime() < deadline) {
            synchronized (sound) {
                if (loaded.getBoolean(sound)) return;
                assertFalse("Original sample failed to decode: " + cue, failed.getBoolean(sound));
            }
            Thread.sleep(10L);
        }
        fail("Original sample was still loading after 10 seconds: " + cue);
    }

    private static Field field(Class<?> owner, String name) throws Exception {
        return SourceBattleCleanupInstrumentedTest.field(owner, name);
    }

    final List<Voice> voices = new ArrayList<>();
    int tick, order;

    private Sound sample(OriginalAudio.Cue cue, SourceAndroidSound actual, boolean finite) {
        Map<Long, Voice> active = new HashMap<>();
        String start = finite ? "playFinite" : "play";
        return (Sound) Proxy.newProxyInstance(FiniteRepeatSound.class.getClassLoader(),
                new Class<?>[]{FiniteRepeatSound.class, SoundHandleOwner.class},
                (proxy, method, args) -> {
                    String call = method.getName();
                    if (start.equals(call)) {
                        assertEquals("Source playback parameters for " + cue, finite ? 4 : 3, args.length);
                        long id = actual == null ? voices.size() + 1L : (long) method.invoke(actual, args);
                        assertTrue("Accepted source playback for " + cue, id > 0);
                        Voice voice = new Voice(cue, id, tick, order++, args);
                        voices.add(voice);
                        active.put(id, voice);
                        return id;
                    }
                    if ("play".equals(call) || "playFinite".equals(call) || "loop".equals(call)) {
                        throw new AssertionError("Expected " + start + " for " + cue);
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

    static final class CueVisit {
        final OriginalAudio.Cue cue;
        final int start, stop, plays;

        CueVisit(OriginalAudio.Cue cue, int start, int stop, int plays) {
            this.cue = cue;
            this.start = start;
            this.stop = stop;
            this.plays = plays;
        }
    }

    static final class Voice {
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
            plays = args.length == 4 ? (int) args[3] : 1;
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
}
