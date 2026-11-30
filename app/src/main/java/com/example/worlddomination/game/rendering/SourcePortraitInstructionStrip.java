package com.example.worlddomination.game.rendering;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.math.Rectangle;
import com.example.worlddomination.game.assets.OriginalFlashAnimationAssets;

/** Shows the original handset crop beneath the rival portraits. */
public final class SourcePortraitInstructionStrip {
    private static final int CROP_X = 24;
    private static final int CROP_Y = 124;
    private static final int CROP_WIDTH = 360;
    private static final int CROP_HEIGHT = 17;
    private static final float MOOD_SOURCE_X = 210.55f - 207f;
    private static final float MOOD_SOURCE_Y = 96.6f - 95f;
    private static final float STRIP_HEIGHT = 10f;
    private static final float HORIZONTAL_PADDING = 6f;

    private final TextureRegion crop = new TextureRegion();
    private TextureRegion panel;

    public static void layout(Rectangle header, Rectangle strip) {
        float scale = Math.min(STRIP_HEIGHT / CROP_HEIGHT,
                Math.max(0f, header.width - HORIZONTAL_PADDING * 2f) / CROP_WIDTH);
        float width = CROP_WIDTH * scale;
        float height = CROP_HEIGHT * scale;
        strip.set(header.x + (header.width - width) / 2f,
                header.y + 2f + (STRIP_HEIGHT - height) / 2f, width, height);
    }

    public void draw(SpriteBatch batch, OriginalFlashAnimationAssets assets, Rectangle strip) {
        TextureRegion ready = assets.getShape(OriginalFlashAnimationAssets.PORTRAIT_INSTRUCTION_PANEL_SHAPE_ID);
        if (ready == null || strip.width <= 0f) return;
        if (panel != ready) {
            panel = ready;
            crop.setRegion(ready, CROP_X, CROP_Y, CROP_WIDTH, CROP_HEIGHT);
        }
        float previousColor = batch.getPackedColor();
        batch.setColor(Color.WHITE);
        batch.draw(crop, strip.x, strip.y, strip.width, strip.height);
        batch.setPackedColor(previousColor);
    }

    public void drawMood(SpriteBatch batch, OriginalFlashAnimationAssets assets,
                         Rectangle strip, int moodTier) {
        int shape = assets.getRivalMoodTextShape(moodTier);
        TextureRegion text = assets.getShape(shape);
        if (text == null || strip.width <= 0f) return;
        float scale = strip.width / CROP_WIDTH;
        float left = strip.x + (MOOD_SOURCE_X + assets.getShapeOriginX(shape)) * scale;
        float height = text.getRegionHeight() * scale;
        float bottom = strip.y + strip.height
                - (MOOD_SOURCE_Y + assets.getShapeOriginY(shape)) * scale - height;
        float previousColor = batch.getPackedColor();
        batch.setColor(Color.WHITE);
        batch.draw(text, left, bottom, text.getRegionWidth() * scale, height);
        batch.setPackedColor(previousColor);
    }
}
