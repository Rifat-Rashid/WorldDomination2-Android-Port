package com.example.worlddomination.game.ui;

import com.badlogic.gdx.math.Rectangle;
import com.example.worlddomination.game.simulation.GameState;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public final class ActionScreenLayoutTest {
    @Test
    public void researchClipsUseTheirAuthoredGroupsAndStagePositions() {
        // Stage origins and desireGroup read from the original running tech1..tech7.
        int[] groups = {1, 6, 7, 2, 3, 4, 5};
        float[] stageX = {214.05f, 215.05f, 345.05f, 445.05f, 445.05f, 214.05f, 214.05f};
        float[] stageY = {175.05f, 228.05f, 174.05f, 172.05f, 216.05f, 277.05f, 330.05f};
        Rectangle modal = new Rectangle(0, 0, 365, 275);
        for (int clip = 0; clip < groups.length; clip++) {
            int card = TechnologyScreenLayout.cardForFlashClip(clip);
            assertEquals(groups[clip], TechnologyScreenLayout.sourceGroupAtCard(card));
            Rectangle box = TechnologyScreenLayout.setCardBounds(card, modal, new Rectangle());
            assertEquals(stageX[clip], 205 + box.x, 0.001f);
            assertEquals(stageY[clip], 135 + modal.height - box.y - box.height, 0.001f);
        }
    }

    @Test
    public void everyNavigationActionAndSkipOpenTheirCenterDetails() {
        GameState.Action[] navigation = GameState.Action.navigationValues();
        assertEquals(9, navigation.length);
        for (GameState.Action action : navigation) {
            assertTrue(action.name(), ActionScreenLayout.opensCenterDialog(action));
        }
        assertTrue(ActionScreenLayout.opensCenterDialog(GameState.Action.SKIP));
        assertFalse(ActionScreenLayout.opensCenterDialog(null));
    }

    @Test
    public void technologyCardsFollowSourceCategoryOrderAndFitWithoutOverlap() {
        int[] expectedGroups = {1, 6, 4, 5, 7, 2, 3};
        Rectangle modal = new Rectangle(130f, 40f, 335f, 253f);
        Rectangle titleBar = new Rectangle(modal.x + 3f, modal.y + modal.height - 29f,
                modal.width - 6f, 25f);
        Rectangle[] cards = new Rectangle[TechnologyScreenLayout.CARD_COUNT];
        for (int i = 0; i < cards.length; i++) {
            assertEquals(expectedGroups[i], TechnologyScreenLayout.sourceGroupAtCard(i));
            assertEquals(i, TechnologyScreenLayout.cardIndexForGroup(expectedGroups[i]));
            cards[i] = TechnologyScreenLayout.setCardBounds(i, modal, new Rectangle());
            assertTrue(modal.contains(cards[i]));
            assertFalse("Category cards stay below the title bar", cards[i].overlaps(titleBar));
            for (int previous = 0; previous < i; previous++) {
                assertFalse(cards[i].overlaps(cards[previous]));
            }
        }

        Rectangle selected = TechnologyScreenLayout.setSelectedBounds(modal, new Rectangle());
        assertTrue(modal.contains(selected));
        for (Rectangle card : cards) {
            assertFalse("Selected technology summary stays below the category grid",
                    selected.overlaps(card));
        }
    }

    @Test
    public void technologyTouchTargetsMatchTheOriginalFlashPanelPositions() {
        Rectangle modal = new Rectangle(50f, 30f, 365f, 275f);
        Rectangle first = TechnologyScreenLayout.setCardBounds(0, modal, new Rectangle());
        Rectangle specialCarrier = TechnologyScreenLayout.setCardBounds(4, modal,
                new Rectangle());
        Rectangle warheads = TechnologyScreenLayout.setCardBounds(5, modal, new Rectangle());
        Rectangle bioloads = TechnologyScreenLayout.setCardBounds(6, modal, new Rectangle());

        assertEquals(modal.x + 9.05f, first.x, 0.001f);
        assertEquals(modal.y + 275f - 39f - 50f - 1.05f, first.y, 0.001f);
        assertEquals(modal.x + 140.05f, specialCarrier.x, 0.001f);
        assertEquals(modal.y + 275f - 38f - 89f - 1.05f, specialCarrier.y, 0.001f);
        assertEquals(modal.x + 240.05f, warheads.x, 0.001f);
        assertEquals(modal.x + 240.05f, bioloads.x, 0.001f);
        assertTrue(ActionScreenLayout.opensCenterDialog(GameState.Action.RESEARCH));
    }

    @Test
    public void researchTextFieldsMatchTheirFlashTimelinePositions() {
        assertEquals(52.25f, TechnologyScreenLayout.cardCostX(0), 0.001f);
        assertEquals(47.25f, TechnologyScreenLayout.cardCostBaselineTop(0), 0.001f);
        assertEquals(148.75f, TechnologyScreenLayout.cardCostBaselineTop(2), 0.001f);
        assertEquals(146.65f, TechnologyScreenLayout.cardCostX(4), 0.001f);
        assertEquals(115.75f, TechnologyScreenLayout.cardCostBaselineTop(4), 0.001f);
        assertEquals(144.55f, TechnologyScreenLayout.selectedNamesTextTop(), 0.001f);
        assertEquals(145.05f, TechnologyScreenLayout.selectedCostsTextTop(), 0.001f);
        assertEquals(227.15f, TechnologyScreenLayout.estimatedTotalTextTop(), 0.001f);
    }

    @Test
    public void centerViewButtonClearsTheDetailsArtworkAndConsoleOnCompactLayouts() {
        Rectangle console = new Rectangle(10f, 21f, 255f, 64f);
        for (float frameWidth : new float[]{380f, 470f}) {
            Rectangle frame = new Rectangle(10f, 90f, frameWidth, 273f);
            float mapWidth = Math.min(frameWidth - 12f, 261f * 523f / 318f);
            float mapHeight = mapWidth * 318f / 523f;
            Rectangle map = new Rectangle(frame.x + (frameWidth - mapWidth) / 2f,
                    frame.y + (frame.height - mapHeight) / 2f, mapWidth, mapHeight);
            Rectangle modal = ProductionScreenLayout.setModalBounds(frame, new Rectangle());
            Rectangle original = new Rectangle(map.x + map.width - 52f,
                    map.y + map.height - 24f, 50f, 22f);

            assertTrue("The previous placement covers the right side of the dialog", original.overlaps(modal));
            Rectangle button = ActionScreenLayout.setCenterViewButtonBounds(map, frame, modal, new Rectangle());
            assertTrue(frame.contains(button));
            assertFalse(button.overlaps(modal));
            assertFalse(button.overlaps(console));
            assertTrue("The button retains space for the DETAILS caption", button.width >= 37f);
            assertEquals(original.height, button.height, 0f);
            assertEquals(original.y, button.y, 0f);
        }
    }

    @Test
    public void centerViewButtonKeepsTheOriginalMapAnchorWhenThereIsRoom() {
        Rectangle frame = new Rectangle(10f, 90f, 600f, 273f);
        Rectangle map = new Rectangle(30f, 96f, 560f, 261f);
        Rectangle modal = ProductionScreenLayout.setModalBounds(frame, new Rectangle());
        Rectangle original = new Rectangle(map.x + map.width - 52f,
                map.y + map.height - 24f, 50f, 22f);

        assertEquals(original, ActionScreenLayout.setCenterViewButtonBounds(map, frame, modal, new Rectangle()));
    }

    @Test
    public void informationRowsUseTheFormerTitleSpaceAndFitInsideThePanel() {
        Rectangle panel = new Rectangle(0f, 0f, 190f, 82f);
        float scale = InformationPanelLayout.fontScale(panel, 15f);
        float renderedLineHeight = scale * 15f;
        float rowHeight = InformationPanelLayout.rowHeight(panel);
        float firstRowTop = InformationPanelLayout.rowCenter(panel, 0) + renderedLineHeight / 2f;
        float lastRowBottom = InformationPanelLayout.rowCenter(panel, 4) - renderedLineHeight / 2f;

        assertTrue("Funds row clears the outer frame", firstRowTop <= panel.y + panel.height - 4f);
        assertTrue("Removing the title makes labels larger", scale > 0.64f);
        assertTrue("All five rows retain readable spacing",
                rowHeight >= renderedLineHeight);
        assertTrue("Spy row remains above the bottom panel frame", lastRowBottom >= panel.y + 8f);
        assertTrue(InformationPanelLayout.barY(panel, 1)
                < InformationPanelLayout.rowCenter(panel, 1));
    }

    @Test
    public void informationBarsSitInsideTheirRowsInsteadOfOnTextBaselines() {
        Rectangle panel = new Rectangle(0f, 20f, 190f, 82f);
        float baseline = InformationPanelLayout.rowCenter(panel, 2);
        float barY = InformationPanelLayout.barY(panel, 2);

        assertTrue("Bars are vertically centered in the label row", barY < baseline);
        assertTrue("Bars remain below the preceding row", barY + InformationPanelLayout.BAR_HEIGHT
                < InformationPanelLayout.rowCenter(panel, 1));
        assertTrue("Bars remain within their own row", barY
                < baseline + InformationPanelLayout.rowHeight(panel));
    }
}
