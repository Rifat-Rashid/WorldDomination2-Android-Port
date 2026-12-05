package com.example.worlddomination.game.ui;

import com.badlogic.gdx.math.Rectangle;

/** Stage coordinates delivered by the source phone HUD to a captured Production slider. */
public final class ProductionPointerLayout {
    private static final int OUTSIDE_STAGE_X = 799;
    private final Patch detail = new Patch(205, 365);
    private final Patch strip = new Patch(207, 360);
    private final Patch logo = new Patch(4, 174);
    private final Patch[] faces = new Patch[4];
    private final Patch[] meters = new Patch[4];

    public ProductionPointerLayout() {
        for (int i = 0; i < faces.length; i++) {
            faces[i] = new Patch(211 + 93 * i, 61);
            meters[i] = new Patch(278 + 93 * i, 8);
        }
    }

    public void update(Rectangle modal, Rectangle logoPanel, Rectangle[] cards, Rectangle portraitStrip) {
        detail.bounds.set(modal);
        strip.bounds.set(portraitStrip);
        logo.fit(logoPanel, 7f, 2f, 102);
        for (int i = 0; i < faces.length; i++) {
            faces[i].fit(cards[i], 5f, 3f, 65);
            RivalPortraitLayout.regardMeterBounds(cards[i], meters[i].bounds);
        }
    }

    public double stageX(float x, float y) {
        // LandscapeUI.stage walks the painted patches in reverse order.
        if (detail.contains(x, y)) return detail.stageX(x);
        if (strip.contains(x, y)) return strip.stageX(x);
        for (int i = faces.length - 1; i >= 0; i--) {
            if (meters[i].contains(x, y)) return meters[i].stageX(x);
            if (faces[i].contains(x, y)) return faces[i].stageX(x);
        }
        if (logo.contains(x, y)) return logo.stageX(x);
        return OUTSIDE_STAGE_X;
    }

    private static final class Patch {
        final Rectangle bounds = new Rectangle();
        final int sourceX;
        final int sourceWidth;

        Patch(int sourceX, int sourceWidth) {
            this.sourceX = sourceX;
            this.sourceWidth = sourceWidth;
        }

        void fit(Rectangle panel, float insetX, float insetY, int sourceHeight) {
            float scale = Math.min((panel.width - 2f * insetX) / sourceWidth,
                    (panel.height - 2f * insetY) / sourceHeight);
            float width = sourceWidth * scale;
            float height = sourceHeight * scale;
            bounds.set(panel.x + (panel.width - width) * .5f,
                    panel.y + (panel.height - height) * .5f, width, height);
        }

        boolean contains(float x, float y) {
            // Pygame Rect includes the left/top edges and excludes right/bottom.
            return x >= bounds.x && x < bounds.x + bounds.width
                    && y > bounds.y && y <= bounds.y + bounds.height;
        }

        double stageX(float x) {
            return sourceX + ((double) x - bounds.x) * sourceWidth / bounds.width;
        }
    }
}
