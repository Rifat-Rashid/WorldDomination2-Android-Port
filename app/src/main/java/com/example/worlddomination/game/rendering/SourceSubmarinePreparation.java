package com.example.worlddomination.game.rendering;

/** The parked hull and independent nested clips at one authored preparation slot. */
public final class SourceSubmarinePreparation {
    private final FlashAnimationTimeline.Layer site;
    private final int playerId;
    private final FlashColorTransform launchedTint;
    private boolean started;
    private int bodyFrameIndex;

    SourceSubmarinePreparation(FlashAnimationTimeline.Layer site, int playerId, int playerColor) {
        this.site = site;
        this.playerId = playerId;
        launchedTint = FlashColorTransform.forPlayerColor(playerColor);
    }

    /** The naked building record plays both children before autoplay for this frame. */
    public void play() {
        started = true;
        if (bodyFrameIndex == 0) bodyFrameIndex = 1;
    }

    /** The hull returns to its first stopped frame without undoing the tint. */
    public void advanceTimelines() {
        if (bodyFrameIndex == 0) return;
        if (++bodyFrameIndex == FlashSubmarineAnimation.SOURCE_FRAME_COUNT) bodyFrameIndex = 0;
    }

    public FlashAnimationTimeline.Layer getSite() { return site; }
    public int getPlayerId() { return playerId; }
    public boolean isStarted() { return started; }
    public int getBodyFrameIndex() { return bodyFrameIndex; }
    public int getTintFrameIndex() {
        return bodyFrameIndex % FlashSubmarineAnimation.TINT_FRAME_COUNT;
    }
    public FlashColorTransform getTint() { return started ? launchedTint : null; }
}
