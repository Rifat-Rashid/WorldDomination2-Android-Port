package com.example.worlddomination.game.ui;

import com.example.worlddomination.game.audio.OriginalAudio;

/** The initial HUD update followed by its 500 ms leader-monitor interval, at 24 Hz. */
public final class LeaderMonitorStartup {
    private static final int HUD_UPDATE_TICKS = 9;
    private static final int INTERVAL_TICKS = 12;
    private static final int[] STATIC_TILES = {
            0, 0, 1, 2, 2, 0, 1, 1, 2, 0, 0, 1, 2, 2, 3, 4, 4, 5, 5, 5, 5
    };

    private int playerCount;
    private int elapsed;

    public void start(int rivalCount) {
        playerCount = rivalCount + 1;
        elapsed = -HUD_UPDATE_TICKS;
    }

    public void clear() {
        playerCount = 0;
    }

    public boolean isActive() {
        return playerCount > 0;
    }

    /** A source control that updates the HUD can start the interval ahead of the timer. */
    public void onHudUpdate() {
        if (elapsed < 0) elapsed = 0;
    }

    public OriginalAudio.Cue tick() {
        if (playerCount == 0) return null;
        elapsed++;
        if (elapsed <= 0 || elapsed % INTERVAL_TICKS != 0) return null;
        if (elapsed / INTERVAL_TICKS <= playerCount) {
            // The first callback plays even though player zero has no rival monitor.
            return OriginalAudio.Cue.MONITOR_NOISE;
        }
        clear();
        return OriginalAudio.Cue.STARTUP;
    }

    /** Returns -1 when the occupied slot displays its settled portrait. Slots are zero-based. */
    public int staticTile(int slot) {
        if (slot < 0 || slot + 1 >= playerCount || elapsed < 0
                || elapsed >= (slot + 2) * INTERVAL_TICKS) return -1;
        return STATIC_TILES[(elapsed + slot) % STATIC_TILES.length];
    }
}
