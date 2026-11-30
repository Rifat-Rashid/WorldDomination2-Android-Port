package com.example.worlddomination.game.rendering;

import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector2;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public final class SourceCityPopulationPopupTest {
    @Test
    public void registeredCityThemesPlaceTheOriginalBackdropAtDifferentOrigins() {
        Rectangle stage = new Rectangle(0f, 0f, 800f, 600f);
        Vector2 topLeft = new Vector2();
        assertBackdrop(stage, topLeft, "bhu", 302.85f, 216.1f);
        assertBackdrop(stage, topLeft, "chr", 306.05f, 207.3f);
        assertBackdrop(stage, topLeft, "com", 304.45f, 211.3f);
        assertBackdrop(stage, topLeft, "jew", 304.05f, 213.38f);
        assertBackdrop(stage, topLeft, "mus", 304.65f, 210.1f);
    }

    @Test
    public void phoneBackdropUsesTheCityCameraAndUniformScale() {
        // Source phone map (231, 74, 394, 240), in bottom-left logical coordinates.
        Rectangle map = new Rectangle(231f, 100f, 394f, 240f);
        Vector2 topLeft = new Vector2();
        float openScale = SourceCityPopulationPopup.placeBackdrop(topLeft, map, 0, "jew", .8f);
        assertEquals(.64f, openScale, .001f);
        assertEquals(389.62f, topLeft.x, .001f);
        assertEquals(185.352f, topLeft.y, .001f);
    }

    @Test
    public void originalNumericFieldCentersBothOddAndEvenDigitCounts() {
        // Native source Arial at 4x has 33px advances and a 172px-wide field.
        assertEquals(69, SourceCityPopulationPopup.firstDigitPixel(1));
        assertEquals(53, SourceCityPopulationPopup.firstDigitPixel(2));
        assertEquals(36, SourceCityPopulationPopup.firstDigitPixel(3));
        assertEquals(-13, SourceCityPopulationPopup.firstDigitPixel(6));
    }

    private static void assertBackdrop(Rectangle stage, Vector2 topLeft, String religion,
                                       float expectedX, float expectedY) {
        float openScale = SourceCityPopulationPopup.placeBackdrop(topLeft, stage, 0, religion, .8f);
        assertEquals(religion, 1.6f, openScale, .001f);
        assertEquals(religion, expectedX, topLeft.x, .001f);
        assertEquals(religion, expectedY, topLeft.y, .001f);
    }
}
