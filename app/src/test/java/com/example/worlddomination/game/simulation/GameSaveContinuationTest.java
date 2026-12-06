package com.example.worlddomination.game.simulation;

import com.example.worlddomination.game.ai.DecisionRequest;
import com.example.worlddomination.game.persistence.GameSaveCodec;
import com.example.worlddomination.game.persistence.GameSaveStore;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;

import static java.nio.file.StandardCopyOption.ATOMIC_MOVE;
import static java.nio.file.StandardCopyOption.REPLACE_EXISTING;
import static org.junit.Assert.*;

/** Reload at every human boundary while the real opponent planner keeps running. */
public final class GameSaveContinuationTest {
    @Rule public final TemporaryFolder saveDirectory = new TemporaryFolder();

    @Test public void repeatedReloadsKeepSeededAiTurnsEquivalentAcrossSetupChoices() throws Exception {
        int checkedTurns = 0;
        for (int difficulty = 0; difficulty < 3; difficulty++) {
            for (int rivals = 1; rivals <= 4; rivals++) {
                for (long seed : new long[]{0L, 42L, 207L}) {
                    GameSetup setup = new GameSetup(seed);
                    setup.setDifficulty(difficulty);
                    for (int rival = 0; rival < rivals; rival++) assertTrue(setup.toggleOpponent(rival));
                    GameState original = new GameState(setup);
                    GameState resumed = GameSaveCodec.decode(GameSaveCodec.encode(original));
                    for (int turn = 0; turn < 16; turn++) {
                        for (GameState state : new GameState[]{original, resumed}) {
                            while (state.getPendingHumanDiplomacyProposal() != null)
                                assertTrue(state.respondToDiplomacyProposal(turn % 2 == 0
                                        && state.canAcceptPendingHumanDiplomacy()));
                            state.selectAction(GameState.Action.RESOURCES);
                            if (!state.acceptSelectedAction()) {
                                state.selectAction(GameState.Action.SKIP);
                                assertTrue(state.acceptSelectedAction());
                            }
                            state.selectAction(turn % 2 == 0 ? GameState.Action.MASS_MEDIA
                                    : GameState.Action.PRODUCTION);
                            if (turn % 2 != 0) state.configureProductionSlider("rockets", 50);
                            if (!state.acceptSelectedAction()) {
                                state.selectAction(GameState.Action.SKIP);
                                assertTrue(state.acceptSelectedAction());
                            }
                        }
                        resumed = GameSaveCodec.decode(GameSaveCodec.encode(resumed));
                        original.confirmTurn();
                        resumed.confirmTurn();
                        checkedTurns++;
                        assertEquals(original.getMatchStatus(), resumed.getMatchStatus());
                        assertEquals(original.getMessages(), resumed.getMessages());
                        assertEquals(original.createPresentationRandomCopy().nextDouble(),
                                resumed.createPresentationRandomCopy().nextDouble(), 0d);
                        if (original.getMatchStatus() != GameState.MatchStatus.ONGOING) break;
                        assertArrayEquals("Setup " + difficulty + "/" + rivals + "/" + seed + " turn " + turn,
                                GameSaveCodec.encode(original), GameSaveCodec.encode(resumed));
                        resumed = GameSaveCodec.decode(GameSaveCodec.encode(resumed));
                    }
                }
            }
        }
        assertTrue("Exercise repeated real AI turns", checkedTurns >= 200);
    }

