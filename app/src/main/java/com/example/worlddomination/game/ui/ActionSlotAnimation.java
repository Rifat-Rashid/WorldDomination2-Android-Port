package com.example.worlddomination.game.ui;

import com.example.worlddomination.game.simulation.GameState;

import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;

/** Source tube frames plus a short label fill for the mobile default-open slots. */
public final class ActionSlotAnimation {
    public enum FrameCue { OPEN, CLOSE }

    private static final int CLOSED_FRAME = 1;
    private static final int OPEN_CUE_FRAME = 2;
    private static final int CLOSE_CUE_FRAME = 9;
    public static final int OPEN_FRAME = 10;
    public static final int SET_FRAME = 11;
    public static final int LABEL_FILL_TICKS = 9;
    private final int[] frames = {OPEN_FRAME, OPEN_FRAME};
    private final int[] targets = {OPEN_FRAME, OPEN_FRAME};
    private final int[] labelTicks = new int[2];
    private final boolean[] returningFromPlayback = new boolean[2];
    private final GameState.Action[] displayed = new GameState.Action[2];
    private final Consumer<FrameCue> onFrameCue;
    private boolean showingMatchResult;

    public ActionSlotAnimation() {
        this(cue -> {});
    }

    public ActionSlotAnimation(Consumer<FrameCue> onFrameCue) {
        this.onFrameCue = onFrameCue;
    }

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
            if (returningFromPlayback[slot]) {
                if (next == null && !playbackBlocking && !confirming) continue;
                returningFromPlayback[slot] = false;
                displayed[slot] = null;
                labelTicks[slot] = 0;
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
            if (returningFromPlayback[slot] && frames[slot] == CLOSED_FRAME) {
                // After the authored close, idle Android tubes are ready and open.
                returningFromPlayback[slot] = false;
                frames[slot] = targets[slot] = OPEN_FRAME;
                displayed[slot] = null;
                labelTicks[slot] = 0;
                continue;
            }
            int direction = Integer.compare(targets[slot], frames[slot]);
            frames[slot] += direction;
            // Btn_tube's onEnterFrame plays these cues only on the respective crossing.
            // The explicit Android pre-turn close has already played its cues.
            if (!returningFromPlayback[slot]) {
                if (direction > 0 && frames[slot] == OPEN_CUE_FRAME) onFrameCue.accept(FrameCue.OPEN);
                if (direction < 0 && frames[slot] == CLOSE_CUE_FRAME) onFrameCue.accept(FrameCue.CLOSE);
            }
            if (displayed[slot] != null && labelTicks[slot] < LABEL_FILL_TICKS) {
                labelTicks[slot]++;
            }
        }
    }

    /** The phone paints the committed canonical tubes while the private host runs. */
    public void showPlaybackOrders(GameState state) {
        showResolvedOrders(state.getHuman().getLastTurnActions(), SET_FRAME);
    }

    public void beginPlaybackReturn() {
        for (int slot = 0; slot < frames.length; slot++) {
            targets[slot] = CLOSED_FRAME;
            returningFromPlayback[slot] = true;
        }
    }

    /** Victory clears the tubes. Defeat keeps the resolved orders on display. */
    public void showMatchResult(GameState state) {
        if (showingMatchResult) return;
        showingMatchResult = true;
        boolean defeated = state.getMatchStatus() == GameState.MatchStatus.DEFEAT;
        showResolvedOrders(defeated ? state.getHuman().getLastTurnActions() : Collections.emptyList(),
                defeated ? SET_FRAME : CLOSED_FRAME);
    }

    private void showResolvedOrders(List<GameState.Action> retained, int frame) {
        for (int slot = 0; slot < frames.length; slot++) {
            frames[slot] = targets[slot] = frame;
            returningFromPlayback[slot] = false;
            displayed[slot] = slot < retained.size() ? retained.get(slot) : null;
            labelTicks[slot] = displayed[slot] == null ? 0 : LABEL_FILL_TICKS;
        }
    }

    public void reset() {
        showingMatchResult = false;
        for (int slot = 0; slot < 2; slot++) {
            frames[slot] = targets[slot] = OPEN_FRAME;
            returningFromPlayback[slot] = false;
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
            if (returningFromPlayback[slot] || frames[slot] != targets[slot]
                    || (displayed[slot] != null && labelTicks[slot] < LABEL_FILL_TICKS)) {
                return true;
            }
        }
        return false;
    }
}
