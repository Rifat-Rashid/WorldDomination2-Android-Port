package com.example.worlddomination.game.rendering;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;
import com.example.worlddomination.game.WorldDominationGame;
import com.example.worlddomination.game.simulation.GameSetup;
import com.example.worlddomination.game.simulation.GameState;
import com.example.worlddomination.game.simulation.ReferenceRandom;
import com.example.worlddomination.game.simulation.WeaponId;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

/** A legal two-turn source replay with both silos tracking against the same physical defense. */
@RunWith(AndroidJUnit4.class)
public final class SourcePairedRocketInterceptionInstrumentedTest {
    private static final WeaponId DEFENSE = WeaponId.ANTI_ROCKET;
    private static final float SOURCE_TICK = 1f / 24f;

    @Test
    public void oneDefenseInterceptsBothRocketsAndTransfersTheTurretLock() throws Exception {
        JsonValue source;
        try (InputStream input = InstrumentationRegistry.getInstrumentation().getContext()
                .getAssets().open("source-paired-rocket-interceptions.json")) {
            source = new JsonReader().parse(input);
        }
        SourceBattleCleanupInstrumentedTest.runInGame(app -> replay(app, source));
    }

    private static void replay(WorldDominationGame app, JsonValue source) throws Exception {
        GameSetup setup = new GameSetup(source.getLong("seed"));
        setup.setDifficulty(source.getInt("difficulty"));
        for (JsonValue leader : source.get("opponents")) {
            assertTrue(setup.toggleOpponent(leader.asInt()));
        }
        GameState game = new GameState(setup);
        field("game").set(app, game);
        BattlefieldCityRenderer cities = (BattlefieldCityRenderer) field("cityRenderer").get(app);
        cities.reset(game);
        Method confirm = method("confirmTurnAndPreparePlayback");
        Method fixed = method("fixedUpdate", float.class);

        assertEquals(source.getInt("initialStock"), game.getWeaponStock(0, DEFENSE));
        queue(game, GameState.Action.RESOURCES);
        queue(game, GameState.Action.MASS_MEDIA);
        confirm.invoke(app);
        assertEquals(1, game.getTurn());
        assertTrue(cities.isBattleActive());
        for (int tick = 0; tick < 1000 && cities.isBattleActive(); tick++) {
            fixed.invoke(app, SOURCE_TICK);
        }
        assertFalse("preparation playback hands off", cities.isBattleActive());
        assertNull(game.getPendingHumanDiplomacyProposal());
        assertEquals(source.getInt("preLaunchStock"), game.getWeaponStock(0, DEFENSE));
        assertEquals(source.getDouble("preLaunchRandom"),
                game.createPresentationRandomCopy().nextDouble(), 0d);
        assertEquals(WeaponId.ROCKET1, game.getPreparedCarrierName(1));
        assertEquals(WeaponId.ROCKET1, game.getPreparedCarrierName(2));

        queue(game, GameState.Action.RESOURCES);
        game.selectAction(GameState.Action.DEFENSE);
        assertTrue(game.configureDefense(DEFENSE));
        assertTrue(game.acceptSelectedAction());
        confirm.invoke(app);
        assertEquals(2, game.getTurn());
        assertEquals(source.getInt("resolvedStock"), game.getWeaponStock(0, DEFENSE));
        assertResolvedStrikes(game, source.get("strikes"));
        assertNull(game.getPreparedCarrierName(1));
        assertNull(game.getPreparedCarrierName(2));

        List<FlashRocketAnimation> rockets = list(app, "rocketBattleAnimations");
        assertEquals(2, rockets.size());
        FlashRocketAnimation first = rocketFrom(rockets, 1);
        FlashRocketAnimation second = rocketFrom(rockets, 2);
        List<SourceRocketDefenseController> controllers = list(app, "sourceRocketDefenseControllers");
        assertEquals(1, controllers.size());
        SourceRocketDefenseController defense = controllers.get(0);
        assertEquals(0, defense.getDefenderPlayerId());
        assertEquals(source.getInt("defenseSlot"), defense.getActionBuildingSlot());
        assertEquals("antiRocket_fire", defense.getBuilding().getSourceFrameName());

        ReferenceRandom privateRandom = (ReferenceRandom) field("battlePresentationRandom").get(app);
        assertNotNull(privateRandom);
        int firstLock = source.getInt("firstLock");
        int firstLoss = source.getInt("firstLoss");
        int secondLock = source.getInt("secondLock");
        int handoff = source.getInt("handoff");
        JsonValue checkpoint = source.get("checkpoints").child;
        double canonicalRandom = source.getDouble("canonicalRandom");
        FlashRocketAnimation expectedOwner = null;
        for (int tick = 0; tick < handoff; tick++) {
            assertTrue("playback active at source tick " + tick, cities.isBattleActive());
            if (tick == firstLock) expectedOwner = first;
            if (tick == firstLoss) expectedOwner = null;
            if (tick == secondLock) expectedOwner = second;
            assertSame("lock at source tick " + tick, expectedOwner, defense.getLockedTarget());
            if (checkpoint != null && tick == checkpoint.getInt("tick")) {
                assertCheckpoint(checkpoint, first, second, defense);
                assertEquals("private random at source tick " + tick,
                        checkpoint.getDouble("privateRandom"), privateRandom.copy().nextDouble(), 0d);
                checkpoint = checkpoint.next;
            }
            assertEquals("canonical random at source tick " + tick, canonicalRandom,
                    game.createPresentationRandomCopy().nextDouble(), 0d);
            fixed.invoke(app, SOURCE_TICK);
        }
        assertNull("all source checkpoints compared", checkpoint);
        assertFalse("battle hands off at source tick " + handoff, cities.isBattleActive());
        assertTrue("both rockets released", rockets.isEmpty());
        assertTrue("shared defense released", controllers.isEmpty());
        assertNull("private battle random released", field("battlePresentationRandom").get(app));
        assertEquals(canonicalRandom, game.createPresentationRandomCopy().nextDouble(), 0d);
        assertEquals(source.getInt("resolvedStock"), game.getWeaponStock(0, DEFENSE));
    }

