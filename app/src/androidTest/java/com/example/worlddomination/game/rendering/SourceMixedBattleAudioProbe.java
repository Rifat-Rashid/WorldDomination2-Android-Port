package com.example.worlddomination.game.rendering;

import com.badlogic.gdx.Audio;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.audio.Music;
import com.badlogic.gdx.audio.Sound;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.utils.JsonValue;
import com.example.worlddomination.game.audio.FiniteRepeatSound;
import com.example.worlddomination.game.audio.OriginalAudio;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/** Records source-linked voices at the actual World audio dispatch boundary. */
final class SourceMixedBattleAudioProbe implements AutoCloseable {
    private static final Map<OriginalAudio.Cue, String> SAMPLES = Map.ofEntries(
            Map.entry(OriginalAudio.Cue.RESOURCES_AMBIENT, "Resources ambient loop.wav"),
            Map.entry(OriginalAudio.Cue.RESOURCES_REVEAL, "building_Resource.wav"),
            Map.entry(OriginalAudio.Cue.PRODUCTION_REVEAL, "building_factory.wav"),
            Map.entry(OriginalAudio.Cue.SILO_REVEAL, "building_silo.wav"),
            Map.entry(OriginalAudio.Cue.AIRFIELD_REVEAL, "building_airfield.wav"),
            Map.entry(OriginalAudio.Cue.FIGHTER_TAKEOFF, "unit_Fightertakeoff.wav"),
            Map.entry(OriginalAudio.Cue.WARROCKET, "unit_Warrocket.wav"),
            Map.entry(OriginalAudio.Cue.SEAL_CHOPPER, "unit_seal chopper.wav"),
            Map.entry(OriginalAudio.Cue.SEAL_RUNNING, "unit_seal running.wav"),
            Map.entry(OriginalAudio.Cue.SEAL_GUN, "unit_seal gun.wav"),
            Map.entry(OriginalAudio.Cue.EXPLOSION_MEDIUM3, "Explode medium 3.wav"),
            Map.entry(OriginalAudio.Cue.EXPLOSION_SMALL3, "Explode small3.wav"));

    private final OriginalAudio audio;
    private final Audio androidAudio;
    private final Map<OriginalAudio.Cue, Sound> sounds;
    private final Map<OriginalAudio.Cue, Sound> originals = new EnumMap<>(OriginalAudio.Cue.class);
    private final Map<Long, String> active = new HashMap<>();
    private final List<Event> events = new ArrayList<>();
    private final boolean restoreDisabled, restoreMuted;
    private long nextHandle;
    int host;

    @SuppressWarnings("unchecked")
    SourceMixedBattleAudioProbe(OriginalAudio audio) throws Exception {
        this.audio = audio;
        androidAudio = Gdx.audio;
        sounds = (Map<OriginalAudio.Cue, Sound>) SourceBattleCleanupInstrumentedTest
                .field(OriginalAudio.class, "sounds").get(audio);
        for (OriginalAudio.Cue cue : SAMPLES.keySet()) {
            String asset = (String) SourceBattleCleanupInstrumentedTest
                    .field(OriginalAudio.Cue.class, "compressedAsset").get(cue);
            assertEquals(SAMPLES.get(cue) + ".mp3.gz", asset.substring(asset.indexOf('_') + 1));
            if (cue != OriginalAudio.Cue.FIGHTER_TAKEOFF) {
                assertNotNull("Preloaded original " + cue, sounds.get(cue));
                assertTrue("Packaged original " + asset, Gdx.files.internal(
                        "original/runtime/audio/" + asset.substring(0, asset.length() - 3)).exists());
            }
        }
        restoreDisabled = !audio.isSoundEnabled();
        restoreMuted = audio.isOutputMuted();
        if (restoreDisabled) audio.toggleSound();
        if (restoreMuted) audio.toggleOutputMuted();
        for (OriginalAudio.Cue cue : SAMPLES.keySet()) {
            if (cue != OriginalAudio.Cue.FIGHTER_TAKEOFF)
                originals.put(cue, sounds.put(cue, sample(SAMPLES.get(cue))));
        }
        Gdx.audio = (Audio) Proxy.newProxyInstance(Audio.class.getClassLoader(),
                new Class<?>[]{Audio.class}, (proxy, method, args) -> {
                    Object result = forward(androidAudio, method, args);
                    if ("newMusic".equals(method.getName())
                            && "66_unit_Fightertakeoff.wav.mp3".equals(((FileHandle) args[0]).name()))
                        return trackTakeoff((Music) result);
                    return result;
                });
    }

