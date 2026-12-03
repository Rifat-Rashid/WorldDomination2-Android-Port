package com.example.worlddomination.game.rendering;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;
import com.example.worlddomination.game.WorldDominationGame;
import com.example.worlddomination.game.audio.OriginalAudio;
import com.example.worlddomination.game.persistence.GameSaveCodec;
import com.example.worlddomination.game.simulation.GameSetup;
import com.example.worlddomination.game.simulation.GameState;
import com.example.worlddomination.game.simulation.WeaponId;
import com.example.worlddomination.game.simulation.ReferenceRandom;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

/** Seed 7 Hard. A turn 9 factory precedes AI2's airfield in the source's reversed last queue. */
@RunWith(AndroidJUnit4.class)
public final class SourceMixedPreparedDefenseInstrumentedTest {
    @Test public void airfieldAndSiloShareAnAntiAircraftDefender() throws Exception {
        replay("antiAir", "7020d1a688a97f3ebbb5c5f44bb346a73cbcd8f82957f06d40422ad4da738bb2");
    }

    @Test public void airfieldAndSiloShareAnAntiRocketDefender() throws Exception {
        replay("antiRocket", "78928d9e0b78f31ee8208a3f4bd154c709461de23b4a9538379a7663d7eb2c09");
    }

    private static void replay(String defenseName, String digest) throws Exception {
        JsonValue source = read("source-mixed-prepared-" + defenseName + ".json", digest);
        JsonValue sourceAudio = read("source-mixed-battle-audio.json",
                "2b5799c664a56a09a855a9aa553ecf10894f941403cf85ac733c7caabd4edda9").get(defenseName);
        assertEquals(1, source.getInt("schema"));
        assertEquals(2, source.get("turn10Strikes").size);
        assertEquals(defenseName, source.get("turn10Defense").get(0).getString("_frame"));
        assertEquals(525, source.getInt("doneTick"));
        assertEquals(526, source.get("hosts").size);
        boolean airDefense = "antiAir".equals(defenseName);

        SourceBattleCleanupInstrumentedTest.runInGame(app -> {
            GameSetup setup = new GameSetup(source.getLong("seed"));
            setup.setDifficulty(source.getInt("difficulty"));
            for (JsonValue id : source.get("opponents")) assertTrue(setup.toggleOpponent(id.asInt()));
            GameState game = new GameState(setup);
            for (JsonValue turn : source.get("prefix")) {
                for (JsonValue rejected : turn.get("offersRejected")) {
                    GameState.DiplomacyProposal pending = game.getPendingHumanDiplomacyProposal();
                    JsonValue proposal = rejected.get("sourceProposal");
                    assertEquals(proposal.getInt("_leader"), pending.proposerId);
                    assertEquals(proposal.getInt("_option"), pending.optionIndex);
                    assertEquals(rejected.getDouble("rngBefore"),
                            game.createPresentationRandomCopy().nextDouble(), 0d);
                    assertTrue(game.respondToDiplomacyProposal(false));
                }
                assertNull(game.getPendingHumanDiplomacyProposal());
                queue(game, GameState.Action.RESOURCES);
                queue(game, GameState.Action.MASS_MEDIA);
                game.confirmTurn();
                assertEquals(turn.getInt("turn"), game.getTurn());
                assertEquals(turn.getDouble("canonicalNext"),
                        game.createPresentationRandomCopy().nextDouble(), 0d);
            }
            assertEquals(9, game.getTurn());
            assertPreparationSlot(game, source, 2, "airfield");
            assertPreparationSlot(game, source, 4, "silo");
            if (!airDefense) game = GameSaveCodec.decode(GameSaveCodec.encode(game));

            assertNull(game.getPendingHumanDiplomacyProposal());
            queue(game, GameState.Action.RESOURCES);
            game.selectAction(GameState.Action.DEFENSE);
            assertTrue(game.configureDefense(WeaponId.fromSourceId(defenseName)));
            assertTrue(game.acceptSelectedAction());

            OriginalAudio runtimeAudio = (OriginalAudio) field("audio").get(app);
            try (SourceMixedBattleAudioProbe probe = new SourceMixedBattleAudioProbe(runtimeAudio)) {
                verifyPlayback(app, game, source, defenseName, airDefense, probe);
                probe.assertMatches(defenseName, sourceAudio);
            }
        });
    }

