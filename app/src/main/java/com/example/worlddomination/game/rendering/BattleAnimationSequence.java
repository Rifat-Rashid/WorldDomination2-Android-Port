package com.example.worlddomination.game.rendering;

import com.example.worlddomination.game.audio.OriginalAudio;

/** One source-frame-timed Flash animation positioned at a battlefield city. */
public final class BattleAnimationSequence {
    public final int targetPlayerId;
    public final int cityIndex;
    public final FlashAnimationTimeline timeline;
    public final OriginalAudio.Cue audioCue;
    /** True when this effect uses a Flash stage coordinate instead of the city anchor. */
    public final boolean hasSourcePosition;
    /** Source stage x coordinate for an explicitly positioned effect. */
    public final float sourceX;
    /** Source stage y coordinate for an explicitly positioned effect. */
    public final float sourceY;

    /** Independent battle-root artwork uses the moving camera and its own shape registration. */
    private final FlashSatelliteAnimation satelliteOwner;
    private static final int SATELLITE_STOP_FRAME_INDEX = 90;

    private int delayFrames;
    private int currentFrameIndex = -1;
    private boolean started;
    private boolean finished;

    public BattleAnimationSequence(FlashAnimationTimeline timeline, int targetPlayerId,
                                   int cityIndex, int delayFrames,
                                   OriginalAudio.Cue audioCue) {
        this(timeline, targetPlayerId, cityIndex, delayFrames, audioCue,
                Float.NaN, Float.NaN);
    }

    /** Creates an effect at an explicit Flash stage coordinate instead of the city anchor. */
    public BattleAnimationSequence(FlashAnimationTimeline timeline, int targetPlayerId,
                                   int cityIndex, int delayFrames,
                                   OriginalAudio.Cue audioCue, float sourceX, float sourceY) {
        this(timeline, targetPlayerId, cityIndex, delayFrames, audioCue, sourceX, sourceY, null);
    }

    /** The original attaches the satellite impact on frame one during the firing callback. */
    public static BattleAnimationSequence satelliteImpact(FlashAnimationTimeline timeline,
            FlashSatelliteAnimation owner) {
        FlashBattleRoutes.SatelliteStrike route = owner.getRoute();
        BattleAnimationSequence effect = new BattleAnimationSequence(timeline, route.targetPlayerId,
                route.targetCityIndex, 0, null, route.targetCity.x, route.targetCity.y, owner);
        effect.tick();
        return effect;
    }

    private BattleAnimationSequence(FlashAnimationTimeline timeline, int targetPlayerId,
                                    int cityIndex, int delayFrames, OriginalAudio.Cue audioCue,
                                    float sourceX, float sourceY, FlashSatelliteAnimation satelliteOwner) {
        if (timeline == null || targetPlayerId < 0 || targetPlayerId >= 5
                || cityIndex < 0 || cityIndex >= 5 || delayFrames < 0
                || Float.isNaN(sourceX) != Float.isNaN(sourceY)) {
            throw new IllegalArgumentException("Invalid battlefield animation sequence");
        }
        this.timeline = timeline;
        this.targetPlayerId = targetPlayerId;
        this.cityIndex = cityIndex;
        this.delayFrames = delayFrames;
        this.audioCue = audioCue;
        this.hasSourcePosition = !Float.isNaN(sourceX);
        this.satelliteOwner = satelliteOwner;
        this.sourceX = sourceX;
        this.sourceY = sourceY;
    }

    /** Advances one source tick; returns true only on the animation's first tick. */
    public boolean tick() {
        if (finished) {
            return false;
        }
        if (!started) {
            if (delayFrames > 0) {
                delayFrames--;
                return false;
            }
            started = true;
            currentFrameIndex = 0;
            finishIfAtEnd();
            return true;
        }
        if (satelliteOwner != null) {
            if (!satelliteOwner.isClipVisible()) {
                finished = true;
                return false;
            }
            // Frame 91 stops. Presenter.allUnitsDone removes the owner's explosionMC.
            if (currentFrameIndex == SATELLITE_STOP_FRAME_INDEX) return false;
        }
        currentFrameIndex++;
        finishIfAtEnd();
        return false;
    }

    public boolean isBattleRootImpact() {
        return satelliteOwner != null;
    }

    public boolean isStarted() {
        return started;
    }

    public boolean isFinished() {
        return finished;
    }

    public FlashAnimationTimeline.Frame getCurrentFrame() {
        return started && !finished ? timeline.getFrame(currentFrameIndex) : null;
    }

    private void finishIfAtEnd() {
        if (timeline.getFrameCount() == 0 || currentFrameIndex >= timeline.getFrameCount()) {
            finished = true;
            currentFrameIndex = -1;
        }
    }
}
