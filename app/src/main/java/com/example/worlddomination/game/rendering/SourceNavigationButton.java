package com.example.worlddomination.game.rendering;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.math.Rectangle;
import com.example.worlddomination.game.simulation.GameState;
import com.example.worlddomination.game.simulation.GameState.Action;

/** The Flash label plate and lever share one transform inside the phone touch row. */
public final class SourceNavigationButton {
    // The plate and extended lever occupy source x=2..164. The rest is cast shadow.
    private static final float HARDWARE_LEFT = 2f;
    private static final float HARDWARE_WIDTH = 162f;

    private SourceNavigationButton() { }

    public enum State {
        IDLE(new Color(0xaaaaaaff)), SELECTED(Color.BLACK), QUEUED(Color.BLACK), READY(Color.WHITE);

        public final Color ink;
        State(Color ink) { this.ink = ink; }
    }

    public static State state(GameState game, Action action) {
        if (game.getQueuedAction(0) == action || game.getQueuedAction(1) == action) return State.QUEUED;
        if (game.getSelectedAction() == action) return State.SELECTED;
        if (action == Action.PREPARED_ATTACK && game.getPreparedCarrierName(0) != null) return State.READY;
        return State.IDLE;
    }

    /** Fit the visible hardware in the touch row and center the plate vertically. */
    public static float fitFace(Rectangle row, Rectangle face) {
        float width = Math.max(0f, row.width - 6f); // clear the phone scroll thumb
        float scale = Math.min(width / HARDWARE_WIDTH, row.height / 28f);
        face.set(row.x + (width - HARDWARE_WIDTH * scale) / 2f - HARDWARE_LEFT * scale,
                row.y + (row.height - 28f * scale) / 2f,
                135f * scale, 28f * scale);
        return scale;
    }
}
