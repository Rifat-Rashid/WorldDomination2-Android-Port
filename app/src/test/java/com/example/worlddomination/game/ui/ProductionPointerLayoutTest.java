package com.example.worlddomination.game.ui;

import com.badlogic.gdx.math.Rectangle;
import org.junit.Test;
import static org.junit.Assert.assertEquals;

public final class ProductionPointerLayoutTest {
    private final ProductionPointerLayout layout = new ProductionPointerLayout();
    private final Rectangle modal = new Rectangle(300, 50, 365, 275);
    private final Rectangle logo = new Rectangle(48, 348, 172, 62);
    private final Rectangle strip = new Rectangle(322, 350, 212, 10);
    private final Rectangle[] cards = {
            new Rectangle(260, 359, 81, 51), new Rectangle(344, 359, 81, 51),
            new Rectangle(428, 359, 81, 51), new Rectangle(512, 359, 81, 51)
    };

    @Test public void sourcePatchesRetainTheirStageCoordinates() {
        layout.update(modal, logo, cards, strip);
        assertEquals(260, layout.stageX(355, 103), .001);
        assertEquals(91, layout.stageX(134, 379), .001);
        assertEquals(387, layout.stageX(428, 355), .001);
        for (int i = 0; i < cards.length; i++) {
            assertEquals(241.5 + 93 * i, layout.stageX(300.5f + 84 * i, 382), .001);
            assertEquals(282 + 93 * i, layout.stageX(335.5f + 84 * i, 380), .001);
        }
        assertEquals(799, layout.stageX(1, 250), 0);
        assertEquals(799, layout.stageX(90, 200), 0);
        assertEquals(799, layout.stageX(261, 385), 0);
    }

    @Test public void resizeMovesTheStageProjectionAndUsesTheSourceTopLeftEdgeRule() {
        layout.update(modal, logo, cards, strip);
        assertEquals(205, layout.stageX(300, 325), 0);
        assertEquals(799, layout.stageX(665, 200), 0);
        assertEquals(799, layout.stageX(355, 50), 0);
        modal.set(40, 100, 182.5f, 137.5f);
        layout.update(modal, logo, cards, strip);
        assertEquals(799, layout.stageX(355, 103), 0);
        assertEquals(260, layout.stageX(67.5f, 150), .001);
    }
}
