package com.example.worlddomination.game.ui;

import com.example.worlddomination.game.simulation.GameState;

import java.util.Collections;
import java.util.List;

/** Source tube frames plus a short label fill for the mobile default-open slots. */
public final class ActionSlotAnimation {
    private static final int CLOSED_FRAME = 1;
    public static final int OPEN_FRAME = 10;
    public static final int SET_FRAME = 11;
    public static final int LABEL_FILL_TICKS = 9;
    private final int[] frames = {OPEN_FRAME, OPEN_FRAME};
    private final int[] targets = {OPEN_FRAME, OPEN_FRAME};
    private final int[] labelTicks = new int[2];
    private final GameState.Action[] displayed = new GameState.Action[2];
    private boolean showingMatchResult;

    /** Preview the selected action in the next free slot; accepting still owns the queue. */
    public void synchronize(GameState state, boolean playbackBlocking,
                            boolean confirming, float confirmationSeconds) {
        for (int slot = 0; slot < 2; slot++) {
            GameState.Action queued = state.getQueuedAction(slot);
            GameState.Action next = playbackBlocking ? null : queued;
            int target = queued == null ? OPEN_FRAME : SET_FRAME;
            if (playbackBlocking || (confirming && (slot == 0
                    || confirmationSeconds >= ConfirmTurnAnimation.SECOND_TUBE_DELAY_SECONDS))) {
                target = CLOSED_FRAME;
            } else if (!confirming && queued == null && slot == state.getNextActionSlot()) {
                next = state.getSelectedAction();
            }
            if (next != displayed[slot]) {
                displayed[slot] = next;
                labelTicks[slot] = 0;
            }
            targets[slot] = target;
        }
    }

    public void tick() {
        for (int slot = 0; slot < 2; slot++) {
            frames[slot] += Integer.compare(targets[slot], frames[slot]);
            if (displayed[slot] != null && labelTicks[slot] < LABEL_FILL_TICKS) {
                labelTicks[slot]++;
            }
        }
    }

    /** Victory clears the tubes. Defeat keeps the resolved orders on display. */
    public void showMatchResult(GameState state) {
        if (showingMatchResult) return;
        showingMatchResult = true;
        boolean defeated = state.getMatchStatus() == GameState.MatchStatus.DEFEAT;
        List<GameState.Action> retained = defeated
                ? state.getHuman().getLastTurnActions() : Collections.emptyList();
        for (int slot = 0; slot < frames.length; slot++) {
            frames[slot] = targets[slot] = defeated ? SET_FRAME : CLOSED_FRAME;
            displayed[slot] = slot < retained.size() ? retained.get(slot) : null;
            labelTicks[slot] = displayed[slot] == null ? 0 : LABEL_FILL_TICKS;
        }
    }

    public void reset() {
        showingMatchResult = false;
        for (int slot = 0; slot < 2; slot++) {
            frames[slot] = targets[slot] = OPEN_FRAME;
            displayed[slot] = null;
            labelTicks[slot] = 0;
        }
    }

    public int getFrame(int slot) { return frames[slot]; }
    public GameState.Action getDisplayedAction(int slot) { return displayed[slot]; }
    public float getLabelAlpha(int slot) { return labelTicks[slot] / (float) LABEL_FILL_TICKS
            * Math.min(1f, (frames[slot] - 1) / 9f); }

    public boolean isAnimating() {
        for (int slot = 0; slot < 2; slot++) {
            if (frames[slot] != targets[slot]
                    || (displayed[slot] != null && labelTicks[slot] < LABEL_FILL_TICKS)) {
                return true;
            }
        }
        return false;
    }
}
