package com.example.worlddomination.game.rendering;

import com.badlogic.gdx.math.Rectangle;
import org.junit.Test;
import static org.junit.Assert.assertEquals;

public final class SourceNavigationButtonTest {
    @Test public void narrowRowFitsTheExtendedLeverAlongsideTheScrollThumb() {
        Rectangle row = new Rectangle(12f, 50f, 184f, 40f);
        Rectangle face = new Rectangle();
        float scale = SourceNavigationButton.fitFace(row, face);

        assertEquals(row.x, face.x + 2f * scale, .001f);
        assertEquals(row.x + row.width - 6f, face.x + 164f * scale, .001f);
        assertEquals(28f * 178f / 162f, face.height, .001f);
        assertEquals(row.y + 20f, face.y + face.height / 2f, .001f);
    }

    @Test public void wideRowCapsThePlateAtTheTouchRowHeight() {
        Rectangle row = new Rectangle(16f, 75f, 300f, 40f);
        Rectangle face = new Rectangle();
        float scale = SourceNavigationButton.fitFace(row, face);

        assertEquals(row.y, face.y, .001f);
        assertEquals(row.height, face.height, .001f);
        assertEquals(135f * scale, face.width, .001f);
        assertEquals(row.x + (row.width - 6f) / 2f, face.x + 83f * scale, .001f);
    }
}