    private static void verifyPlayback(WorldDominationGame app, GameState game, JsonValue source,
                                       String defenseName, boolean airDefense,
                                       SourceMixedBattleAudioProbe probe) throws Exception {
        field("game").set(app, game);
        BattlefieldCityRenderer cities = (BattlefieldCityRenderer) field("cityRenderer").get(app);
        cities.reset(game);
        ((SourceBattleRecordClock) field("battleRecordClock").get(app)).reset();
        Method confirm = WorldDominationGame.class.getDeclaredMethod("confirmTurnAndPreparePlayback");
        confirm.setAccessible(true);
        confirm.invoke(app);
        assertEquals(10, game.getTurn());
        for (JsonValue strike : source.get("turn10Strikes")) {
            GameState.CombatEvent event = game.getLastTurnCombatEvents().stream()
                    .filter(candidate -> candidate.attackerPlayerId == strike.getInt("_a")
                            && candidate.defenderPlayerId == strike.getInt("_b")
                            && candidate.cityIndex == strike.getInt("_city"))
                    .findFirst().orElseThrow(AssertionError::new);
            GameState.CombatEventType expected = strike.getBoolean("_result")
                    ? GameState.CombatEventType.STRIKE_IMPACT
                    : GameState.CombatEventType.STRIKE_INTERCEPTED;
            assertEquals(expected, event.type);
            assertEquals(strike.getInt("_casualties"), event.casualtiesMillions);
        }
        assertEquals(source.getDouble("canonicalAfterTurnNext"),
                game.createPresentationRandomCopy().nextDouble(), 0d);

        List<SourceInterceptedAircraftDisplayDepths> aircraftBindings =
                list(app, "sourceInterceptedAircraftBindings");
        SourceInterceptedAircraftDisplayDepths aircraft = aircraftBindings.stream()
                .filter(binding -> binding.animation.getRoute().attackerPlayerId == 2
                        && binding.animation.targetPlayerId() == 0
                        && binding.animation.getRoute().targetCityIndex == 1
                        && "plane001".equals(binding.animation.getRoute().linkage))
                .findFirst().orElseThrow(AssertionError::new);
        List<SourceRocketDisplayDepths> rocketBindings = list(app, "sourceRocketBindings");
        SourceRocketDisplayDepths.Binding rocket = rocketBindings.stream().map(SourceRocketDisplayDepths::binding)
                .filter(binding -> binding.animation.getRoute().attackerPlayerId == 4
                        && binding.animation.targetPlayerId() == 0
                        && binding.animation.getRoute().targetCityIndex == 2
                        && binding.animation.getSourcePlayback().isOrdinary())
                .findFirst().orElseThrow(AssertionError::new);
        SourceAircraftPlayback planeCore = aircraft.animation.getSourcePlayback();
        SourceRocketPlayback rocketCore = rocket.animation.getSourcePlayback();

        List<SourceAirDefenseController> air = list(app, "sourceAirDefenseControllers");
        List<SourceRocketDefenseController> rockets = list(app, "sourceRocketDefenseControllers");
        assertEquals(airDefense ? 1 : 0, air.size());
        assertEquals(airDefense ? 0 : 1, rockets.size());
        SourceAirDefenseController aa = airDefense ? air.get(0) : null;
        SourceRocketDefenseController ar = airDefense ? null : rockets.get(0);
        assertEquals(0, airDefense ? aa.getDefenderPlayerId() : ar.getDefenderPlayerId());

        ReferenceRandom privateRandom = (ReferenceRandom) field("battlePresentationRandom").get(app);
        assertEquals(source.getDouble("privateAfterInitNext"), privateRandom.copy().nextDouble(), 0d);
        Method fixed = WorldDominationGame.class.getDeclaredMethod("fixedUpdate", float.class);
        fixed.setAccessible(true);
        for (JsonValue host : source.get("hosts")) {
            int tick = host.getInt("tick");
            probe.host = tick;
            if (tick > 0) fixed.invoke(app, 1f / 24f);
            String context = defenseName + " host " + tick;
            assertEquals(context + " canonical random", host.getDouble("canonicalNext"),
                    game.createPresentationRandomCopy().nextDouble(), 0d);
            assertEquals(context + " handoff", host.getBoolean("done"), !cities.isBattleActive());
            if (host.getBoolean("done")) break;

            assertEquals(context + " private random", host.getDouble("privateNext"),
                    privateRandom.copy().nextDouble(), 0d);
            compare(context + " plane", host.get("plane"), !planeCore.isRemoved(),
                    planeCore.getAction(), planeCore.getUnitStatus(), planeCore.isActiveAndMoving(),
                    aircraft.body().isAttached(), planeCore.getX(), planeCore.getY(), planeCore.getAngle());
            compare(context + " rocket", host.get("rocket"), !rocketCore.isRemoved(),
                    rocketCore.getAction(), rocketCore.getUnitStatus(), rocketCore.isActiveAndMoving(),
                    rocket.body().isAttached(), rocketCore.getX(), rocketCore.getY(), rocketCore.getRawAngle());

            FlashAntiDefenseTrackingAnimation.Target owner = airDefense
                    ? aa.getLockedTarget() : ar.getLockedTarget();
            JsonValue lock = host.get("lock");
            if (lock.isNull()) assertNull(context + " defender lock", owner);
            else {
                assertEquals(context + " source lock owner",
                        airDefense ? "plane001" : "rocket", lock.asString());
                assertSame(context + " defender lock",
                        airDefense ? aircraft.animation : rocket.animation, owner);
            }
            JsonValue turret = host.get("turret");
            if (!turret.isNull()) {
                SourceAntiDefensePlayback playback = airDefense ? aa.getPlayback() : ar.getPlayback();
                assertEquals(context + " turret frame", turret.getInt("frame"), playback.getTurretFrame());
                assertEquals(context + " turret alpha", turret.getDouble("alpha"),
                        playback.getTurretAlphaPercent(), 0d);
            }
            if (tick == 251 || tick == 524)
                SourceBattleCleanupInstrumentedTest.capture(app, "mixed-prepared-" + defenseName + "-" + tick + ".png");
        }
        assertFalse(cities.isBattleActive());
        assertTrue("defense controllers released at handoff", air.isEmpty() && rockets.isEmpty());
    }

