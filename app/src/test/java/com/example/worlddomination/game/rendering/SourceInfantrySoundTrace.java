package com.example.worlddomination.game.rendering;

import com.example.worlddomination.game.audio.UnitSoundListener;
import com.example.worlddomination.game.audio.OriginalAudio;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/** Records actor callbacks in their source visit order before media playback. */
final class SourceInfantrySoundTrace implements UnitSoundListener {
    private final List<String> callbacks = new ArrayList<>();
    private final boolean enabled;
    private int tick;

    SourceInfantrySoundTrace(boolean enabled) {
        this.enabled = enabled;
    }

    void atTick(int tick) {
        this.tick = tick;
    }

    @Override public boolean isSoundEnabled() { return enabled; }

    @Override public void start(int actor, OriginalAudio.Cue cue, int plays) {
        record(actor, "start\t" + cue.name() + "\t" + plays);
    }

    @Override public void stop(int actor) {
        record(actor, "stop");
    }

    @Override public void stopLinkage(OriginalAudio.Cue cue) {
        record(-1, "stopLinkage\t" + cue.name());
    }

    @Override public void pan(int actor, float pan) {
        record(actor, "pan\t" + Math.round(pan * 100f));
    }

    @Override public void volume(int actor, float volume) {
        record(actor, "volume\t" + Math.round(volume * 100f));
    }

    private void record(int actor, String command) {
        callbacks.add(tick + "\t" + actor + "\t" + command);
    }

    void assertSilent() {
        assertTrue("muted playback must issue no sound commands", callbacks.isEmpty());
    }

    void assertMatches(String file) throws IOException {
        InputStream input = getClass().getResourceAsStream("/" + file);
        assertNotNull(file, input);
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(input, StandardCharsets.UTF_8))) {
            int index = 0;
            for (String line; (line = reader.readLine()) != null;) {
                if (line.startsWith("#")) continue;
                assertTrue("missing source callback " + line, index < callbacks.size());
                assertEquals("source callback " + index, line, callbacks.get(index));
                index++;
            }
            assertEquals("unexpected extra source callbacks", index, callbacks.size());
        }
    }
}
