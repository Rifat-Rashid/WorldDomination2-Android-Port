package com.example.worlddomination.game.rendering;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.utils.viewport.Viewport;
import com.example.worlddomination.game.WorldDominationGame;
import java.lang.reflect.Field;
import static org.junit.Assert.assertTrue;

/** Presses the authored track at a source position safely inside a slider step. */
final class SourceProductionTrackTouch {
    private static final int[] ROW_X = {213, 213, 330, 447, 447, 213, 213, 213};
    private static final int[] TRACK_Y = {184, 227, 184, 184, 227, 270, 313, 357};
    private static final int[] STEP_X = {2, 15, 25, 35, 45, 53, 62, 72, 82, 92, 105};

    private SourceProductionTrackTouch() { }

    static void tap(WorldDominationGame app, Rectangle modal, int row, int percent) throws Exception {
        if (percent < 0 || percent > 100 || percent % 10 != 0) {
            throw new IllegalArgumentException("Expected a source slider step from 0 to 100");
        }
        // Upper track, above the moving handle, in the stage crop (205,135,365,275).
        int stageX = ROW_X[row] + STEP_X[percent / 10];
        float x = modal.x + (stageX - 205f) * modal.width / 365f;
        float y = modal.y + (410f - TRACK_Y[row]) * modal.height / 275f;
        Field field = WorldDominationGame.class.getDeclaredField("viewport");
        field.setAccessible(true);
        Vector2 screen = ((Viewport) field.get(app)).project(new Vector2(x, y));
        int screenX = Math.round(screen.x);
        int screenY = Gdx.graphics.getHeight() - Math.round(screen.y);
        assertTrue(app.touchDown(screenX, screenY, 0, Input.Buttons.LEFT));
        assertTrue(app.touchUp(screenX, screenY, 0, Input.Buttons.LEFT));
    }
}
