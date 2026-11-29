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
}
