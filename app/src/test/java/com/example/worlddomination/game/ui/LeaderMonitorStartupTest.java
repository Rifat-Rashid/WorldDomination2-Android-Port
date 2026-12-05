package com.example.worlddomination.game.ui;

import com.example.worlddomination.game.audio.OriginalAudio.Cue;
import org.junit.Test;

import java.util.Arrays;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public final class LeaderMonitorStartupTest {
    @Test public void everyRivalCountPlaysItsSourceCuesOnce() {
        int[][] noiseTicks = {
                {21, 33}, {21, 33, 45}, {21, 33, 45, 57}, {21, 33, 45, 57, 69}
        };
        int[] startupTicks = {45, 57, 69, 81};
        for (int rivals = 1; rivals <= 4; rivals++) {
            LeaderMonitorStartup monitors = new LeaderMonitorStartup();
            monitors.start(rivals);
            for (int tick = 1; tick <= 120; tick++) {
                assertEquals("Cue with " + rivals + " rivals at tick " + tick,
                        expectedCue(tick, startupTicks[rivals - 1], noiseTicks[rivals - 1]), monitors.tick());
                for (int slot = rivals; slot < 4; slot++) {
                    assertEquals("Empty rival monitor remains inactive", -1, monitors.staticTile(slot));
                }
            }
        }
    }

    @Test public void earlyHudUpdateStartsIntervalAndLaterUpdatesDoNotRestartIt() {
        LeaderMonitorStartup monitors = new LeaderMonitorStartup();
        monitors.start(4);
        int[] noiseTicks = {16, 28, 40, 52, 64};
        for (int tick = 1; tick <= 100; tick++) {
            if (tick == 5) {
                assertEquals(-1, monitors.staticTile(0));
                monitors.onHudUpdate();
                assertEquals("Early refresh shows the first static frame immediately", 0, monitors.staticTile(0));
            }
            if (tick == 11 || tick == 45 || tick == 90) monitors.onHudUpdate();
            assertEquals("Cue at tick " + tick, expectedCue(tick, 76, noiseTicks), monitors.tick());
        }
    }

    @Test public void occupiedSlotsStaggerThe21SourceFramesAndSettleIndependently() {
        // Tile numbers in source frame order, including the held static and color-bar frames.
        int[] sourceFrames = {0, 0, 1, 2, 2, 0, 1, 1, 2, 0, 0, 1, 2, 2, 3, 4, 4, 5, 5, 5, 5};
        int[] settledAt = {33, 45, 57, 69};
        LeaderMonitorStartup monitors = new LeaderMonitorStartup();
        monitors.start(4);
        for (int tick = 0; tick <= 90; tick++) {
            for (int slot = 0; slot < settledAt.length; slot++) {
                int expected = tick < 9 || tick >= settledAt[slot]
                        ? -1 : sourceFrames[(tick - 9 + slot) % sourceFrames.length];
                assertEquals("Monitor " + (slot + 1) + " at tick " + tick, expected, monitors.staticTile(slot));
            }
            monitors.tick();
        }
    }

    @Test public void cancelAndRestartDiscardThePreviousSequence() {
        LeaderMonitorStartup monitors = new LeaderMonitorStartup();
        assertIdle(monitors);
        monitors.start(4);
        for (int tick = 1; tick <= 21; tick++) monitors.tick();
        assertTrue("The cancelled sequence had an active monitor", monitors.staticTile(3) >= 0);
        monitors.clear();
        assertIdle(monitors);

        monitors.start(4);
        monitors.onHudUpdate();
        for (int tick = 1; tick <= 40; tick++) monitors.tick();
        assertTrue("The replaced sequence still had an active monitor", monitors.staticTile(3) >= 0);
        monitors.start(1);
        assertEquals("A new match resets the pre-roll", -1, monitors.staticTile(0));
        int[] noiseTicks = {21, 33};
        for (int tick = 1; tick <= 90; tick++) {
            assertEquals("Restart cue at tick " + tick, expectedCue(tick, 45, noiseTicks), monitors.tick());
            assertEquals("The previous match's fourth monitor stays inactive", -1, monitors.staticTile(3));
        }
    }

    private static Cue expectedCue(int tick, int startupTick, int[] noiseTicks) {
        if (tick == startupTick) return Cue.STARTUP;
        return Arrays.binarySearch(noiseTicks, tick) >= 0 ? Cue.MONITOR_NOISE : null;
    }

    private static void assertIdle(LeaderMonitorStartup monitors) {
        monitors.onHudUpdate();
        for (int tick = 0; tick < 90; tick++) {
            assertNull("Idle tick " + tick + " must be silent", monitors.tick());
            for (int slot = 0; slot < 4; slot++) assertEquals(-1, monitors.staticTile(slot));
        }
    }
}
