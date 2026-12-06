package com.example.worlddomination.game.rendering;

import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;
import com.example.worlddomination.game.simulation.GameSetup;
import com.example.worlddomination.game.simulation.GameState;
import com.example.worlddomination.game.simulation.WeaponId;
import com.example.worlddomination.game.simulation.ReferenceRandom;

import org.junit.Test;

import java.io.InputStreamReader;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.zip.GZIPInputStream;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public final class SourceBattleActionFramesTest {
    private static final int[] IDS = {4010, 4015, 4018, 4023, 4028};
    private static final int[] LENGTHS = {146, 163, 161, 121, 130};
    private static final String[] RELIGIONS = {"mus", "jew", "com", "chr", "bhu"};

    @Test
    public void firstFrameCallbacksUseShownOrderAfterRoutesNotAllListOrder() throws Exception {
        GameState.ActionBuildingEvent first = event(0, 1, "mus", "religion", 0);
        GameState.ActionBuildingEvent second = event(3, 2, "jew", "religion", 1);
        FlashActionBuildingAnimation firstClip = new FlashActionBuildingAnimation(first);
        FlashActionBuildingAnimation secondClip = new FlashActionBuildingAnimation(second);
        ReferenceRandom random = new ReferenceRandom(42L);
        ReferenceRandom expected = random.copy();
        SourceBattleActionFrames owner = new SourceBattleActionFrames();
        owner.begin(Arrays.asList(secondClip, firstClip), Arrays.asList(first, second), random);

        assertEquals(1 + expected.nextInt(109), firstClip.getNestedFrameIndex(4010, 146));
        expected.nextInt(109); // New religion parent first enters default mus.
        assertEquals(1 + expected.nextInt(109), secondClip.getNestedFrameIndex(4015, 163));
        assertEquals(expected.nextDouble(), random.nextDouble(), 0d);
    }

    @Test
    public void simultaneousWrapCallbacksFollowPhysicalDepthOrder() throws Exception {
        GameState.ActionBuildingEvent lowDepth = event(3, 2, "mus", "religion", 0);
        GameState.ActionBuildingEvent highDepth = event(0, 1, "mus", "religion", 1);
        FlashActionBuildingAnimation lowClip = new FlashActionBuildingAnimation(lowDepth);
        FlashActionBuildingAnimation highClip = new FlashActionBuildingAnimation(highDepth);
        ReferenceRandom random = new ReferenceRandom(17L);
        SourceBattleActionFrames owner = new SourceBattleActionFrames();
        owner.begin(Arrays.asList(highClip, lowClip),
                Arrays.asList(highDepth, lowDepth), random);
        ReferenceRandom expected = random.copy();
        setFlameFrame(owner, 7, 146); // ab3_2 depth 176
        setFlameFrame(owner, 0, 146); // ab0_1 depth 200

        owner.tick();
        assertEquals(1 + expected.nextInt(109), lowClip.getNestedFrameIndex(4010, 146));
        assertEquals(1 + expected.nextInt(109), highClip.getNestedFrameIndex(4010, 146));
        assertEquals(expected.nextDouble(), random.nextDouble(), 0d);
    }

    @Test
    public void allFiveReligionTimelinesWrapAtTheirAuthoredLengths() throws Exception {
        List<GameState.ActionBuildingEvent> events = new ArrayList<>();
        List<FlashActionBuildingAnimation> clips = new ArrayList<>();
        for (int player = 0; player < 5; player++) {
            GameState.ActionBuildingEvent event = event(player, 1, RELIGIONS[player],
                    "religion", player);
            events.add(event);
            clips.add(new FlashActionBuildingAnimation(event));
        }
        ReferenceRandom random = new ReferenceRandom(72L);
        ReferenceRandom expected = random.copy();
        SourceBattleActionFrames owner = new SourceBattleActionFrames();
        owner.begin(clips, events, random);
        int[] frames = new int[5];
        for (int index = 0; index < 5; index++) {
            if (index != 0) expected.nextInt(109); // Discarded default-mus child.
            frames[index] = 2 + expected.nextInt(109);
            assertEquals(frames[index] - 1,
                    clips.get(index).getNestedFrameIndex(IDS[index], LENGTHS[index]));
        }
        // Five slot-1 depths are player2, player3, player0, player1, player4.
        int[] depthOrder = {2, 3, 0, 1, 4};
        for (int tick = 1; tick <= 325; tick++) {
            owner.tick();
            for (int index : depthOrder) {
                frames[index] = frames[index] == LENGTHS[index]
                        ? 2 + expected.nextInt(109) : frames[index] + 1;
            }
            for (int index = 0; index < 5; index++) {
                assertEquals("religion " + RELIGIONS[index] + " tick " + tick,
                        frames[index] - 1,
                        clips.get(index).getNestedFrameIndex(IDS[index], LENGTHS[index]));
            }
        }
        assertEquals(expected.nextDouble(), random.nextDouble(), 0d);
    }

    @Test
    public void sameSlotReligionCarriesPhaseAcrossTurnsAndRebindsRandom() throws Exception {
        GameState.ActionBuildingEvent firstEvent = event(2, 2, "mus", "religion", 0);
        FlashActionBuildingAnimation first = new FlashActionBuildingAnimation(firstEvent);
        ReferenceRandom firstRandom = new ReferenceRandom(3L);
        SourceBattleActionFrames owner = new SourceBattleActionFrames();
        owner.begin(Arrays.asList(first), Arrays.asList(firstEvent), firstRandom);
        for (int tick = 0; tick < 23; tick++) owner.tick();
        int carried = first.getNestedFrameIndex(4010, 146);
        GameState.ActionBuildingEvent nextEvent = event(2, 2, "mus", "religion", 1);
        FlashActionBuildingAnimation next = new FlashActionBuildingAnimation(nextEvent, first);
        ReferenceRandom nextRandom = new ReferenceRandom(8L);
        ReferenceRandom expected = nextRandom.copy();
        owner.begin(Arrays.asList(next), Arrays.asList(nextEvent), nextRandom);
        assertEquals(carried, next.getNestedFrameIndex(4010, 146));
        assertEquals(0, first.getNestedFrameIndex(4010, 146));
        assertEquals("same frame must not redraw", expected.nextDouble(),
                nextRandom.copy().nextDouble(), 0d);
        owner.tick();
        assertEquals(carried + 1, next.getNestedFrameIndex(4010, 146));

        GameState.ActionBuildingEvent replacement = event(2, 2, "mus", "tech", 2);
        FlashActionBuildingAnimation technology = new FlashActionBuildingAnimation(replacement);
        owner.begin(Arrays.asList(technology), Arrays.asList(replacement), nextRandom);
        assertEquals(0, next.getNestedFrameIndex(4010, 146));
        owner.reset();
        assertEquals(0, technology.getNestedFrameIndex(4010, 146));
    }

    @Test
    public void soundVariantConsumesOnlyEnabledReligionLabelDraw() throws Exception {
        SourceBattleActionFrames owner = new SourceBattleActionFrames();
        ReferenceRandom random = new ReferenceRandom(22L);
        ReferenceRandom expected = random.copy();
        owner.begin(new ArrayList<>(), new ArrayList<>(), random);
        assertEquals(0, owner.onActionRevealed(GameState.Action.MASS_MEDIA, false));
        assertEquals(0, owner.onActionRevealed(GameState.Action.ATTACK, true));
        assertEquals(expected.nextDouble(), random.copy().nextDouble(), 0d);
        ReferenceRandom beforeSound = random.copy();
        assertEquals(1 + beforeSound.nextInt(4),
                owner.onActionRevealed(GameState.Action.MASS_MEDIA, true));
        assertEquals(beforeSound.nextDouble(), random.nextDouble(), 0d);
        owner.reset();
        assertEquals(0, owner.onActionRevealed(GameState.Action.MASS_MEDIA, false));
    }

    @Test
    public void validThreeTurnApacheUsesSourceFlameAndSoundRandomStream() throws Exception {
        GameSetup setup = new GameSetup(0L);
        setup.setDifficulty(1);
        assertTrue(setup.toggleOpponent(0));
        assertTrue(setup.toggleOpponent(1));
        GameState game = new GameState(setup);
        game.selectAction(GameState.Action.RESEARCH);
        assertTrue(game.selectResearchTechnology("soldier2"));
        assertTrue(game.acceptSelectedAction());
        queueResources(game);
        game.confirmTurn();
        game.selectAction(GameState.Action.PRODUCTION);
        assertTrue(game.configureProduction("soldier", 100));
        assertTrue(game.acceptSelectedAction());
        queueResources(game);
        game.confirmTurn();
        game.selectAction(GameState.Action.ATTACK);
        assertTrue(game.configureAttack(1, 0, WeaponId.SOLDIER2));
        assertTrue(game.acceptSelectedAction());
        queueResources(game);
        game.confirmTurn();
        GameState.CombatEvent attack = null;
        for (GameState.CombatEvent event
                : game.getLastTurnCombatEventsInSourcePresentationOrder()) {
            if (event.attackerPlayerId == 0 && event.weaponName == WeaponId.SOLDIER2) attack = event;
        }
        assertTrue(attack != null);
        ReferenceRandom random = game.createBattlePresentationRandomCopy();
        String anchorsJson = new String(Files.readAllBytes(projectAsset(
                "original/runtime/battle_anchors.json")), StandardCharsets.UTF_8);
        Map<String, FlashBattleRoutes.Point> anchors = FlashBattleRoutes.parseAnchors(anchorsJson);
        FlashBattleRoutes.createSoldierTwoAttack(attack.attackerPlayerId,
                attack.defenderPlayerId, attack.cityIndex, attack.actionBuildingSlot,
                anchors, random);
        assertEquals(0.9086575543967805, random.copy().nextDouble(), 0d);
        List<GameState.ActionBuildingEvent> shown = game.getLastTurnActionBuildings();
        List<FlashActionBuildingAnimation> all = new ArrayList<>();
        for (GameState.ActionBuildingEvent event : shown) {
            for (int index = all.size() - 1; index >= 0; index--) {
                FlashActionBuildingAnimation prior = all.get(index);
                if (prior.playerId == event.playerId && prior.slot == event.slot) all.remove(index);
            }
            all.add(new FlashActionBuildingAnimation(event));
        }
        SourceBattleActionFrames owner = new SourceBattleActionFrames();
        owner.begin(all, shown, random);
        assertEquals("source host construction", 0.4740046511372964,
                random.copy().nextDouble(), 0d);
        SourceBattleInterfaceFrames center = new SourceBattleInterfaceFrames();
        center.begin();
        TurnPlaybackSequence labels = new TurnPlaybackSequence();
        List<GameState.Action> actions = new ArrayList<>();
        for (GameState.ActionBuildingEvent event : shown) actions.add(event.action);
        labels.begin(actions);
        for (int tick = 1; tick <= 290; tick++) {
            owner.tick();
            center.tick(random);
            owner.onActionRevealed(labels.advance(1f / 24f), true);
        }
        assertEquals("source before first marine activation", 0.8943997782145745,
                random.copy().nextDouble(), 0d);
        assertEquals("source unit3 x at tick 291", 178, 160 + random.nextInt(21));
    }

    @Test
    public void newNonDefaultReligionRunsBothSourceFrameOneCallbacks() throws Exception {
        GameState.ActionBuildingEvent event = event(4, 1, "bhu", "religion", 0);
        FlashActionBuildingAnimation clip = new FlashActionBuildingAnimation(event);
        ReferenceRandom random = new ReferenceRandom(0L);
        ReferenceRandom expected = random.copy();
        expected.nextInt(109); // Symbol4085 frame1 -> flame4010.
        int expectedFrame = 1 + expected.nextInt(109); // frame5 -> flame4028.
        SourceBattleActionFrames owner = new SourceBattleActionFrames();
        owner.begin(Arrays.asList(clip), Arrays.asList(event), random);
        assertEquals(expectedFrame, clip.getNestedFrameIndex(4028, 130));
        assertEquals(expected.nextDouble(), random.copy().nextDouble(), 0d);
        ReferenceRandom retained = random.copy();
        owner.begin(Arrays.asList(clip), Arrays.asList(event), random);
        assertEquals("same physical child does not reenter frame1", retained.nextDouble(),
                random.copy().nextDouble(), 0d);
        owner.reset();
        expected = random.copy();
        expected.nextInt(109);
        expectedFrame = 1 + expected.nextInt(109);
        owner.begin(Arrays.asList(clip), Arrays.asList(event), random);
        assertEquals("fresh parent recreates both children", expectedFrame,
                clip.getNestedFrameIndex(4028, 130));
        assertEquals(expected.nextDouble(), random.copy().nextDouble(), 0d);
    }

    @Test
    public void occupiedDepthSwapsChangeSimultaneousFlameCallbackOrder() throws Exception {
        GameState.ActionBuildingEvent first = event(0, 1, "mus", "religion", 0);
        GameState.ActionBuildingEvent second = event(3, 2, "mus", "religion", 1);
        FlashActionBuildingAnimation firstClip = new FlashActionBuildingAnimation(first);
        FlashActionBuildingAnimation secondClip = new FlashActionBuildingAnimation(second);
        BattlefieldDisplayState display = new BattlefieldDisplayState();
        SourceDisplayList.Entry<BattlefieldDisplayState.Item> high = display.attach(
                BattlefieldDisplayState.Kind.ACTION_BUILDING, 0, "ab0_1", firstClip, 200);
        SourceDisplayList.Entry<BattlefieldDisplayState.Item> low = display.attach(
                BattlefieldDisplayState.Kind.ACTION_BUILDING, 7, "ab3_2", secondClip, 176);
        ReferenceRandom random = new ReferenceRandom(17L);
        SourceBattleActionFrames owner = new SourceBattleActionFrames();
        owner.begin(Arrays.asList(firstClip, secondClip), Arrays.asList(first, second), random);
        setFlameFrame(owner, 0, 146);
        setFlameFrame(owner, 7, 146);
        display.clips().swapDepths(high, low);
        ReferenceRandom expected = random.copy();
        owner.tick(display);
        assertEquals(1 + expected.nextInt(109), firstClip.getNestedFrameIndex(4010, 146));
        assertEquals(1 + expected.nextInt(109), secondClip.getNestedFrameIndex(4010, 146));
        assertEquals(expected.nextDouble(), random.copy().nextDouble(), 0d);
        display.remove(low);
        setFlameFrame(owner, 0, 146);
        setFlameFrame(owner, 7, 146);
        int detachedFrame = secondClip.getNestedFrameIndex(4010, 146);
        expected = random.copy();
        owner.tick(display);
        assertEquals(1 + expected.nextInt(109), firstClip.getNestedFrameIndex(4010, 146));
        assertEquals("detached parent never advances", detachedFrame,
                secondClip.getNestedFrameIndex(4010, 146));
        assertEquals(expected.nextDouble(), random.copy().nextDouble(), 0d);
    }

    @Test
    public void frameStartCaptureSurvivesUnitSwapAndSkipsReplacedEntry() throws Exception {
        GameState.ActionBuildingEvent highEvent = event(0, 1, "mus", "religion", 0);
        GameState.ActionBuildingEvent lowEvent = event(3, 2, "mus", "religion", 1);
        FlashActionBuildingAnimation highClip = new FlashActionBuildingAnimation(highEvent);
        FlashActionBuildingAnimation lowClip = new FlashActionBuildingAnimation(lowEvent);
        BattlefieldDisplayState display = new BattlefieldDisplayState();
        SourceDisplayList.Entry<BattlefieldDisplayState.Item> high = display.attach(
                BattlefieldDisplayState.Kind.ACTION_BUILDING, 0, "ab0_1", highClip, 200);
        SourceDisplayList.Entry<BattlefieldDisplayState.Item> low = display.attach(
                BattlefieldDisplayState.Kind.ACTION_BUILDING, 7, "ab3_2", lowClip, 176);
        ReferenceRandom random = new ReferenceRandom(31L);
        SourceBattleActionFrames owner = new SourceBattleActionFrames();
        owner.begin(Arrays.asList(highClip, lowClip),
                Arrays.asList(highEvent, lowEvent), random);
        setFlameFrame(owner, 0, 146);
        setFlameFrame(owner, 7, 146);

        // MovieClipHost takes a physical walk snapshot before Unit callbacks.
        owner.captureFrameOrder(display); // low, high
        display.clips().swapDepths(high, low); // Unit moves high ahead of low.
        ReferenceRandom expected = random.copy();
        owner.tickCapturedFrame();
        assertEquals("old low entry consumes the first wrap draw",
                1 + expected.nextInt(109), lowClip.getNestedFrameIndex(4010, 146));
        assertEquals("old high entry consumes the second wrap draw",
                1 + expected.nextInt(109), highClip.getNestedFrameIndex(4010, 146));
        assertEquals(expected.nextDouble(), random.copy().nextDouble(), 0d);

        setFlameFrame(owner, 0, 146);
        setFlameFrame(owner, 7, 146);
        owner.captureFrameOrder(display); // now high, low
        int unchangedHighFrame = highClip.getNestedFrameIndex(4010, 146);
        // A Unit replaces the captured clip; a newly attached peer cannot
        // inherit this frame's already captured callback.
        display.attach(BattlefieldDisplayState.Kind.EFFECT, 99,
                "unitReplacement", new Object(), high.getDepth());
        assertFalse(high.isAttached());
        SourceDisplayList.Entry<BattlefieldDisplayState.Item> newHigh = display.attach(
                BattlefieldDisplayState.Kind.ACTION_BUILDING, 0, "ab0_1", highClip, 150);
        expected = random.copy();
        owner.tickCapturedFrame();
        assertEquals("replacement skips the detached old callback",
                unchangedHighFrame, highClip.getNestedFrameIndex(4010, 146));
        assertEquals("still attached low clip advances once",
                1 + expected.nextInt(109), lowClip.getNestedFrameIndex(4010, 146));
        assertEquals(expected.nextDouble(), random.copy().nextDouble(), 0d);

        setFlameFrame(owner, 0, 146);
        setFlameFrame(owner, 7, 146);
        owner.captureFrameOrder(display); // new high at 150, low at 200
        assertTrue(newHigh.isAttached());
        expected = random.copy();
        owner.tickCapturedFrame();
        assertEquals("new physical frame starts with newly attached low-depth peer",
                1 + expected.nextInt(109), highClip.getNestedFrameIndex(4010, 146));
        assertEquals("second peer follows new physical order",
                1 + expected.nextInt(109), lowClip.getNestedFrameIndex(4010, 146));
        assertEquals(expected.nextDouble(), random.copy().nextDouble(), 0d);
    }

    @Test
    public void spacePreparationPlaysFrameTwoOnceAndStopsOnFrameNinetyFive() throws Exception {
        int[] launchSymbols = {5632, 5638, 5644, 5649, 5655};
        FlashActionBuildingAnimation space = new FlashActionBuildingAnimation(spaceEvent(0, 1));
        BattlefieldDisplayState display = new BattlefieldDisplayState();
        display.attach(BattlefieldDisplayState.Kind.ACTION_BUILDING, 0, "ab0_1", space, 17502);
        int[] soundStarts = {0};
        SourceBattleActionFrames frames = new SourceBattleActionFrames(() -> soundStarts[0]++);

        frames.captureFrameOrder(display);
        space.playSelection(GameState.Action.PREPARED_ATTACK);
        frames.tickCapturedFrame();
        // Seed 109 turn 10: the tick-116 reveal only starts the stopped child.
        for (int symbol : launchSymbols) assertEquals(0, space.getNestedFrameIndex(symbol, 95));
        assertEquals(0, soundStarts[0]);
        frames.tick(display);
        for (int symbol : launchSymbols) assertEquals(1, space.getNestedFrameIndex(symbol, 95));
        assertEquals(1, soundStarts[0]);

        for (int tick = 118; tick <= 209; tick++) frames.tick(display);
        for (int symbol : launchSymbols) assertEquals(93, space.getNestedFrameIndex(symbol, 95));
        frames.tick(display);
        for (int symbol : launchSymbols) assertEquals(94, space.getNestedFrameIndex(symbol, 95));
        assertFalse(space.isSpaceLaunchPlaying());
        space.playSelection(GameState.Action.PREPARED_ATTACK);
        frames.tick(display);
        assertEquals(94, space.getNestedFrameIndex(5644, 95));
        assertEquals(1, soundStarts[0]);
    }

    @Test
    public void overlappingSpaceClipsHaveIndependentOwnersAndUnplacedStrikesDoNotSelect() throws Exception {
        GameState.ActionBuildingEvent firstEvent = spaceEvent(0, 1);
        GameState.ActionBuildingEvent secondEvent = spaceEvent(1, 1);
        GameState.ActionBuildingEvent unplacedStrike = spaceEvent(2, -1);
        FlashActionBuildingAnimation first = new FlashActionBuildingAnimation(firstEvent);
        FlashActionBuildingAnimation second = new FlashActionBuildingAnimation(secondEvent);
        BattlefieldDisplayState display = new BattlefieldDisplayState();
        SourceDisplayList.Entry<BattlefieldDisplayState.Item> detached = display.attach(
                BattlefieldDisplayState.Kind.ACTION_BUILDING, 0, "ab0_1", first, 200);
        display.attach(BattlefieldDisplayState.Kind.ACTION_BUILDING, 2, "ab1_1", second, 180);

        List<Integer> framesAtSound = new ArrayList<>();
        SourceBattleActionFrames frames = new SourceBattleActionFrames(
                () -> framesAtSound.add(first.getNestedFrameIndex(5644, 95)
                        + second.getNestedFrameIndex(5644, 95)));
        first.playSelection(GameState.Action.PREPARED_ATTACK);
        second.playSelection(GameState.Action.PREPARED_ATTACK);
        List<GameState.ActionBuildingEvent> rows = List.of(firstEvent, secondEvent, unplacedStrike);
        frames.begin(List.of(first, second), rows, new ReferenceRandom(0L));
        assertEquals(0, SourceActionLabelMapping.selectionSlot(rows, 2, GameState.Action.PREPARED_ATTACK));

        frames.captureFrameOrder(display);
        display.clips().remove(detached);
        frames.tickCapturedFrame();
        assertEquals(List.of(1), framesAtSound);

        display.attach(BattlefieldDisplayState.Kind.ACTION_BUILDING, 0, "ab0_1", first, 200);
        frames.tick(display);
        assertEquals(List.of(1, 3), framesAtSound);
        frames.reset();
        frames.tickCapturedFrame();
        assertEquals(List.of(1, 3), framesAtSound);
    }

    @Test
    public void sourceSpaceTrailVisitsOldPoseBeforeTimelineAndCleansUpAfterDueTick() throws Exception {
        FlashAnimationTimeline rocket = sourceRocket(5644);
        GameState.ActionBuildingEvent event = spaceEvent(0, 1);
        FlashActionBuildingAnimation space = new FlashActionBuildingAnimation(event);
        BattlefieldDisplayState display = new BattlefieldDisplayState();
        display.attach(BattlefieldDisplayState.Kind.ACTION_BUILDING, 0, "ab0_1", space, 17502);
        ReferenceRandom random = new ReferenceRandom(109L);
        // Source seed 109's copied RNG has already made 1281 draws at tick 117.
        for (int draw = 0; draw < 1281; draw++) random.nextDouble();
        SourceBattleActionFrames frames = new SourceBattleActionFrames(() -> { },
                symbol -> symbol == rocket.symbolId ? rocket : null);
        frames.begin(List.of(space), List.of(event), random);
        for (int tick = 1; tick < 116; tick++) frames.tick(display);
        frames.captureFrameOrder(display);
        frames.visitCapturedSpaceRocketTrails();
        space.playSelection(GameState.Action.PREPARED_ATTACK);
        frames.tickCapturedFrame();
        frames.advanceWorldTick();
        assertNull(space.getSourceSpaceRocketTrail(5644));

        frames.tick(display); // 117: frame 2 attaches the emitter, without visiting it.
        SourceSpaceRocketTrail trail = space.getSourceSpaceRocketTrail(5644);
        assertNotNull(trail);
        assertNull(space.getSourceSpaceRocketTrail(5638));
        assertEquals(0, trail.getCreatedCount());
        assertEquals(.009204428207337245d, random.copy().nextDouble(), 0d);
        frames.tick(display); // 118: first visit binds the spawn offset, without a draw.
        assertEquals(0, trail.getCreatedCount());
        assertEquals(.009204428207337245d, random.copy().nextDouble(), 0d);
        frames.tick(display);
        assertEquals(1, trail.getCreatedCount());
        assertEquals(5, trail.getDepth(0));
        assertEquals(64.4d, trail.getX(0), 1e-12d);
        assertEquals(80.4d, trail.getY(0), 1e-12d);
        assertEquals(52d, trail.getAlpha(0), 1e-12d);
        assertEquals(108.8d, trail.getScalePercent(0), 1e-12d);
        assertEquals(.13356211459672962d, random.copy().nextDouble(), 0d);
        for (int tick = 120; tick <= 163; tick++) frames.tick(display);
        assertEquals(45, trail.getCreatedCount());
        assertEquals(49, trail.getDepth(44));
        assertEquals(78.4d, trail.getX(0), 1e-12d);
        assertEquals(81.95d, trail.getY(0), 1e-12d);
        assertEquals(39.15d, trail.getY(44), 1e-12d);
        assertEquals(.6255471812600141d, random.copy().nextDouble(), 0d);
        for (int tick = 164; tick <= 210; tick++) frames.tick(display);
        assertFalse(space.isSpaceLaunchPlaying());
        assertEquals(92, trail.getCreatedCount());
        for (int tick = 211; tick <= 308; tick++) {
            frames.captureFrameOrder(display);
            if (tick == 232 || tick == 243 || tick == 254) {
                // The enclosing BattleMC Unit visit precedes the emitter and
                // draws the three tank explosion offsets and sound variation.
                random.nextInt(6);
                random.nextInt(6);
                random.nextInt(7);
                random.nextInt(4);
            }
            frames.visitCapturedSpaceRocketTrails();
            frames.tickCapturedFrame();
            frames.advanceWorldTick();
        }
        assertEquals(190, trail.getCreatedCount());
        assertEquals(194, trail.getDepth(189));
        frames.captureFrameOrder(display);
        frames.visitCapturedSpaceRocketTrails();
        assertEquals(191, trail.getCreatedCount());
        assertEquals(195, trail.getDepth(190));
        assertTrue(trail.isAttached(190));
        frames.tickCapturedFrame();
        frames.advanceWorldTick();
        assertFalse(trail.isAttached(190));
        assertNull(space.getSourceSpaceRocketTrail(5644));
        assertEquals(.8075059251457655d, random.copy().nextDouble(), 0d);
        frames.tick(display);
        assertEquals(.8075059251457655d, random.copy().nextDouble(), 0d);
    }

    @Test
    public void sourceSpaceTrailsVisitOccupiedDepthsAndAnUnbridgedStrikeHasNoEmitter() throws Exception {
        FlashAnimationTimeline rocket = sourceRocket(5644);
        GameState.ActionBuildingEvent firstEvent = spaceEvent(0, 1);
        GameState.ActionBuildingEvent secondEvent = spaceEvent(1, 1);
        GameState.ActionBuildingEvent unbridged = spaceEvent(2, -1);
        FlashActionBuildingAnimation first = new FlashActionBuildingAnimation(firstEvent);
        FlashActionBuildingAnimation second = new FlashActionBuildingAnimation(secondEvent);
        BattlefieldDisplayState display = new BattlefieldDisplayState();
        SourceDisplayList.Entry<BattlefieldDisplayState.Item> firstEntry = display.attach(
                BattlefieldDisplayState.Kind.ACTION_BUILDING, 0, "ab0_1", first, 200);
        display.attach(BattlefieldDisplayState.Kind.ACTION_BUILDING, 2, "ab1_1", second, 180);
        display.attach(BattlefieldDisplayState.Kind.ACTION_BUILDING, 4, "ab2_1", null, 190);
        ReferenceRandom random = new ReferenceRandom(109L);
        ReferenceRandom expected = random.copy();
        SourceBattleActionFrames frames = new SourceBattleActionFrames(() -> { }, symbol -> rocket);
        List<GameState.ActionBuildingEvent> shown = List.of(firstEvent, secondEvent, unbridged);
        frames.begin(List.of(first, second), shown, random);
        assertEquals(0, SourceActionLabelMapping.selectionSlot(shown, 2, GameState.Action.PREPARED_ATTACK));
        first.playSelection(GameState.Action.PREPARED_ATTACK);
        second.playSelection(GameState.Action.PREPARED_ATTACK);
        frames.tick(display);
        frames.tick(display);
        frames.captureFrameOrder(display);
        display.clips().swapDepths(firstEntry, 170);
        frames.visitCapturedSpaceRocketTrails();
        frames.tickCapturedFrame();
        frames.advanceWorldTick();
        SourceSpaceRocketTrail lowerExpected = new SourceSpaceRocketTrail(expected, 84.4d, 1);
        SourceSpaceRocketTrail upperExpected = new SourceSpaceRocketTrail(expected, 84.4d, 1);
        lowerExpected.visit(66.4d, 84.4d, () -> 5);
        upperExpected.visit(66.4d, 84.4d, () -> 5);
        lowerExpected.visit(66.4d, 84.4d, () -> 5);
        upperExpected.visit(66.4d, 84.4d, () -> 5);
        assertEquals(lowerExpected.getX(0), second.getSourceSpaceRocketTrail(5644).getX(0), 0d);
        assertEquals(upperExpected.getX(0), first.getSourceSpaceRocketTrail(5644).getX(0), 0d);
        assertEquals(expected.nextDouble(), random.copy().nextDouble(), 0d);
        frames.reset();
        assertNull(first.getSourceSpaceRocketTrail(5644));
        assertNull(second.getSourceSpaceRocketTrail(5644));
    }

    @Test
    public void eachSpaceVariantUsesItsAuthoredEmitterTransform() throws Exception {
        int[] symbols = {5632, 5638, 5644, 5649, 5655};
        double[] x = {38.4d, 66.4d, 66.4d, 46.4d, 36.4d};
        double[] y = {90.4d, 84.4d, 84.4d, 54.4d, 66.4d};
        for (int variant = 0; variant < symbols.length; variant++) {
            int symbol = symbols[variant];
            FlashAnimationTimeline rocket = sourceRocket(symbol);
            GameState.ActionBuildingEvent event = spaceEvent(0, 1, RELIGIONS[variant]);
            FlashActionBuildingAnimation building = new FlashActionBuildingAnimation(event);
            BattlefieldDisplayState display = new BattlefieldDisplayState();
            display.attach(BattlefieldDisplayState.Kind.ACTION_BUILDING, 0, "ab0_1", building, 100);
            ReferenceRandom random = new ReferenceRandom(42L);
            SourceBattleActionFrames frames = new SourceBattleActionFrames(() -> { },
                    id -> id == symbol ? rocket : null);
            frames.begin(List.of(building), List.of(event), random);
            building.playSelection(GameState.Action.PREPARED_ATTACK);
            for (int tick = 1; tick <= 3; tick++) frames.tick(display);
            SourceSpaceRocketTrail trail = building.getSourceSpaceRocketTrail(symbol);
            assertNotNull(RELIGIONS[variant], trail);
            assertEquals(1, trail.getCreatedCount());
            assertEquals(5, trail.getDepth(0));
            // For seed 42, horizontal spawn jitter and its first step cancel.
            assertEquals(x[variant], trail.getX(0), 1e-12d);
            assertEquals(y[variant] - 3d, trail.getY(0), 1e-12d);
        }
    }

    static FlashAnimationTimeline sourceRocket(int id) throws Exception {
        Path asset = projectAsset("original/runtime/scene.json.gz");
        try (InputStreamReader reader = new InputStreamReader(
                new GZIPInputStream(Files.newInputStream(asset)), StandardCharsets.UTF_8)) {
            JsonValue scene = new JsonReader().parse(reader);
            for (JsonValue symbol : scene.get("symbols")) {
                if (symbol.getInt("id") == id) return FlashAnimationTimeline.fromSymbol(symbol, 24f);
            }
        }
        throw new AssertionError("Missing source rocket " + id);
    }

    static GameState.ActionBuildingEvent spaceEvent(int player, int slot)
            throws Exception {
        return spaceEvent(player, slot, "com");
    }

    private static GameState.ActionBuildingEvent spaceEvent(int player, int slot, String religion)
            throws Exception {
        Constructor<GameState.ActionBuildingEvent> constructor =
                GameState.ActionBuildingEvent.class.getDeclaredConstructor(int.class,
                        GameState.Action.class, int.class, String.class, String.class, int.class,
                        int.class);
        constructor.setAccessible(true);
        return constructor.newInstance(player, GameState.Action.PREPARED_ATTACK, slot,
                "space", religion, player, 0);
    }

    private static void queueResources(GameState game) {
        game.selectAction(GameState.Action.RESOURCES);
        assertTrue(game.acceptSelectedAction());
    }

    private static void setFlameFrame(SourceBattleActionFrames owner, int index,
                                      int oneBasedFrame) throws Exception {
        Field flamesField = SourceBattleActionFrames.class.getDeclaredField("flames");
        flamesField.setAccessible(true);
        Object flame = ((Object[]) flamesField.get(owner))[index];
        Field frame = flame.getClass().getDeclaredField("frameOneBased");
        frame.setAccessible(true);
        frame.setInt(flame, oneBasedFrame);
    }

    private static GameState.ActionBuildingEvent event(int playerId, int slot,
                                                       String religion, String frame,
                                                       int sequenceIndex) throws Exception {
        Constructor<GameState.ActionBuildingEvent> ctor =
                GameState.ActionBuildingEvent.class.getDeclaredConstructor(int.class,
                        GameState.Action.class, int.class, String.class, String.class, int.class);
        ctor.setAccessible(true);
        return ctor.newInstance(playerId, GameState.Action.MASS_MEDIA, slot,
                frame, religion, sequenceIndex);
    }

    private static Path projectAsset(String relative) {
        Path moduleAsset = Paths.get("app", "src", "main", "assets", relative);
        return Files.isRegularFile(moduleAsset)
                ? moduleAsset : Paths.get("src", "main", "assets", relative);
    }
}
