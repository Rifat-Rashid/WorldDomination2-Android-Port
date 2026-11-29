package com.example.worlddomination.game.rendering;

import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.math.Rectangle;
import com.example.worlddomination.game.assets.OriginalFlashAnimationAssets;

import static com.example.worlddomination.game.assets.OriginalFlashAnimationAssets.RIVAL_CONTAMINATION_BADGE_SHAPE_ID;

/** Paints the authored contamination icon inside the phone portrait crop. */
public final class SourceRivalContaminationBadge {
    private static final float PORTRAIT_CROP_WIDTH = 61f;
    private static final float PORTRAIT_CROP_HEIGHT = 65f;
    private static final float ICON_SCALE = 0.5833282470703125f;
    private static final float ICON_OPACITY = 184f / 256f;
    private final TextureRegion croppedIcon = new TextureRegion();

    public void draw(SpriteBatch batch, OriginalFlashAnimationAssets assets, Rectangle card,
                     int playerId, Rectangle strip) {
        TextureRegion icon = assets.getShape(RIVAL_CONTAMINATION_BADGE_SHAPE_ID);
        if (icon == null) return;
        float scale = Math.min((card.width - 10f) / PORTRAIT_CROP_WIDTH,
                (card.height - 6f) / PORTRAIT_CROP_HEIGHT);
        if (scale <= 0f) return;
        float sourceX = (playerId == 1 ? 11.55f : 11.05f)
                + assets.getShapeOriginX(RIVAL_CONTAMINATION_BADGE_SHAPE_ID) * ICON_SCALE;
        float sourceY = 55.75f
                + assets.getShapeOriginY(RIVAL_CONTAMINATION_BADGE_SHAPE_ID) * ICON_SCALE;
        float width = icon.getRegionWidth() * ICON_SCALE * scale;
        float x = card.x + (card.width - PORTRAIT_CROP_WIDTH * scale) / 2f + sourceX * scale;
        float cropBottom = card.y + (card.height - PORTRAIT_CROP_HEIGHT * scale) / 2f;
        if (x < strip.x + strip.width && x + width > strip.x) {
            // In the phone crop the instruction strip overlaps only its last source row.
            cropBottom = Math.max(cropBottom, strip.y + strip.height - scale);
        }
        float sourceHeight = icon.getRegionHeight() * ICON_SCALE;
        float visibleHeight = Math.min(sourceHeight, PORTRAIT_CROP_HEIGHT - sourceY);
        float y = cropBottom + (PORTRAIT_CROP_HEIGHT - sourceY - visibleHeight) * scale;
        croppedIcon.setRegion(icon);
        croppedIcon.setV2(MathUtils.lerp(icon.getV(), icon.getV2(), visibleHeight / sourceHeight));
        float previousColor = batch.getPackedColor();
        batch.setColor(1f, 1f, 1f, ICON_OPACITY);
        batch.draw(croppedIcon, x, y, width, visibleHeight * scale);
        batch.setPackedColor(previousColor);
    }
}
