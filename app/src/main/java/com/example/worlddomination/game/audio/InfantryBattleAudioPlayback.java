package com.example.worlddomination.game.audio;

import java.util.Arrays;

/** A transport and its three troops each retain their own source Sound object. */
final class InfantryBattleAudioPlayback implements InfantrySoundListener {
    private final OriginalAudio audio;
    private final OriginalAudio.Cue[] cues = new OriginalAudio.Cue[4];
    private final long[] handles = new long[4];
    private boolean closed;

    InfantryBattleAudioPlayback(OriginalAudio audio) {
        this.audio = audio;
        Arrays.fill(handles, -1L);
    }

    @Override public boolean isSoundEnabled() {
        return !closed && audio.isSoundEnabled();
    }

    @Override public void start(int actor, OriginalAudio.Cue cue, int plays) {
        if (!isSoundEnabled()) return;
        stop(actor);
        cues[actor] = cue;
        handles[actor] = audio.startInfantryVoice(cue, plays);
    }

    @Override public void stop(int actor) {
        if (handles[actor] >= 0L) audio.stop(cues[actor], handles[actor]);
        handles[actor] = -1L;
        cues[actor] = null;
    }

    @Override public void pan(int actor, float pan) {
        if (handles[actor] >= 0L) audio.setInstancePan(cues[actor], handles[actor], pan);
    }

    @Override public void volume(int actor, float volume) {
        if (handles[actor] >= 0L) audio.setInfantryVolume(cues[actor], handles[actor], volume);
    }

    void close() {
        closed = true;
        for (int actor = 0; actor < handles.length; actor++) stop(actor);
    }
}
