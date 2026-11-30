package com.example.worlddomination.game.ui;

import java.util.Arrays;

/** Source infoLine mood frames and the independent regard meter highlight clips. */
public final class SourceRivalRelationship {
    public static final int BLANK_TEXT_FRAME = 1;
    public static final int FIRST_MOOD_FRAME = 31;
    /** Exact alpha transforms on source symbol 4644's seven one-based frames. */
    private static final int[] PULSE_ALPHA = {0, 32, 65, 97, 65, 32, 0};

    private final int[] pulseTicks = new int[4];
    private int pointedPlayer;
    private boolean pointedAtMeter;
    private int textFrame = BLANK_TEXT_FRAME;
    private int textTicks;

    public int getTextFrame() {
        return textFrame;
    }

    public int getPulseFrame(int playerId) {
        int ticks = pulseTicks[playerId - 1];
        return ticks == 0 ? 1 : PULSE_ALPHA.length + 1 - ticks;
    }

    public float getPulseOpacity(int playerId) {
        return PULSE_ALPHA[getPulseFrame(playerId) - 1] / 256f;
    }

    /** A rollover happens on entry to a particular face or meter, not every move. */
    public boolean pointAt(int playerId, boolean meter, double regard) {
        if (pointedPlayer == playerId && pointedAtMeter == meter) return false;
        pointedPlayer = playerId;
        pointedAtMeter = meter;
        textFrame = moodFrame(regard);
        textTicks = SourceActionInstruction.DURATION_TICKS;
        if (pulseTicks[playerId - 1] == 0) pulseTicks[playerId - 1] = PULSE_ALPHA.length;
        return true;
    }

    /** Source roll-out clears text while the already playing highlight finishes. */
    public boolean leave() {
        boolean wasPointing = pointedPlayer != 0;
        pointedPlayer = 0;
        textTicks = 0;
        textFrame = BLANK_TEXT_FRAME;
        return wasPointing;
    }

    public void reset() {
        leave();
        Arrays.fill(pulseTicks, 0);
    }

    public void tick() {
        if (textTicks > 0 && --textTicks == 0) textFrame = BLANK_TEXT_FRAME;
        for (int slot = 0; slot < pulseTicks.length; slot++) {
            if (pulseTicks[slot] > 0) pulseTicks[slot]--;
        }
    }

    static int moodFrame(double regard) {
        if (regard > 75d) return 35;
        if (regard > 55d) return 34;
        if (regard > 45d) return 33;
        if (regard > 25d) return 32;
        return FIRST_MOOD_FRAME;
    }
}
