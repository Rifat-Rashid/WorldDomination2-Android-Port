package com.example.worlddomination.game.ui;

import com.badlogic.gdx.math.Rectangle;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public final class SourceRivalRelationshipTest {
    @Test
    public void fractionalRegardUsesTheOriginalMoodFrameBoundaries() {
        double[] regard = {0d, 25d, 25.01d, 45d, 45.01d, 55d, 55.01d, 75d, 75.01d, 100d};
        int[] frames = {31, 31, 32, 32, 33, 33, 34, 34, 35, 35};
        for (int index = 0; index < regard.length; index++) {
            assertEquals("Regard " + regard[index], frames[index],
                    SourceRivalRelationship.moodFrame(regard[index]));
        }
    }

    @Test
    public void holdingTheSameTargetDoesNotRearmThe108TickLabel() {
        SourceRivalRelationship mood = new SourceRivalRelationship();
        assertTrue(mood.pointAt(1, true, 50d));
        for (int tick = 0; tick < 107; tick++) mood.tick();
        assertEquals(33, mood.getTextFrame());
        assertFalse(mood.pointAt(1, true, 65d));
        mood.tick();
        assertEquals(1, mood.getTextFrame());
        assertFalse(mood.pointAt(1, true, 65d));
        assertTrue(mood.pointAt(1, false, 65d));
        assertEquals(34, mood.getTextFrame());
        assertTrue(mood.leave());
        assertEquals(1, mood.getTextFrame());
    }

    @Test
    public void sourcePulsesCanOverlapAndFinishAfterRollout() {
        SourceRivalRelationship mood = new SourceRivalRelationship();
        int[] alpha = {0, 32, 65, 97, 65, 32, 0};
        assertTrue(mood.pointAt(1, true, 50d));
        for (int frame = 1; frame <= alpha.length; frame++) {
            assertEquals(frame, mood.getPulseFrame(1));
            assertEquals(alpha[frame - 1] / 256f, mood.getPulseOpacity(1), 0f);
            if (frame == 3) {
                assertTrue(mood.pointAt(2, false, 90d));
                assertEquals(1, mood.getPulseFrame(2));
                assertEquals(35, mood.getTextFrame());
                assertTrue(mood.leave());
                assertEquals(1, mood.getTextFrame());
            }
            mood.tick();
        }
        assertEquals(1, mood.getPulseFrame(1));
        assertEquals(6, mood.getPulseFrame(2));
        mood.reset();
        assertEquals(1, mood.getPulseFrame(2));
    }

    @Test
    public void meterHitUsesTheSameWellAsTheRenderer() {
        Rectangle card = new Rectangle(260f, 340f, 81f, 51f);
        Rectangle meter = new Rectangle();
        RivalPortraitLayout.regardMeterBounds(card, meter);
        assertEquals(new Rectangle(334f, 351f, 3f, 27f), meter);
        assertTrue(meter.contains(335f, 365f));
        assertFalse(meter.contains(300f, 365f));
        assertFalse("Padding above the fitted source patch", meter.contains(335f, 382f));
        card.height = 33f;
        RivalPortraitLayout.regardMeterBounds(card, meter);
        assertEquals(new Rectangle(334f, 347f, 2f, 18f), meter);
    }
}
