package com.example.worlddomination.game.simulation;

import org.junit.Test;

import java.util.List;
import java.util.stream.Collectors;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/** Source SetupMenu placement callbacks for legal human and AI spy turns. */
public final class SourceSpyBuildingPreviewTest {
    @Test
    public void humanSpyUsesSecondPhysicalSlotInEitherActionEntryOrder() {
        assertHumanPair(GameState.Action.RESOURCES, "resources", "resources", "spyCenter",
                0.9741176980735718);
        assertHumanPair(GameState.Action.MASS_MEDIA, "religion", "religion", "spyCenter",
                0.9741176980735718);
        assertHumanPair(GameState.Action.PRODUCTION, "factory", "factory", "spyCenter",
                0.8557395166646735);
        assertHumanPair(GameState.Action.RESEARCH, "tech", "tech", "spyCenter",
                0.9741176980735718);
        assertHumanPair(GameState.Action.DEFENSE, "factory", "antiRocket_still", "factory",
                0.34787953974709507);
        assertHumanPair(GameState.Action.DIPLOMACY, "tech", "diplomacy", "tech",
                0.34787953974709507);
    }

    @Test
    public void preparedSiloPrecedesTheSpyAfterLegalPayloadProduction() {
        for (boolean spyFirst : new boolean[]{false, true}) {
            GameState game = setup(122L, 0, 0, 1, 2, 3);
            game.selectAction(GameState.Action.PRODUCTION);
            assertTrue(game.configureProduction("rockets", 50));
            assertTrue(game.configureProduction("warhead", 50));
            assertTrue(game.acceptSelectedAction());
            queue(game, GameState.Action.RESOURCES);
            game.confirmTurn();
            while (game.getPendingHumanDiplomacyProposal() != null) {
                assertTrue(game.respondToDiplomacyProposal(false));
            }

            if (spyFirst) queueSpy(game, "spyCenter");
            game.selectAction(GameState.Action.PREPARED_ATTACK);
            assertTrue(game.configurePreparedCarrier(WeaponId.ROCKET1));
            assertTrue(game.acceptSelectedAction());
            if (!spyFirst) queueSpy(game, "spyCenter");
            game.confirmTurn();

            assertEquals(2, game.getTurn());
            assertEquals(0.014975369991850784, game.createPresentationRandomCopy().nextDouble(), 0d);
            assertBuildings(game, 0, "silo", "spyCenter");
        }
    }

    @Test
    public void aiFactoryPrecedesItsDuplicateSpyBuildingOnHardTurnTen() {
        GameState game = setup(7L, 2, 0, 1, 2, 4);
        for (int turn = 0; turn < 9; turn++) {
            while (game.getPendingHumanDiplomacyProposal() != null) {
                assertTrue(game.respondToDiplomacyProposal(false));
            }
            queue(game, GameState.Action.RESOURCES);
            queue(game, GameState.Action.MASS_MEDIA);
            game.confirmTurn();
        }
        queue(game, GameState.Action.RESOURCES);
        queue(game, GameState.Action.DEFENSE);
        game.confirmTurn();

        assertEquals(10, game.getTurn());
        assertEquals(0.04400198207444328, game.createPresentationRandomCopy().nextDouble(), 0d);
        assertBuildings(game, 1, "factory", "spyCenter");
    }

    private static void assertHumanPair(GameState.Action companion, String requestedSpyBuilding,
            String companionFrame, String resolvedSpyFrame, double nextRandom) {
        for (boolean spyFirst : new boolean[]{false, true}) {
            GameState game = setup(122L, 0, 0, 1, 2, 3);
            if (spyFirst) queueSpy(game, requestedSpyBuilding);
            queue(game, companion);
            if (!spyFirst) queueSpy(game, requestedSpyBuilding);
            game.confirmTurn();

            assertEquals("source gameplay random after " + companion,
                    nextRandom, game.createPresentationRandomCopy().nextDouble(), 0d);
            assertBuildings(game, 0, companionFrame, resolvedSpyFrame);
        }
    }

    private static GameState setup(long seed, int difficulty, int... leaders) {
        GameSetup setup = new GameSetup(seed);
        setup.setDifficulty(difficulty);
        for (int leader : leaders) assertTrue(setup.toggleOpponent(leader));
        return new GameState(setup);
    }

    private static void queueSpy(GameState game, String frame) {
        game.selectAction(GameState.Action.ATTACK);
        assertTrue(game.configureAttack(1, 4, WeaponId.SPY1));
        assertTrue(game.selectSpyBuilding(frame));
        assertTrue(game.acceptSelectedAction());
    }

    private static void queue(GameState game, GameState.Action action) {
        game.selectAction(action);
        switch (action) {
            case PRODUCTION:
                assertTrue(game.configureProduction("rockets", 100));
                break;
            case RESEARCH:
                assertTrue(game.selectResearchTechnology("rocket3"));
                break;
            case DEFENSE:
                assertTrue(game.configureDefense(WeaponId.ANTI_ROCKET));
                break;
            case DIPLOMACY:
                assertTrue(game.selectDiplomacyTarget(1));
                assertTrue(game.selectDiplomacyOption(3));
                break;
            default:
                break;
        }
        assertTrue("accept " + action, game.acceptSelectedAction());
    }

    private static void assertBuildings(GameState game, int playerId, String companion, String spy) {
        List<GameState.ActionBuildingEvent> buildings = game.getLastTurnActionBuildings().stream()
                .filter(building -> building.playerId == playerId)
                .collect(Collectors.toList());
        assertEquals(companion + " and " + spy, 2, buildings.size());
        assertEquals(companion, buildings.get(0).frameName);
        assertEquals(1, buildings.get(0).slot);
        assertEquals(spy, buildings.get(1).frameName);
        assertEquals(2, buildings.get(1).slot);
        GameState.SpyMissionEvent mission = game.getLastTurnSpyMissions().stream()
                .filter(event -> event.attackerPlayerId == playerId)
                .findFirst().orElseThrow(AssertionError::new);
        assertEquals(spy, mission.actionBuildingFrame);
        assertEquals(2, mission.actionBuildingSlot);
    }
}
