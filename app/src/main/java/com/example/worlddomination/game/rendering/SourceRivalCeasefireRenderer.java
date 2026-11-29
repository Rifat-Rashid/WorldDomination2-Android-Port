package com.example.worlddomination.game.rendering;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.math.Rectangle;
import com.example.worlddomination.game.assets.OriginalFlashAnimationAssets;
import com.example.worlddomination.game.simulation.GameState;

import static com.example.worlddomination.game.assets.OriginalFlashAnimationAssets.RIVAL_CEASEFIRE_BADGE_SHAPE_ID;

/** Draws the source ceasefire movie clips over the phone HUD portrait crop. */
public final class SourceRivalCeasefireRenderer {
    private static final float CROP_WIDTH = 61f;
    private static final float CROP_HEIGHT = 65f;
    private static final float PEER_BADGE_SCALE = 0.5910797119140625f;
    private static final float PEER_BADGE_SPACING = 20.75f;
    private static final Color[] BADGE_COLORS = new Color[5];

    static {
        for (int color = 1; color <= BADGE_COLORS.length; color++) {
            FlashColorTransform tint = FlashColorTransform.forPlayerColor(color);
            // The vector is white, so the transformed channels are constant across the path.
            BADGE_COLORS[color - 1] = new Color(tint.redMultiplier + tint.redAdd,
                    tint.greenMultiplier + tint.greenAdd, tint.blueMultiplier + tint.blueAdd,
                    tint.alphaMultiplier + tint.alphaAdd);
        }
    }

    private final TextureRegion clippedBadge = new TextureRegion();

    public void draw(SpriteBatch batch, OriginalFlashAnimationAssets assets, GameState game,
                     Rectangle[] cards, int[] playerIds, Rectangle strip) {
        TextureRegion badge = assets.getShape(RIVAL_CEASEFIRE_BADGE_SHAPE_ID);
        if (badge == null) return;
        float registrationX = assets.getShapeOriginX(RIVAL_CEASEFIRE_BADGE_SHAPE_ID);
        float registrationY = assets.getShapeOriginY(RIVAL_CEASEFIRE_BADGE_SHAPE_ID);
        float packedColor = batch.getPackedColor();
        GameState.PlayerState human = game.getHuman();
        for (int slot = 0; slot < cards.length; slot++) {
            int playerId = playerIds[slot];
            if (playerId <= 0) continue;
            Rectangle card = cards[slot];
            float scale = Math.min((card.width - 10f) / CROP_WIDTH,
                    (card.height - 6f) / CROP_HEIGHT);
            if (scale <= 0f) continue;
            float cropLeft = card.x + (card.width - CROP_WIDTH * scale) / 2f;
            float cropBottom = card.y + (card.height - CROP_HEIGHT * scale) / 2f;
            // The first Flash leader clip is placed half a stage pixel farther right.
            float firstCardOffset = playerId == 1 ? .5f : 0f;
            GameState.PlayerState rival = game.getPlayerState(playerId);
            int peerBadge = 0;
            for (int peerId = 1; peerId <= 4 && peerBadge < 3; peerId++) {
                if (!rival.hasCeasefireWith(peerId)) continue;
                int peerColor = game.getPlayerState(peerId).getPlayerColor();
                drawBadge(batch, badge, peerColor, cropLeft, cropBottom, scale,
                        2.75f + firstCardOffset + PEER_BADGE_SPACING * peerBadge
                                + registrationX * PEER_BADGE_SCALE,
                        4.35f + registrationY * PEER_BADGE_SCALE, PEER_BADGE_SCALE);
                peerBadge++;
            }
            if (human.hasCeasefireWith(playerId)) {
                float sourceX = 38.7f + firstCardOffset + registrationX;
                float badgeLeft = cropLeft + sourceX * scale;
                float badgeRight = badgeLeft + badge.getRegionWidth() * scale;
                float badgeBottom = cropBottom;
                if (badgeLeft < strip.x + strip.width && badgeRight > strip.x) {
                    // The source strip overlaps one pixel of the portrait crop.
                    badgeBottom = Math.max(cropBottom, strip.y + strip.height - scale);
                }
                drawBadge(batch, badge, human.getPlayerColor(), cropLeft, badgeBottom, scale,
                        sourceX, 45.85f + registrationY, 1f);
            }
        }
        batch.setPackedColor(packedColor);
    }

    private void drawBadge(SpriteBatch batch, TextureRegion badge, int countryColor,
                           float cropLeft, float cropBottom, float cropScale,
                           float sourceX, float sourceY, float badgeScale) {
        if (countryColor < 1 || countryColor > BADGE_COLORS.length) return;
        float sourceHeight = badge.getRegionHeight() * badgeScale;
        float visibleHeight = Math.min(sourceHeight, CROP_HEIGHT - sourceY);
        clippedBadge.setRegion(badge);
        clippedBadge.setV2(MathUtils.lerp(badge.getV(), badge.getV2(), visibleHeight / sourceHeight));
        batch.setColor(BADGE_COLORS[countryColor - 1]);
        batch.draw(clippedBadge, cropLeft + sourceX * cropScale,
                cropBottom + (CROP_HEIGHT - sourceY - visibleHeight) * cropScale,
                badge.getRegionWidth() * badgeScale * cropScale, visibleHeight * cropScale);
    }
}
