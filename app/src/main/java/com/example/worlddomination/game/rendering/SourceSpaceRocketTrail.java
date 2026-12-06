package com.example.worlddomination.game.rendering;

import com.example.worlddomination.game.simulation.ReferenceRandom;

import java.util.Objects;
import java.util.function.IntSupplier;

/** One SpaceRocket_smoke emitter and its dynamically attached sibling puffs. */
public final class SourceSpaceRocketTrail {
    private static final int LIFETIME_TICKS = 8 * 24;
    // The source never uses its declared trailCount_max. The first visit only
    // advances the spawn offset, so even with a visit on the registration tick
    // and another on the due tick there are at most 192 physical puffs.
    private final Puff[] puffs = new Puff[LIFETIME_TICKS];
    private final ReferenceRandom random;
    private final double groundY;
    private final long cleanupTick;
    private boolean firstVisit = true;
    private boolean emitterAttached = true;
    private boolean finished;
    private int createdCount;

    public SourceSpaceRocketTrail(ReferenceRandom sharedBattleRandom, double groundY,
                                 int attachedHostTick) {
        random = Objects.requireNonNull(sharedBattleRandom, "sharedBattleRandom");
        this.groundY = groundY;
        cleanupTick = (long) attachedHostTick + LIFETIME_TICKS;
        for (int slot = 0; slot < puffs.length; slot++) puffs[slot] = new Puff();
    }

    /** The emitter's onEnterFrame, using the pose before the timeline advances. */
    public void visit(double parentX, double parentY, IntSupplier nextOccupiedDepth) {
        if (!emitterAttached) return;
        if (firstVisit) {
            firstVisit = false;
            return;
        }
        if (createdCount == puffs.length) {
            throw new IllegalStateException("The host must advance the Space Rocket smoke timer every tick");
        }
        Puff newborn = puffs[createdCount];
        newborn.depth = nextOccupiedDepth.getAsInt();
        spawn(newborn, parentX, parentY);
        createdCount++;
        // AS2 array keys run newest first. This also fixes the shared RNG order
        // when several puffs recycle during the same callback.
        for (int slot = createdCount - 1; slot >= 0; slot--) {
            Puff puff = puffs[slot];
            puff.x += puff.xAdd;
            puff.sizeDecay -= 0.2d;
            if (puff.y <= groundY) {
                puff.y += puff.yAdd;
            } else {
                puff.x += puff.xAdd * 3d;
                puff.alphaFactor = (puff.alpha() - puff.alphaDecay * 2d) / 100d;
            }
            puff.alphaFactor = (puff.alpha() - puff.alphaDecay) / 100d;
            puff.setScalePercent(puff.scalePercent() + puff.sizeDecay);
            if (puff.alpha() <= 0d) spawn(puff, parentX, parentY);
        }
    }

    private void spawn(Puff puff, double parentX, double parentY) {
        puff.x = randRange(parentX - 2d, parentX + 2d);
        puff.y = randRange(parentY - 5d, parentY + 5d);
        puff.setScalePercent(100d);
        puff.alphaFactor = randRange(50d, 60d) / 100d;
        puff.xAdd = randRange(-1d, 1d);
        puff.yAdd = randRange(1d, 2d);
        puff.sizeDecay = randRange(3d, 15d);
        puff.alphaDecay = randRange(2d, 4d);
    }

    private double randRange(double low, double high) {
        return Math.floor(random.nextDouble() * (high - low + 1d)) + low;
    }

    /** A removed or replaced emitter leaves its sibling puffs frozen until the timer. */
    public void detachEmitter() {
        emitterAttached = false;
    }

    /** Run after display callbacks, even for an emitter detached from the timeline. */
    public boolean advanceWorldTick(int hostTick) {
        if (finished || hostTick < cleanupTick) return false;
        detachEmitter();
        finished = true;
        return true;
    }

    public boolean isFinished() { return finished; }
    public int getCreatedCount() { return createdCount; }
    public boolean isAttached(int slot) { return slot >= 0 && slot < createdCount && !finished; }
    public int getDepth(int slot) { return puffs[slot].depth; }
    public double getX(int slot) { return puffs[slot].x; }
    public double getY(int slot) { return puffs[slot].y; }
    public double getScalePercent(int slot) { return puffs[slot].scalePercent(); }
    public double getAlpha(int slot) { return puffs[slot].alpha(); }

    private static final class Puff {
        int depth;
        double x, y;
        double alphaFactor;
        double scaleFactor = 1d;
        double xAdd, yAdd;
        double sizeDecay, alphaDecay;

        double alpha() { return alphaFactor * 100d; }
        double scalePercent() { return scaleFactor * 100d; }

        void setScalePercent(double percent) {
            // MovieClipHost changes the unrotated affine matrix by a ratio.
            // In particular, a recycled puff's reset need not read back as 100.
            scaleFactor *= percent / scalePercent();
        }
    }
}
