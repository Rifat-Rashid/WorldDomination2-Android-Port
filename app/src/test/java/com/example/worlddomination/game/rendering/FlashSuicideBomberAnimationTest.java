package com.example.worlddomination.game.rendering;

import com.example.worlddomination.game.audio.OriginalAudio;
import com.example.worlddomination.game.audio.UnitSoundListener;

import org.junit.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

public final class FlashSuicideBomberAnimationTest {
    @Test
    public void fadesAtTheSourceLaunchBuildingThenScreamsBeforeAppearingOnTargetIsland()
            throws Exception {
        FlashBattleRoutes.SuicideBomberAttack route = createRoute();
        FlashSuicideBomberAnimation animation = new FlashSuicideBomberAnimation(route, 2);
        FlashSuicideBomberAnimation.Actor bomber = animation.getActor(0);
        FlashSuicideBomberAnimation.Actor tint = animation.getActor(1);

        // Unit.as attaches visible clips at (0,0); View seeks heliStart on its
        // first waiting traversal, before active-unit movement can begin.
        assertTrue(bomber.visible);
        assertEquals(0f, bomber.renderX, 0f);
        assertEquals(0.75f, tint.alpha, 0f);
        animation.presentWaitingFrame();
        assertEquals(route.initialPosition.x, bomber.sourceX, 0f);
        assertEquals(route.initialPosition.y, bomber.sourceY, 0f);
        assertEquals(1f, bomber.alpha, 0f);
        assertEquals(0.75f, tint.alpha, 0f);
        assertEquals("suicide_fade_out", animation.getSourceAction());
        animation.tickSourceFrame();
        animation.tickSourceFrame();
        assertEquals(route.initialPosition.x, bomber.sourceX, 0f);

        VoiceTrace voice = new VoiceTrace(true);
        animation.setAudioListener(voice);
        boolean reappearedAtHome = false;
        for (int tick = 0; tick < 300 && !reappearedAtHome; tick++) {
            animation.tickSourceFrame();
            assertEquals(bomber.sourceX, tint.sourceX, 0f);
            assertEquals(bomber.sourceY, tint.sourceY, 0f);
            assertEquals(bomber.sourceFrame, tint.sourceFrame);
            if (bomber.alpha < 1f) assertEquals(bomber.alpha, tint.alpha, 0f);
            reappearedAtHome = voice.startTick >= 0 && bomber.sourceX == 158f
                    && bomber.sourceY == 199f;
        }

        assertTrue("The launch fade must trigger the source scream", voice.startTick >= 0);
        assertTrue("The unit must seek the target island after disappearance",
                reappearedAtHome);
        assertEquals("suicide_appear", animation.getSourceAction());
        assertTrue(bomber.visible);
        assertSame(bomber, animation.getActor(0));
        assertSame(tint, animation.getActor(1));
    }

    @Test
    public void wrapperRemovalDoesNotEndOriginalExplosionTimeline()
            throws Exception {
        FlashSuicideBomberAnimation animation = new FlashSuicideBomberAnimation(
                createRoute(), 0);
        boolean sawBomber = false;
        boolean sawTint = false;
        boolean sawExplosion = false;
        int tick;
        animation.presentWaitingFrame();
        for (tick = 0; tick < 8000 && !animation.isRemoved(); tick++) {
            animation.advanceAttachedTimelines();
            animation.tickSourceFrame();
            sawBomber |= animation.getActor(0).visible;
            sawTint |= animation.getActor(1).visible;
            sawExplosion |= animation.getActor(2).visible;
        }

        assertTrue("The source wrapper should leave active units", tick < 8000);
        assertTrue(sawBomber);
        assertTrue(sawTint);
        assertTrue(sawExplosion);
        assertTrue("The explosion clip outlives its source wrapper",
                animation.getActor(2).visible);
        for (int frame = 0; frame < 30; frame++) animation.advanceAttachedTimelines();
        assertEquals(20, animation.getActor(2).sourceFrame);
    }

