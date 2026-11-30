package com.example.worlddomination.game.audio;

/** Unit soundAction and setStep callbacks from one private infantry battle formation. */
public interface InfantrySoundListener {
    boolean isSoundEnabled();
    void start(int actor, OriginalAudio.Cue cue, int plays);
    void stop(int actor);
    void pan(int actor, float pan);
    void volume(int actor, float volume);
}
