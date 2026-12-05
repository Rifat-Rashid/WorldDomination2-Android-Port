package com.example.worlddomination.game.ui;

/** Independent vertical scroll and fling state for one side panel. */
public final class ScrollPaneState {
    private static final float DRAG_SLOP = 8f;
    private static final float TAP_SLOP = 10f;
    private static final float WHEEL_STEP = 48f;
    private float offset;
    private float velocity;
    private float limit;

    public float getOffset() {
        return offset;
    }

    public float getLimit() {
        return limit;
    }

    /** Returns whether another fixed tick can still move the panel after a fling. */
    public boolean hasMotion() {
        return velocity != 0f;
    }

    public void setRange(float contentHeight, float viewportHeight) {
        limit = Math.max(0f, contentHeight - viewportHeight);
        offset = clamp(offset, 0f, limit);
        if (offset == 0f || offset == limit) {
            velocity = 0f;
        }
    }

    /** Source phone presses stop inertia without moving this panel. */
    public void beginGesture() {
        velocity = 0f;
    }

    public void dragBy(float fingerDeltaY) {
        offset = clamp(offset - fingerDeltaY, 0f, limit);
        velocity = 0f;
    }

    public void endGesture(float fingerVelocityY) {
        velocity = -fingerVelocityY;
    }

    public void moveBy(float amount) {
        offset = clamp(offset + amount, 0f, limit);
        velocity = 0f;
    }

    /** The input backend reports a downward wheel step as positive. */
    public void scrollWheel(float amount) {
        moveBy(amount * WHEEL_STEP);
    }

    public static boolean startsDrag(float verticalTravel) {
        return Math.abs(verticalTravel) > DRAG_SLOP;
    }

    public static boolean canReleaseAsTap(float distance) {
        return distance <= TAP_SLOP;
    }

    public void tick(float seconds) {
        if (seconds <= 0f || velocity == 0f) {
            return;
        }
        offset = clamp(offset + velocity * seconds, 0f, limit);
        velocity *= (float) Math.exp(-10.0 * seconds);
        if (offset == 0f || offset == limit || Math.abs(velocity) < 4f) {
            velocity = 0f;
        }
    }

    private static float clamp(float value, float minimum, float maximum) {
        return Math.max(minimum, Math.min(maximum, value));
    }
}
