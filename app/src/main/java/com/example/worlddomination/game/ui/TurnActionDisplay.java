package com.example.worlddomination.game.ui;

import com.example.worlddomination.game.rendering.SourceActionLabelMapping;
import com.example.worlddomination.game.simulation.GameState;
import java.util.List;

/** Source curActionDisplay: one action caption and the nations performing that action. */
public final class TurnActionDisplay {
    private GameState.Action action;
    private int participatingPlayers;
    private int alphaPercent;
    private boolean visible;

    public void reveal(GameState.Action next, List<GameState.ActionBuildingEvent> buildings) {
        if (next == null) return;
        int players = 0;
        for (GameState.ActionBuildingEvent building : buildings) {
            if (building.hasPhysicalSlot() && SourceActionLabelMapping.selectsBuilding(building.frameName, next)) {
                players |= 1 << building.playerId;
            }
        }
        // No source curActionText callback leaves the previous caption alone.
        if (players == 0) return;
        action = next;
        participatingPlayers = players;
        visible = true;
    }

    /** View.fadeClip uses 20 percentage points per source frame and targets 80%. */
    public void tick() {
        alphaPercent = visible ? Math.min(80, alphaPercent + 20) : Math.max(0, alphaPercent - 20);
    }

    public void hide() {
        // curActionText("none") seeks the empty caption before the clip fades out.
        action = null;
        participatingPlayers = 0;
        visible = false;
    }
    public GameState.Action getAction() { return action; }
    public boolean includesPlayer(int playerId) { return (participatingPlayers & (1 << playerId)) != 0; }
    public float getAlpha() { return alphaPercent / 100f; }
    public boolean isAnimating() { return alphaPercent != (visible ? 80 : 0); }
    public void reset() { action = null; participatingPlayers = alphaPercent = 0; visible = false; }
}
