package com.example.worlddomination.game.ui;

import com.badlogic.gdx.math.Rectangle;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public final class BattlefieldCityLayoutTest {
    @Test
    public void targetDotAtStageOriginChangesCameraOnlyAboveDepth300() {
        Rectangle phone = new Rectangle(40, 0, 1200, 600);
        assertEquals(240f, BattlefieldCityLayout.rootClipX(phone, 0f, 300), 0f);
        assertEquals(40f, BattlefieldCityLayout.rootClipX(phone, 0f, 301), 0f);
        Rectangle original = new Rectangle(40, 0, 800, 600);
        assertEquals(40f, BattlefieldCityLayout.rootClipX(original, 0f, 300), 0f);
        assertEquals(40f, BattlefieldCityLayout.rootClipX(original, 0f, 301), 0f);
    }

    @Test
    public void movingClipsFollowThePhoneCameraAcrossTheExtraOcean() {
        Rectangle map = new Rectangle(10, 0, 600, 300);
        // Original IslandCamera.tree root placements, including actual flying and smoking rocket clips.
        float[] stageX = {100f, 236.36004f, 396.25f, 401.02902f, 442.25f, 700f};
        float[] phoneX = {50f, 136.36004f, 296.25f, 301.02902f, 342.25f, 550f};
        for (int i = 0; i < stageX.length; i++) {
            assertEquals(map.x + phoneX[i], BattlefieldCityLayout.movingClipX(map, stageX[i]), 0.001f);
        }
    }

    @Test
    public void sourceDepthsRetainZeroBasedCityIdsAcrossAllFiveIslands() {
        // Recovered City.as image_depth values, indexed by Presenter cityID 0..24.
        int[] expected = {21504, 15505, 13006, 16507, 22508,
                13509, 13510, 9011, 4512, 4513,
                4514, 9015, 11516, 14017, 4518,
                30019, 25020, 22021, 21522, 30023,
                29524, 25525, 22026, 20527, 29028};
        for (int address = 0; address < expected.length; address++) {
            assertEquals("Source cityID " + address, expected[address],
                    BattlefieldCityLayout.sourceDepth(address));
        }
    }

    @Test
    public void projectsReferenceAnchorsWithIslandOceanShifts() {
        Rectangle map = new Rectangle(0f, 0f, 523f, 318f);

        assertEquals(227.3945f,
                BattlefieldCityLayout.x(map, 0, 0), 0.001f);
        assertEquals(97.149f,
                BattlefieldCityLayout.y(map, 0, 0), 0.001f);
        assertEquals(15.37f,
                BattlefieldCityLayout.x(map, 1, 0), 0.001f);
        assertEquals(179.14f,
                BattlefieldCityLayout.y(map, 1, 0), 0.001f);
        assertEquals(385.73f,
                BattlefieldCityLayout.x(map, 2, 0), 0.001f);
        assertEquals(276.13f,
                BattlefieldCityLayout.y(map, 2, 0), 0.001f);
    }

    @Test
    public void everySourceCityAnchorIsTouchableWithinMapBounds() {
        Rectangle map = new Rectangle(12f, 8f, 523f, 318f);
        for (int playerId = 0; playerId < BattlefieldCityLayout.PLAYER_COUNT; playerId++) {
            for (int cityIndex = 0;
                 cityIndex < BattlefieldCityLayout.CITIES_PER_PLAYER; cityIndex++) {
                int expected = playerId * BattlefieldCityLayout.CITIES_PER_PLAYER + cityIndex;
                assertEquals(expected, BattlefieldCityLayout.hitTest(
                        BattlefieldCityLayout.x(map, playerId, cityIndex),
                        BattlefieldCityLayout.y(map, playerId, cityIndex), map));
            }
        }
    }

    @Test
    public void cityHitTestingClipsToMapAndUsesTouchFriendlySourceBounds() {
        Rectangle map = new Rectangle(0f, 0f, 1000f, 600f);
        float cityX = BattlefieldCityLayout.x(map, 1, 0);
        float cityY = BattlefieldCityLayout.y(map, 1, 0);
        float radius = BattlefieldCityLayout.selectionRadius(map);

        assertTrue(radius >= 24f);
        assertEquals(5, BattlefieldCityLayout.hitTest(cityX, cityY, map));
        assertEquals(-1, BattlefieldCityLayout.hitTest(cityX + radius + 1f, cityY, map));
        assertEquals(-1, BattlefieldCityLayout.hitTest(-1f, cityY, map));
    }
}