    private static void assertResolvedStrikes(GameState game, JsonValue sourceStrikes) {
        List<GameState.CombatEvent> strikes = game.getLastTurnCombatEvents();
        assertEquals(sourceStrikes.size, strikes.size());
        for (JsonValue result : sourceStrikes) {
            int attacker = result.getInt("_a");
            GameState.CombatEvent strike = strikes.stream()
                    .filter(event -> event.attackerPlayerId == attacker)
                    .findFirst().orElseThrow(AssertionError::new);
            assertEquals(GameState.CombatEventType.STRIKE_INTERCEPTED, strike.type);
            assertEquals(result.getInt("_b"), strike.defenderPlayerId);
            assertEquals(result.getInt("_city"), strike.cityIndex);
            assertEquals(result.getInt("_casualties"), strike.casualtiesMillions);
            assertEquals(WeaponId.ROCKET1, strike.weaponName);
            assertEquals(WeaponId.WARHEAD1, strike.payloadName);
            assertEquals(DEFENSE, strike.counterWeaponName);
        }
    }

    private static void assertCheckpoint(JsonValue checkpoint, FlashRocketAnimation first,
            FlashRocketAnimation second, SourceRocketDefenseController defense) {
        String context = "source tick " + checkpoint.getInt("tick");
        int turret = checkpoint.getInt("turretFrame");
        assertEquals(context + " shared turret frame", turret, defense.getPlayback().getTurretFrame());
        assertRocket(context + " first rocket", checkpoint.get("first"), first.getSourcePlayback());
        assertRocket(context + " second rocket", checkpoint.get("second"), second.getSourcePlayback());
    }

    private static void assertRocket(String context, JsonValue expected, SourceRocketPlayback rocket) {
        assertEquals(context + " action", expected.getString("action"), rocket.getAction());
        assertEquals(context + " movement", expected.getBoolean("moving"), rocket.isActiveAndMoving());
        assertEquals(context + " status", expected.getString("status"), rocket.getUnitStatus());
    }

    private static FlashRocketAnimation rocketFrom(List<FlashRocketAnimation> rockets, int attacker) {
        return rockets.stream().filter(rocket -> rocket.getRoute().attackerPlayerId == attacker)
                .findFirst().orElseThrow(AssertionError::new);
    }

    private static void queue(GameState game, GameState.Action action) {
        game.selectAction(action);
        assertTrue("accept " + action, game.acceptSelectedAction());
    }

    private static Field field(String name) throws ReflectiveOperationException {
        Field field = WorldDominationGame.class.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }

    private static Method method(String name, Class<?>... parameterTypes) throws ReflectiveOperationException {
        Method method = WorldDominationGame.class.getDeclaredMethod(name, parameterTypes);
        method.setAccessible(true);
        return method;
    }

    @SuppressWarnings("unchecked")
    private static <T> List<T> list(WorldDominationGame app, String name) throws ReflectiveOperationException {
        return (List<T>) field(name).get(app);
    }
}
