package com.example.worlddomination.game.ui;

import com.badlogic.gdx.math.Rectangle;

/** The source phone HUD keeps four evenly spaced portrait wells. */
public final class RivalPortraitLayout {
    private RivalPortraitLayout() { }

    public static void setBounds(Rectangle header, Rectangle[] wells) {
        float step = Math.min(84f, (header.width - 16f) / 4f);
        float x = header.x + header.width / 2f - 2f * step;
        float y = header.y + 6f;
        float height = Math.min(51f, header.height - 9f);
        for (int slot = 0; slot < wells.length; slot++) {
            wells[slot].set(x + slot * step, y, step - 3f, height);
        }
    }

    /** Shared drawing and touch bounds of the original meter crop. */
    public static void regardMeterBounds(Rectangle card, Rectangle result) {
        // LandscapeUI.patch fits the 8 x 72 stage crop into a three-point well.
        // Pygame positions the integer target by its center in top-down coordinates.
        int wellHeight = Math.max(1, Math.round(card.height) - 15);
        float scale = Math.min(3f / 8f, wellHeight / 72f);
        int width = Math.max(1, (int) Math.rint(8f * scale));
        int height = Math.max(1, (int) Math.rint(72f * scale));
        float top = card.y + card.height - 8f - wellHeight / 2 + height / 2;
        result.set(card.x + card.width - 6f - width / 2, top - height, width, height);
    }
}