    @Test public void authoredTintAlphaUsesEachPlayerPaletteUntilFadeOverridesIt()
            throws Exception {
        float[] initial = {1f, 0.75f, 1f, 0.75f, 0.75f};
        for (int color = 1; color <= initial.length; color++) {
            FlashSuicideBomberAnimation animation = new FlashSuicideBomberAnimation(
                    createRoute(), 0, color);
            assertEquals(1f, animation.getActor(0).alpha, 0f);
            assertEquals(initial[color - 1], animation.getActor(1).alpha, 0f);
            animation.presentWaitingFrame();
            assertEquals(initial[color - 1], animation.getActor(1).alpha, 0f);
            animation.tickSourceFrame();
            assertEquals(0.98f, animation.getActor(0).alpha, 0.000001f);
            assertEquals(0.98f, animation.getActor(1).alpha, 0.000001f);
        }
    }

    @Test public void legalSourceUnitTraceMatchesEveryDisplayedPoseThroughRemoval()
            throws Exception {
        Path fixture = Paths.get("app", "src", "test", "resources",
                "source-suicide-unit.csv");
        if (!Files.isRegularFile(fixture)) {
            fixture = Paths.get("src", "test", "resources", "source-suicide-unit.csv");
        }
        List<String> rows = Files.readAllLines(fixture, StandardCharsets.UTF_8);
        Path anchorsFile = projectAsset("original/runtime/battle_anchors.json");
        Map<String, FlashBattleRoutes.Point> anchors = FlashBattleRoutes.parseAnchors(
                new String(Files.readAllBytes(anchorsFile), StandardCharsets.UTF_8));
        FlashBattleRoutes.SuicideBomberAttack route =
                FlashBattleRoutes.createSuicideBomberAttack(0, 1, 2, 1, anchors);
        FlashSuicideBomberAnimation animation = new FlashSuicideBomberAnimation(route, 0);
        List<Double> impactPositions = new ArrayList<>();
        animation.setImpactListener(impactPositions::add);
        assertEquals("one header and four source roles per tick", 1 + 364 * 4,
                rows.size());
        for (int tick = 0; tick <= 301; tick++) {
            if (tick > 0) advanceLegalSourceVisit(animation, tick);
            String[] body = rows.get(1 + tick * 4).split(",", -1);
            assertEquals("source role at " + tick, "body", body[1]);
            assertEquals("source action at " + tick, body[2], animation.getSourceAction());
            FlashSuicideBomberAnimation.Actor actor = animation.getActor(0);
            assertEquals("logical X at " + tick, Double.parseDouble(body[7]),
                    actor.sourceX, 0.02d);
            assertEquals("logical Y at " + tick, Double.parseDouble(body[8]),
                    actor.sourceY, 0.02d);
            if (tick < 300) {
                assertEquals("painted frame at " + tick, Integer.parseInt(body[16]) - 1,
                        actor.sourceFrame);
                assertEquals("painted X at " + tick, Double.parseDouble(body[18]),
                        actor.renderX, 0.02d);
                assertEquals("painted Y at " + tick, Double.parseDouble(body[19]),
                        actor.renderY, 0.02d);
                assertEquals("raw alpha at " + tick, Double.parseDouble(body[17]) / 100d,
                        actor.alpha, 0.0002d);
            }
            if (tick == 300) {
                String[] explosion = rows.get(4 + tick * 4).split(",", -1);
                assertEquals(206d, animation.getActor(2).renderX, 0.02d);
                assertEquals(162.2d, animation.getActor(2).renderY, 0.02d);
                assertEquals(Integer.parseInt(explosion[16]) - 1,
                        animation.getActor(2).sourceFrame);
                assertEquals(Arrays.asList(206d), impactPositions);
            }
            assertEquals("source wrapper membership at " + tick,
                    Integer.parseInt(body[5]) < 0, animation.isRemoved());
        }
    }

    @Test public void legalSourceVoiceStartsOnceAndPansAtEachMovingVisit() throws Exception {
        assertSourceVoiceTrace(true, -1, 246);
    }

    @Test public void mutedDisappearanceRetriesThroughTheLastSourceRequest() throws Exception {
        assertSourceVoiceTrace(false, 272, 272);
        assertSourceVoiceTrace(false, 273, -1);
    }

