package com.example.worlddomination.game.ui;

import com.badlogic.gdx.math.Rectangle;
import com.example.worlddomination.game.simulation.GameState;

/** Layout of the original action details and the shared MAP/DETAILS control. */
public final class ActionScreenLayout {
    private static final float BUTTON_WIDTH = 50f;
    private static final float BUTTON_HEIGHT = 22f;
    private static final float INSET = 2f;

    private ActionScreenLayout() { }

    public static boolean opensCenterDialog(GameState.Action action) {
        return action != null && action.isPorted();
    }

    /** Keeps both captions at the original map anchor when it clears the details artwork. */
    public static Rectangle setCenterViewButtonBounds(Rectangle map, Rectangle frame,
                                                       Rectangle dialog, Rectangle output) {
        float top = map.y + map.height - INSET;
        float mapRight = map.x + map.width - INSET;
        float dialogRight = dialog.x + dialog.width + INSET;
        if (mapRight - BUTTON_WIDTH >= dialogRight) {
            return output.set(mapRight - BUTTON_WIDTH, top - BUTTON_HEIGHT, BUTTON_WIDTH, BUTTON_HEIGHT);
        }
        float right = Math.max(frame.x, frame.x + frame.width - INSET);
        float left = Math.min(right, Math.max(dialogRight, right - BUTTON_WIDTH));
        return output.set(left, top - BUTTON_HEIGHT, right - left, BUTTON_HEIGHT);
    }
}
