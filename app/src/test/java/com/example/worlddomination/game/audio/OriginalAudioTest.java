package com.example.worlddomination.game.audio;

import com.example.worlddomination.game.simulation.GameState;
import com.example.worlddomination.game.simulation.WeaponId;
import com.badlogic.gdx.Audio;
import com.badlogic.gdx.Files;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.audio.Sound;
import com.badlogic.gdx.files.FileHandle;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.GZIPInputStream;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public final class OriginalAudioTest {
    @Rule public final TemporaryFolder temporary = new TemporaryFolder();

    @Test
    public void startupUsesPackagedMusicAndSoundsEvenWithTruncatedOldCopies() throws Exception {
        FileHandle truncated = new FileHandle(temporary.newFile("partial.mp3"));
        truncated.writeBytes(new byte[]{0}, false);
        List<String> music = new ArrayList<>();
        List<String> effects = new ArrayList<>();
        Files previousFiles = Gdx.files;
        Audio previousAudio = Gdx.audio;
        try {
            Sound preparedEffect = (Sound) Proxy.newProxyInstance(Sound.class.getClassLoader(),
                    new Class<?>[]{Sound.class}, (proxy, method, args) -> {
                        throw new AssertionError("App startup played an effect: " + method.getName());
                    });
            Gdx.files = (Files) Proxy.newProxyInstance(Files.class.getClassLoader(),
                    new Class<?>[]{Files.class}, (proxy, method, args) -> {
                        if (method.getName().equals("local")) return truncated;
                        if (method.getName().equals("internal")) return new FileHandle((String) args[0]);
                        throw new AssertionError(method.getName());
                    });
            Gdx.audio = (Audio) Proxy.newProxyInstance(Audio.class.getClassLoader(),
                    new Class<?>[]{Audio.class}, (proxy, method, args) -> {
                        String path = ((FileHandle) args[0]).path();
                        if (method.getName().equals("newMusic")) music.add(path);
                        else if (method.getName().equals("newSound")) {
                            effects.add(path);
                            return preparedEffect;
                        }
                        else throw new AssertionError(method.getName());
                        return null;
                    });
            new OriginalAudio().initialize();
        } finally {
            Gdx.files = previousFiles;
            Gdx.audio = previousAudio;
        }
        assertEquals(List.of("original/runtime/audio/2_WDTheme.wav.mp3"), music);
        assertTrue(effects.contains("original/runtime/audio/58_interface_startup.wav.mp3"));
        assertTrue(effects.contains("original/runtime/audio/26_TV noise.wav.mp3"));
        assertTrue(effects.contains("original/runtime/audio/3_unit_Warrocket.wav.mp3"));
        assertFalse(effects.contains(truncated.path()));
    }

    @Test
    public void sourceAntiDefenseGroupsUsePretrimmedFiniteWavs() {
        assertEquals("generated/audio/anti-air-gun-eight.wav",
                OriginalAudio.antiDefenseMusicPath(OriginalAudio.Cue.ANTI_AIR_GUN, 8));
        assertEquals("generated/audio/anti-air-rotate.wav",
                OriginalAudio.antiDefenseMusicPath(OriginalAudio.Cue.ANTI_AIR_ROTATE, 1));
        assertEquals("generated/audio/anti-rocket-fire.wav",
                OriginalAudio.antiDefenseMusicPath(OriginalAudio.Cue.ANTI_ROCKET_FIRE, 1));
    }

    @Test(expected = IllegalArgumentException.class)
    public void sourceAntiDefenseRejectsAnUntrimmedSingleAirGunRequest() {
        OriginalAudio.antiDefenseMusicPath(OriginalAudio.Cue.ANTI_AIR_GUN, 1);
    }

    @Test(expected = IllegalArgumentException.class)
    public void sourceAntiDefenseRejectsUnrelatedSoundGroups() {
        OriginalAudio.antiDefenseMusicPath(OriginalAudio.Cue.FIGHTER_FLIGHT, 1);
    }

    @Test
    public void satelliteCompletionUsesTheRecoveredAttackSound() {
        assertEquals("original/runtime/audio/32_Sattelite attack.wav.mp3",
                OriginalAudio.internalPath(OriginalAudio.Cue.SATELLITE_ATTACK));
    }

    @Test
    public void religionLabelUsesTheFourRecoveredMassMediaVariations() {
        assertNull(OriginalAudio.massMediaRevealCue(0));
        for (int variant = 1; variant <= 4; variant++) {
            assertEquals("original/runtime/audio/" + (47 - variant)
                            + "_Massmedia " + variant + ".wav.mp3",
                    OriginalAudio.internalPath(OriginalAudio.massMediaRevealCue(variant)));
        }
        assertNull(OriginalAudio.massMediaRevealCue(5));
    }

    @Test
    public void sourceSoundAndMusicSwitchesStartEnabledAndToggleIndependently() {
        OriginalAudio audio = new OriginalAudio();

        assertTrue(audio.isSoundEnabled());
        assertTrue(audio.isMusicEnabled());
        assertFalse(audio.toggleSound());
        assertFalse(audio.isSoundEnabled());
        assertTrue(audio.isMusicEnabled());

        assertFalse(audio.toggleMusic());
        assertFalse(audio.isSoundEnabled());
        assertFalse(audio.isMusicEnabled());

        assertTrue(audio.toggleSound());
        assertTrue(audio.isSoundEnabled());
        assertFalse(audio.isMusicEnabled());
        assertTrue(audio.toggleMusic());
        assertTrue(audio.isSoundEnabled());
        assertTrue(audio.isMusicEnabled());
    }

    @Test
    public void legacyMuteSwitchOnlyControlsSoundEffects() {
        OriginalAudio audio = new OriginalAudio();

        assertTrue(audio.toggleMuted());
        assertTrue(audio.isMuted());
        assertTrue(audio.isMusicEnabled());
        assertFalse(audio.toggleMuted());
        assertFalse(audio.isMuted());
        assertTrue(audio.isMusicEnabled());
    }

    @Test
    public void everyMappedCueIsAnOriginalGzipWrappedMp3Asset() throws Exception {
        for (OriginalAudio.Cue cue : OriginalAudio.Cue.values()) {
            assertTrue(OriginalAudio.internalPath(cue).endsWith(".mp3"));
            assertEquals(OriginalAudio.internalPath(cue) + ".gz",
                    OriginalAudio.sourceAssetPath(cue));
            File asset = locateAsset(OriginalAudio.sourceAssetPath(cue));
            assertTrue("Missing original audio asset: " + cue.name(), asset.isFile());
            try (InputStream gzip = new GZIPInputStream(new FileInputStream(asset))) {
                int first = gzip.read();
                int second = gzip.read();
                boolean mpegSync = first == 0xff && (second & 0xe0) == 0xe0;
                boolean id3Header = first == 'I' && second == 'D';
                assertTrue("Audio asset is not an MP3 stream: " + cue.name(),
                        mpegSync || id3Header);
            }
        }
    }

    @Test
    public void themeUsesTheRecoveredWorldDominationTrack() {
        assertEquals("original/runtime/audio/2_WDTheme.wav.mp3",
                OriginalAudio.internalPath(OriginalAudio.Cue.THEME));
    }

    @Test
    public void endgameUsesRecoveredCounterAndBonusSounds() {
        assertEquals("original/runtime/audio/31_Score counter.Mp3.mp3",
                OriginalAudio.internalPath(OriginalAudio.Cue.SCORE_COUNTER));
        assertEquals("original/runtime/audio/34_Satelite multiplier.Mp3.mp3",
                OriginalAudio.internalPath(OriginalAudio.Cue.SATELLITE_MULTIPLIER));
        assertEquals("original/runtime/audio/75_Country domination bonus.Mp3.mp3",
                OriginalAudio.internalPath(OriginalAudio.Cue.FLAG_BONUS));
        assertEquals("original/runtime/audio/48_Loose.Mp3.mp3",
                OriginalAudio.internalPath(OriginalAudio.Cue.DEFEAT));
        assertEquals("original/runtime/audio/33_Satelite_flight.wav.mp3",
                OriginalAudio.internalPath(OriginalAudio.Cue.SATELLITE_FLIGHT));
        assertEquals("original/runtime/audio/19_unit_Sattelite Lasershot.wav.mp3",
                OriginalAudio.internalPath(OriginalAudio.Cue.SATELLITE_LASER));
    }

    @Test
    public void submarineSurfacingUsesTheOriginalWaterSplashCue() {
        assertEquals("original/runtime/audio/10_unit_Submarine water splash.wav.mp3",
                OriginalAudio.internalPath(OriginalAudio.Cue.SUBMARINE_SURFACE));
    }

    @Test
    public void antiDefenseTrackingCuesUseTheOriginalPackagedSounds() {
        assertEquals("original/runtime/audio/91_building_Anti air rotate.wav.mp3",
                OriginalAudio.internalPath(OriginalAudio.Cue.ANTI_AIR_ROTATE));
        assertEquals("original/runtime/audio/94_building_Anti air gun.wav.mp3",
                OriginalAudio.internalPath(OriginalAudio.Cue.ANTI_AIR_GUN));
        assertEquals("original/runtime/audio/90_building_Anti rocket fire 4.wav.mp3",
                OriginalAudio.internalPath(OriginalAudio.Cue.ANTI_ROCKET_FIRE));
    }

    @Test
    public void resolvedCombatEventsUseTheFlashUnitAndExplosionSoundMap() {
        assertEquals(OriginalAudio.Cue.SOLDIER_GUN,
                OriginalAudio.cueForCombatEvent(
                        GameState.CombatEventType.DIRECT_ATTACK, null));
        assertEquals(OriginalAudio.Cue.EXPLOSION_SMALL3,
                OriginalAudio.cueForCombatEvent(
                        GameState.CombatEventType.STRIKE_INTERCEPTED, WeaponId.WARHEAD4));
        assertEquals(OriginalAudio.Cue.EXPLOSION_SMALL3,
                OriginalAudio.cueForCombatEvent(
                        GameState.CombatEventType.STRIKE_IMPACT, WeaponId.WARHEAD1));
        assertEquals(OriginalAudio.Cue.EXPLOSION_MEDIUM3,
                OriginalAudio.cueForCombatEvent(
                        GameState.CombatEventType.STRIKE_IMPACT, WeaponId.BIOLOAD2));
        assertEquals(OriginalAudio.Cue.EXPLOSION_MEDIUM,
                OriginalAudio.cueForCombatEvent(
                        GameState.CombatEventType.STRIKE_IMPACT, WeaponId.WARHEAD3));
        assertEquals(OriginalAudio.Cue.EXPLOSION_LARGE2,
                OriginalAudio.cueForCombatEvent(
                        GameState.CombatEventType.STRIKE_IMPACT, WeaponId.WARHEAD4));
        assertEquals(OriginalAudio.Cue.EXPLOSION_LARGE,
                OriginalAudio.cueForCombatEvent(
                        GameState.CombatEventType.STRIKE_IMPACT, WeaponId.BIOLOAD4));
        assertNull(OriginalAudio.cueForCombatEvent(
                GameState.CombatEventType.STRIKE_IMPACT, WeaponId.ROCKET1));
        assertNull(OriginalAudio.cueForCombatEvent(null, null));
        assertNull(OriginalAudio.cueForCombatEvent((GameState.CombatEvent) null));
    }

    @Test
    public void combatCuesPointToTheOriginalPackagedSounds() {
        assertEquals("original/runtime/audio/14_unit_Soldier gun.wav.mp3",
                OriginalAudio.internalPath(OriginalAudio.Cue.SOLDIER_GUN));
        assertEquals("original/runtime/audio/16_unit_seal gun.wav.mp3",
                OriginalAudio.internalPath(OriginalAudio.Cue.SEAL_GUN));
        assertEquals("original/runtime/audio/3_unit_Warrocket.wav.mp3",
                OriginalAudio.internalPath(OriginalAudio.Cue.WARROCKET));
        assertEquals("original/runtime/audio/7_unit_Suicide scream.wav.mp3",
                OriginalAudio.internalPath(OriginalAudio.Cue.SUICIDE_SCREAM));
        assertEquals("original/runtime/audio/9_unit_Suicide explode.wav.mp3",
                OriginalAudio.internalPath(OriginalAudio.Cue.SUICIDE_EXPLODE));
        assertEquals("original/runtime/audio/98_Explode small3.wav.mp3",
                OriginalAudio.internalPath(OriginalAudio.Cue.EXPLOSION_SMALL3));
        assertEquals("original/runtime/audio/71_Explode medium 3.wav.mp3",
                OriginalAudio.internalPath(OriginalAudio.Cue.EXPLOSION_MEDIUM3));
        assertEquals("original/runtime/audio/70_explode medium.wav.mp3",
                OriginalAudio.internalPath(OriginalAudio.Cue.EXPLOSION_MEDIUM));
        assertEquals("original/runtime/audio/97_Explode large2.wav.mp3",
                OriginalAudio.internalPath(OriginalAudio.Cue.EXPLOSION_LARGE2));
        assertEquals("original/runtime/audio/72_Explode large.wav.mp3",
                OriginalAudio.internalPath(OriginalAudio.Cue.EXPLOSION_LARGE));
    }

    @Test
    public void tankBattleCuesUseTheRecoveredOriginalSounds() {
        assertEquals("original/runtime/audio/4_unit_Tank.wav.mp3",
                OriginalAudio.internalPath(OriginalAudio.Cue.TANK_DRIVE));
        assertEquals("original/runtime/audio/5_unit_Tank gun.wav.mp3",
                OriginalAudio.internalPath(OriginalAudio.Cue.TANK_GUN));
        assertEquals("original/runtime/audio/6_unit_Tank chopper.wav.mp3",
                OriginalAudio.internalPath(OriginalAudio.Cue.TANK_CHOPPER));
    }

    @Test
    public void carrierAircraftCuesUseTheRecoveredOriginalTakeoffAndFlightSounds() {
        assertEquals("original/runtime/audio/76_unit_Carrierjet take off.wav.mp3.gz",
                OriginalAudio.sourceAssetPath(OriginalAudio.Cue.CARRIERJET_TAKEOFF));
        assertEquals("original/runtime/audio/21_unit_Carrierjet flight.wav.mp3.gz",
                OriginalAudio.sourceAssetPath(OriginalAudio.Cue.CARRIERJET_FLIGHT));
    }

    @Test
    public void standaloneAircraftCuesUseTheRecoveredFighterAndCarrierJetSounds() {
        assertEquals("original/runtime/audio/66_unit_Fightertakeoff.wav.mp3.gz",
                OriginalAudio.sourceAssetPath(OriginalAudio.Cue.FIGHTER_TAKEOFF));
        assertEquals("original/runtime/audio/20_unit_fighterflight.wav.mp3.gz",
                OriginalAudio.sourceAssetPath(OriginalAudio.Cue.FIGHTER_FLIGHT));
        assertEquals("original/runtime/audio/76_unit_Carrierjet take off.wav.mp3.gz",
                OriginalAudio.sourceAssetPath(OriginalAudio.Cue.CARRIERJET_TAKEOFF));
        assertEquals("original/runtime/audio/21_unit_Carrierjet flight.wav.mp3.gz",
                OriginalAudio.sourceAssetPath(OriginalAudio.Cue.CARRIERJET_FLIGHT));
    }

    @Test
    public void buildingFramesUseTheirOriginalAmbientSoundAssignments() {
        assertEquals(OriginalAudio.Cue.RESOURCES_AMBIENT, BattleAmbientPlayback.cueForFrame("resources"));
        assertEquals(OriginalAudio.Cue.PRODUCTION_AMBIENT, BattleAmbientPlayback.cueForFrame("production"));
        assertEquals(OriginalAudio.Cue.TECHNOLOGY_AMBIENT, BattleAmbientPlayback.cueForFrame("research"));
        assertEquals(OriginalAudio.Cue.MASS_MEDIA_AMBIENT, BattleAmbientPlayback.cueForFrame("religion"));
        assertEquals(OriginalAudio.Cue.DIPLOMACY_AMBIENT, BattleAmbientPlayback.cueForFrame("diplomacy"));
        assertEquals(OriginalAudio.Cue.DEFENSE_AMBIENT, BattleAmbientPlayback.cueForFrame("defense"));
        assertEquals(OriginalAudio.Cue.GAME_AMBIENT, BattleAmbientPlayback.cueForFrame("game"));
        assertNull(BattleAmbientPlayback.cueForFrame("factory"));
        assertNull(BattleAmbientPlayback.cueForFrame(null));
    }

    @Test
    public void ambienceCuePathsMatchTheOriginalMenuMappings() {
        assertEquals("original/runtime/audio/65_General ambient.wav.mp3",
                OriginalAudio.internalPath(OriginalAudio.Cue.GAME_AMBIENT));
        assertEquals("original/runtime/audio/35_Resources ambient loop.wav.mp3",
                OriginalAudio.internalPath(OriginalAudio.Cue.RESOURCES_AMBIENT));
        assertEquals("original/runtime/audio/41_Production Ambient loop.wav.mp3",
                OriginalAudio.internalPath(OriginalAudio.Cue.PRODUCTION_AMBIENT));
        assertEquals("original/runtime/audio/96_Ambience Diplomacy.wav.mp3",
                OriginalAudio.internalPath(OriginalAudio.Cue.DIPLOMACY_AMBIENT));
        assertEquals("original/runtime/audio/74_Defence.wav.mp3",
                OriginalAudio.internalPath(OriginalAudio.Cue.DEFENSE_AMBIENT));
        assertEquals("original/runtime/audio/47_Massmedia ambient loop.wav.mp3",
                OriginalAudio.internalPath(OriginalAudio.Cue.MASS_MEDIA_AMBIENT));
        assertEquals("original/runtime/audio/28_Technology ambient loop.wav.mp3",
                OriginalAudio.internalPath(OriginalAudio.Cue.TECHNOLOGY_AMBIENT));
    }

    private static File locateAsset(String relativePath) {
        File directory = new File(System.getProperty("user.dir"));
        while (directory != null) {
            File appAsset = new File(directory, "app/src/main/assets/" + relativePath);
            if (appAsset.isFile()) {
                return appAsset;
            }
            File moduleAsset = new File(directory, "src/main/assets/" + relativePath);
            if (moduleAsset.isFile()) {
                return moduleAsset;
            }
            directory = directory.getParentFile();
        }
        return new File(System.getProperty("user.dir"), relativePath);
    }
}