    private static void assertSourceVoiceTrace(boolean initiallyEnabled, int enableAt,
                                               int expectedStart) throws Exception {
        FlashSuicideBomberAnimation animation = new FlashSuicideBomberAnimation(
                createRoute(2, 1), 0);
        VoiceTrace voice = new VoiceTrace(initiallyEnabled);
        animation.setAudioListener(voice);
        animation.setImpactListener(sourceX -> {
            assertEquals(300, voice.tick);
            assertEquals(206d, sourceX, 0d);
            assertFalse("impact precedes explosion clip attachment", animation.getActor(2).visible);
            voice.impactSeen = true;
        });
        for (voice.tick = 1; voice.tick <= 301; voice.tick++) {
            if (voice.tick == enableAt) voice.enabled = true;
            advanceLegalSourceVisit(animation, voice.tick);
        }
        assertEquals(expectedStart, voice.startTick);
        assertTrue(voice.impactSeen);
        if (expectedStart < 0) {
            assertEquals(-1, voice.stopTick);
            assertTrue(voice.panTicks.isEmpty());
        } else {
            assertEquals(300, voice.stopTick);
            List<Integer> sourcePans = Arrays.asList(
                    -7, -8, -60, -61, -62, -62, -62, -62, -62, -62, -62, -62,
                    -61, -60, -60, -59, -58, -57, -57, -56, -55, -54, -54, -53,
                    -52, -51, -51, -50, -49, -48, -48);
            int firstPanTick = Math.max(271, expectedStart);
            int firstPanIndex = firstPanTick - 271;
            assertEquals(sourcePans.subList(firstPanIndex, sourcePans.size()), voice.pans);
            for (int i = 0; i < voice.panTicks.size(); i++) {
                assertEquals(firstPanTick + i, voice.panTicks.get(i).intValue());
            }
        }
    }

    private static void advanceLegalSourceVisit(FlashSuicideBomberAnimation animation, int tick) {
        animation.advanceAttachedTimelines();
        if (tick <= 234) animation.presentWaitingFrame();
        else animation.tickSourceFrame();
    }

    private static final class VoiceTrace implements UnitSoundListener {
        private final List<Integer> panTicks = new ArrayList<>();
        private final List<Integer> pans = new ArrayList<>();
        private boolean enabled;
        private boolean impactSeen;
        private int tick;
        private int startTick = -1;
        private int stopTick = -1;

        VoiceTrace(boolean enabled) { this.enabled = enabled; }

        @Override public boolean isSoundEnabled() { return enabled; }

        @Override public void start(int actor, OriginalAudio.Cue cue, int plays) {
            assertEquals(-1, startTick);
            assertEquals(0, actor);
            assertSame(OriginalAudio.Cue.SUICIDE_SCREAM, cue);
            assertEquals(1, plays);
            startTick = tick;
        }

        @Override public void stop(int actor) {
            assertEquals(0, actor);
            assertEquals(-1, stopTick);
            assertTrue("impact callback precedes the actor stop", impactSeen);
            stopTick = tick;
        }

        @Override public void pan(int actor, float pan) {
            assertEquals(0, actor);
            panTicks.add(tick);
            pans.add(Math.round(pan * 100f));
        }

        @Override public void stopLinkage(OriginalAudio.Cue cue) {
            throw new AssertionError("Source killUnit stops only this sound");
        }

        @Override public void volume(int actor, float volume) {
            throw new AssertionError("Source uses default scream gain");
        }
    }

    private static FlashBattleRoutes.SuicideBomberAttack createRoute() throws Exception {
        return createRoute(1, 2);
    }

    private static FlashBattleRoutes.SuicideBomberAttack createRoute(int city, int buildingSlot)
            throws Exception {
        Path asset = projectAsset("original/runtime/battle_anchors.json");
        String json = new String(Files.readAllBytes(asset), StandardCharsets.UTF_8);
        Map<String, FlashBattleRoutes.Point> anchors = FlashBattleRoutes.parseAnchors(json);
        return FlashBattleRoutes.createSuicideBomberAttack(0, 1, city, buildingSlot, anchors);
    }

    private static Path projectAsset(String relative) {
        Path moduleAsset = Paths.get("app", "src", "main", "assets", relative);
        if (Files.isRegularFile(moduleAsset)) {
            return moduleAsset;
        }
        return Paths.get("src", "main", "assets", relative);
    }
}
