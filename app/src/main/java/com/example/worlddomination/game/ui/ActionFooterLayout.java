package com.example.worlddomination.game.ui;

import com.badlogic.gdx.math.Rectangle;

/** Source-style Details, Cancel and Accept controls in the message footer. */
public final class ActionFooterLayout {
    public static final int BUTTON_COUNT = 3;
    private static final float HORIZONTAL_INSET = 9f;
    private static final float GAP = 2f;
    private static final float BOTTOM_INSET = 9f;
    private static final float BUTTON_HEIGHT = 22f;
    private static final float MAP_BUTTON_WIDTH = 50f;
    private static final float MAP_BUTTON_INSET = 2f;

    private ActionFooterLayout() { }

    public static Rectangle setMapButtonBounds(Rectangle map, Rectangle output) {
        return output.set(map.x + map.width - MAP_BUTTON_INSET - MAP_BUTTON_WIDTH,
                map.y + map.height - MAP_BUTTON_INSET - BUTTON_HEIGHT, MAP_BUTTON_WIDTH, BUTTON_HEIGHT);
    }

    /** Keeps the MAP control beside the dialog when the narrower terrain fit would cover it. */
    public static Rectangle setActionMapButtonBounds(Rectangle map, Rectangle frame,
                                                      Rectangle dialog, Rectangle output) {
        setMapButtonBounds(map, output);
        float dialogRight = dialog.x + dialog.width + GAP;
        if (output.x >= dialogRight) return output;

        float right = Math.max(frame.x, frame.x + frame.width - MAP_BUTTON_INSET);
        float left = Math.min(right, Math.max(dialogRight, right - MAP_BUTTON_WIDTH));
        return output.set(left, output.y, right - left, output.height);
    }

    public static Rectangle setButtonBounds(Rectangle footer, int buttonIndex,
                                            Rectangle output) {
        if (buttonIndex < 0 || buttonIndex >= BUTTON_COUNT) {
            throw new IndexOutOfBoundsException("Action footer button: " + buttonIndex);
        }
        // LandscapeUI.draw_footer bases the three columns on its inset message well.
        float step = (footer.width - 2f * HORIZONTAL_INSET) / BUTTON_COUNT;
        float width = step - GAP;
        float height = Math.min(BUTTON_HEIGHT,
                Math.max(0f, footer.height - BOTTOM_INSET * 2f));
        float x = footer.x + HORIZONTAL_INSET + buttonIndex * step;
        return output.set(x, footer.y + BOTTOM_INSET, width, height);
    }
}
