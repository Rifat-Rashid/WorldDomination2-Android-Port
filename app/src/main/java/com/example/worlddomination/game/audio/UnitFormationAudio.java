package com.example.worlddomination.game.audio;

import java.util.Arrays;

/** Each physical actor retains its own Sound within the private battle host. */
final class UnitFormationAudio implements UnitSoundListener {
    private final OriginalAudio audio;
    private final OriginalAudio.Cue[] cues;
    private final long[] handles;
    private boolean closed;

    UnitFormationAudio(OriginalAudio audio, int actorCount) {
        this.audio = audio;
        cues = new OriginalAudio.Cue[actorCount];
        handles = new long[actorCount];
        Arrays.fill(handles, -1L);
    }

    @Override public boolean isSoundEnabled() {
        return !closed && audio.isSoundEnabled();
    }

    @Override public void start(int actor, OriginalAudio.Cue cue, int plays) {
        if (!isSoundEnabled()) return;
        stop(actor);
        cues[actor] = cue;
        handles[actor] = audio.startUnitVoice(cue, plays);
    }

    @Override public void stop(int actor) {
        if (handles[actor] >= 0L) audio.stop(cues[actor], handles[actor]);
        handles[actor] = -1L;
        cues[actor] = null;
    }

    @Override public void stopLinkage(OriginalAudio.Cue cue) {
        if (!closed) audio.stopUnitLinkage(cue);
    }

    void stopMatchingVoices(OriginalAudio.Cue cue) {
        for (int actor = 0; actor < cues.length; actor++) {
            if (cues[actor] == cue) stop(actor);
        }
    }

    @Override public void pan(int actor, float pan) {
        if (handles[actor] >= 0L) audio.setInstancePan(cues[actor], handles[actor], pan);
    }

    @Override public void volume(int actor, float volume) {
        if (handles[actor] >= 0L) audio.setUnitVolume(cues[actor], handles[actor], volume);
    }

    void close() {
        closed = true;
        for (int actor = 0; actor < handles.length; actor++) stop(actor);
    }
}
