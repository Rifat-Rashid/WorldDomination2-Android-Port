package com.example.worlddomination.game.ui;

import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;
import com.example.worlddomination.game.simulation.GameState;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.junit.Test;
import static org.junit.Assert.*;

public final class ActionSlotAnimationTest {
    @Test
    public void bothEmptySlotsStartOpenWithoutInventingQueuedActions() {
        GameState state = new GameState(1, 17L);
        ActionSlotAnimation animation = new ActionSlotAnimation();
        animation.synchronize(state, false, false, 0);
        assertEquals(10, animation.getFrame(0));
        assertEquals(10, animation.getFrame(1));
        assertNull(animation.getDisplayedAction(0));
        assertNull(animation.getDisplayedAction(1));
        assertEquals(0, state.getQueuedActionCount());
        assertFalse(animation.isAnimating());
    }

    @Test
    public void selectingPreviewsTheFirstFreeSlotAndAcceptingKeepsItsLabel() {
        GameState state = new GameState(1, 17L);
        ActionSlotAnimation animation = new ActionSlotAnimation();
        state.selectAction(GameState.Action.RESOURCES);
        animation.synchronize(state, false, false, 0);
        assertEquals(GameState.Action.RESOURCES, animation.getDisplayedAction(0));
        assertNull(animation.getDisplayedAction(1));
        assertEquals(0, state.getQueuedActionCount());
        for (int tick = 0; tick < 9; tick++) {
            animation.tick();
        }
        assertEquals(1f, animation.getLabelAlpha(0), 0f);
        assertTrue(state.acceptSelectedAction());
        animation.synchronize(state, false, false, 0);
        animation.tick();
        assertEquals(11, animation.getFrame(0));
        assertEquals(GameState.Action.RESOURCES, animation.getDisplayedAction(0));
        state.selectAction(GameState.Action.MASS_MEDIA);
        animation.synchronize(state, false, false, 0);
        assertEquals(GameState.Action.RESOURCES, animation.getDisplayedAction(0));
        assertEquals(GameState.Action.MASS_MEDIA, animation.getDisplayedAction(1));
        assertEquals(1, state.getQueuedActionCount());
    }

    @Test
    public void cancellingPreviewClearsItsLabelAndKeepsTheSlotOpen() {
        GameState state = new GameState(1, 17L);
        ActionSlotAnimation animation = new ActionSlotAnimation();
        state.selectAction(GameState.Action.PRODUCTION);
        animation.synchronize(state, false, false, 0);
        assertEquals(GameState.Action.PRODUCTION, animation.getDisplayedAction(0));
        state.cancelSelection();
        animation.synchronize(state, false, false, 0);
        animation.tick();
        assertNull(animation.getDisplayedAction(0));
        assertEquals(10, animation.getFrame(0));
        assertEquals(0, state.getQueuedActionCount());
    }

    @Test
    public void bothAcceptedSlotsRemainSetAndClearingReturnsThemToOpen() {
        GameState state = new GameState(1, 17L);
        ActionSlotAnimation animation = new ActionSlotAnimation();
        state.selectAction(GameState.Action.RESOURCES);
        assertTrue(state.acceptSelectedAction());
        state.selectAction(GameState.Action.MASS_MEDIA);
        assertTrue(state.acceptSelectedAction());
        animation.synchronize(state, false, false, 0);
        animation.tick();
        assertEquals(11, animation.getFrame(0));
        assertEquals(11, animation.getFrame(1));
        state.clearQueuedActions();
        animation.synchronize(state, false, false, 0);
        animation.tick();
        assertEquals(10, animation.getFrame(0));
        assertEquals(10, animation.getFrame(1));
        assertNull(animation.getDisplayedAction(0));
        assertNull(animation.getDisplayedAction(1));
    }

    @Test
    public void tubeFrameCuesPlayOncePerMatchingDirectionOnBothSlots() throws Exception {
        JsonValue source;
        try (InputStream input = getClass().getResourceAsStream("/source-action-tube-cues.json")) {
            assertNotNull(input);
            source = new JsonReader().parse(input);
        }
        GameState state = new GameState(1, 17L);
        state.selectAction(GameState.Action.RESOURCES);
        assertTrue(state.acceptSelectedAction());
        state.selectAction(GameState.Action.MASS_MEDIA);
        assertTrue(state.acceptSelectedAction());

        List<ActionSlotAnimation.FrameCue> heard = new ArrayList<>();
        ActionSlotAnimation animation = new ActionSlotAnimation(heard::add);
        animation.synchronize(state, false, false, 0f);
        animation.tick();
        assertTrue("Accepting from the default-open position does not cross a cue", heard.isEmpty());
        animation.synchronize(state, true, false, 0f);
        assertCueAtFrame(animation, heard, source.get("closing").getInt("frame"), ActionSlotAnimation.FrameCue.CLOSE);

        state.clearQueuedActions();
        animation.synchronize(state, false, false, 0f);
        assertCueAtFrame(animation, heard, source.get("opening").getInt("frame"), ActionSlotAnimation.FrameCue.OPEN);
    }

    private static void assertCueAtFrame(ActionSlotAnimation animation, List<ActionSlotAnimation.FrameCue> heard,
                                         int sourceFrame, ActionSlotAnimation.FrameCue cue) {
        int crossings = 0;
        for (int tick = 0; tick < 13; tick++) {
            int before = animation.getFrame(0);
            animation.tick();
            if (animation.getFrame(0) == sourceFrame && before != sourceFrame) {
                assertEquals(Arrays.asList(cue, cue), heard);
                crossings++;
            } else assertEquals(Collections.emptyList(), heard);
            heard.clear();
        }
        assertEquals(1, crossings);
    }

