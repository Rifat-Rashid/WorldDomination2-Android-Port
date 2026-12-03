package com.example.worlddomination.game.rendering;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.math.Rectangle;
import com.example.worlddomination.game.assets.OriginalFlashAnimationAssets;
import com.example.worlddomination.game.ui.RivalPortraitLayout;

/** Paints the Flash country strip, meter backing and masked regard using the phone HUD crop. */
public final class SourceRivalStatusRenderer {
    private static final int[] STRIP_CROP_X = {2, 3, 2, 1};
    private static final float[] REGARD_CROP_X = {2.65f, 3f, 2.75f, 3f};
    private static final float[] REGARD_ANCHOR_Y = {86.1f, 86.25f, 86.35f, 85.75f};
    private static final float REGARD_MASK_WIDTH = 4.75f * 1.1894683837890625f;
    private static final float REGARD_MASK_HEIGHT = 70f;
    private static final float REGARD_MASK_BELOW_ANCHOR = 0.55f;
    private static final float REGARD_OPACITY = 154f / 256f;
    // The source star mask has its own registration and clips to a white
    // rectangle inset by a quarter pixel on its top and bottom edges.
    private static final float[] PULSE_CROP_X = {3.15f, 3.7f, 3.8f, 3.65f};
    private static final float[] PULSE_CROP_TOP = {0.9f, 1.1f, 0.65f, 0.45f};
    private static final float PULSE_EDGE_INSET = .25f;
    private final TextureRegion stripCrop = new TextureRegion();
    private final TextureRegion meterCrop = new TextureRegion();
    private final TextureRegion pulseCrop = new TextureRegion();
    private final Rectangle meter = new Rectangle();

    public void drawBackings(SpriteBatch batch, OriginalFlashAnimationAssets assets, Rectangle[] cards) {
        TextureRegion backing = assets.getShape(OriginalFlashAnimationAssets.PORTRAIT_INSTRUCTION_PANEL_SHAPE_ID);
        if (backing == null) return;
        float packedColor = batch.getPackedColor();
        batch.setColor(Color.WHITE);
        // These four non-overlapping crops share an atlas page.
        for (int slot = 0; slot < cards.length; slot++) {
            RivalPortraitLayout.regardMeterBounds(cards[slot], meter);
            // Phone stage crop (278 + 93 * slot, 16) within the HUD bitmap at (183, -29).
            meterCrop.setRegion(backing, 95 + 93 * slot, 45, 8, 72);
            batch.draw(meterCrop, meter.x, meter.y, meter.width, meter.height);
        }
        batch.setPackedColor(packedColor);
    }

    public void draw(SpriteBatch batch, OriginalFlashAnimationAssets assets, Rectangle card,
                     int playerId, int countryColor, double regard, float pulseOpacity) {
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
        if (mask != null) {
            RivalPortraitLayout.regardMeterBounds(card, meter);
            // The existing meter maps an 8 by 72 stage crop into its well.
            float scaleX = meter.width / 8f;
            float scaleY = meter.height / 72f;
            if (regard > 0d) {
                float fraction = (float) (Math.min(100d, regard) / 100d);
                float x = meter.x + REGARD_CROP_X[slot] * scaleX;
                float y = meter.y + (88f - REGARD_ANCHOR_Y[slot]
                        - REGARD_MASK_BELOW_ANCHOR * fraction) * scaleY;
                batch.setColor(1f, 1f, 1f, REGARD_OPACITY);
                batch.draw(mask, x, y, REGARD_MASK_WIDTH * scaleX,
                        REGARD_MASK_HEIGHT * fraction * scaleY);
            }
            if (pulseOpacity > 0f) {
                float uvInset = (mask.getV2() - mask.getV()) * PULSE_EDGE_INSET / REGARD_MASK_HEIGHT;
                pulseCrop.setTexture(mask.getTexture());
                pulseCrop.setRegion(mask.getU(), mask.getV() + uvInset,
                        mask.getU2(), mask.getV2() - uvInset);
                float x = meter.x + PULSE_CROP_X[slot] * scaleX;
                float y = meter.y + (72f - PULSE_CROP_TOP[slot] - REGARD_MASK_HEIGHT
                        + PULSE_EDGE_INSET) * scaleY;
                batch.setColor(1f, 1f, 1f, pulseOpacity);
                batch.draw(pulseCrop, x, y, mask.getRegionWidth() * scaleX,
                        (REGARD_MASK_HEIGHT - 2f * PULSE_EDGE_INSET) * scaleY);
            }
        }
        batch.setPackedColor(packedColor);
    }
}
