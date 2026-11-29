package com.example.worlddomination.game.rendering;

import com.badlogic.gdx.math.Rectangle;
import org.junit.Test;

import static org.junit.Assert.assertEquals;

public final class SourcePortraitInstructionStripTest {
    @Test public void sourceAspectRatioSurvivesNarrowAndWideHeaderLayouts() {
        Rectangle strip = new Rectangle();
        Rectangle header = new Rectangle(41f, 398f, 490f, 62f);
        SourcePortraitInstructionStrip.layout(header, strip);
        assertEquals(360f * 10f / 17f, strip.width, .001f);
        assertEquals(10f, strip.height, 0f);
        assertEquals(400f, strip.y, 0f);
        assertCentered(header, strip);

        header.width = 160f;
        SourcePortraitInstructionStrip.layout(header, strip);
        assertEquals(148f, strip.width, .001f);
        assertEquals(148f * 17f / 360f, strip.height, .001f);
        assertEquals(47f, strip.x, .001f);
        assertCentered(header, strip);
    }

    private static void assertCentered(Rectangle header, Rectangle strip) {
        assertEquals(header.x + header.width / 2f, strip.x + strip.width / 2f, .001f);
        assertEquals(header.y + 7f, strip.y + strip.height / 2f, .001f);
    }
}