    private Sound sample(String linkage) {
        return (Sound) Proxy.newProxyInstance(FiniteRepeatSound.class.getClassLoader(),
                new Class<?>[]{FiniteRepeatSound.class}, (proxy, method, args) -> {
                    switch (method.getName()) {
                        case "play":
                        case "playFinite":
                            assertEquals("Source pitch for " + linkage, 1f, (float) args[1], 0f);
                            return start(linkage, args.length == 4 ? (int) args[3] : 1,
                                    (float) args[0], (float) args[2]);
                        case "loop":
                            throw new AssertionError("Source used finite playback for " + linkage);
                        case "stop":
                            assertTrue("Stop must identify one private " + linkage + " voice",
                                    args != null && args.length == 1);
                            stop(linkage, (long) args[0]);
                            return null;
                        default: return null;
                    }
                });
    }

    private Music trackTakeoff(Music nativeVoice) {
        String name = SAMPLES.get(OriginalAudio.Cue.FIGHTER_TAKEOFF);
        return (Music) Proxy.newProxyInstance(Music.class.getClassLoader(), new Class<?>[]{Music.class},
                new java.lang.reflect.InvocationHandler() {
                    private float volume = 1f, pan;
                    private long handle;

                    @Override public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
                        switch (method.getName()) {
                            case "setPan": pan = (float) args[0]; volume = (float) args[1]; break;
                            case "play": handle = start(name, 1, volume, pan); break;
                            case "stop": stop(name, handle); break;
                            default: break;
                        }
                        // Keep Android's real completion listener and never advance media by host ticks.
                        return forward(nativeVoice, method, args);
                    }
                });
    }

    private static Object forward(Object receiver, Method method, Object[] args) throws Throwable {
        try { return method.invoke(receiver, args); }
        catch (InvocationTargetException failure) { throw failure.getCause(); }
    }

    private long start(String linkage, int plays, float volume, float pan) {
        long handle = ++nextHandle;
        active.put(handle, linkage);
        events.add(new Event(host + " start " + linkage, plays, volume, pan));
        return handle;
    }

    private void stop(String linkage, long handle) {
        assertEquals("Stop owns one previously started voice at host " + host, linkage, active.remove(handle));
        events.add(new Event(host + " stop " + linkage, 0, 0f, 0f));
    }

    void assertMatches(String defense, JsonValue source) {
        List<Event> expected = new ArrayList<>();
        for (JsonValue row : source) {
            JsonValue call = row.get(1);
            String op = call.getString("event");
            expected.add(new Event(row.getInt(0) + " " + op + " " + call.getString("linkage"),
                    call.getInt("loops", 0), call.getFloat("volume", 0f) / 100f,
                    call.getFloat("pan", 0f) / 100f));
        }
        assertEquals(defense + " source start/stop order",
                expected.stream().map(e -> e.label).collect(Collectors.toList()),
                events.stream().map(e -> e.label).collect(Collectors.toList()));
        for (int i = 0; i < expected.size(); i++) {
            Event capture = expected.get(i), actual = events.get(i);
            assertEquals(capture.label + " plays", capture.plays, actual.plays);
            assertEquals(capture.label + " source gain", capture.volume, actual.volume, 0f);
            assertEquals(capture.label + " source start pan", capture.pan, actual.pan, 0.00001f);
        }
        assertTrue("Battle handoff stops every recorded voice", active.isEmpty());
    }

    @Override public void close() {
        Gdx.audio = androidAudio;
        sounds.putAll(originals);
        if (restoreMuted) audio.toggleOutputMuted();
        if (restoreDisabled) audio.toggleSound();
    }

    private static final class Event {
        final String label;
        final int plays;
        final float volume, pan;

        Event(String label, int plays, float volume, float pan) {
            this.label = label;
            this.plays = plays;
            this.volume = volume;
            this.pan = pan;
        }
    }
}
