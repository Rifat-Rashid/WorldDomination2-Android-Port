package com.example.worlddomination.game.audio;

import com.example.worlddomination.game.simulation.GameState;
import com.example.worlddomination.game.simulation.SourceCarrierBuildingFrames;

import java.util.List;
import java.util.Objects;

/** Source View.play_AB_selectMC label cue order, independent of physical draw order. */
final class ActionRevealSounds {
    interface CueSink { void play(OriginalAudio.Cue cue); }

    private ActionRevealSounds() { }

    static void play(GameState.Action action, List<GameState.ActionBuildingEvent> buildings,
                     int mediaVariant, CueSink sink) {
        Objects.requireNonNull(action, "action");
        Objects.requireNonNull(sink, "sink");
        Objects.requireNonNull(buildings, "buildings");

        OriginalAudio.Cue general = generalCue(action, mediaVariant);
        if (general != null) sink.play(general);
        if (action != GameState.Action.PREPARED_ATTACK && action != GameState.Action.ATTACK)
            return;

        boolean airfield = false, silo = false, sub = false;
        // Presenter fills each player's highest empty logical index first, then
        // View scans descending keys. Shared physical clips keep both rows.
        for (int player = 4; player >= 0; player--) {
            for (int index = 0; index < buildings.size(); index++) {
                GameState.ActionBuildingEvent building = buildings.get(index);
                if (building.playerId != player) continue;
                String frame = building.frameName;
                if (action == GameState.Action.ATTACK) {
                    if ("hatch".equals(frame)) sink.play(OriginalAudio.Cue.HATCH_REVEAL);
                } else if (SourceCarrierBuildingFrames.AIRFIELD.equals(frame) && !airfield) {
                    sink.play(OriginalAudio.Cue.AIRFIELD_REVEAL);
                    airfield = true;
                } else if (SourceCarrierBuildingFrames.SILO.equals(frame) && !silo) {
                    sink.play(OriginalAudio.Cue.SILO_REVEAL);
                    silo = true;
                } else if (SourceCarrierBuildingFrames.SUBMARINE.equals(frame) && !sub) {
                    sink.play(OriginalAudio.Cue.SUB_REVEAL);
                    sub = true;
                }
                // Source requests building_space_launch_2.wav, which has no linkage.
            }
        }
    }

    private static OriginalAudio.Cue generalCue(GameState.Action action, int mediaVariant) {
        switch (action) {
            case RESOURCES: return OriginalAudio.Cue.RESOURCES_REVEAL;
            case PRODUCTION: return OriginalAudio.Cue.PRODUCTION_REVEAL;
            case RESEARCH: return OriginalAudio.Cue.RESEARCH_REVEAL;
            case PROPAGANDA: return OriginalAudio.Cue.PROPAGANDA_REVEAL;
            case DIPLOMACY: return OriginalAudio.Cue.DIPLOMACY_REVEAL;
            case MASS_MEDIA: return OriginalAudio.massMediaRevealCue(mediaVariant);
            default: return null;
        }
    }
}
