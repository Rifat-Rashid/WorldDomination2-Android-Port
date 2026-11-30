package com.example.worlddomination.game.audio;

/** Unit soundAction and setStep callbacks from the actors in one battle formation. */
public interface UnitSoundListener {
    boolean isSoundEnabled();
    void start(int actor, OriginalAudio.Cue cue, int plays);
    void stop(int actor);
    /** The named AS2 Sound.stop form affects every instance with this exported linkage. */
    void stopLinkage(OriginalAudio.Cue cue);
    void pan(int actor, float pan);
    /** Unit.setStep pans from the displayed X before View writes the new pose. */
    default void panAtSourceX(int actor, double sourceX) {
        long percent = Math.round((sourceX / 8d - 50d) * 2d);
        pan(actor, Math.max(-100, Math.min(100, percent)) / 100f);
    }

    void volume(int actor, float volume);
}
