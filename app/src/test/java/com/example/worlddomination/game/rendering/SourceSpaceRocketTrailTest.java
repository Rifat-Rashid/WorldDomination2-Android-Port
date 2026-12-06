package com.example.worlddomination.game.rendering;

import com.example.worlddomination.game.simulation.ReferenceRandom;

import org.junit.Test;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public final class SourceSpaceRocketTrailTest {
    @Test public void sourcePosesRetainFractionalOriginsAndRecycleNewestFirst() {
        ReferenceRandom random = new ReferenceRandom(0L);
        SourceSpaceRocketTrail trail = new SourceSpaceRocketTrail(random, 30.625d, 1);
        AtomicInteger depth = new AtomicInteger(8);
        // Independent read-only probe of the generated classes on MovieClipHost.
        // The emitter's noninteger origin moves slightly before each callback.
        for (int tick = 1; tick <= 16; tick++) {
            trail.visit(100.25d + (tick - 1) * 0.125d,
                    30.625d - (tick - 1) * 0.25d, depth::getAndIncrement);
            assertFalse(trail.advanceWorldTick(tick));
            assertEquals(tick - 1, trail.getCreatedCount());
            if (tick == 1) assertEquals(new ReferenceRandom(0L).nextDouble(), random.copy().nextDouble(), 0d);
            if (tick == 2) assertPuff(trail, 0, 8, 98.375d, 33.375d, 107.80000000000001d, 42d);
            if (tick == 4) assertPuff(trail, 2, 10, 102.625d, 28.875d, 113.79999999999998d,
                    57.99999999999999d);
            if (tick == 6) assertPuff(trail, 0, 8, 98.875d, 31.375d, 100d, 54d);
            if (tick == 12) {
                // Several puffs recycle on this tick. Their order changes their individual draws.
                assertPuff(trail, 0, 8, 99.625d, 28.875d, 100d, 60d);
                assertPuff(trail, 4, 12, 100.625d, 30.875d, 100d, 53d);
            }
            if (tick == 14) assertPuff(trail, 1, 9, 101.875d, 23.375d, 99.99999999999999d, 52d);
        }
        assertEquals("Only physical births allocate depths", 23, depth.get());
        assertEquals("Every birth and recycle advances the same source stream",
                0.40990539565755457d, random.nextDouble(), 0d);
    }

    @Test public void detachedEmitterFreezesItsSiblingsUntilItsOwnWorldTimer() {
        ReferenceRandom random = new ReferenceRandom(0L);
        SourceSpaceRocketTrail first = new SourceSpaceRocketTrail(random, 30.625d, 117);
        AtomicInteger depth = new AtomicInteger(5);
        first.visit(100.25d, 30.625d, depth::getAndIncrement);
        first.visit(100.375d, 30.375d, depth::getAndIncrement);
        first.detachEmitter();

        double expectedNextDraw = random.copy().nextDouble();
        first.visit(101d, 29d, depth::getAndIncrement);
        assertEquals(1, first.getCreatedCount());
        assertEquals(expectedNextDraw, random.copy().nextDouble(), 0d);
        assertPuff(first, 0, 5, 98.375d, 33.375d, 107.80000000000001d, 42d);

        SourceSpaceRocketTrail second = new SourceSpaceRocketTrail(random, 30d, 120);
        second.visit(101d, 30d, depth::getAndIncrement);
        second.visit(101d, 29.5d, depth::getAndIncrement);
        assertEquals(6, second.getDepth(0));
        assertFalse(first.advanceWorldTick(308));
        assertTrue(first.isAttached(0));
        assertTrue(first.advanceWorldTick(309));
        assertTrue(first.isFinished());
        assertEquals("Cleanup retains the depth for the host to release", 5, first.getDepth(0));
        assertFalse(first.isAttached(0));
        assertFalse(first.advanceWorldTick(310));
        assertFalse(second.advanceWorldTick(311));
        assertTrue(second.isAttached(0));
        assertTrue(second.advanceWorldTick(312));
        assertFalse(second.isAttached(0));
    }

    @Test public void legalPreparationMatchesTheSourceThroughItsCleanupTick() {
        ReferenceRandom random = new ReferenceRandom(109L);
        for (int draw = 0; draw < 1281; draw++) random.nextDouble();
        assertEquals(0.009204428207337245d, random.copy().nextDouble(), 0d);
        SourceSpaceRocketTrail trail = new SourceSpaceRocketTrail(random, 84.4d, 117);
        AtomicInteger depth = new AtomicInteger(5);
        // Legal seed-109 preparation, captured from the emitter before each
        // onEnterFrame. After tick 210 the parent remains on its stopped frame.
        double[] emitterY = {
                84.4d, 84.4d, 84.35d, 84.25d, 84.15d, 84.0d, 83.85d, 83.6d,
                83.35d, 83.05d, 82.7d, 82.35d, 81.9d, 81.45d, 80.9d, 80.35d,
                79.7d, 79.05d, 78.35d, 77.55d, 76.75d, 75.85d, 74.95d, 73.95d,
                72.9d, 71.75d, 70.6d, 69.35d, 68.05d, 66.7d, 65.25d, 63.75d,
                62.15d, 60.5d, 58.75d, 56.95d, 55.1d, 53.1d, 51.05d, 48.95d,
                46.7d, 44.4d, 41.95d, 39.45d, 36.85d, 34.15d, 31.35d, 28.45d,
                25.4d, 22.25d, 19.0d, 15.6d, 12.1d, 8.45d, 4.65d, 0.7d,
                -3.35d, -7.6d, -12.0d, -16.55d, -21.3d, -26.2d, -31.3d, -36.6d,
                -42.15d, -47.85d, -53.85d, -60.05d, -66.5d, -73.25d, -80.3d, -87.65d,
                -95.3d, -103.35d, -111.75d, -120.55d, -129.85d, -139.6d, -149.85d, -160.7d,
                -172.2d, -184.4d, -197.4d, -211.3d, -226.25d, -242.45d, -260.05d, -279.45d,
                -301.0d, -325.35d, -353.6d, -387.65d, -431.9d
        };
        for (int tick = 118; tick <= 309; tick++) {
            // The shared source stream has four other display draws on each
            // of these ticks before the stopped stage's emitter callback.
            if (tick == 232 || tick == 243 || tick == 254) {
                for (int draw = 0; draw < 4; draw++) random.nextDouble();
            }
            trail.visit(66.4d, tick <= 210 ? emitterY[tick - 118] : -503.6d, depth::getAndIncrement);
            if (tick == 119) {
                assertPuff(trail, 0, 5, 64.4d, 80.4d, 108.80000000000001d, 52d);
                assertEquals(0.13356211459672962d, random.copy().nextDouble(), 0d);
            }
            if (tick == 163) {
                assertEquals(45, trail.getCreatedCount());
                assertPuff(trail, 0, 5, 78.4d, 81.95d, 228.99999999999997d, 32d);
                assertPuff(trail, 44, 49, 67.4d, 39.15d, 114.8d, 53d);
                assertEquals(0.6255471812600141d, random.copy().nextDouble(), 0d);
            }
            if (tick == 308) assertEquals(190, trail.getCreatedCount());
            if (tick == 309) assertPuff(trail, 190, 195, 64.4d, -498.6d, 112.79999999999998d, 47d);
            assertEquals(tick == 309, trail.advanceWorldTick(tick));
        }
        assertEquals(191, trail.getCreatedCount());
        for (int slot = 0; slot < trail.getCreatedCount(); slot++) assertFalse(trail.isAttached(slot));
        trail.visit(66.4d, 84.4d, depth::getAndIncrement);
        assertEquals(196, depth.get());
        assertEquals(0.8075059251457655d, random.copy().nextDouble(), 0d);
    }

    private static void assertPuff(SourceSpaceRocketTrail trail, int slot, int depth,
                                   double x, double y, double scale, double alpha) {
        assertTrue(trail.isAttached(slot));
        assertEquals(depth, trail.getDepth(slot));
        assertEquals(x, trail.getX(slot), 0d);
        assertEquals(y, trail.getY(slot), 0d);
        assertEquals(scale, trail.getScalePercent(slot), 0d);
        assertEquals(alpha, trail.getAlpha(slot), 0d);
    }
}
