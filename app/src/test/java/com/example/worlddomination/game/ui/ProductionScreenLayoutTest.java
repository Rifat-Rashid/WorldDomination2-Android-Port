package com.example.worlddomination.game.ui;

import com.badlogic.gdx.math.Rectangle;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public final class ProductionScreenLayoutTest {
    @Test
    public void summaryRowsUseSourceFieldClipsAndSeparateLineSpacing() {
        Rectangle modal = new Rectangle(0f, 0f, 365f, 275f);
        Rectangle categories = ProductionScreenLayout.setSummaryCategoryBounds(modal, new Rectangle());
        Rectangle amounts = ProductionScreenLayout.setSummaryAmountBounds(modal, new Rectangle());
        assertEquals(128.95f, categories.x, .001f);
        assertEquals(96.4f, categories.width, .001f);
        assertEquals(47f, categories.y, .001f);
        assertEquals(71.9f, categories.height, .001f);
        assertEquals(220.85f, amounts.x, .001f);
        assertEquals(134.2f, amounts.width, .001f);
        assertEquals(categories.y, amounts.y, 0f);
        assertEquals(130.95f, ProductionScreenLayout.summaryCategoryLeft(modal), .001f);
        assertEquals(353.85f, ProductionScreenLayout.summaryAmountRight(modal), .001f);
        assertEquals(114.9f, ProductionScreenLayout.summaryRowTop(modal, 0, false), .001f);
        assertEquals(62.9f, ProductionScreenLayout.summaryRowTop(modal, 4, false), .001f);
        assertEquals(66.9f, ProductionScreenLayout.summaryRowTop(modal, 4, true), .001f);
        assertTrue(ProductionScreenLayout.summaryRowTop(modal, 4, false)
                > ProductionScreenLayout.summaryTotalTop(modal));
    }

    @Test
    public void summaryTotalUsesCroppedSourceFieldAndAnchors() {
        Rectangle modal = new Rectangle(100f, 40f, 730f, 550f);
        Rectangle field = ProductionScreenLayout.setSummaryTotalBounds(modal, new Rectangle());
        assertEquals(359.2f, field.x, 0.001f);
        assertEquals(103.6f, field.y, 0.001f);
        assertEquals(453.9f, field.width, 0.001f);
        assertEquals(33.1f, field.height, 0.001f);
        assertEquals(809.2f, ProductionScreenLayout.summaryTotalRight(modal), 0.001f);
        assertEquals(128.7f, ProductionScreenLayout.summaryTotalTop(modal), 0.001f);
    }

    @Test
    public void productionRowsFollowTheOriginalFlashOrderAndColumns() {
        String[] expected = {
                "rockets", "planes", "special", "warhead", "bioload", "soldier", "spy", "defense"
        };
        assertEquals(expected.length, ProductionScreenLayout.sliderCount());
        for (int index = 0; index < expected.length; index++) {
            assertEquals(expected[index], ProductionScreenLayout.categoryKey(index));
        }

        Rectangle modal = new Rectangle(100f, 40f,
                ProductionScreenLayout.ART_WIDTH, ProductionScreenLayout.ART_HEIGHT);
        Rectangle[] tracks = new Rectangle[expected.length];
        for (int index = 0; index < tracks.length; index++) {
            tracks[index] = ProductionScreenLayout.setSliderHitBounds(
                    index, modal, new Rectangle());
            assertTrue("Slider hit area must stay inside the production artwork",
                    modal.contains(tracks[index]));
        }
        assertFalse("Warhead and special-carrier tracks are separate columns",
                tracks[2].overlaps(tracks[3]));
        assertFalse("Bioload and aircraft tracks are separate columns",
                tracks[1].overlaps(tracks[4]));
    }

    @Test
    public void productionArtworkFitsDesktopAndMobileFramesWithoutDistortion() {
        Rectangle[] mapFrames = {
                new Rectangle(0f, 0f, 380f, 360f),
                new Rectangle(120f, 30f, 620f, 340f),
                new Rectangle(40f, 20f, 1040f, 410f)
        };

        for (Rectangle mapFrame : mapFrames) {
            Rectangle modal = ProductionScreenLayout.setModalBounds(
                    mapFrame, new Rectangle());

            assertTrue("The production artwork must fit inside the battlefield",
                    mapFrame.contains(modal));
            assertEquals("The source Flash artwork aspect ratio must be preserved",
                    ProductionScreenLayout.ART_WIDTH / ProductionScreenLayout.ART_HEIGHT,
                    modal.width / modal.height, 0.001f);
            assertEquals("The production modal remains centered",
                    mapFrame.x + mapFrame.width / 2f,
                    modal.x + modal.width / 2f, 0.001f);
            assertEquals("The production modal remains centered vertically",
                    mapFrame.y + mapFrame.height / 2f,
                    modal.y + modal.height / 2f, 0.001f);
        }
    }

    @Test
    public void specialCarrierTrackKeepsItsOriginalBoundsWhileTechnologyIsLocked() {
        Rectangle modal = new Rectangle(0f, 0f,
                ProductionScreenLayout.ART_WIDTH, ProductionScreenLayout.ART_HEIGHT);
        Rectangle track = ProductionScreenLayout.setSliderHitBounds(
                2, modal, new Rectangle());
        Rectangle zeroHandle = ProductionScreenLayout.setHandleBounds(
                2, 0, modal, new Rectangle());
        Rectangle fullHandle = ProductionScreenLayout.setHandleBounds(
                2, 100, modal, new Rectangle());

        assertTrue(track.contains(zeroHandle.x + zeroHandle.width / 2f,
                zeroHandle.y + zeroHandle.height / 2f));
        assertTrue(track.contains(fullHandle.x + fullHandle.width / 2f,
                fullHandle.y + fullHandle.height / 2f));
        assertEquals(96.5f, fullHandle.x + fullHandle.width / 2f
                - (zeroHandle.x + zeroHandle.width / 2f), 0.001f);
    }

    @Test
    public void footerHitTargetsFollowTheAuthoredCropWhenScaled() {
        Rectangle modal = new Rectangle(12f, 18f, 730f, 550f);
        Rectangle cancel = ProductionScreenLayout.setFooterButtonBounds(modal, false, new Rectangle());
        Rectangle accept = ProductionScreenLayout.setFooterButtonBounds(modal, true, new Rectangle());
        assertEquals(58.4f, cancel.x, .001f);
        assertEquals(560.4f, accept.x, .001f);
        assertEquals(25f, cancel.y, .001f);
        assertEquals(cancel.y, accept.y, .001f);
        assertEquals(110f, accept.width, .001f);
        assertEquals(48f, accept.height, .001f);
        assertFalse(cancel.overlaps(accept));
    }

    @Test
    public void sourceSliderUsesTenPercentStepsAndSourceMidpointRounding() {
        Rectangle modal = new Rectangle(0f, 0f,
                ProductionScreenLayout.ART_WIDTH, ProductionScreenLayout.ART_HEIGHT);
        // RealTest slide1 starts at stage x=213.05 and the phone crop starts at x=205.
        float origin = 8.05f;
        assertEquals(0, ProductionScreenLayout.percentAt(0, modal, origin - 5f, 100));
        assertEquals(20, ProductionScreenLayout.percentAt(0, modal, origin + 29f, 100));
        assertEquals(40, ProductionScreenLayout.percentAt(0, modal, origin + 49f, 100));
        assertEquals(50, ProductionScreenLayout.percentAt(0, modal, origin + 49.12f, 100));
        assertEquals(50, ProductionScreenLayout.percentAt(0, modal, origin + 55.9f, 100));
        assertEquals(60, ProductionScreenLayout.percentAt(0, modal, origin + 56.2f, 100));
        assertEquals(80, ProductionScreenLayout.percentAt(0, modal, origin + 80f, 100));
        assertEquals(100, ProductionScreenLayout.percentAt(0, modal, origin + 100f, 100));
        assertEquals(60, ProductionScreenLayout.percentAt(3, modal, 242.05f + 56.2f, 100));
    }

    @Test
    public void screenTouchClampsToTheRemainingBudgetAndKeepsEndpointsExact() {
        Rectangle modal = new Rectangle(12f, 18f, 408f, 305f);
        Rectangle endHandle = ProductionScreenLayout.setHandleBounds(
                0, 100, modal, new Rectangle());
        float endX = endHandle.x + endHandle.width / 2f;

        assertEquals(100, ProductionScreenLayout.percentAt(0, modal, endX, 100));
        assertEquals(50, ProductionScreenLayout.percentAt(0, modal,
                modal.x + 61.028f * (modal.width / ProductionScreenLayout.ART_WIDTH), 55));
        assertEquals(55, ProductionScreenLayout.percentAt(0, modal,
                modal.x + (13.5f + 96.5f * 0.92f)
                        * (modal.width / ProductionScreenLayout.ART_WIDTH), 55));
    }

    @Test
    public void draggingFromTheHandlePreservesTheSourceGrabOffset() {
        Rectangle modal = new Rectangle(20f, 30f,
                ProductionScreenLayout.ART_WIDTH, ProductionScreenLayout.ART_HEIGHT);
        Rectangle handle = ProductionScreenLayout.setHandleBounds(
                0, 30, modal, new Rectangle());
        float handleCenterX = handle.x + handle.width / 2f;
        float pointerDownX = handleCenterX + 4f;

        float offset = ProductionScreenLayout.handleGrabOffset(modal, handle, pointerDownX);
        assertEquals(9.7f, offset, .001f);
        int afterDrag = ProductionScreenLayout.percentAt(0, modal, pointerDownX + 6f, offset, 100);
        assertEquals("A short drag keeps the original clip registration", 30, afterDrag);
        assertEquals("Treating the drag as a track tap would incorrectly snap to 40%", 40,
                ProductionScreenLayout.percentAt(0, modal, pointerDownX + 6f, 100));
    }

    @Test
    public void specialCarrierProgressBarsRespectTheirBounds() {
        Rectangle modal = new Rectangle(0f, 0f,
                ProductionScreenLayout.ART_WIDTH, ProductionScreenLayout.ART_HEIGHT);
        Rectangle empty = ProductionScreenLayout.setSpecialStatFillBounds(
                0, 0f, modal, new Rectangle());
        Rectangle full = ProductionScreenLayout.setSpecialStatFillBounds(
                0, 1.5f, modal, new Rectangle());

        assertEquals(0f, empty.width, 0.001f);
        assertEquals(full.x, empty.x, 0.001f);
        assertTrue(full.width < 97f);
        assertTrue(full.height > 0f);
    }
}
