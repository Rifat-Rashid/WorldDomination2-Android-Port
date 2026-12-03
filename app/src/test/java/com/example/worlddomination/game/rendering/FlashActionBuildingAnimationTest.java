package com.example.worlddomination.game.rendering;

import com.example.worlddomination.game.simulation.GameState;
import com.example.worlddomination.game.simulation.WeaponId;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public final class FlashActionBuildingAnimationTest {
    @Test
    public void resourcePumpMatchesTheReadOnlySourceLoop() {
        FlashActionBuildingAnimation animation = new FlashActionBuildingAnimation(
                eventFor(GameState.Action.RESOURCES));
        int[] ticks = {0, 1, 10, 24, 31, 32, 48, 64};
        int[] sourceFrames = {1, 2, 11, 25, 1, 2, 18, 3};
        assertFrameTrace(animation, FlashActionBuildingAnimation.RESOURCE_PUMP_SYMBOL_ID,
                31, ticks, sourceFrames);
        assertTrue(animation.isAnimating());
    }

    @Test
    public void researchLightMatchesTheReadOnlySourceTwentyFiveFrameLoop() {
        FlashActionBuildingAnimation animation = new FlashActionBuildingAnimation(
                eventFor(GameState.Action.RESEARCH));
        int[] ticks = {0, 1, 10, 24, 31, 32, 48, 64};
        int[] sourceFrames = {1, 2, 11, 25, 7, 8, 24, 15};
        assertFrameTrace(animation, FlashActionBuildingAnimation.TECHNOLOGY_LIGHT_SYMBOL_ID,
                25, ticks, sourceFrames);
        assertTrue(animation.isAnimating());
        assertEquals("Religion selector frames must remain externally controlled", 0,
                animation.getNestedFrameIndex(3716, 5));
    }

    @Test
    public void factorySmokeWaitsForItsActionLabelThenStopsAtSourceFrameFortyOne() {
        GameState.ActionBuildingEvent event = eventFor(GameState.Action.PRODUCTION);
        FlashActionBuildingAnimation animation = new FlashActionBuildingAnimation(event);
        // Isolated source playback: tick 76 is stopped at frame 1; the Production
        // label at tick 77 calls play(); ticks 78/116/117 show frames 2/40/41.
        for (int tick = 1; tick <= 77; tick++) {
            animation.tick();
        }
        assertEquals(0, SourceActionLabelMapping.selectionSlot(List.of(event), event.playerId,
                GameState.Action.RESOURCES));
        assertEquals(0, animation.getNestedFrameIndex(3996, 50));
        assertFalse(animation.isAnimating());
        animation.playSelection(GameState.Action.PRODUCTION);
        assertTrue(animation.isAnimating());
        assertFrameTrace(animation, 3996, 50,
                new int[]{0, 1, 39, 40, 83}, new int[]{1, 2, 40, 41, 41});
        assertFalse(animation.isAnimating());
    }

    @Test
    public void factorySpyStartsItsRingAndSmokeDuringProductionReveal() {
        GameState game = new GameState(1, 17L);
        GameState.WeaponState spy = game.getHuman().getWeapons().get(WeaponId.SPY1);
        spy.active = true;
        spy.inStock = 1;
        game.selectAction(GameState.Action.ATTACK);
        assertTrue(game.configureAttack(1, 0, WeaponId.SPY1));
        assertTrue(game.selectSpyBuilding("factory"));
        assertTrue(game.acceptSelectedAction());
        game.selectAction(GameState.Action.RESOURCES);
        assertTrue(game.acceptSelectedAction());
        game.confirmTurn();

        GameState.ActionBuildingEvent event = game.getLastTurnActionBuildings().stream()
                .filter(building -> building.playerId == 0 && building.action == GameState.Action.ATTACK)
                .findFirst().orElseThrow(AssertionError::new);
        assertEquals("factory", event.frameName);
        FlashActionBuildingAnimation animation = new FlashActionBuildingAnimation(event);
        assertEquals(0, SourceActionLabelMapping.selectionSlot(
                game.getLastTurnActionBuildings(), 0, GameState.Action.ATTACK));
        animation.tick();
        assertEquals(0, animation.getNestedFrameIndex(5277, 30));
        assertEquals(0, animation.getNestedFrameIndex(3996, 50));
        assertEquals(event.slot, SourceActionLabelMapping.selectionSlot(
                game.getLastTurnActionBuildings(), 0, GameState.Action.PRODUCTION));
        animation.playSelection(GameState.Action.PRODUCTION);
        animation.tick();
        assertEquals(1, animation.getNestedFrameIndex(5277, 30));
        assertEquals(1, animation.getNestedFrameIndex(3996, 50));
    }

    @Test
    public void reusingTheSameBuildingPreservesItsNestedClock() {
        GameState.ActionBuildingEvent event = eventFor(GameState.Action.RESOURCES);
        FlashActionBuildingAnimation previous = new FlashActionBuildingAnimation(event);
        for (int tick = 0; tick < 48; tick++) {
            previous.tick();
        }
        FlashActionBuildingAnimation reused = new FlashActionBuildingAnimation(event, previous);
        assertEquals(17, reused.getNestedFrameIndex(5334, 31));
        reused.tick();
        assertEquals(18, reused.getNestedFrameIndex(5334, 31));
        FlashActionBuildingAnimation changed = new FlashActionBuildingAnimation(
                eventFor(GameState.Action.RESEARCH), previous);
        assertEquals(0, changed.getNestedFrameIndex(3707, 25));
    }

    @Test
    public void replayingStoppedFactorySmokeContinuesFromFortyOneAndStopsOnWrap() {
        GameState.ActionBuildingEvent event = eventFor(GameState.Action.PRODUCTION);
        FlashActionBuildingAnimation previous = new FlashActionBuildingAnimation(event);
        previous.playSelection(GameState.Action.PRODUCTION);
        for (int tick = 0; tick < 40; tick++) {
            previous.tick();
        }
        FlashActionBuildingAnimation reused = new FlashActionBuildingAnimation(event, previous);
        reused.playSelection(GameState.Action.PRODUCTION);
        assertFrameTrace(reused, 3996, 50,
                new int[]{0, 1, 9, 10, 25}, new int[]{41, 42, 50, 1, 1});
        assertTrue("The selection highlight is still playing after factory smoke stops", reused.isAnimating());
        for (int tick = 25; tick < 30; tick++) reused.tick();
        assertFalse(reused.isAnimating());
    }

    @Test
    public void eachNationsSelectionRingPlaysThirtyFramesOnlyForItsAnnouncedAction() {
        GameState.ActionBuildingEvent event = eventFor(GameState.Action.MASS_MEDIA);
        FlashActionBuildingAnimation animation = new FlashActionBuildingAnimation(event);
        for (int i = 0; i < 30; i++) animation.tick();
        assertEquals(0, SourceActionLabelMapping.selectionSlot(List.of(event), event.playerId,
                GameState.Action.RESOURCES));
        assertEquals(0, animation.getNestedFrameIndex(5277, 30));
        animation.playSelection(GameState.Action.MASS_MEDIA);
        assertTrue(animation.isAnimating());
        for (int expected = 1; expected < 30; expected++) {
            animation.tick();
            assertEquals(expected, animation.getNestedFrameIndex(5277, 30));
        }
        animation.tick();
        assertEquals(0, animation.getNestedFrameIndex(5277, 30));
        assertFalse(animation.isAnimating());
    }

    private static void assertFrameTrace(FlashActionBuildingAnimation animation,
                                         int symbolId, int frameCount,
                                         int[] ticks, int[] oneBasedSourceFrames) {
        int elapsed = 0;
        for (int index = 0; index < ticks.length; index++) {
            while (elapsed < ticks[index]) {
                animation.tick();
                elapsed++;
            }
            assertEquals("Source nested frame at tick " + ticks[index],
                    oneBasedSourceFrames[index] - 1,
                    animation.getNestedFrameIndex(symbolId, frameCount));
        }
    }

    private static GameState.ActionBuildingEvent eventFor(GameState.Action action) {
        GameState state = new GameState(1, 17L);
        state.selectAction(action);
        if (action == GameState.Action.RESEARCH) {
            assertTrue(state.selectResearchTechnology("soldier2"));
        } else if (action == GameState.Action.PRODUCTION) {
            state.configureProduction("soldier", 20);
        }
        assertTrue(state.acceptSelectedAction());
        state.selectAction(GameState.Action.MASS_MEDIA);
        assertTrue(state.acceptSelectedAction());
        state.confirmTurn();
        for (GameState.ActionBuildingEvent event : state.getLastTurnActionBuildings()) {
            if (event.playerId == 0 && event.action == action) {
                return event;
            }
        }
        throw new AssertionError("Missing source action-building event " + action);
    }

    @Test
    public void onlyThePumpAnimatesWhenResourcesAndMassMediaAppearTogether() {
        List<GameState.ActionBuildingEvent> events = resourceAndMediaEvents();
        assertEquals(2, events.size());

        FlashActionBuildingAnimation resources =
                new FlashActionBuildingAnimation(events.get(0));
        FlashActionBuildingAnimation media =
                new FlashActionBuildingAnimation(events.get(1));
        assertEquals(GameState.Action.RESOURCES, resources.action);
        assertEquals(GameState.Action.MASS_MEDIA, media.action);
        for (int tick = 0; tick <= 21; tick++) {
            assertTrue(resources.isAnimating());
            assertFalse("Static Mass Media at source tick " + tick, media.isAnimating());
            resources.tick();
            media.tick();
        }
    }

    @Test
    public void visitingTheSameStaticFrameDoesNotStartAnAnimation() {
        GameState.ActionBuildingEvent event = resourceAndMediaEvents().get(1);
        FlashActionBuildingAnimation first = new FlashActionBuildingAnimation(event);
        FlashActionBuildingAnimation repeated = new FlashActionBuildingAnimation(event, first);
        assertFalse(first.isAnimating());
        assertFalse(repeated.isAnimating());
        repeated.tick();
        assertFalse(repeated.isAnimating());
    }

    @Test
    public void propagandaTransmitterFollowsTheCapturedSourceLoopAndStops() {
        GameState game = new GameState(0, 157L);
        game.selectAction(GameState.Action.PROPAGANDA);
        assertTrue(game.configurePropaganda(1, 4));
        assertTrue(game.acceptSelectedAction());
        game.selectAction(GameState.Action.RESOURCES);
        assertTrue(game.acceptSelectedAction());
        game.confirmTurn();
        GameState.ActionBuildingEvent event = game.getLastTurnActionBuildings().stream()
                .filter(building -> building.playerId == 0 && "propaganda".equals(building.frameName))
                .findFirst().orElseThrow();
        FlashActionBuildingAnimation animation = new FlashActionBuildingAnimation(event);
        for (int tick = 0; tick < 24; tick++) animation.tick();
        assertFalse(animation.isAnimating());
        assertEquals(0, animation.getNestedFrameIndex(4425, 109));

        animation.playPropagandaBeam(4);
        assertEquals(.75f, animation.getPropagandaBeamTint().alphaMultiplier, 0f);
        assertEquals(1f, animation.getPropagandaBeamTint().redAdd, 0f);
        assertEquals(1f, animation.getPropagandaBeamTint().greenAdd, 0f);
        int[] ticks = {0, 1, 2, 12, 18, 19, 35, 36, 52, 53, 69, 70, 71};
        int[] frames = {1, 2, 3, 13, 19, 3, 19, 3, 19, 3, 19, 1, 1};
        assertFrameTrace(animation, 4425, 109, ticks, frames);
        assertFalse(animation.isAnimating());

        animation.playPropagandaBeam(4);
        assertFrameTrace(animation, 4425, 109, new int[]{2}, new int[]{3});
        animation.playPropagandaBeam(4);
        assertEquals("Flash play does not seek an active clip",
                2, animation.getNestedFrameIndex(4425, 109));
    }

    private static List<GameState.ActionBuildingEvent> resourceAndMediaEvents() {
        GameState state = new GameState(1, 17L);
        state.selectAction(GameState.Action.RESOURCES);
        assertTrue(state.acceptSelectedAction());
        state.selectAction(GameState.Action.MASS_MEDIA);
        assertTrue(state.acceptSelectedAction());
        state.confirmTurn();
        List<GameState.ActionBuildingEvent> humanEvents = new ArrayList<>();
        for (GameState.ActionBuildingEvent event : state.getLastTurnActionBuildings()) {
            if (event.playerId == 0) {
                humanEvents.add(event);
            }
        }
        return humanEvents;
    }
}
