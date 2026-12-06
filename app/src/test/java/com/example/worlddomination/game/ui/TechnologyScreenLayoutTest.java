package com.example.worlddomination.game.ui;

import com.badlogic.gdx.math.Rectangle;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;

public final class TechnologyScreenLayoutTest {
    // Stage-space left, top, right and bottom from the live source tech1..tech7 clips.
    private static final double[][] STAGE_CARD_BOUNDS = {
            {214.55, 176.0, 328.76875, 224.65},
            {215.05, 229.05, 329.26875, 264.4},
            {345.05, 176.5, 428.08123474121095, 258.05},
            {445.55, 174.55, 559.76875, 216.3485290527344},
            {445.55, 218.05, 559.76875, 259.8485290527344},
            {214.05, 278.05, 328.7875, 322.6},
            {214.05, 331.65, 329.034375, 372.2}
    };
    private static final double OUTSIDE = 0.01;

    @Test
    public void allCardsIncludeTheirSourceCornersAtNativeScale() {
        Rectangle modal = new Rectangle(205, 190, 365, 275);
        assertSourceBounds(modal);
    }

    @Test
    public void allCardsFollowThePositionAndScaleOfTheModal() {
        Rectangle modal = new Rectangle(433, 61, 547.5f, 206.25f);
        assertSourceBounds(modal);
    }

    @Test
    public void cardHitBoundsClearTheSelectedResearchText() {
        // Live edit-text fields 3329, 3330 and 3328 after their world transforms.
        assertSummaryFieldClearsCards(334.45f, 275.55f, 430.85f, 359.5f);
        assertSummaryFieldClearsCards(430.85f, 276.05f, 558.05f, 359.5f);
        assertSummaryFieldClearsCards(335.1f, 358.15f, 558.55f, 374.7f);
    }

    @Test
    public void rightEdgeOfRocketsIsClickableAndGapsDoNotHitAnyCard() {
        Rectangle modal = new Rectangle(205, 190, 365, 275);

        // Actual source phone touch at pixel (501, 174), beyond the former right edge.
        assertEquals(0, findCard(modal, 327.38346906948533, 199.82307370184253));
        // Blank strip between Warheads and Bioloads, margins outside the carrier, and summary.
        assertEquals(-1, findCard(modal, 500, 217.2));
        assertEquals(-1, findCard(modal, 435, 220));
        assertEquals(-1, findCard(modal, 380, 262));
        assertEquals(-1, findCard(modal, 450, 282));
    }

    private static void assertSourceBounds(Rectangle modal) {
        for (int clip = 0; clip < STAGE_CARD_BOUNDS.length; clip++) {
            int card = TechnologyScreenLayout.cardForFlashClip(clip);
            double[] bounds = STAGE_CARD_BOUNDS[clip];
            double left = bounds[0];
            double top = bounds[1];
            double right = bounds[2];
            double bottom = bounds[3];
            double centerX = (left + right) / 2;
            double centerY = (top + bottom) / 2;

            assertEquals(card, findCard(modal, left, top));
            assertEquals(card, findCard(modal, right, top));
            assertEquals(card, findCard(modal, left, bottom));
            assertEquals(card, findCard(modal, right, bottom));
            assertEquals(-1, findCard(modal, left - OUTSIDE, centerY));
            assertEquals(-1, findCard(modal, right + OUTSIDE, centerY));
            assertEquals(-1, findCard(modal, centerX, top - OUTSIDE));
            assertEquals(-1, findCard(modal, centerX, bottom + OUTSIDE));
        }
    }

    private static void assertSummaryFieldClearsCards(float left, float top, float right,
                                                       float bottom) {
        Rectangle modal = new Rectangle(205, 190, 365, 275);
        Rectangle field = new Rectangle(left, 600 - bottom, right - left, bottom - top);
        Rectangle hit = new Rectangle();
        for (int card = 0; card < TechnologyScreenLayout.CARD_COUNT; card++) {
            TechnologyScreenLayout.setCardBounds(card, modal, hit);
            assertFalse("Card " + card + " overlaps the selected research text", field.overlaps(hit));
        }
    }

    private static int findCard(Rectangle modal, double stageX, double stageY) {
        float x = (float) (modal.x + (stageX - 205) / 365 * modal.width);
        float y = (float) (modal.y + (410 - stageY) / 275 * modal.height);
        Rectangle hit = new Rectangle();
        for (int card = 0; card < TechnologyScreenLayout.CARD_COUNT; card++) {
            if (TechnologyScreenLayout.setCardBounds(card, modal, hit).contains(x, y)) {
                return card;
            }
        }
        return -1;
    }
}
