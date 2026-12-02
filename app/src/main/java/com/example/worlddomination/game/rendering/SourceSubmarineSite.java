package com.example.worlddomination.game.rendering;

/** The hull and independent nested clips at one authored submarine site. */
public final class SourceSubmarineSite {
    private final FlashAnimationTimeline.Layer site;
    private final int playerId;
    private FlashColorTransform preparationTint;
    private FlashColorTransform tint;
    private boolean started;
    private int bodyFrameIndex;

    SourceSubmarineSite(FlashAnimationTimeline.Layer site, int playerId) {
        this.site = site;
        this.playerId = playerId;
    }

    void bindPreparation(int playerColor) {
        preparationTint = FlashColorTransform.forPlayerColor(playerColor);
    }

    /** A launch recolors the physical clip until its private battle parent is discarded. */
    void retainLaunchTint(FlashColorTransform launchedTint) {
        tint = launchedTint;
    }

    /** The naked building record plays both children before autoplay for this frame. */
    public void play() {
        started = true;
        tint = preparationTint;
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
    public FlashColorTransform getTint() { return tint; }
}
