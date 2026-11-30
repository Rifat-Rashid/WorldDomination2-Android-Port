package com.example.worlddomination.game.rendering;

import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.example.worlddomination.game.WorldDominationGame;
import com.example.worlddomination.game.audio.OriginalAudio;
import com.example.worlddomination.game.rendering.SourceBattleAudioProbe.CueVisit;
import com.example.worlddomination.game.rendering.SourceBattleAudioProbe.Voice;
import com.example.worlddomination.game.simulation.GameState;
import com.example.worlddomination.platform.audio.SourceAndroidSound;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.lang.reflect.Method;

import static com.example.worlddomination.game.audio.OriginalAudio.Cue.TANK_CHOPPER;
import static com.example.worlddomination.game.audio.OriginalAudio.Cue.TANK_DRIVE;
import static com.example.worlddomination.game.audio.OriginalAudio.Cue.TANK_GUN;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public final class SourceChinookAudioInstrumentedTest {
    private static final int HANDOFF = 479;
    // Original seed-0 turn 3, player 1 city 2. The repeated source named-stop
    // requests after tick 319 find no live drive voice.
    private static final CueVisit[] VISITS = {
            new CueVisit(TANK_CHOPPER, 0, 269, 999),
            new CueVisit(TANK_CHOPPER, 269, 416, 2),
            new CueVisit(TANK_DRIVE, 289, 319, 6),
            new CueVisit(TANK_GUN, 345, HANDOFF, 2)
    };

    @Test public void legalChinookAndTankFollowSourceAudioVisits() throws Exception {
        SourceBattleCleanupInstrumentedTest.runInGame(app ->
                SourceBiologicalPlaybackInstrumentedTest.withSourceSound(app, ignored -> verify(app)));
    }

    private static void verify(WorldDominationGame app) throws Exception {
        GameState game = SourceChinookDepthsInstrumentedTest.gameReadyForAttack();
        SettingsSaveLoadInstrumentedTest.installMatch(app, game);
        OriginalAudio audio = (OriginalAudio) SourceBattleCleanupInstrumentedTest
                .field(WorldDominationGame.class, "audio").get(app);
        boolean wasMuted = audio.isOutputMuted();
        if (wasMuted) audio.toggleOutputMuted();

        try (SourceBattleAudioProbe probe = new SourceBattleAudioProbe(audio)) {
            SourceAndroidSound chopper = probe.instrument(TANK_CHOPPER, "6_unit_Tank chopper.wav", true);
            probe.instrument(TANK_DRIVE, "4_unit_Tank.wav", false);
            probe.instrument(TANK_GUN, "5_unit_Tank gun.wav", false);
            Method confirm = WorldDominationGame.class.getDeclaredMethod("confirmTurnAndPreparePlayback");
            confirm.setAccessible(true);
            confirm.invoke(app);
            assertEquals(3, game.getTurn());
            double canonicalNext = game.createPresentationRandomCopy().nextDouble();
            Method update = WorldDominationGame.class.getDeclaredMethod("fixedUpdate", float.class);
            update.setAccessible(true);
            TurnPlaybackSequence playback = (TurnPlaybackSequence) SourceBattleCleanupInstrumentedTest
                    .field(WorldDominationGame.class, "turnPlaybackSequence").get(app);

            for (int tick = 0; tick <= HANDOFF; tick++) {
                probe.tick = tick;
                if (tick > 0) update.invoke(app, 1f / 24f);
                probe.assertVisits(VISITS, 1f);
                assertMix(probe, audio, chopper);
                if (tick == HANDOFF - 1) {
                    assertEquals(TurnPlaybackSequence.Phase.CLEANUP_HANDOFF, playback.getPhase());
                }
            }
            assertEquals(TurnPlaybackSequence.Phase.IDLE, playback.getPhase());
            probe.assertReplacementOrder(VISITS);
            probe.assertRegistryCleared();
            assertFalse(chopper.isVoiceRetained(probe.voices.get(0).handle));
            assertFalse(chopper.isVoiceRetained(probe.voices.get(1).handle));
            assertEquals("Sound visits leave gameplay RNG independent", canonicalNext,
                    game.createPresentationRandomCopy().nextDouble(), 0d);
        } finally {
            if (audio.isOutputMuted() != wasMuted) audio.toggleOutputMuted();
        }
    }

    private static void assertMix(SourceBattleAudioProbe probe, OriginalAudio audio,
            SourceAndroidSound chopper) throws Exception {
        switch (probe.tick) {
            case 0:
                probe.assertNativeVoice(chopper, 0, 998, 0f, 1f);
                break;
            case 233:
                probe.assertMix(0, 0f, 1f);
                assertEquals("The constructor voice stays centered before the first source pan",
                        -1, probe.voices.get(0).mixTick);
                break;
            case 234:
                probe.assertMix(0, -.03f, 1f);
                probe.assertNativeVoice(chopper, 0, 998, -.03f, 1f);
                break;
            case 269:
                probe.assertMix(0, -.54f, 1f);
                assertEquals(269, probe.voices.get(0).mixTick);
                assertNotEquals(probe.voices.get(0).handle, probe.voices.get(1).handle);
                assertFalse("Replacement stops the first native stream",
                        chopper.isVoiceRetained(probe.voices.get(0).handle));
                probe.assertNativeVoice(chopper, 1, 1, 0f, 1f);
                break;
            case 270:
                probe.assertMix(1, -.56f, 1f);
                break;
            case 289:
                probe.assertMix(1, -.84f, 1f);
                probe.assertMix(2, 0f, 1f);
                break;
            case 290:
                probe.assertMix(1, -.86f, .98f);
                Voice outgoing = probe.voices.get(1);
                assertEquals("First gain change applies before the new source pan",
                        290, outgoing.previousMixTick);
                assertEquals(-.84f, outgoing.previousPan, .0001f);
                assertEquals(.98f, outgoing.previousVolume, .0001f);
                probe.assertMix(2, -.54f, 1f);
                assertTrue(audio.toggleOutputMuted());
                assertTrue(audio.isSoundEnabled());
                probe.assertNativeVoice(chopper, 1, 1, -.86f, 0f);
                probe.assertMix(2, -.54f, 0f);
                break;
            case 291:
                probe.assertMix(1, -.87f, 0f);
                assertFalse(audio.toggleOutputMuted());
                probe.assertNativeVoice(chopper, 1, 1, -.87f, .96f);
                probe.assertMix(2, -.54f, 1f);
                break;
            case 319:
                probe.assertMix(1, -1f, .40f);
                probe.assertMix(2, -.61f, 1f);
                assertEquals("Drive gets its last pan before the named stop",
                        319, probe.voices.get(2).mixTick);
                break;
            case 338:
                probe.assertMix(1, -1f, .02f);
                break;
            case 339:
                probe.assertMix(1, -1f, 0f);
                break;
            case 416:
                assertEquals("Chinook continues to pan at zero gain until its last live visit",
                        415, probe.voices.get(1).mixTick);
                assertFalse(chopper.isVoiceRetained(probe.voices.get(1).handle));
                break;
            case HANDOFF - 1:
                probe.assertMix(3, 0f, 1f);
                assertEquals("The turret voice never pans", -1, probe.voices.get(3).mixTick);
                break;
            default:
                break;
        }
    }
}