    @Test public void manualSlotPreservesCombatObservationsWithoutRestoringPlayback() throws Exception {
        GameState original = playEconomyTurns(3L, 2, 3);
        Path firstSlot = saveDirectory.getRoot().toPath().resolve("manual-game.wd2");
        createStore(firstSlot).save(2, original);
        GameSaveStore reopened = createStore(firstSlot);
        GameState restored = reopened.load(2);

        assertEquals(3, restored.getTurn());
        assertFalse(original.getLastTurnCombatEvents().isEmpty());
        assertTrue(restored.getLastTurnCombatEvents().isEmpty());
        assertTrue(restored.getLastTurnBattleRecords().isEmpty());
        assertTrue(restored.getLastTurnSpyMissions().isEmpty());
        assertTrue(restored.getLastTurnPropagandaEvents().isEmpty());
        assertTrue(restored.getLastTurnActionBuildings().isEmpty());

        reopened.save(3, restored);
        assertArrayEquals(Files.readAllBytes(firstSlot.resolveSibling("manual-game-slot-2.wd2")),
                Files.readAllBytes(firstSlot.resolveSibling("manual-game-slot-3.wd2")));

        queueEconomyTurn(original);
        queueEconomyTurn(restored);
        original.beginOpponentPlanning();
        restored.beginOpponentPlanning();

        DecisionRequest participant = assertSameDecisionRequest(original, restored, 2);
        assertTrue(participant.user, participant.user.contains("\"last_combat\":["
                + "{\"event\":\"STRIKE_IMPACT\",\"from\":2,\"to\":0,\"city\":3,\"casualties\":17}]"));
        DecisionRequest outsider = assertSameDecisionRequest(original, restored, 1);
        assertTrue(outsider.user, outsider.user.contains("\"last_combat\":[]"));

        original.finishOpponentPlanning(Collections.emptyMap());
        restored.finishOpponentPlanning(Collections.emptyMap());
        assertEquals(4, restored.getTurn());
        assertArrayEquals(GameSaveCodec.encode(original), GameSaveCodec.encode(restored));
        DecisionRequest next = assertSameDecisionRequest(original, restored, 2);
        assertTrue(next.user, next.user.contains("\"last_combat\":[]"));
    }

    @Test public void manualSlotPreservesLastThreeVisibleEventsInOrder() throws Exception {
        GameState original = playEconomyTurns(5L, 4, 26);
        assertEquals(4L, original.getLastTurnCombatEvents().stream()
                .filter(event -> event.attackerPlayerId == 2 || event.defenderPlayerId == 2)
                .count());
        Path firstSlot = saveDirectory.getRoot().toPath().resolve("manual-game.wd2");
        createStore(firstSlot).save(1, original);
        GameState restored = createStore(firstSlot).load(1);
        queueEconomyTurn(original);
        queueEconomyTurn(restored);
        original.beginOpponentPlanning();
        restored.beginOpponentPlanning();

        DecisionRequest request = assertSameDecisionRequest(original, restored, 2);
        assertTrue(request.planIds.size() >= 2);
        assertTrue(request.user, request.user.contains("\"last_combat\":["
                + "{\"event\":\"STRIKE_IMPACT\",\"from\":3,\"to\":2,\"city\":3,\"casualties\":48},"
                + "{\"event\":\"STRIKE_IMPACT\",\"from\":3,\"to\":2,\"city\":4,\"casualties\":81},"
                + "{\"event\":\"STRIKE_IMPACT\",\"from\":3,\"to\":2,\"city\":3,\"casualties\":19}]"));
    }

    private static GameSaveStore createStore(Path firstSlot) {
        return new GameSaveStore(firstSlot.toFile(), (temporary, destination) ->
                Files.move(temporary.toPath(), destination.toPath(), ATOMIC_MOVE, REPLACE_EXISTING));
    }

    private static DecisionRequest assertSameDecisionRequest(GameState original, GameState restored, int actor) {
        DecisionRequest uninterrupted = DecisionRequest.capture(original, actor, "Probe");
        DecisionRequest reloaded = DecisionRequest.capture(restored, actor, "Probe");
        assertEquals(uninterrupted.planIds, reloaded.planIds);
        assertEquals(uninterrupted.candidateJson, reloaded.candidateJson);
        assertEquals("Decision request for actor " + actor, uninterrupted.user, reloaded.user);
        return uninterrupted;
    }

    private static GameState playEconomyTurns(long seed, int rivals, int turns) {
        GameSetup setup = new GameSetup(seed);
        setup.setDifficulty(1);
        for (int rival = 0; rival < rivals; rival++) assertTrue(setup.toggleOpponent(rival));
        GameState game = new GameState(setup);
        for (int turn = 0; turn < turns; turn++) {
            queueEconomyTurn(game);
            game.confirmTurn();
        }
        return game;
    }

    private static void queueEconomyTurn(GameState game) {
        while (game.getPendingHumanDiplomacyProposal() != null) {
            assertTrue(game.respondToDiplomacyProposal(false));
        }
        for (GameState.Action action : new GameState.Action[]{GameState.Action.RESOURCES, GameState.Action.MASS_MEDIA}) {
            game.selectAction(action);
            if (!game.acceptSelectedAction()) {
                game.selectAction(GameState.Action.SKIP);
                assertTrue(game.acceptSelectedAction());
            }
        }
    }
}