    @Test
    public void confirmationClosesFirstTubeThenSecondAfterTwoHundredMilliseconds() {
        GameState state = new GameState(1, 17L);
        state.selectAction(GameState.Action.RESOURCES);
        assertTrue(state.acceptSelectedAction());
        state.selectAction(GameState.Action.MASS_MEDIA);
        assertTrue(state.acceptSelectedAction());
        ActionSlotAnimation animation = new ActionSlotAnimation();
        animation.synchronize(state, false, false, 0);
        animation.tick();
        animation.synchronize(state, false, true, 0);
        animation.tick();
        assertEquals(10, animation.getFrame(0));
        assertEquals(11, animation.getFrame(1));
        animation.synchronize(state, false, true, 0.2f);
        animation.tick();
        assertEquals(9, animation.getFrame(0));
        assertEquals(10, animation.getFrame(1));
        for (int i = 0; i < 10; i++) animation.tick();
        assertEquals(1, animation.getFrame(0));
        assertEquals(1, animation.getFrame(1));
        assertEquals(0f, animation.getLabelAlpha(0), 0f);
        assertEquals(2, state.getQueuedActionCount());
    }

    @Test
    public void playbackRetainsTheResolvedSlotsWithoutRestartingTubeSounds() {
        GameState state = new GameState(1, 17L);
        state.selectAction(GameState.Action.MASS_MEDIA);
        assertTrue(state.acceptSelectedAction());
        state.selectAction(GameState.Action.RESOURCES);
        assertTrue(state.acceptSelectedAction());
        state.confirmTurn();
        assertEquals(0, state.getQueuedActionCount());

        List<ActionSlotAnimation.FrameCue> heard = new ArrayList<>();
        ActionSlotAnimation animation = new ActionSlotAnimation(heard::add);
        animation.showPlaybackOrders(state);
        assertEquals(GameState.Action.MASS_MEDIA, animation.getDisplayedAction(0));
        assertEquals(GameState.Action.RESOURCES, animation.getDisplayedAction(1));
        assertEquals(ActionSlotAnimation.SET_FRAME, animation.getFrame(0));
        assertEquals(ActionSlotAnimation.SET_FRAME, animation.getFrame(1));
        assertEquals(1f, animation.getLabelAlpha(0), 0f);
        assertFalse(animation.isAnimating());
        animation.tick();

        animation.beginPlaybackReturn();
        for (int expected = 10; expected >= 1; expected--) {
            animation.synchronize(state, false, false, 0f);
            animation.tick();
            assertEquals(expected, animation.getFrame(0));
            assertEquals(expected, animation.getFrame(1));
            assertEquals(GameState.Action.MASS_MEDIA, animation.getDisplayedAction(0));
            assertEquals(GameState.Action.RESOURCES, animation.getDisplayedAction(1));
        }
        assertEquals(0f, animation.getLabelAlpha(0), 0f);
        animation.synchronize(state, false, false, 0f);
        animation.tick();
        assertNull(animation.getDisplayedAction(0));
        assertNull(animation.getDisplayedAction(1));
        assertEquals(ActionSlotAnimation.OPEN_FRAME, animation.getFrame(0));
        assertEquals(ActionSlotAnimation.OPEN_FRAME, animation.getFrame(1));
        assertTrue(heard.isEmpty());
    }

    @Test
    public void freshSelectionReplacesTheHeldLabelInItsOwnReturningSlot() {
        GameState state = new GameState(1, 17L);
        state.selectAction(GameState.Action.MASS_MEDIA);
        assertTrue(state.acceptSelectedAction());
        state.selectAction(GameState.Action.RESOURCES);
        assertTrue(state.acceptSelectedAction());
        state.confirmTurn();

        ActionSlotAnimation animation = new ActionSlotAnimation();
        animation.showPlaybackOrders(state);
        animation.beginPlaybackReturn();
        animation.tick();
        state.selectAction(GameState.Action.MASS_MEDIA);
        animation.synchronize(state, false, false, 0f);
        assertEquals(GameState.Action.MASS_MEDIA, animation.getDisplayedAction(0));
        assertEquals(0f, animation.getLabelAlpha(0), 0f);
        assertTrue(state.acceptSelectedAction());
        animation.synchronize(state, false, false, 0f);
        animation.tick();
        assertEquals(GameState.Action.MASS_MEDIA, animation.getDisplayedAction(0));
        assertEquals(ActionSlotAnimation.SET_FRAME, animation.getFrame(0));
        assertEquals(GameState.Action.RESOURCES, animation.getDisplayedAction(1));
        assertEquals(9, animation.getFrame(1));
    }

    @Test
    public void planningKeepsHumanTubesClosedAndIdleRestoresDefaultOpen() {
        GameState state = new GameState(1, 17L);
        ActionSlotAnimation animation = new ActionSlotAnimation();
        animation.synchronize(state, true, false, 0);
        for (int tick = 0; tick < 10; tick++) animation.tick();
        assertEquals(1, animation.getFrame(0));
        assertEquals(1, animation.getFrame(1));
        assertNull(animation.getDisplayedAction(0));
        assertNull(animation.getDisplayedAction(1));
        assertFalse(animation.isAnimating());
        animation.synchronize(state, false, false, 0);
        for (int tick = 0; tick < 9; tick++) animation.tick();
        assertEquals(10, animation.getFrame(0));
        assertEquals(10, animation.getFrame(1));
    }
}
