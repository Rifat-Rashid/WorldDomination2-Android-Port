package com.example.worlddomination.game.rendering;

import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.utils.viewport.Viewport;
import com.example.worlddomination.game.WorldDominationGame;
import com.example.worlddomination.game.rendering.SourceBattleAudioProbe.CueVisit;
import com.example.worlddomination.game.rendering.SourceBattleAudioProbe.Voice;
import com.example.worlddomination.game.audio.OriginalAudio;
import com.example.worlddomination.game.simulation.GameState;
import com.example.worlddomination.game.simulation.ReferenceRandom;
import com.example.worlddomination.platform.audio.SourceAndroidSound;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

import static com.example.worlddomination.game.audio.OriginalAudio.Cue.SEAL_CHOPPER;
import static com.example.worlddomination.game.audio.OriginalAudio.Cue.SEAL_GUN;
import static com.example.worlddomination.game.audio.OriginalAudio.Cue.SEAL_RUNNING;
import static com.example.worlddomination.game.audio.OriginalAudio.Cue.SOLDIER_GUN;
import static com.example.worlddomination.game.audio.OriginalAudio.Cue.SOLDIER_MOTORBOAT;
import static com.example.worlddomination.game.audio.OriginalAudio.Cue.SOLDIER_RUNNING;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public final class SourceInfantryAudioInstrumentedTest {
    // The source starts each clip at center and full gain, then updates only that Unit's voice.
    private static final CueVisit[] SOLDIER = {
            new CueVisit(SOLDIER_MOTORBOAT, 158, 216, 999),
            new CueVisit(SOLDIER_RUNNING, 215, 291, 999),
            new CueVisit(SOLDIER_RUNNING, 226, 303, 999),
            new CueVisit(SOLDIER_RUNNING, 237, 288, 999),
            new CueVisit(SOLDIER_GUN, 288, 442, 11),
            new CueVisit(SOLDIER_GUN, 291, 442, 11),
            new CueVisit(SOLDIER_GUN, 303, 442, 11)
    };
    private static final CueVisit[] APACHE = {
            new CueVisit(SEAL_CHOPPER, 234, 292, 999),
            new CueVisit(SEAL_RUNNING, 291, 364, 999),
            new CueVisit(SEAL_CHOPPER, 292, 462, 2),
            new CueVisit(SEAL_RUNNING, 302, 370, 999),
            new CueVisit(SEAL_RUNNING, 313, 354, 999),
            new CueVisit(SEAL_GUN, 354, 525, 5),
            new CueVisit(SEAL_GUN, 364, 525, 5),
            new CueVisit(SEAL_GUN, 370, 525, 5)
    };

    @Test public void legalSoldierBoatAndRifleFollowSourceAudioVisits() throws Exception {
        SourceBattleCleanupInstrumentedTest.runInGame(app -> checkBattle(app, false));
    }

    @Test public void legalApacheAndMarinesFollowSourceAudioVisits() throws Exception {
        SourceBattleCleanupInstrumentedTest.runInGame(app -> checkBattle(app, true));
    }

    private static void checkBattle(WorldDominationGame app, boolean apache) throws Exception {
        GameState game = legalTurn(apache);
        SettingsSaveLoadInstrumentedTest.installMatch(app, game);
        OriginalAudio audio = (OriginalAudio) field(WorldDominationGame.class, "audio").get(app);
        boolean soundWasEnabled = audio.isSoundEnabled();
        boolean wasMuted = audio.isOutputMuted();
        if (!soundWasEnabled) audio.toggleSound();
        if (wasMuted) audio.toggleOutputMuted();
        try (SourceBattleAudioProbe probe = new SourceBattleAudioProbe(audio)) {
            SourceAndroidSound nativeBoat = null;
            if (apache) {
                probe.instrument(SEAL_CHOPPER, "17_unit_seal chopper.wav", false);
                probe.instrument(SEAL_RUNNING, "15_unit_seal running.wav", false);
                probe.instrument(SEAL_GUN, "16_unit_seal gun.wav", false);
                muteFromToolbar(app);
                assertTrue("The real toolbar starts this playback output-muted", audio.isOutputMuted());
                assertTrue("Toolbar mute preserves source Sound requests", audio.isSoundEnabled());
            } else {
                nativeBoat = probe.instrument(SOLDIER_MOTORBOAT,
                        "13_unit_Soldier Motorboat loop.wav", true);
                probe.instrument(SOLDIER_RUNNING, "12_unit_Soldier running.wav", false);
                probe.instrument(SOLDIER_GUN, "14_unit_Soldier gun.wav", false);
            }

            Method confirm = WorldDominationGame.class.getDeclaredMethod("confirmTurnAndPreparePlayback");
            confirm.setAccessible(true);
            confirm.invoke(app);
            assertEquals(apache ? 3 : 1, game.getTurn());
            double simulationNext = game.createPresentationRandomCopy().nextDouble();
            ReferenceRandom random = (ReferenceRandom)
                    field(WorldDominationGame.class, "battlePresentationRandom").get(app);
            TurnPlaybackSequence playback = (TurnPlaybackSequence)
                    field(WorldDominationGame.class, "turnPlaybackSequence").get(app);
            Method update = WorldDominationGame.class.getDeclaredMethod("fixedUpdate", float.class);
            update.setAccessible(true);
            CueVisit[] expected = apache ? APACHE : SOLDIER;
            int lastTick = apache ? 525 : 442;
            for (int tick = 0; tick <= lastTick; tick++) {
                probe.tick = tick;
                if (tick > 0) update.invoke(app, 1f / 24f);
                probe.assertVisits(expected, apache ? 0f : 1f);
                if (apache) assertApacheMix(probe, game, random, audio);
                else assertSoldierMix(probe, nativeBoat);
                if (tick == lastTick - 1) {
                    assertEquals(TurnPlaybackSequence.Phase.CLEANUP_HANDOFF, playback.getPhase());
                }
            }
            assertEquals(TurnPlaybackSequence.Phase.IDLE, playback.getPhase());
            assertEquals("Playback leaves gameplay RNG independent", simulationNext,
                    game.createPresentationRandomCopy().nextDouble(), 0d);
            probe.assertReplacementOrder(expected);
            probe.assertRegistryCleared();
            boolean muteAfterBattle = audio.isOutputMuted();
            assertEquals(!muteAfterBattle, audio.toggleOutputMuted());
            assertEquals(muteAfterBattle, audio.toggleOutputMuted());
            if (nativeBoat != null) {
                assertFalse("The real motorboat handle was removed at unload",
                        nativeBoat.isVoiceRetained(probe.voices.get(0).handle));
            }
        } finally {
            if (audio.isSoundEnabled() != soundWasEnabled) audio.toggleSound();
            if (audio.isOutputMuted() != wasMuted) audio.toggleOutputMuted();
        }
    }

    private static void assertSoldierMix(SourceBattleAudioProbe probe, SourceAndroidSound nativeBoat) throws Exception {
        switch (probe.tick) {
            case 158:
                probe.assertMix(0, .03f, 1f);
                probe.assertNativeVoice(nativeBoat, 0, 998, .03f, 1f);
                break;
            case 159: probe.assertMix(0, .02f, 1f); break;
            case 215:
                probe.assertMix(0, -.54f, 1f);
                probe.assertMix(1, 0f, 1f);
                break;
            case 216: probe.assertMix(1, -.59f, 1f); break;
            case 227: probe.assertMix(2, -.59f, 1f); break;
            case 238: probe.assertMix(3, -.59f, 1f); break;
            case 288: probe.assertMix(4, -.87f, 1f); break;
            case 291: probe.assertMix(5, -1f, 1f); break;
            case 303: probe.assertMix(6, -1f, 1f); break;
            case 441:
                probe.assertMix(4, -.87f, 1f);
                probe.assertMix(5, -1f, 1f);
                probe.assertMix(6, -1f, 1f);
                break;
            default: break;
        }
    }

    private static void assertApacheMix(SourceBattleAudioProbe probe, GameState game, ReferenceRandom random,
            OriginalAudio audio) {
        switch (probe.tick) {
            case 153:
                assertEquals(.30190311621935595, random.copy().nextDouble(), 0d);
                break;
            case 154:
                assertEquals("Output mute preserves the source Mass Media choice draw",
                        .7347509912186152, random.copy().nextDouble(), 0d);
                break;
            case 234:
                probe.assertMix(0, -.01f, 0f);
                toggleMutePreservingRandom(audio, game, random, false);
                probe.assertMix(0, -.01f, 1f);
                break;
            case 291: probe.assertMix(1, 0f, 1f); break;
            case 292:
                probe.assertMix(1, -.55f, 1f);
                probe.assertMix(2, 0f, 1f);
                break;
            case 303: probe.assertMix(3, -.55f, 1f); break;
            case 314: probe.assertMix(4, -.60f, 1f); break;
            case 334: probe.assertMix(2, 0f, 1f); break;
            case 335: probe.assertMix(2, -.47f, 1f); break;
            case 336:
                probe.assertMix(2, -.49f, .98f);
                Voice outbound = probe.voices.get(2);
                assertEquals("The fade writes before the new pan on the same visit", 336, outbound.previousMixTick);
                assertEquals(-.47f, outbound.previousPan, .0001f);
                assertEquals(.98f, outbound.previousVolume, .0001f);
                toggleMutePreservingRandom(audio, game, random, true);
                probe.assertMix(2, -.49f, 0f);
                break;
            case 337:
                probe.assertMix(2, -.50f, 0f);
                toggleMutePreservingRandom(audio, game, random, false);
                probe.assertMix(2, -.50f, .96f);
                break;
            case 354:
                probe.assertMix(2, -.76f, .62f);
                probe.assertMix(5, -.88f, 1f);
                break;
            case 364: probe.assertMix(6, -1f, 1f); break;
            case 370: probe.assertMix(7, -1f, 1f); break;
            case 384: probe.assertMix(2, -1f, .02f); break;
            case 385:
            case 461:
                probe.assertMix(2, -1f, 0f);
                break;
            case 524:
                probe.assertMix(5, -.88f, 1f);
                probe.assertMix(6, -1f, 1f);
                probe.assertMix(7, -1f, 1f);
                break;
            default: break;
        }
    }

    private static void toggleMutePreservingRandom(OriginalAudio audio, GameState game,
            ReferenceRandom random, boolean muted) {
        double nextCanonical = game.createPresentationRandomCopy().nextDouble();
        double nextPrivate = random.copy().nextDouble();
        assertEquals(muted, audio.toggleOutputMuted());
        assertTrue("Output mute keeps the source sound option enabled", audio.isSoundEnabled());
        assertEquals(nextCanonical, game.createPresentationRandomCopy().nextDouble(), 0d);
        assertEquals(nextPrivate, random.copy().nextDouble(), 0d);
    }

    private static GameState legalTurn(boolean apache) throws Exception {
        Method setup = apache
                ? ApacheTurnPlaybackInstrumentedTest.class.getDeclaredMethod("prepareThirdTurn", int.class)
                : SourceInfantryDepthsInstrumentedTest.class.getDeclaredMethod(
                        "legalBattle", int.class, int.class, int.class);
        setup.setAccessible(true);
        return (GameState) (apache ? setup.invoke(null, 0) : setup.invoke(null, 2, 1, 0));
    }

    private static void muteFromToolbar(WorldDominationGame app) throws Exception {
        field(WorldDominationGame.class, "skipNextFrameDelta").setBoolean(app, true);
        app.render();
        Rectangle button = (Rectangle) field(WorldDominationGame.class, "muteButton").get(app);
        Viewport viewport = (Viewport) field(WorldDominationGame.class, "viewport").get(app);
        Vector2 point = viewport.project(new Vector2(button.x + button.width / 2f,
                button.y + button.height / 2f));
        int x = Math.round(point.x);
        int y = Gdx.graphics.getHeight() - Math.round(point.y);
        app.touchDown(x, y, 0, 0);
        app.touchUp(x, y, 0, 0);
    }

    private static Field field(Class<?> owner, String name) throws Exception {
        return SourceBattleCleanupInstrumentedTest.field(owner, name);
    }

}
