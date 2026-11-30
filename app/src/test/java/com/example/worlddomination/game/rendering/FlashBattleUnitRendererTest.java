package com.example.worlddomination.game.rendering;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;

public final class FlashBattleUnitRendererTest {
    @Test
    public void satelliteLaserColorsMatchTheSourceColorAndBrightnessSteps() {
        // RGB values from the original battle Presenter's 2-, 2- and 3-step calls.
        int[][] source = {
                {0x011101, 0x111111, 0x111111},
                {0x011101, 0x111111, 0x111111},
                {0x011101, 0x011111, 0x011111},
                {0x011101, 0x111111, 0x111111},
                {0x11FF01, 0x111111, 0x111111}
        };
        for (int player = 1; player <= source.length; player++) {
            int[] rgb = source[player - 1];
            int[] palette = {rgb[0], rgb[0], rgb[1], rgb[2], rgb[2], 0xFFFFFF, 0xFFFFFF, 0xFFFFFF};
            for (int index = 0; index < palette.length; index++) {
                assertEquals("player " + player + " palette " + index, palette[index],
                        FlashBattleUnitRenderer.sourceSatelliteLaserColor(player, index));
            }
        }
    }

    @Test
    public void satelliteLaserPaletteRejectsInvalidSourceIndices() {
        assertThrows(IllegalArgumentException.class,
                () -> FlashBattleUnitRenderer.sourceSatelliteLaserColor(0, 0));
        assertThrows(IllegalArgumentException.class,
                () -> FlashBattleUnitRenderer.sourceSatelliteLaserColor(5, 8));
    }

    @Test public void suicidePaletteAlphaIsNotMultipliedTwiceAtConstruction() {
        FlashColorTransform.Composition color = new FlashColorTransform.Composition();
        FlashBattleUnitRenderer.setSuicideColor(color, "suicide_bomber_tint", "green", .75f);
        assertEquals(.75f, color.alphaMultiplier, 0f);
        assertEquals(0f, color.redMultiplier, 0f);
        assertEquals(.5f, color.greenMultiplier, 0f);
        assertEquals(1f, color.greenAdd, 0f);
        assertEquals(0f, color.blueMultiplier, 0f);
    }

    @Test public void sourceFadeReplacesTintAlphaAndRetainsPlayerRgbTransform() {
        FlashColorTransform.Composition color = new FlashColorTransform.Composition();
        FlashBattleUnitRenderer.setSuicideColor(color, "suicide_bomber_tint", "red", .98f);
        assertEquals(.98f, color.alphaMultiplier, 0f);
        assertEquals(.5f, color.redMultiplier, 0f);
        assertEquals(1f, color.redAdd, 0f);
        assertEquals(0f, color.greenMultiplier, 0f);
    }

    @Test public void bodyAndExplosionDoNotInheritTheTintPeerColor() {
        FlashColorTransform.Composition color = new FlashColorTransform.Composition();
        FlashBattleUnitRenderer.setSuicideColor(color, "suicide_bomber_tint", "red", .98f);
        for (String linkage : new String[]{"suicide_bomber", "explosion001"}) {
            FlashBattleUnitRenderer.setSuicideColor(color, linkage, "red", 1f);
            org.junit.Assert.assertTrue(color.isIdentity());
        }
    }
}
