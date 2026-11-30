package com.example.worlddomination.game.rendering;

/** A source-tick playback of the original submarine hull and player-tinted wake clips. */
public final class FlashSubmarineAnimation {
    public static final int SOURCE_FRAME_COUNT = 66;
    public static final int TINT_FRAME_COUNT = 65;
    /** View.submarineSequence releases one queued hull clip every 8,000 ms at 24 Hz. */
    public static final int SOURCE_SEQUENCE_INTERVAL_TICKS = 8 * 24;

    private final FlashBattleRoutes.RocketStrike route;
    private final FlashColorTransform tint;
    private int delayTicks;
    private int sourceFrameIndex = -1;
    private boolean started;
    private boolean finished;
    private boolean surfaceCuePending;

    /** Converts the source's one-based 8-second interval into the first 24 Hz tick. */
    public static int delayForSequenceIndex(int oneBasedSequenceIndex) {
        if (oneBasedSequenceIndex < 1) {
            throw new IllegalArgumentException("Submarine sequence index must be positive");
        }
        return oneBasedSequenceIndex * SOURCE_SEQUENCE_INTERVAL_TICKS - 1;
    }

    public FlashSubmarineAnimation(FlashBattleRoutes.RocketStrike route,
                                   int playerColor, int delayTicks) {
        if (route == null || !route.submarineLaunch || delayTicks < 0) {
            throw new IllegalArgumentException("A submarine route and non-negative delay are required");
        }
        this.route = route;
        tint = FlashColorTransform.forPlayerColor(playerColor);
        this.delayTicks = delayTicks;
    }

    /** Advances one original 24 Hz frame and reports whether the movie clip began. */
    public boolean tick() {
        if (finished) {
            return false;
        }
        if (delayTicks > 0) {
            delayTicks--;
            return false;
        }
        if (!started) {
            started = true;
            sourceFrameIndex = 0;
            surfaceCuePending = true;
            return true;
        }
        sourceFrameIndex++;
        if (sourceFrameIndex >= SOURCE_FRAME_COUNT) {
            sourceFrameIndex = -1;
            finished = true;
        }
        return false;
    }

    public boolean takeSurfaceCue() {
        boolean pending = surfaceCuePending;
        surfaceCuePending = false;
        return pending;
    }

    public boolean isStarted() {
        return started;
    }

    public boolean isFinished() {
        return finished;
    }

    public int getSourceFrameIndex() {
        return sourceFrameIndex;
    }

    public FlashBattleRoutes.RocketStrike getRoute() {
        return route;
    }

    public FlashColorTransform getTint() {
        return tint;
    }

    /** View passes the nested tint's local X (-6.15), which clips to full left. */
    public float getSurfaceSoundPan() {
        return -1f;
    }
}
