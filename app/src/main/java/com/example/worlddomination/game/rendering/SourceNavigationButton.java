package com.example.worlddomination.game.rendering;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.math.Rectangle;
import com.example.worlddomination.game.simulation.GameState;
import com.example.worlddomination.game.simulation.GameState.Action;

/** The Flash label plate and lever share one transform inside the phone touch row. */
public final class SourceNavigationButton {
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

    /** 170 stage points span the plate and lever. The cast shadow extends past the lever. */
    public static float fitFace(Rectangle row, Rectangle face) {
        float width = Math.max(0f, row.width - 6f); // clear the phone scroll thumb
        float scale = Math.min(width / 170f, row.height / 30f);
        face.set(row.x + (width - 170f * scale) / 2f, row.y + (row.height - 28f * scale) / 2f,
                135f * scale, 28f * scale);
        return scale;
    }
}
