package com.example.worlddomination.game.rendering;

import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector2;
import com.example.worlddomination.game.ui.BattlefieldCityLayout;

/** The open frame of the authored citizensMovie child, in city-local coordinates. */
final class SourceCityPopulationPopup {
    private static final float OPEN_SCALE = 2f;
    private static final float BACKDROP_Y = 9f;
    // Text 1312 sits at (-0.5, 14.15). Its bounds begin at (-2, -2), and
    // the source renderer paints the visible glyph top 4 px into that field.
    private static final float TEXT_X = -2.5f;
    private static final float TEXT_Y = 16.15f;
    private static final int TEXT_RASTER_SCALE = 4;
    private static final int FIELD_WIDTH = 43 * TEXT_RASTER_SCALE;
    private static final int GLYPH_ADVANCE = 33;
    private static final int GLYPH_HEIGHT = 44;
    private static final int ATLAS_STRIDE = 37;
    private static final int ATLAS_PADDING = 2;

    private final Vector2 backdropTopLeft = new Vector2();
    private int lastPopulation;
    private String digits = "";

    /** The five registered city clips place the same child at different origins. */
    static float placeBackdrop(Vector2 topLeft, Rectangle mapBounds, int cityIndex,
                               String religion, float artworkScale) {
        float x = -37f;
        float y = -48f;
        switch (religion) {
            case "com": x = -39f; y = -53f; break;
            case "bhu": x = -41f; y = -59f; break;
            case "jew": x = -39.5f; y = -55.6f; break;
            case "mus": x = -38.75f; y = -51.5f; break;
            default: break; // Christian, including the default city theme.
        }
        float cityScale = CitySpriteLayout.scale(mapBounds, artworkScale);
        float openScale = cityScale * OPEN_SCALE;
        topLeft.set(BattlefieldCityLayout.x(mapBounds, 0, cityIndex) + x * cityScale,
                BattlefieldCityLayout.y(mapBounds, 0, cityIndex) - y * cityScale
                        - BACKDROP_Y * openScale);
        return openScale;
    }

    static int firstDigitPixel(int count) {
        return FIELD_WIDTH / 2 - (count * GLYPH_ADVANCE + 1) / 2;
    }

    void draw(SpriteBatch batch, Rectangle mapBounds, int cityIndex, String religion,
              float artworkScale, int population, TextureRegion backdrop, Texture digitAtlas) {
        if (population <= 0 || backdrop == null || digitAtlas == null) return;
        if (population != lastPopulation) {
            digits = Integer.toString(population);
            lastPopulation = population;
        }

        float scale = placeBackdrop(backdropTopLeft, mapBounds, cityIndex, religion, artworkScale);
        float packedColor = batch.getPackedColor();
        // The original 1311 child applies 50% alpha to the 1310 shape alone.
        batch.setColor(batch.getColor().r, batch.getColor().g, batch.getColor().b,
                batch.getColor().a * 0.5f);
        float height = backdrop.getRegionHeight() * scale;
        batch.draw(backdrop, backdropTopLeft.x, backdropTopLeft.y - height,
                backdrop.getRegionWidth() * scale, height);
        batch.setPackedColor(packedColor);

        float pixelScale = scale / TEXT_RASTER_SCALE;
        float fieldLeft = backdropTopLeft.x + TEXT_X * scale;
        float textBottom = backdropTopLeft.y - (TEXT_Y - BACKDROP_Y) * scale
                - GLYPH_HEIGHT * pixelScale;
        int digitStart = firstDigitPixel(digits.length());
        for (int index = 0; index < digits.length(); index++, digitStart += GLYPH_ADVANCE) {
            int left = Math.max(digitStart, 0);
            int right = Math.min(digitStart + GLYPH_ADVANCE, FIELD_WIDTH);
            if (right <= left) continue;
            int digit = digits.charAt(index) - '0';
            int sourceX = digit * ATLAS_STRIDE + ATLAS_PADDING + left - digitStart;
            int width = right - left;
            batch.draw(digitAtlas, fieldLeft + left * pixelScale, textBottom,
                    width * pixelScale, GLYPH_HEIGHT * pixelScale,
                    sourceX, ATLAS_PADDING, width, GLYPH_HEIGHT, false, false);
        }
    }
}
