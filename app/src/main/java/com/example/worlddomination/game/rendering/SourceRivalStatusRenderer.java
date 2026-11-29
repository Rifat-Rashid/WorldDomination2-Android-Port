package com.example.worlddomination.game.rendering;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.math.Rectangle;
import com.example.worlddomination.game.assets.OriginalFlashAnimationAssets;

/** Paints the Flash country strip and masked regard fill using the phone HUD crop. */
public final class SourceRivalStatusRenderer {
    private static final int[] STRIP_CROP_X = {2, 3, 2, 1};
    private static final float[] REGARD_CROP_X = {2.65f, 3f, 2.75f, 3f};
    private static final float[] REGARD_ANCHOR_Y = {86.1f, 86.25f, 86.35f, 85.75f};
    private static final float REGARD_MASK_WIDTH = 4.75f * 1.1894683837890625f;
    private static final float REGARD_MASK_HEIGHT = 70f;
    private static final float REGARD_MASK_BELOW_ANCHOR = 0.55f;
    private static final float REGARD_OPACITY = 154f / 256f;
    private final TextureRegion stripCrop = new TextureRegion();

    public void draw(SpriteBatch batch, OriginalFlashAnimationAssets assets, Rectangle card,
                     int playerId, int countryColor, double regard) {
        int slot = playerId - 1;
        float packedColor = batch.getPackedColor();
        TextureRegion strip = assets.getRivalCountryStrip(countryColor);
        if (strip != null) {
            int left = STRIP_CROP_X[slot];
            int visible = Math.min(68, strip.getRegionWidth() - left);
            stripCrop.setRegion(strip, left, 1, visible, 5);
            batch.setColor(Color.WHITE);
            batch.draw(stripCrop, card.x + 7f, card.y + card.height - 4f,
                    (card.width - 14f) * visible / 68f, 2f);
        }

        TextureRegion mask = assets.getRivalRegardMask();
        if (mask != null && regard > 0d) {
            // Original phone crop is 8 by 72 stage pixels, projected into
            // the three-point-wide well on the right side of each card.
            float scaleX = 3f / 8f;
            float scaleY = (card.height - 15f) / 72f;
            float fraction = (float) (Math.min(100d, regard) / 100d);
            float x = card.x + card.width - 7f + REGARD_CROP_X[slot] * scaleX;
            float y = card.y + 7f + (88f - REGARD_ANCHOR_Y[slot]
                    - REGARD_MASK_BELOW_ANCHOR * fraction) * scaleY;
            batch.setColor(1f, 1f, 1f, REGARD_OPACITY);
            batch.draw(mask, x, y, REGARD_MASK_WIDTH * scaleX,
                    REGARD_MASK_HEIGHT * fraction * scaleY);
        }
        batch.setPackedColor(packedColor);
    }
}
