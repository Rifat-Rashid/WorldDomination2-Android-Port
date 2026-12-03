package com.example.worlddomination.game.simulation;

import com.example.worlddomination.game.audio.OriginalAudio;
import com.example.worlddomination.game.persistence.GameSaveCodec;
import com.example.worlddomination.game.rendering.FlashBattleRoutes;
import org.junit.Test;

import java.io.IOException;
import java.lang.reflect.Field;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public final class GameStateCombatEventTest {
    @Test
    public void antiDefenseActionsUseTheirDistinctSourceBuildingFrames() {
        assertEquals("antiAir_fire", GameState.sourceDefenseBuildingFrame(WeaponId.ANTI_AIR));
        assertEquals("antiRocket_fire",
                GameState.sourceDefenseBuildingFrame(WeaponId.ANTI_ROCKET));
    }

    @Test
    public void eliminatedNationKeepsItsFinalBattleReportOnLaterTurns() throws IOException {
        GameState state = new GameState(1, 120L, false);
        GameState.PlayerState target = state.getPlayerState(1);
        for (int city = 0; city < 5; city++) {
            target.getCity(city).populationMillions = city == 0 ? 1 : 0;
        }
        target.populationMillions = 1;
        activateWeapon(state, WeaponId.SOLDIER4, 1);

        queueAttack(state, 1, 0, WeaponId.SOLDIER4);
        queueResources(state);
        state.confirmTurn();

        assertFalse(target.alive);
        assertEquals(GameState.MatchStatus.ONGOING, state.getMatchStatus());
        List<String> finalReport = List.of("You LOST 1.000.000 citizens in battle.");
        assertEquals(finalReport, state.getMessages(1));
        assertTrue(state.getMessages().contains("You KILLED 1.000.000 citizens in battle."));

        state = GameSaveCodec.decode(GameSaveCodec.encode(state));
        for (int turn = 2; turn <= 3; turn++) {
            queueResources(state);
            state.selectAction(GameState.Action.SKIP);
            assertTrue(state.acceptSelectedAction());
            state.confirmTurn();

            assertEquals(turn, state.getTurn());
            assertEquals(finalReport, state.getMessages(1));
            assertFalse(state.getMessages().contains("You KILLED 1.000.000 citizens in battle."));
        }
    }

    @Test
    public void eliminatedNationKeepsItsFinalProductionRefund() {
        GameState state = new GameState(1, 120L);
        GameState.PlayerState target = state.getPlayerState(1);
        for (int city = 0; city < 5; city++) {
            target.getCity(city).populationMillions = city == 0 ? 1 : 0;
        }
        target.populationMillions = 1;
        activateWeapon(state, WeaponId.SOLDIER4, 1);
        queueAttack(state, 1, 0, WeaponId.SOLDIER4);
        queueResources(state);
        state.beginOpponentPlanning();
        TurnPlan.Order skip = TurnPlan.Order.simple(GameState.Action.SKIP);
        TurnPlan.Order production = TurnPlan.Order.production("defense", 1, 1);
        assertEquals(Set.of(1, 2, 3, 4), state.finishOpponentPlanning(Map.of(
                1, new TurnPlan(state, 1, production, skip),
                2, new TurnPlan(state, 2, skip, skip),
                3, new TurnPlan(state, 3, skip, skip),
                4, new TurnPlan(state, 4, skip, skip))));

        assertFalse(target.alive);
        List<String> expected = List.of("Money returned from production: 1.000.000",
                "You LOST 1.000.000 citizens in battle.");
        assertEquals(expected, state.getMessages(1));

        queueResources(state);
        state.selectAction(GameState.Action.SKIP);
        assertTrue(state.acceptSelectedAction());
        state.confirmTurn();
        assertEquals(expected, state.getMessages(1));
    }

    @Test
    public void resolvedSoldierAttackEmitsOneDirectAttackEvent() {
        GameState state = new GameState(1, 120L, false);
        GameState.WeaponState soldier = state.getHuman().getWeapons().get(WeaponId.SOLDIER1);
        soldier.active = true;
        soldier.inStock = 1;

        state.selectAction(GameState.Action.ATTACK);
        assertTrue(state.configureAttack(1, 0, WeaponId.SOLDIER1));
        assertTrue(state.acceptSelectedAction());
        queueResources(state);
        state.confirmTurn();

        List<GameState.CombatEvent> events = state.getLastTurnCombatEvents();
        assertEquals(1, events.size());
        assertEquals(GameState.CombatEventType.DIRECT_ATTACK, events.get(0).type);
        assertEquals(0, events.get(0).attackerPlayerId);
        assertEquals(1, events.get(0).defenderPlayerId);
        assertEquals(0, events.get(0).cityIndex);
        assertEquals(WeaponId.SOLDIER1, events.get(0).weaponName);
        assertEquals(1, events.get(0).actionBuildingSlot);
        assertTrue(events.get(0).casualtiesMillions > 0);
        assertEquals("base", state.getLastTurnActionBuildings().get(0).frameName);
        assertEquals(1, state.getLastTurnActionBuildings().get(0).slot);
        assertEquals(OriginalAudio.Cue.SOLDIER_GUN,
                OriginalAudio.cueForCombatEvent(events.get(0)));
    }

    @Test
    public void resolvedSpyMissionEmitsTheChosenOriginalBuildingAndSourceSlot() {
        GameState state = new GameState(1, 122L, false);
        GameState.WeaponState spy = state.getHuman().getWeapons().get(WeaponId.SPY1);
        spy.active = true;
        spy.inStock = 1;

        state.selectAction(GameState.Action.RESOURCES);
        assertTrue(state.acceptSelectedAction());
        state.selectAction(GameState.Action.ATTACK);
        assertTrue(state.configureAttack(1, 0, WeaponId.SPY1));
        state.cycleSpyBuilding(1);
        assertEquals("tech", state.getSelectedSpyBuilding());
        assertTrue(state.acceptSelectedAction());
        state.confirmTurn();

        List<GameState.ActionBuildingEvent> buildings = state.getLastTurnActionBuildings();
        assertEquals(2, buildings.size());
        assertEquals(GameState.Action.RESOURCES, buildings.get(0).action);
        assertEquals(1, buildings.get(0).slot);
        assertEquals(GameState.Action.ATTACK, buildings.get(1).action);
        assertEquals(0, buildings.get(1).playerId);
        assertEquals(2, buildings.get(1).slot);
        assertEquals("tech", buildings.get(1).frameName);
        assertEquals(state.getHuman().getReligionCode(), buildings.get(1).religionCode);

        queueResources(state);
        state.selectAction(GameState.Action.MASS_MEDIA);
        assertTrue(state.acceptSelectedAction());
        state.confirmTurn();
        for (GameState.ActionBuildingEvent event : state.getLastTurnActionBuildings()) {
            assertTrue(event.action != GameState.Action.ATTACK);
        }
    }

    @Test
    public void spyActionBuildingUsesSourceSpyCenterFrameWhenItsBuildingIsDuplicated() {
        GameState state = new GameState(1, 123L, false);
        GameState.WeaponState spy = state.getHuman().getWeapons().get(WeaponId.SPY1);
        spy.active = true;
        spy.inStock = 1;

        state.selectAction(GameState.Action.RESOURCES);
        assertTrue(state.acceptSelectedAction());
        state.selectAction(GameState.Action.ATTACK);
        assertTrue(state.configureAttack(1, 0, WeaponId.SPY1));
        state.cycleSpyBuilding(1);
        state.cycleSpyBuilding(1);
        state.cycleSpyBuilding(1);
        assertEquals("resources", state.getSelectedSpyBuilding());
        assertTrue(state.acceptSelectedAction());
        state.confirmTurn();

        List<GameState.ActionBuildingEvent> buildings = state.getLastTurnActionBuildings();
        assertEquals(GameState.Action.RESOURCES, buildings.get(0).action);
        assertEquals(1, buildings.get(0).slot);
        assertEquals(GameState.Action.ATTACK, buildings.get(1).action);
        assertEquals(2, buildings.get(1).slot);
        assertEquals("spyCenter", buildings.get(1).frameName);
    }

    @Test
    public void spyAndPreparedCarrierUseTheirSourceBuildingQueueSlots() {
        GameState state = new GameState(1, 124L, false);
        GameState.WeaponState rocket = state.getHuman().getWeapons().get(WeaponId.ROCKET1);
        GameState.WeaponState spy = state.getHuman().getWeapons().get(WeaponId.SPY1);
        rocket.active = true;
        rocket.inStock = 1;
        spy.active = true;
        spy.inStock = 1;

        state.selectAction(GameState.Action.PREPARED_ATTACK);
        assertTrue(state.configurePreparedCarrier(WeaponId.ROCKET1));
        assertTrue(state.acceptSelectedAction());
        state.selectAction(GameState.Action.ATTACK);
        assertTrue(state.configureAttack(1, 0, WeaponId.SPY1));
        assertTrue(state.acceptSelectedAction());
        state.confirmTurn();

        List<GameState.ActionBuildingEvent> buildings = state.getLastTurnActionBuildings();
        assertEquals(2, buildings.size());
        assertEquals(GameState.Action.PREPARED_ATTACK, buildings.get(0).action);
        assertEquals("silo", buildings.get(0).frameName);
        assertEquals(1, buildings.get(0).slot);
        assertEquals(GameState.Action.ATTACK, buildings.get(1).action);
        assertEquals("spyCenter", buildings.get(1).frameName);
        assertEquals(2, buildings.get(1).slot);
    }

    @Test
    public void resolvedPreparedRocketAttackEmitsPayloadImpactEvent() {
        GameState state = new GameState(1, 121L, false);
        GameState.WeaponState rocket = state.getHuman().getWeapons().get(WeaponId.ROCKET1);
        GameState.WeaponState warhead = state.getHuman().getWeapons().get(WeaponId.WARHEAD1);
        rocket.active = true;
        rocket.inStock = 1;
        warhead.active = true;
        warhead.inStock = 1;

        state.selectAction(GameState.Action.PREPARED_ATTACK);
        assertTrue(state.configurePreparedCarrier(WeaponId.ROCKET1));
        assertTrue(state.acceptSelectedAction());
        queueResources(state);
        state.confirmTurn();
        assertEquals("silo", state.getLastTurnActionBuildings().get(0).frameName);

        state.selectAction(GameState.Action.PREPARED_ATTACK);
        assertTrue(state.configurePreparedLaunch(1, 0, WeaponId.WARHEAD1));
        assertTrue(state.acceptSelectedAction());
        queueResources(state);
        state.confirmTurn();

        List<GameState.CombatEvent> events = state.getLastTurnCombatEvents();
        assertEquals(1, events.size());
        assertEquals(GameState.CombatEventType.STRIKE_IMPACT, events.get(0).type);
        assertEquals(0, events.get(0).attackerPlayerId);
        assertEquals(1, events.get(0).defenderPlayerId);
        assertEquals(0, events.get(0).cityIndex);
        assertEquals(WeaponId.ROCKET1, events.get(0).weaponName);
        assertEquals(WeaponId.WARHEAD1, events.get(0).payloadName);
        assertEquals(1, events.get(0).actionBuildingSlot);
        assertEquals("silo", state.getLastTurnActionBuildings().get(0).frameName);
        assertTrue(com.example.worlddomination.game.rendering.FlashBattleRoutes
                .supportsRocketStrike(events.get(0)));
        assertTrue(events.get(0).casualtiesMillions > 0);
    }

    @Test
    public void resolvedPreparedAircraftAttackCarriesItsAirfieldSlotForNativePlayback() {
        GameState state = new GameState(1, 1211L, false);
        GameState.WeaponState plane = state.getHuman().getWeapons().get(WeaponId.PLANE1);
        GameState.WeaponState warhead = state.getHuman().getWeapons().get(WeaponId.WARHEAD1);
        plane.active = true;
        plane.inStock = 1;
        warhead.active = true;
        warhead.inStock = 1;

        state.selectAction(GameState.Action.PREPARED_ATTACK);
        assertTrue(state.configurePreparedCarrier(WeaponId.PLANE1));
        assertTrue(state.acceptSelectedAction());
        queueResources(state);
        state.confirmTurn();

        state.selectAction(GameState.Action.PREPARED_ATTACK);
        assertTrue(state.configurePreparedLaunch(1, 3, WeaponId.WARHEAD1));
        assertTrue(state.acceptSelectedAction());
        queueResources(state);
        state.confirmTurn();

        GameState.CombatEvent event = state.getLastTurnCombatEvents().get(0);
        assertEquals(GameState.CombatEventType.STRIKE_IMPACT, event.type);
        assertEquals(WeaponId.PLANE1, event.weaponName);
        assertEquals(1, event.actionBuildingSlot);
        assertTrue(FlashBattleRoutes.supportsStandalonePlaneStrike(event));
        FlashBattleRoutes.StandalonePlaneStrike route =
                FlashBattleRoutes.createStandalonePlaneStrike(event.attackerPlayerId,
                        event.defenderPlayerId, event.cityIndex, event.actionBuildingSlot,
                        event.weaponName, false);
        assertEquals("plane001", route.linkage);
        assertEquals(OriginalAudio.Cue.EXPLOSION_SMALL3,
                OriginalAudio.cueForCombatEvent(event));
        assertEquals("explosion_warhead_1",
                com.example.worlddomination.game.rendering.SourceCombatAnimationMapping
                        .linkageFor(event));
    }

    @Test
    public void antiAirCounterRetainsItsActionBuildingSlotOnAirStrikeOutcomes()
            throws Exception {
        boolean sawInterception = false;
        boolean sawImpact = false;
        for (long seed = 1; seed <= 128 && !(sawInterception && sawImpact); seed++) {
            GameState.CombatEvent event = resolveAntiAirPlaneStrike(seed);
            if (event == null) {
                continue;
            }
            assertEquals(WeaponId.ANTI_AIR, event.counterWeaponName);
            assertTrue("The human's anti-air building uses source slot one or two",
                    event.counterActionBuildingSlot == 1
                            || event.counterActionBuildingSlot == 2);
            assertTrue(FlashBattleRoutes.supportsStandalonePlaneStrike(event));
            sawInterception |= event.type == GameState.CombatEventType.STRIKE_INTERCEPTED;
            sawImpact |= event.type == GameState.CombatEventType.STRIKE_IMPACT;
        }
        assertTrue("A seeded anti-air counter should exercise the successful interception path",
                sawInterception);
        assertTrue("A seeded anti-air counter should exercise the failed interception path",
                sawImpact);
    }

    @Test
    public void antiRocketCounterRetainsItsActionBuildingSlotOnRocketOutcomes()
            throws Exception {
        boolean sawInterception = false;
        boolean sawImpact = false;
        for (long seed = 1; seed <= 128 && !(sawInterception && sawImpact); seed++) {
            GameState.CombatEvent event = resolveAntiRocketStrike(seed, false);
            if (event == null) {
                continue;
            }
            assertEquals(WeaponId.ANTI_ROCKET, event.counterWeaponName);
            assertEquals(1, event.counterActionBuildingSlot);
            assertTrue(FlashBattleRoutes.supportsRocketStrike(event));
            if (event.type == GameState.CombatEventType.STRIKE_INTERCEPTED) {
                assertEquals("explosion002",
                        com.example.worlddomination.game.rendering
                                .SourceCombatAnimationMapping.linkageFor(event));
            }
            sawInterception |= event.type == GameState.CombatEventType.STRIKE_INTERCEPTED;
            sawImpact |= event.type == GameState.CombatEventType.STRIKE_IMPACT;
        }
        assertTrue("A seeded anti-rocket defense should exercise an interception",
                sawInterception);
        assertTrue("A seeded anti-rocket defense should exercise a missed interception",
                sawImpact);
    }

    @Test
    public void antiRocketRetainsTheSecondSourceDefenseBuildingSlot() throws Exception {
        GameState.CombatEvent event = null;
        for (long seed = 1; seed <= 128 && event == null; seed++) {
            event = resolveAntiRocketStrike(seed, true);
        }

        assertTrue("The prepared rocket should resolve", event != null);
        assertEquals(WeaponId.ANTI_ROCKET, event.counterWeaponName);
        assertEquals("The anti-air frame occupies slot one, leaving the distinct rocket frame slot two",
                2, event.counterActionBuildingSlot);
    }

    private static GameState.CombatEvent resolveAntiAirPlaneStrike(long seed)
            throws Exception {
        GameState state = new GameState(1, seed, true);
        for (int playerId = 2; playerId < 5; playerId++) {
            state.getPlayerState(playerId).alive = false;
        }
        GameState.PlayerState attacker = state.getPlayerState(1);
        activate(attacker, WeaponId.PLANE1);
        activate(attacker, WeaponId.WARHEAD1);
        Field preparedCarrier = GameState.PlayerState.class
                .getDeclaredField("preparedCarrierName");
        preparedCarrier.setAccessible(true);
        preparedCarrier.set(attacker, WeaponId.PLANE1);

        GameState.WeaponState antiAir = state.getHuman().getWeapons().get(WeaponId.ANTI_AIR);
        antiAir.active = true;
        antiAir.inStock = 1;
        state.selectAction(GameState.Action.DEFENSE);
        assertTrue(state.configureDefense(WeaponId.ANTI_AIR));
        assertTrue(state.acceptSelectedAction());
        queueResources(state);
        state.confirmTurn();

        for (GameState.CombatEvent candidate : state.getLastTurnCombatEvents()) {
            if ((WeaponId.PLANE1 == candidate.weaponName)) {
                return candidate;
            }
        }
        return null;
    }

    private static GameState.CombatEvent resolveAntiRocketStrike(long seed,
                                                                 boolean occupyFirstSlot)
            throws Exception {
        GameState state = new GameState(1, seed, true);
        for (int playerId = 2; playerId < 5; playerId++) {
            state.getPlayerState(playerId).alive = false;
        }
        GameState.PlayerState attacker = state.getPlayerState(1);
        activate(attacker, WeaponId.ROCKET1);
        activate(attacker, WeaponId.WARHEAD1);
        Field preparedCarrier = GameState.PlayerState.class
                .getDeclaredField("preparedCarrierName");
        preparedCarrier.setAccessible(true);
        preparedCarrier.set(attacker, WeaponId.ROCKET1);

        if (occupyFirstSlot) {
            activateWeapon(state, WeaponId.ANTI_AIR, 1);
            state.selectAction(GameState.Action.DEFENSE);
            assertTrue(state.configureDefense(WeaponId.ANTI_AIR));
            assertTrue(state.acceptSelectedAction());
        }
        activateWeapon(state, WeaponId.ANTI_ROCKET, 1);
        state.selectAction(GameState.Action.DEFENSE);
        assertTrue(state.configureDefense(WeaponId.ANTI_ROCKET));
        assertTrue(state.acceptSelectedAction());
        if (!occupyFirstSlot) {
            queueResources(state);
        }
        state.confirmTurn();

        for (GameState.CombatEvent candidate : state.getLastTurnCombatEvents()) {
            if ((WeaponId.ROCKET1 == candidate.weaponName)) {
                return candidate;
            }
        }
        return null;
    }

    @Test
    public void resolvedPreparedSubmarineAttackEmitsAPlayablePayloadImpact() {
        GameState state = new GameState(1, 1221L, false);
        GameState.WeaponState submarine = state.getHuman().getWeapons().get(WeaponId.SUB);
        GameState.WeaponState warhead = state.getHuman().getWeapons().get(WeaponId.WARHEAD1);
        submarine.active = true;
        submarine.inStock = 1;
        warhead.active = true;
        warhead.inStock = 1;

        state.selectAction(GameState.Action.PREPARED_ATTACK);
        assertTrue(state.configurePreparedCarrier(WeaponId.SUB));
        assertTrue(state.acceptSelectedAction());
        queueResources(state);
        state.confirmTurn();

        state.selectAction(GameState.Action.PREPARED_ATTACK);
        assertTrue(state.configurePreparedLaunch(1, 2, WeaponId.WARHEAD1));
        assertTrue(state.acceptSelectedAction());
        queueResources(state);
        state.confirmTurn();

        List<GameState.CombatEvent> events = state.getLastTurnCombatEvents();
        assertEquals(1, events.size());
        GameState.CombatEvent event = events.get(0);
        assertEquals(GameState.CombatEventType.STRIKE_IMPACT, event.type);
        assertEquals(0, event.attackerPlayerId);
        assertEquals(1, event.defenderPlayerId);
        assertEquals(2, event.cityIndex);
        assertEquals(WeaponId.SUB, event.weaponName);
        assertEquals(WeaponId.WARHEAD1, event.payloadName);
        assertTrue(FlashBattleRoutes.supportsSubmarineRocketStrike(event));
        FlashBattleRoutes.RocketStrike route = FlashBattleRoutes.createSubmarineRocketStrike(
                event.attackerPlayerId, event.defenderPlayerId, event.cityIndex,
                event.type == GameState.CombatEventType.STRIKE_INTERCEPTED);
        assertTrue(route.submarineLaunch);
        assertEquals(0.5f, new com.example.worlddomination.game.rendering.FlashRocketAnimation(
                route, 0).getRocket().scaleY, 0f);
        assertEquals("explosion_warhead_1",
                com.example.worlddomination.game.rendering.SourceCombatAnimationMapping
                        .linkageFor(event));
        assertTrue(event.casualtiesMillions > 0);
    }

    @Test
    public void shipStrikeEmitsAnImpactForEachResolvedPayload() {
        GameState state = new GameState(1, 122L, false);
        GameState.WeaponState ship = state.getHuman().getWeapons().get(WeaponId.SHIP);
        GameState.WeaponState warhead = state.getHuman().getWeapons().get(WeaponId.WARHEAD1);
        ship.active = true;
        ship.inStock = 1;
        warhead.active = true;
        warhead.inStock = 3;

        state.selectAction(GameState.Action.PREPARED_ATTACK);
        assertTrue(state.configurePreparedCarrier(WeaponId.SHIP));
        assertTrue(state.acceptSelectedAction());
        queueResources(state);
        state.confirmTurn();

        state.selectAction(GameState.Action.PREPARED_ATTACK);
        assertTrue(state.configurePreparedShipStrike(1, 0, WeaponId.WARHEAD1));
        assertTrue(state.configurePreparedShipStrike(1, 1, WeaponId.WARHEAD1));
        assertTrue(state.configurePreparedShipStrike(1, 2, WeaponId.WARHEAD1));
        assertTrue(state.acceptSelectedAction());
        queueResources(state);
        state.confirmTurn();

        List<GameState.CombatEvent> events = state.getLastTurnCombatEvents();
        assertEquals(3, events.size());
        for (int cityIndex = 0; cityIndex < events.size(); cityIndex++) {
            GameState.CombatEvent event = events.get(cityIndex);
            assertEquals(GameState.CombatEventType.STRIKE_IMPACT, event.type);
            assertEquals(cityIndex, event.cityIndex);
            assertEquals(WeaponId.SHIP, event.weaponName);
            assertEquals(WeaponId.WARHEAD1, event.payloadName);
            assertTrue(FlashBattleRoutes.supportsCarrierPlaneStrike(event));
            FlashBattleRoutes.CarrierPlaneStrike route =
                    FlashBattleRoutes.createCarrierPlaneStrike(event.attackerPlayerId,
                            event.defenderPlayerId, event.cityIndex, cityIndex, false);
            assertEquals(cityIndex, route.planeIndex);
            assertTrue(event.casualtiesMillions > 0);
        }
    }

    @Test
    public void eachShipSortieUsesItsOwnSourcePayloadOrderAndLaunchOffsets() {
        GameState first = resolvedHumanShipSortie(2, 130L);
        GameState second = resolvedHumanShipSortie(1, 131L);
        GameState third = resolvedHumanShipSortie(3, 132L);

        assertSourceShipSortie(first, 2);
        assertSourceShipSortie(second, 1);
        assertSourceShipSortie(third, 3);
        List<GameState.CombatEvent> combined = new java.util.ArrayList<>();
        combined.addAll(second.getLastTurnCombatEventsInSourcePresentationOrder());
        combined.addAll(first.getLastTurnCombatEventsInSourcePresentationOrder());
        assertEquals(3, combined.size());
        assertEquals(0, combined.get(0).shipPayloadIndex);
        assertEquals(0, combined.get(1).shipPayloadIndex);
        assertEquals(1, combined.get(2).shipPayloadIndex);
        assertEquals(WeaponId.BIOLOAD1, combined.get(1).payloadName);
        assertEquals(WeaponId.WARHEAD1, combined.get(2).payloadName);
        // Each resolved sortie retains one source record even though it has multiple planes.
        int record = first.getLastTurnCombatEventsInSourcePresentationOrder().get(0).battleStartNum;
        assertTrue(record > 0);
        for (GameState.CombatEvent event : first.getLastTurnCombatEvents()) {
            assertEquals(record, event.battleStartNum);
        }
    }

    private static GameState resolvedHumanShipSortie(int payloadCount, long seed) {
        GameState state = new GameState(1, seed, false);
        GameState.WeaponState ship = state.getHuman().getWeapons().get(WeaponId.SHIP);
        GameState.WeaponState warhead = state.getHuman().getWeapons().get(WeaponId.WARHEAD1);
        GameState.WeaponState bioload = state.getHuman().getWeapons().get(WeaponId.BIOLOAD1);
        ship.active = true;
        ship.inStock = 1;
        warhead.active = true;
        warhead.inStock = 3;
        bioload.active = true;
        bioload.inStock = 1;

        state.selectAction(GameState.Action.PREPARED_ATTACK);
        assertTrue(state.configurePreparedCarrier(WeaponId.SHIP));
        assertTrue(state.acceptSelectedAction());
        queueResources(state);
        state.confirmTurn();

        state.selectAction(GameState.Action.PREPARED_ATTACK);
        for (int i = 0; i < payloadCount; i++) {
            assertTrue(state.configurePreparedShipStrike(1, i,
                    i == 1 ? WeaponId.BIOLOAD1 : WeaponId.WARHEAD1));
        }
        assertTrue(state.acceptSelectedAction());
        queueResources(state);
        state.confirmTurn();
        return state;
    }

    private static void assertSourceShipSortie(GameState state, int payloadCount) {
        List<GameState.CombatEvent> events =
                state.getLastTurnCombatEventsInSourcePresentationOrder();
        assertEquals(payloadCount, events.size());
        for (int sourceIndex = 0; sourceIndex < payloadCount; sourceIndex++) {
            GameState.CombatEvent event = events.get(sourceIndex);
            assertEquals(payloadCount - 1 - sourceIndex, event.cityIndex);
            assertEquals(sourceIndex == payloadCount - 2 ? WeaponId.BIOLOAD1 : WeaponId.WARHEAD1,
                    event.payloadName);
            assertEquals(sourceIndex, event.shipPayloadIndex);
            assertEquals(sourceIndex,
                    FlashBattleRoutes.createCarrierPlaneStrike(event).planeIndex);
        }
    }

    @Test
    public void attackThatBecomesUnavailableDoesNotEmitCombatEvent() {
        GameState state = new GameState(1, 123L, false);
        GameState.WeaponState soldier = state.getHuman().getWeapons().get(WeaponId.SOLDIER1);
        soldier.active = true;
        soldier.inStock = 1;

        state.selectAction(GameState.Action.ATTACK);
        assertTrue(state.configureAttack(1, 0, WeaponId.SOLDIER1));
        assertTrue(state.acceptSelectedAction());
        queueResources(state);
        soldier.active = false;
        state.confirmTurn();

        assertTrue(state.getLastTurnCombatEvents().isEmpty());
    }

    @Test
    public void directAttacksUseSourceUniqueBuildingOrderForApacheLaunchSlot() {
        GameState state = new GameState(1, 124L, false);
        activateWeapon(state, WeaponId.SOLDIER1, 1);
        activateWeapon(state, WeaponId.SOLDIER2, 1);

        queueAttack(state, 1, 0, WeaponId.SOLDIER1);
        queueAttack(state, 1, 1, WeaponId.SOLDIER2);
        state.confirmTurn();

        List<GameState.CombatEvent> events = state.getLastTurnCombatEvents();
        assertEquals(2, events.size());
        assertEquals(WeaponId.SOLDIER1, events.get(0).weaponName);
        assertEquals(1, events.get(0).actionBuildingSlot);
        assertEquals(WeaponId.SOLDIER2, events.get(1).weaponName);
        assertEquals(2, events.get(1).actionBuildingSlot);
    }

    @Test
    public void repeatedApacheAttacksReuseTheDeduplicatedHelipadSlot() {
        GameState state = new GameState(1, 125L, false);
        activateWeapon(state, WeaponId.SOLDIER2, 2);

        queueAttack(state, 1, 0, WeaponId.SOLDIER2);
        queueAttack(state, 1, 1, WeaponId.SOLDIER2);
        state.confirmTurn();

        List<GameState.CombatEvent> events = state.getLastTurnCombatEvents();
        assertEquals(2, events.size());
        assertEquals(1, events.get(0).actionBuildingSlot);
        assertEquals(1, events.get(1).actionBuildingSlot);
    }

    @Test
    public void marineDirectAttackUsesTheOriginalSealGunCue() {
        GameState state = new GameState(1, 126L, false);
        activateWeapon(state, WeaponId.SOLDIER2, 1);
        queueAttack(state, 1, 0, WeaponId.SOLDIER2);
        queueResources(state);
        state.confirmTurn();

        assertEquals(OriginalAudio.Cue.SEAL_GUN,
                OriginalAudio.cueForCombatEvent(state.getLastTurnCombatEvents().get(0)));
    }

    @Test
    public void tankDirectAttackUsesItsSourceSlotAndChinookSound() {
        GameState state = new GameState(1, 128L, false);
        activateWeapon(state, WeaponId.SOLDIER3, 1);
        queueAttack(state, 1, 0, WeaponId.SOLDIER3);
        queueResources(state);
        state.confirmTurn();

        GameState.CombatEvent event = state.getLastTurnCombatEvents().get(0);
        assertEquals(WeaponId.SOLDIER3, event.weaponName);
        assertEquals(1, event.actionBuildingSlot);
        assertEquals(OriginalAudio.Cue.TANK_CHOPPER,
                OriginalAudio.cueForCombatEvent(event));
    }

    @Test
    public void suicideBomberAttackUsesTheHatchSlotAndOriginalScreamCue() {
        GameState state = new GameState(1, 127L, false);
        activateWeapon(state, WeaponId.SOLDIER4, 1);
        queueAttack(state, 1, 0, WeaponId.SOLDIER4);
        queueResources(state);
        state.confirmTurn();

        GameState.CombatEvent event = state.getLastTurnCombatEvents().get(0);
        assertEquals(1, event.actionBuildingSlot);
        assertEquals(OriginalAudio.Cue.SUICIDE_SCREAM,
                OriginalAudio.cueForCombatEvent(event));
    }

    private static void activateWeapon(GameState state, WeaponId name, int stock) {
        GameState.WeaponState weapon = state.getHuman().getWeapons().get(name);
        weapon.active = true;
        weapon.inStock = stock;
    }

    private static void queueAttack(GameState state, int targetPlayerId,
                                    int cityIndex, WeaponId weaponName) {
        state.selectAction(GameState.Action.ATTACK);
        assertTrue(state.configureAttack(targetPlayerId, cityIndex, weaponName));
        assertTrue(state.acceptSelectedAction());
    }

    private static void queueResources(GameState state) {
        state.selectAction(GameState.Action.RESOURCES);
        assertTrue(state.acceptSelectedAction());
    }

    private static void activate(GameState.PlayerState player, WeaponId weaponName) {
        GameState.WeaponState weapon = player.getWeapons().get(weaponName);
        weapon.active = true;
        weapon.inStock = 1;
    }
}