    private static void assertPreparationSlot(GameState game, JsonValue source, int playerId, String frame) {
        GameState.ActionBuildingEvent event = game.getLastTurnActionBuildings().stream()
                .filter(building -> building.playerId == playerId && frame.equals(building.frameName))
                .findFirst().orElseThrow(AssertionError::new);
        int expected = source.get("preparations").get(Integer.toString(playerId)).getInt("slot");
        assertEquals("source preparation " + frame + " for nation " + playerId, expected, event.slot);
    }

    private static void compare(String context, JsonValue source, boolean active, String action,
                                 String status, boolean moving, boolean body, double x, double y, double angle) {
        assertEquals(context + " wrapper", source.getBoolean("active"), active);
        assertEquals(context + " action", source.getString("action"), action);
        assertEquals(context + " status", source.getString("status"), status);
        assertEquals(context + " movement", source.getBoolean("moving"), moving);
        assertEquals(context + " attached body", source.getBoolean("body"), body);
        assertEquals(context + " x", source.getDouble("x"), x, 1e-7);
        assertEquals(context + " y", source.getDouble("y"), y, 1e-7);
        assertEquals(context + " angle", source.getDouble("angle"), angle, 0d);
    }

    private static void queue(GameState game, GameState.Action action) {
        game.selectAction(action);
        assertTrue("accept " + action, game.acceptSelectedAction());
    }

    private static JsonValue read(String fixture, String digest) throws Exception {
        try (InputStream input = InstrumentationRegistry.getInstrumentation().getContext()
                .getAssets().open(fixture); ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[8192];
            int count;
            while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
            byte[] bytes = output.toByteArray();
            StringBuilder actual = new StringBuilder();
            for (byte value : MessageDigest.getInstance("SHA-256").digest(bytes))
                actual.append(String.format(java.util.Locale.US, "%02x", value & 0xff));
            assertEquals("guarded source capture", digest, actual.toString());
            return new JsonReader().parse(new String(bytes, StandardCharsets.UTF_8));
        }
    }

    @SuppressWarnings("unchecked")
    private static <T> List<T> list(WorldDominationGame app, String name)
            throws ReflectiveOperationException {
        return (List<T>) field(name).get(app);
    }

    private static Field field(String name) throws NoSuchFieldException {
        Field field = WorldDominationGame.class.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }
}
