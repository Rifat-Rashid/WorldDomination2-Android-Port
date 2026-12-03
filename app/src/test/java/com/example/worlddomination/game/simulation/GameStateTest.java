package com.example.worlddomination.game.simulation;

import com.example.worlddomination.game.rendering.FlashBattleRoutes;
import com.example.worlddomination.game.rendering.SourceCombatAnimationMapping;

import org.junit.Test;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.fail;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

public final class GameStateTest {
    @Test
    public void settledTurnPublishesZeroForAnOverdrawnCity() {
        GameState game = new GameState(2, 125L, false);
        CityState city = game.getPlayerState(3).getCity(0);
        city.setPopulationMillions(-11);
        int ruinFrame = city.getDeathFrame();

        game.selectAction(GameState.Action.RESOURCES);
        assertTrue(game.acceptSelectedAction());
        game.selectAction(GameState.Action.MASS_MEDIA);
        assertTrue(game.acceptSelectedAction());
        game.confirmTurn();

        assertEquals(1, game.getTurn());
        assertEquals(0, city.populationMillions);
        assertEquals(ruinFrame, city.getArtworkFrame());
    }

    @Test
    public void implementedActionsAreAvailableFromTheNativeNavigationPanel() {
        for (GameState.Action action : GameState.Action.values()) {
            assertTrue(action.label, action.isPorted());
        }
    }

    @Test
    public void planningActionsKeepsTurnReportsUntilTheNextSettlement() {
        GameState state = new GameState(1, 734L, false);
        assertTrue(state.getMessages(1).isEmpty());
        List<String> initialReports = List.copyOf(state.getMessages());
        state.selectAction(GameState.Action.RESOURCES);
        assertTrue(state.acceptSelectedAction());
        state.selectAction(GameState.Action.MASS_MEDIA);
        assertTrue(state.acceptSelectedAction());
        assertEquals(initialReports, state.getMessages());

        int estimatedIncome = state.getResourceIncomeMillions();
        state.confirmTurn();
        List<String> reports = List.of("You GAINED $ " + estimatedIncome
                + ".000.000 from resources");
        assertEquals(reports, state.getMessages());

        state.selectAction(GameState.Action.SKIP);
        assertTrue(state.acceptSelectedAction());
        state.selectAction(GameState.Action.MASS_MEDIA);
        assertTrue(state.acceptSelectedAction());
        for (int i = 0; i < 6; i++) {
            state.removeQueuedAction(1);
            assertEquals(reports, state.getMessages());
            state.selectAction(GameState.Action.MASS_MEDIA);
            assertTrue(state.acceptSelectedAction());
            assertEquals(reports, state.getMessages());
        }

        state.confirmTurn();

        assertTrue(state.getMessages().isEmpty());
    }

    @Test
    public void sourceResourcesTurnKeepsOnlyTheSettledIncomeMessage() {
        GameState state = settleSourceHistoryTurn(GameState.Action.RESOURCES, GameState.Action.MASS_MEDIA);
        assertEquals(136, state.getHuman().moneyMillions);
        assertEquals(List.of("You GAINED $ 56.000.000 from resources"), state.getMessages());
    }

    @Test
    public void sourceTurnWithNoReportableResultLeavesShortHistoryEmpty() {
        GameState state = settleSourceHistoryTurn(GameState.Action.MASS_MEDIA, GameState.Action.SKIP);
        assertEquals(80, state.getHuman().moneyMillions);
        assertTrue(state.getMessages().isEmpty());
        assertEquals("Choose two actions, then confirm.", state.getLatestMessage());
    }

    private static GameState settleSourceHistoryTurn(GameState.Action first, GameState.Action second) {
        GameSetup setup = new GameSetup(157L);
        setup.setDifficulty(0);
        for (int leader = 1; leader <= 4; leader++) assertTrue(setup.toggleOpponent(leader));
        GameState state = new GameState(setup);
        for (GameState.Action action : List.of(first, second)) {
            state.selectAction(action);
            assertTrue(state.acceptSelectedAction());
        }
        state.confirmTurn();
        assertEquals(1, state.getTurn());
        assertEquals(0, state.getQueuedActionCount());
        return state;
    }

    @Test
    public void messageHistoryAccessorReturnsSeparateReadOnlyPlayerLogs() {
        GameState state = new GameState(1, 22L, false);

        assertEquals(Collections.singletonList("Welcome, commander. Select two actions."),
                state.getMessages(0));
        assertTrue(state.getMessages(1).isEmpty());
        try {
            state.getMessages(1).add("must not mutate another player's log");
            fail("Player message logs should be read-only to callers");
        } catch (UnsupportedOperationException expected) {
            // Expected: callers observe, but cannot mutate, simulation results.
        }
    }

    @Test
    public void propagandaResultsAreStoredWithThePlayersTheyAffect() {
        GameState state = new GameState(1, 51L, false);
        GameState.PlayerState attacker = state.getHuman();
        GameState.PlayerState defender = state.getPlayerState(1);
        attacker.religion = 100;
        defender.religion = 0;
        assertTrue(state.getPropagandaTransferEstimate(defender.id, 0) > 0);

        state.selectAction(GameState.Action.PROPAGANDA);
        assertTrue(state.configurePropaganda(defender.id, 0));
        assertTrue(state.acceptSelectedAction());
        state.selectAction(GameState.Action.RESOURCES);
        assertTrue(state.acceptSelectedAction());
        state.confirmTurn();

        assertTrue(state.getMessages().stream()
                .anyMatch(message -> message.startsWith("You gained ")));
        assertTrue(state.getMessages(1).stream()
                .anyMatch(message -> message.startsWith("You lost ")));
        assertFalse(state.getMessages().stream()
                .anyMatch(message -> message.startsWith("You lost ")));
        assertFalse(state.getMessages(1).stream()
                .anyMatch(message -> message.startsWith("You gained ")));
    }

    @Test
    public void battlefieldCitySelectionSeedsActionTargetAndRejectsEmptyCities() {
        GameState state = new GameState(1, 0L, false);

        assertTrue(state.selectBattlefieldCity(2, 3));
        assertEquals(2, state.getSelectedIsland());
        assertEquals(2, state.getSelectedMapCityOwner());
        assertEquals(3, state.getSelectedMapCityIndex());

        state.selectAction(GameState.Action.PROPAGANDA);
        assertEquals(2, state.getSelectedTargetPlayer());
        assertEquals(3, state.getSelectedTargetCity());
        state.cancelSelection();

        state.getPlayerState(3).getCity(2).populationMillions = 0;
        assertFalse(state.selectBattlefieldCity(3, 2));
        assertEquals(2, state.getSelectedMapCityOwner());
        assertEquals(3, state.getSelectedMapCityIndex());
        assertEquals(2, state.getSelectedTargetPlayer());
        assertEquals(3, state.getSelectedTargetCity());
        assertFalse(state.selectBattlefieldCity(-1, 0));
        assertFalse(state.selectBattlefieldCity(2, 5));

        state.selectIsland(1);
        assertEquals(-1, state.getSelectedMapCityOwner());
        assertEquals(-1, state.getSelectedMapCityIndex());
        state.selectAction(GameState.Action.ATTACK);
        assertEquals(1, state.getSelectedTargetPlayer());
        assertEquals(0, state.getSelectedTargetCity());
    }

    @Test
    public void battlefieldCitySelectionCannotTargetEliminatedPlayers() {
        GameSetup setup = new GameSetup();
        assertTrue(setup.toggleOpponent(0));
        GameState state = new GameState(setup, 0L);

        assertFalse(state.selectBattlefieldCity(4, 0));
        assertEquals(-1, state.getSelectedMapCityOwner());
        assertEquals(-1, state.getSelectedMapCityIndex());
    }

    @Test
    public void actionTargetDoesNotKeepADepletedOrEliminatedMapCity() {
        GameState state = new GameState(1, 0L, false);
        assertTrue(state.selectBattlefieldCity(2, 3));

        state.getPlayerState(2).getCity(3).populationMillions = 0;
        state.selectAction(GameState.Action.PROPAGANDA);
        assertEquals(2, state.getSelectedTargetPlayer());
        assertEquals(0, state.getSelectedTargetCity());
        state.cancelSelection();

        state.getPlayerState(2).alive = false;
        state.selectAction(GameState.Action.ATTACK);
        assertEquals(1, state.getSelectedTargetPlayer());
        assertEquals(0, state.getSelectedTargetCity());
    }

    @Test
    public void setupCreatesOnlySelectedRivalsWithTheirSourceIdentity() {
        GameSetup setup = new GameSetup();
        setup.setDifficulty(2);
        setup.setPlayerColor(2);
        setup.setStartingBuilding(5);
        assertTrue(setup.toggleOpponent(3));
        assertTrue(setup.toggleOpponent(18));
        GameState state = new GameState(setup, 41L);

        assertEquals(2, state.getDifficulty());
        assertEquals("mus", state.getHuman().getReligionCode());
        assertEquals(2, state.getHuman().getPlayerColor());
        GameState.PlayerState first = state.getPlayerState(1);
        GameState.PlayerState second = state.getPlayerState(2);
        assertEquals(3, first.getLeaderId());
        assertEquals("bhu", first.getReligionCode());
        assertEquals(18, second.getLeaderId());
        assertEquals("mus", second.getReligionCode());
        assertTrue(first.alive);
        assertTrue(second.alive);
        assertTrue(first.getPlayerColor() != 2);
        assertTrue(second.getPlayerColor() != 2);
        assertTrue(first.getPlayerColor() != second.getPlayerColor());
        assertFalse(state.getPlayerState(3).alive);
        assertFalse(state.getPlayerState(4).alive);
        assertEquals(0, state.getPlayerState(3).populationMillions);
        assertEquals(GameState.MatchStatus.ONGOING, state.getMatchStatus());
    }

    @Test
    public void aiEnemySetupStoresFilteredOpponentSlotAsSourcePlayerNumber() {
        GameSetup setup = new GameSetup();
        assertTrue(setup.toggleOpponent(0));
        assertTrue(setup.toggleOpponent(1));
        GameState state = new GameState(setup, 1L);
        ArrayList<GameState.PlayerState> candidates = new ArrayList<>();
        candidates.add(state.getPlayerState(0));
        candidates.add(state.getPlayerState(2));

        int selectedNumber = GameState.sourceRandomEnemyNumber(candidates,
                new FixedIndexRandom(1));

        assertEquals("source stores the filtered array slot as player number",
                1, selectedNumber);
        assertEquals("slot one is the AI itself in this filtered list",
                1, state.getPlayerState(1).id);
        assertEquals("the source result is not the selected player's actual ID",
                2, candidates.get(1).id);
    }

    @Test
    public void aiInitializationCanAssignTheActorAsItsSourceEnemyNumber() {
        GameSetup setup = new GameSetup();
        assertTrue(setup.toggleOpponent(0));
        assertTrue(setup.toggleOpponent(1));
        boolean foundSelfNumber = false;

        for (long seed = 0; seed < 128 && !foundSelfNumber; seed++) {
            GameState state = new GameState(setup, seed);
            foundSelfNumber = state.getPlayerState(1).getPrimaryEnemyId() == 1;
        }

        assertTrue("filtered slot one is stored as player one, the selecting AI",
                foundSelfNumber);
    }

    @Test
    public void emptySourceEnemySelectionStillConsumesItsRandomDraw() {
        CountingDoubleRandom random = new CountingDoubleRandom();

        int selected = GameState.sourceRandomEnemyNumber(
                Collections.<GameState.PlayerState>emptyList(), random);

        assertEquals(0, selected);
        assertEquals("Tools.randRange(0, -1) consumes Math.random()", 1,
                random.doubleDraws);
    }

    @Test
    public void aiDesireChoicesUseTheFirstValueOfSourceOneToTwoDraws() {
        GameState state = new GameState(1, 0L);
        GameState.PlayerState player = state.getHuman();
        SequenceRandom random = new SequenceRandom(0, 1, 0);

        GameState.initializeAiDesires(player, random);

        assertEquals(2, player.getDesiredStock(WeaponId.ROCKET1));
        assertEquals(5, player.getDesiredStock(WeaponId.ROCKET4));
        assertEquals(0, player.getDesiredStock(WeaponId.WARHEAD1));
        assertEquals(2, player.getDesiredStock(WeaponId.BIOLOAD1));
        assertEquals(1, player.getDesiredStock(WeaponId.SOLDIER1));
        assertEquals(5, player.getDesiredStock(WeaponId.SOLDIER4));
        assertEquals("carrier, payload, then conventional-unit draws", 3,
                random.drawCount);
    }

    @Test
    public void startingCityAllocationUsesFractionalQuarterAndConsumesFiveDraws() {
        SequenceDoubleRandom random = new SequenceDoubleRandom(
                Math.nextDown(1.0), 0.0, 0.0, 0.0, 0.0);

        int[] populations = GameState.sourceStartingCityPopulations(450, true, random);

        assertArrayEquals(new int[]{113, 40, 40, 40, 217}, populations);
        assertEquals(450, populations[0] + populations[1] + populations[2]
                + populations[3] + populations[4]);
        assertEquals("The last source randRange result is discarded", 5,
                random.doubleDraws);
    }

    @Test
    public void inactivePlayerSlotsDoNotConsumeStartingCityPopulationDraws() {
        SequenceDoubleRandom random = new SequenceDoubleRandom();

        int[] populations = GameState.sourceStartingCityPopulations(0, false, random);

        assertArrayEquals(new int[5], populations);
        assertEquals(0, random.doubleDraws);
    }

    @Test
    public void selectedOpponentSetupDistributesPopulationAcrossItsFiveCities() {
        GameSetup setup = new GameSetup();
        assertTrue(setup.toggleOpponent(0));

        GameState state = new GameState(setup, 17L);

        for (int playerId = 0; playerId < 2; playerId++) {
            GameState.PlayerState player = state.getPlayerState(playerId);
            int cityPopulation = 0;
            for (CityState city : player.getCities()) {
                cityPopulation += city.populationMillions;
            }
            assertEquals(player.populationMillions, cityPopulation);
        }
        for (int playerId = 2; playerId < 5; playerId++) {
            GameState.PlayerState inactive = state.getPlayerState(playerId);
            assertFalse(inactive.alive);
            for (CityState city : inactive.getCities()) {
                assertEquals(0, city.populationMillions);
            }
        }
    }

    @Test
    public void seededAiPersonalitiesAreUniqueAndUseTheOriginalDesireProfiles() {
        boolean foundSpecial = false;
        boolean foundSuicide = false;
        for (long seed = 0; seed < 500 && !(foundSpecial && foundSuicide); seed++) {
            GameState state = new GameState(1, seed);
            GameState repeated = new GameState(1, seed);
            int specialCount = 0;
            int suicideCount = 0;
            for (int playerId = 1; playerId < 5; playerId++) {
                GameState.PlayerState player = state.getPlayerState(playerId);
                GameState.PlayerState sameSeed = repeated.getPlayerState(playerId);
                assertEquals(sameSeed.isSpecialPerson(), player.isSpecialPerson());
                assertEquals(sameSeed.isSuicidePerson(), player.isSuicidePerson());
                assertFalse(player.isSpecialPerson() && player.isSuicidePerson());
                if (player.isSpecialPerson()) {
                    specialCount++;
                    foundSpecial = true;
                    assertEquals(70, player.getRegardToward(0));
                    assertFalse(player.allowsSpecialTechnologies());
                    assertEquals(1, player.getDesiredStock(WeaponId.WARHEAD1));
                    assertEquals(1, player.getDesiredStock(WeaponId.WARHEAD2));
                    assertEquals(15, player.getDesiredStock(WeaponId.WARHEAD3));
                    assertEquals(1, player.getDesiredStock(WeaponId.SUB));
                    assertEquals(15, player.getDesiredStock(WeaponId.SHIP));
                    assertEquals(0, player.getDesiredStock(WeaponId.SPACE));
                }
                if (player.isSuicidePerson()) {
                    suicideCount++;
                    foundSuicide = true;
                    assertEquals(1, player.getDesiredStock(WeaponId.SOLDIER1));
                    assertEquals(1, player.getDesiredStock(WeaponId.SOLDIER2));
                    assertEquals(1, player.getDesiredStock(WeaponId.SOLDIER3));
                    assertEquals(4, player.getDesiredStock(WeaponId.SOLDIER4));
                }
            }
            assertTrue(specialCount <= 1);
            assertTrue(suicideCount <= 1);
            if (specialCount == 1) {
                int specialPlayerId = -1;
                for (int playerId = 1; playerId < 5; playerId++) {
                    if (state.getPlayerState(playerId).isSpecialPerson()) {
                        specialPlayerId = playerId;
                        break;
                    }
                }
                for (int playerId = 0; playerId < 5; playerId++) {
                    assertEquals(70, state.getPlayerState(playerId)
                            .getRegardToward(specialPlayerId));
                }
            }
        }
        assertTrue("seed sweep should exercise the special profile", foundSpecial);
        assertTrue("seed sweep should exercise the suicide profile", foundSuicide);
    }

    @Test
    public void aiEnemiesAreSeededFromFilteredListSlotsWithSourceRegard() {
        GameState state = new GameState(1, 85L);
        GameState repeated = new GameState(1, 85L);
        for (int playerId = 1; playerId < 5; playerId++) {
            GameState.PlayerState player = state.getPlayerState(playerId);
            GameState.PlayerState sameSeed = repeated.getPlayerState(playerId);
            int primaryId = player.getPrimaryEnemyId();
            int secondaryId = player.getSecondaryEnemyId();

            assertEquals(sameSeed.getPrimaryEnemyId(), primaryId);
            assertEquals(sameSeed.getSecondaryEnemyId(), secondaryId);
            assertTrue(primaryId >= 0 && primaryId < 4);
            assertTrue(secondaryId >= 0 && secondaryId < 4);
            assertTrue(state.getPlayerState(primaryId).alive);
            assertTrue(state.getPlayerState(secondaryId).alive);
            if (!player.isSpecialPerson()) {
                assertEquals(primaryId == secondaryId ? 50 : 45,
                        player.getRegardToward(primaryId));
                assertEquals(50, player.getRegardToward(secondaryId));
            }
        }
    }

    @Test
    public void hardAndEasyDifficultyUseTheReferenceStartingTechnologyLevels() {
        GameState easy = new GameState(0, 29L);
        assertTrue(easy.getHuman().hasTechnology("rocket2"));
        assertTrue(easy.getHuman().hasTechnology("plane2"));
        assertFalse(easy.getPlayerState(1).hasTechnology("rocket2"));

        GameState hard = new GameState(2, 31L);
        GameState.PlayerState hardOpponent = hard.getPlayerState(1);
        assertTrue(hard.getHuman().hasTechnology("rocket1"));
        assertFalse(hard.getHuman().hasTechnology("rocket2"));
        assertTrue(hardOpponent.hasTechnology("rocket2"));
        assertTrue(hardOpponent.hasTechnology("warhead2"));
        assertTrue(hardOpponent.hasTechnology("plane2"));
        assertFalse(hardOpponent.hasTechnology("sub"));
        assertEquals(2, hard.getWeaponStock(1, WeaponId.ROCKET1));
        assertEquals(1, hard.getWeaponStock(1, WeaponId.ROCKET2));
        assertEquals(2, hard.getWeaponStock(1, WeaponId.ANTI_AIR));
        assertEquals(0, hardOpponent.getPrimaryEnemyId());
        assertEquals(0, hardOpponent.getSecondaryEnemyId());
        if (!hardOpponent.isSpecialPerson()) {
            assertTrue(hardOpponent.getRegardToward(0) >= 15);
            assertTrue(hardOpponent.getRegardToward(0) <= 60);
        } else {
            assertEquals(70, hardOpponent.getRegardToward(0));
        }
    }

    @Test
    public void defeatedAiTargetsAreReassignedUsingFilteredListSlots() {
        GameState state = null;
        for (long seed = 0; seed < 500; seed++) {
            GameState candidate = new GameState(1, seed, false);
            int primary = candidate.getPlayerState(1).getPrimaryEnemyId();
            int secondary = candidate.getPlayerState(1).getSecondaryEnemyId();
            if (primary > 1 && secondary > 1 && primary != secondary) {
                state = candidate;
                break;
            }
        }
        assertTrue("seed sweep should find AI-on-AI target assignments", state != null);
        GameState.PlayerState attacker = state.getPlayerState(1);
        int oldPrimary = attacker.getPrimaryEnemyId();
        int oldSecondary = attacker.getSecondaryEnemyId();
        for (int defeatedId : new int[]{oldPrimary, oldSecondary}) {
            GameState.PlayerState defeated = state.getPlayerState(defeatedId);
            defeated.alive = false;
            defeated.populationMillions = 0;
            for (CityState city : defeated.getCities()) {
                city.populationMillions = 0;
            }
        }

        state.selectAction(GameState.Action.RESOURCES);
        assertTrue(state.acceptSelectedAction());
        state.selectAction(GameState.Action.MASS_MEDIA);
        assertTrue(state.acceptSelectedAction());
        state.confirmTurn();

        assertTrue(attacker.getPrimaryEnemyId() != oldPrimary);
        assertTrue(attacker.getSecondaryEnemyId() != oldSecondary);
        assertTrue(attacker.getPrimaryEnemyId() >= 0 && attacker.getPrimaryEnemyId() < 2);
        assertTrue(attacker.getSecondaryEnemyId() >= 0 && attacker.getSecondaryEnemyId() < 2);
    }

    @Test
    public void normalResourcesAndMassMediaResolveOneTurn() {
        GameState state = new GameState(1);
        assertEquals(65, state.getHuman().moneyMillions);
        assertEquals(450, state.getHuman().populationMillions);
        assertEquals(65, state.getHuman().religion);
        assertEquals(41, state.getResourceIncomeMillions());
        assertEquals(30, state.getMassMediaGain());

        state.selectAction(GameState.Action.RESOURCES);
        assertEquals(true, state.acceptSelectedAction());
        state.selectAction(GameState.Action.MASS_MEDIA);
        assertEquals(true, state.acceptSelectedAction());
        state.confirmTurn();

        assertEquals(1, state.getTurn());
        assertEquals(106, state.getHuman().moneyMillions);
        assertTrue(state.getHuman().religion >= 85);
        assertTrue(state.getHuman().religion <= 90);
        assertEquals(0, state.getQueuedActionCount());
        assertNull(state.getSelectedAction());
    }

    @Test
    public void massMediaTurnKeepsSourceResourceSummaryWithoutInfluenceMessage() {
        GameState state = new GameState(1, 42L, false);
        int income = state.getResourceIncomeMillions();

        state.selectAction(GameState.Action.RESOURCES);
        assertTrue(state.acceptSelectedAction());
        state.selectAction(GameState.Action.MASS_MEDIA);
        assertTrue(state.acceptSelectedAction());
        state.confirmTurn();

        assertTrue(state.getMessages().contains("You GAINED $ " + income
                + ".000.000 from resources"));
        assertFalse(state.getMessages().stream()
                .anyMatch(message -> message.contains("increased influence by")));
        assertTrue(state.getHuman().religion > 65);
        assertTrue(state.getHuman().score > 0);
    }

    @Test
    public void resourcesAndMassMediaAddTheirSourceHighscoreWeights() {
        for (int difficulty = 0; difficulty <= 2; difficulty++) {
            GameState state = new GameState(difficulty, 72L + difficulty, false);
            int income = state.getResourceIncomeMillions();
            int mediaGain = state.getMassMediaGain();

            completeTurnWithResourcesAndMedia(state);

            int sourceDifficulty = difficulty;
            long minimum = sourceDifficulty * (200L * income + 101L * mediaGain);
            long maximum = sourceDifficulty * (250L * income + 151L * mediaGain);
            assertTrue("score " + state.getHuman().score + " outside source range "
                            + minimum + ".." + maximum,
                    state.getHuman().score >= minimum && state.getHuman().score <= maximum);
        }
    }

    @Test
    public void zeroHighscoreMultiplierDefaultsToOneLikeTheSource() {
        for (int difficulty = 0; difficulty <= 2; difficulty++) {
            GameState state = new GameState(difficulty, 75L + difficulty, false);

            state.addToHighscore(state.getHuman(), 5, 0);

            long sourceDifficulty = difficulty;
            assertTrue("difficulty " + difficulty + " score " + state.getHuman().score,
                    state.getHuman().score >= sourceDifficulty * 200L);
            assertTrue("difficulty " + difficulty + " score " + state.getHuman().score,
                    state.getHuman().score <= sourceDifficulty * 250L);
        }
    }

    @Test
    public void resourceYieldUsesDifficultyDividerAndSourceRounding() {
        assertEquals(56, new GameState(0).getResourceIncomeMillions());
        assertEquals(41, new GameState(1).getResourceIncomeMillions());
        assertEquals(31, new GameState(2).getResourceIncomeMillions());
    }

    @Test
    public void sourceTurnRequiresTwoActions() {
        GameState state = new GameState(1);
        int funds = state.getHuman().moneyMillions;
        int influence = state.getHuman().religion;
        state.selectAction(GameState.Action.RESOURCES);
        state.acceptSelectedAction();
        try {
            state.confirmTurn();
            fail("A source turn needs two action slots");
        } catch (IllegalStateException expected) {
            assertEquals(0, state.getTurn());
        }
        assertEquals(funds, state.getHuman().moneyMillions);
        assertEquals(influence, state.getHuman().religion);
        assertEquals(1, state.getQueuedActionCount());
    }

    @Test
    public void modelCanQueueDuplicateResourcesAndSlotControlRemovesOnlyTheSecond() {
        GameState state = new GameState(1, 54L, false);
        state.selectAction(GameState.Action.RESOURCES);
        assertTrue(state.acceptSelectedAction());
        assertEquals(1, state.getQueuedActionCount());

        state.selectAction(GameState.Action.RESOURCES);
        assertEquals(GameState.Action.RESOURCES, state.getSelectedAction());
        assertTrue(state.acceptSelectedAction());
        assertEquals(2, state.getQueuedActionCount());

        state.removeQueuedAction(1);
        assertEquals(1, state.getQueuedActionCount());
    }

    @Test
    public void sourceStartingTablesIncludeOpponentEconomyAndBaseInventory() {
        GameState state = new GameState(1, 17L);
        assertEquals(65, state.getHuman().moneyMillions);
        assertEquals(65, state.getHuman().religion);
        assertEquals(65, state.getPlayers()[1].moneyMillions);
        assertEquals(40, state.getPlayers()[1].religion);
        assertEquals(45, state.getResourceIncomeMillions(1));
        assertEquals(35, state.getMassMediaGain(1));
        assertEquals(1, state.getWeaponStock(0, WeaponId.SOLDIER1));
        assertEquals(1, state.getWeaponStock(0, WeaponId.ROCKET1));
        assertEquals(2, state.getWeaponStock(0, WeaponId.ANTI_AIR));
        assertTrue(state.isWeaponActive(0, WeaponId.PLANE1));
        assertFalse(state.isWeaponActive(0, WeaponId.PLANE2));
    }

    @Test
    public void weaponBioloadStatusIsAvailableForInterfaceRendering() {
        GameState state = new GameState(1, 18L);
        assertFalse(state.isWeaponBioloaded(0, WeaponId.ROCKET1));
        assertFalse(state.isWeaponBioloaded(0, null));

        GameState.WeaponState rocket = state.getHuman().getWeapons().get(WeaponId.ROCKET1);
        rocket.bioloaded = true;
        assertTrue(state.isWeaponBioloaded(0, WeaponId.ROCKET1));
    }

    @Test
    public void researchRequiresPrerequisiteAndReservesItsSourceCost() {
        GameState state = new GameState(1, 3L);
        state.selectAction(GameState.Action.RESEARCH);
        assertFalse(state.selectResearchTechnology("soldier3"));
        assertTrue(state.selectResearchTechnology("soldier2"));
        assertTrue(state.acceptSelectedAction());
        assertEquals(55, state.getTurnMoneyMillions());
        assertEquals(65, state.getHuman().moneyMillions);
        assertFalse(state.getHuman().hasTechnology("soldier2"));
    }

    @Test
    public void sameUninventedTechnologyCanFillBothSlotsButResearchesOnce() {
        GameState state = new GameState(1, 55L, false);
        GameState.PlayerState human = state.getHuman();
        int startingFunds = human.moneyMillions;
        int researchCost = state.getTechnologyCost("soldier2");

        for (int slot = 0; slot < 2; slot++) {
            state.selectAction(GameState.Action.RESEARCH);
            assertTrue(state.isResearchAvailable("soldier2"));
            assertTrue(state.selectResearchTechnology("soldier2"));
            assertTrue(state.acceptSelectedAction());
            assertEquals(startingFunds - (slot + 1) * researchCost,
                    state.getTurnMoneyMillions());
        }
        assertEquals(2, state.getQueuedActionCount());

        state.confirmTurn();

        assertTrue(human.hasTechnology("soldier2"));
        assertEquals(startingFunds - researchCost, human.moneyMillions);
        assertEquals(human.moneyMillions, state.getTurnMoneyMillions());
    }

    @Test
    public void researchSelectsMultipleGroupsReservesCombinedCostAndCompletesThem() {
        GameState state = new GameState(1, 33L);
        state.selectAction(GameState.Action.RESEARCH);
        java.util.List<String> choices = state.getResearchChoices();
        assertTrue(choices.size() >= 2);
        String first = choices.get(0);
        String second = choices.get(1);
        assertTrue(state.selectResearchTechnology(first));
        assertTrue(state.selectResearchTechnology(second));

        int reserved = state.getTechnologyCost(first) + state.getTechnologyCost(second);
        assertEquals(reserved, state.getSelectedResearchCostMillions());
        assertEquals(2, state.getSelectedResearchTechnologies().size());
        int initialTurnMoney = state.getTurnMoneyMillions();
        assertTrue(state.acceptSelectedAction());
        assertEquals(initialTurnMoney - reserved, state.getTurnMoneyMillions());
        assertEquals(0, state.getSelectedResearchCostMillions());

        state.selectAction(GameState.Action.RESOURCES);
        assertTrue(state.acceptSelectedAction());
        state.confirmTurn();

        assertTrue(state.getHuman().hasTechnology(first));
        assertTrue(state.getHuman().hasTechnology(second));
    }

    @Test
    public void sourceResearchSummaryFollowsProductionAndUsesAuthoredCatalogOrder() {
        // Original Hard seed 191, rivals selected in this order. Both research
        // checkboxes and the three production sliders were used in the reference UI.
        GameSetup setup = new GameSetup(191L);
        setup.setDifficulty(2);
        for (int opponent : new int[]{5, 4, 3, 2}) {
            assertTrue(setup.toggleOpponent(opponent));
        }
        GameState state = new GameState(setup);
        state.selectAction(GameState.Action.RESEARCH);
        assertTrue(state.selectResearchTechnology("plane2"));
        assertTrue(state.selectResearchTechnology("warhead2"));
        assertTrue(state.acceptSelectedAction());
        state.selectAction(GameState.Action.PRODUCTION);
        assertTrue(state.configureProductionSlider("planes", 30));
        assertTrue(state.configureProductionSlider("warhead", 30));
        assertTrue(state.configureProductionSlider("defense", 40));
        assertTrue(state.acceptSelectedAction());
        state.confirmTurn();

        String productionRefund = "Money returned from production: 16.000.000";
        String research = "Technologies invented: BOMBER, WARHEAD (25 MEG)";
        List<String> messages = state.getMessages();
        assertTrue(messages.toString(), messages.contains(productionRefund));
        assertEquals(messages.toString(), messages.indexOf(productionRefund) + 1, messages.indexOf(research));
        assertEquals(1, Collections.frequency(messages, research));

        while (state.getPendingHumanDiplomacyProposal() != null) {
            assertTrue(state.respondToDiplomacyProposal(false));
        }
        for (GameState.Action action : new GameState.Action[]{GameState.Action.RESOURCES, GameState.Action.MASS_MEDIA}) {
            state.selectAction(action);
            assertTrue(state.acceptSelectedAction());
        }
        state.confirmTurn();
        assertFalse(state.getMessages().toString(), state.getMessages().contains(research));
    }

    @Test
    public void unaffordableResearchDoesNotAddAResultMessage() {
        GameState state = new GameState(1, 0L, false);
        state.selectAction(GameState.Action.RESEARCH);
        assertTrue(state.selectResearchTechnology("soldier2"));
        assertTrue(state.acceptSelectedAction());
        state.selectAction(GameState.Action.MASS_MEDIA);
        assertTrue(state.acceptSelectedAction());
        state.getHuman().moneyMillions = 0;

        state.confirmTurn();
        assertFalse(state.getHuman().hasTechnology("soldier2"));
        assertFalse(state.getMessages().toString(), state.getMessages().stream()
                .anyMatch(message -> message.contains("research") || message.startsWith("Technologies invented: ")));
    }

    @Test
    public void cancelingMultiTechnologyResearchRefundsAllReservedFunds() {
        GameState state = new GameState(1, 34L);
        state.selectAction(GameState.Action.RESEARCH);
        java.util.List<String> choices = state.getResearchChoices();
        String first = choices.get(0);
        String second = choices.get(1);
        int initialTurnMoney = state.getTurnMoneyMillions();

        assertTrue(state.selectResearchTechnology(first));
        assertTrue(state.selectResearchTechnology(second));
        assertTrue(state.selectResearchTechnology(first));
        assertEquals(state.getTechnologyCost(second), state.getSelectedResearchCostMillions());
        assertTrue(state.selectResearchTechnology(first));
        assertEquals(state.getTechnologyCost(first) + state.getTechnologyCost(second),
                state.getSelectedResearchCostMillions());
        assertTrue(state.acceptSelectedAction());
        assertEquals(initialTurnMoney - state.getTechnologyCost(first)
                - state.getTechnologyCost(second), state.getTurnMoneyMillions());

        state.removeQueuedAction(0);
        assertEquals(initialTurnMoney, state.getTurnMoneyMillions());
        assertFalse(state.getHuman().hasTechnology(first));
        assertFalse(state.getHuman().hasTechnology(second));
    }

    @Test
    public void researchChoicesStayVisibleWhenUnaffordableOrSpecialLocked() {
        GameState state = new GameState(1, 35L);
        state.selectAction(GameState.Action.RESEARCH);
        String ordinaryChoice = state.getResearchChoices().get(0);
        state.getHuman().turnMoneyMillions = 0;
        assertTrue(state.getResearchChoices().contains(ordinaryChoice));
        assertFalse(state.getAvailableResearch().contains(ordinaryChoice));
        String beforeFundsWarning = state.getLatestMessage();
        assertFalse(state.selectResearchTechnology(ordinaryChoice));
        assertEquals("Source validation uses its warning modal, not the turn log",
                beforeFundsWarning, state.getLatestMessage());
        assertTrue(state.getSelectedResearchTechnologies().isEmpty());

        GameState locked = new GameState(1, 36L);
        locked.selectAction(GameState.Action.RESEARCH);
        assertTrue(locked.getResearchChoices().contains("sub"));
        assertFalse(locked.isResearchAvailable("sub"));
        String beforeSpecialWarning = locked.getLatestMessage();
        assertFalse(locked.selectResearchTechnology("sub"));
        assertEquals(beforeSpecialWarning, locked.getLatestMessage());
        assertTrue(locked.getSelectedResearchTechnologies().isEmpty());
    }

    @Test
    public void researchSelectionEnforcesTheCombinedRemainingBudget() {
        GameState state = new GameState(1, 37L);
        state.selectAction(GameState.Action.RESEARCH);
        java.util.List<String> choices = state.getResearchChoices();
        String first = choices.get(0);
        String second = choices.get(1);
        int firstCost = state.getTechnologyCost(first);
        int secondCost = state.getTechnologyCost(second);
        state.getHuman().turnMoneyMillions = firstCost + secondCost - 1;

        assertTrue(state.selectResearchTechnology(first));
        String beforeCombinedWarning = state.getLatestMessage();
        assertFalse(state.selectResearchTechnology(second));
        assertEquals(firstCost, state.getSelectedResearchCostMillions());
        assertTrue(state.getResearchChoices().contains(second));
        assertFalse(state.getAvailableResearch().contains(second));
        assertEquals(beforeCombinedWarning, state.getLatestMessage());
    }

    @Test
    public void specialTechnologiesUnlockAfterFourLevelFourTechnologies() {
        GameState state = new GameState(1, 71L, false);
        GameState.PlayerState human = state.getHuman();
        assertFalse(human.allowsSpecialTechnologies());
        assertFalse(state.isResearchAvailable("sub"));
        human.moneyMillions = 500;
        human.turnMoneyMillions = 500;

        String[] researchByTurn = {
                "rocket2", "rocket3", "rocket4",
                "warhead2", "warhead3", "warhead4",
                "bioload2", "bioload3", "bioload4",
                "soldier2", "soldier3", "soldier4"
        };
        for (String technology : researchByTurn) {
            state.selectAction(GameState.Action.RESEARCH);
            assertTrue("research should accept " + technology,
                    state.selectResearchTechnology(technology));
            assertTrue(state.acceptSelectedAction());
            state.selectAction(GameState.Action.RESOURCES);
            assertTrue(state.acceptSelectedAction());
            state.confirmTurn();
        }

        assertTrue(human.allowsSpecialTechnologies());
        assertTrue(state.isResearchAvailable("sub"));
    }

    @Test
    public void specialLeaderIncomeIsAddedAfterAiPlanningBudgetSnapshot() {
        GameState state = new GameState(1, 72L, true);
        GameState.PlayerState special = state.getPlayerState(1);
        GameState.PlayerState regular = state.getPlayerState(2);
        setSpecialPerson(special, true);
        special.moneyMillions = 100;
        special.turnMoneyMillions = 7;
        regular.moneyMillions = 200;
        regular.turnMoneyMillions = 8;

        state.initializeAiTurnMoney();

        assertEquals(100, special.moneyMillions);
        assertEquals("AI plans use the pre-bonus money snapshot", 100,
                special.turnMoneyMillions);
        assertEquals(200, regular.moneyMillions);
        assertEquals(200, regular.turnMoneyMillions);

        state.applySpecialAiIncome();

        assertEquals(103, special.moneyMillions);
        assertEquals("the source income does not increase the planning budget", 100,
                special.turnMoneyMillions);
        assertEquals(200, regular.moneyMillions);
        assertEquals(200, regular.turnMoneyMillions);

        GameState quietState = new GameState(1, 72L, false);
        GameState.PlayerState quietSpecial = quietState.getPlayerState(1);
        setSpecialPerson(quietSpecial, true);
        quietSpecial.moneyMillions = 100;
        quietState.initializeAiTurnMoney();
        quietState.applySpecialAiIncome();

        assertEquals("quiet-opponent simulation does not grant AI income", 100,
                quietSpecial.moneyMillions);
        assertEquals(100, quietSpecial.turnMoneyMillions);
    }

    @Test
    public void researchCompletesAndActivatesTheCorrespondingWeapon() {
        GameState state = new GameState(1, 9L);
        int startingTechnologyLevel = state.getHuman().getTechnologyLevel();
        state.selectAction(GameState.Action.RESEARCH);
        assertTrue(state.selectResearchTechnology("soldier2"));
        assertTrue(state.acceptSelectedAction());
        state.selectAction(GameState.Action.MASS_MEDIA);
        assertTrue(state.acceptSelectedAction());
        state.confirmTurn();

        assertTrue(state.getHuman().hasTechnology("soldier2"));
        assertTrue(state.isWeaponActive(0, WeaponId.SOLDIER2));
        assertEquals("Technology level uses each researched item's source strength weight",
                startingTechnologyLevel + 3, state.getHuman().getTechnologyLevel());
        assertEquals(55, state.getHuman().moneyMillions);
        assertEquals(55, state.getTurnMoneyMillions());
        assertEquals(1, state.getTurn());
    }

    @Test
    public void productionReservesBudgetAndTurnsItIntoWeaponStock() {
        GameState state = new GameState(1, 0L);
        state.selectAction(GameState.Action.PRODUCTION);
        state.configureProduction("soldier", 50);
        assertEquals(32, state.getSelectedProductionBudgetMillions());
        assertEquals(33, state.getSelectedProductionTotalBudgetMillions());
        assertTrue(state.acceptSelectedAction());
        assertEquals(32, state.getTurnMoneyMillions());
        state.selectAction(GameState.Action.RESOURCES);
        assertTrue(state.acceptSelectedAction());
        state.confirmTurn();

        assertTrue(state.getWeaponStock(WeaponId.SOLDIER1) > 1);
        assertTrue(state.getHuman().moneyMillions < 106);
        assertEquals(state.getHuman().moneyMillions, state.getTurnMoneyMillions());
    }

    @Test
    public void productionMenuUsesTheRemainingTurnBudgetAfterAnEarlierAction() {
        GameState state = new GameState(1, 0L);
        state.selectAction(GameState.Action.PRODUCTION);
        assertTrue(state.configureProduction("soldier", 40));
        assertEquals(26, state.getSelectedProductionTotalBudgetMillions());
        assertTrue(state.acceptSelectedAction());
        assertEquals(39, state.getTurnMoneyMillions());

        state.selectAction(GameState.Action.PRODUCTION);
        assertTrue(state.configureProduction("rockets", 50));
        assertEquals(20, state.getSelectedProductionTotalBudgetMillions());
        assertTrue(state.acceptSelectedAction());
        assertEquals(19, state.getTurnMoneyMillions());
        assertEquals(65, state.getHuman().moneyMillions);
    }

    @Test
    public void productionBudgetUsesFlashDoublePrecisionBeforeFlooring() {
        assertEquals(57, GameState.sourceProductionBudgetMillions(116, 50));
        assertEquals(46, GameState.sourceProductionBudgetMillions(116, 40));
    }

    @Test
    public void productionRejectsLockedTechnologyGroupAndKeepsExistingSelection() {
        GameState state = new GameState(1, 0L, false);
        state.selectAction(GameState.Action.PRODUCTION);

        assertTrue(state.configureProduction("soldier", 30));
        String beforeProductionWarning = state.getLatestMessage();
        assertFalse(state.configureProduction("special", 40));
        assertEquals("soldier", state.getSelectedProductionCategory());
        assertEquals(30, state.getSelectedProductionPercent());
        assertEquals(beforeProductionWarning, state.getLatestMessage());

        assertTrue("Defense group 8 is always available",
                state.configureProduction("defense", 30));
        assertEquals("defense", state.getSelectedProductionCategory());
        assertEquals(30, state.getProductionPercent("soldier"));
        assertEquals(30, state.getProductionPercent("defense"));
        assertEquals(60, state.getSelectedProductionAllocatedPercent());
    }

    @Test
    public void productionCanSplitOneHundredPercentAcrossMultipleCategories() {
        GameState state = new GameState(1, 0L, false);
        state.selectAction(GameState.Action.PRODUCTION);
        state.configureProduction("soldier", 50);

        state.selectProductionCategory("rockets");
        assertEquals(0, state.getSelectedProductionPercent());
        assertEquals(50, state.getSelectedProductionMaximumPercent());
        state.configureProduction("rockets", 50);

        assertEquals(100, state.getSelectedProductionAllocatedPercent());
        assertEquals(50, state.getProductionPercent("soldier"));
        assertEquals(50, state.getProductionPercent("rockets"));
        assertEquals(32, state.getSelectedProductionBudgetMillions());
        assertEquals(65, state.getSelectedProductionTotalBudgetMillions());

        state.selectProductionCategory("soldier");
        assertEquals(50, state.getSelectedProductionPercent());
        assertEquals(50, state.getSelectedProductionMaximumPercent());
    }

    @Test
    public void productionAllocationCannotExceedSharedHundredPercentLimit() {
        GameState state = new GameState(1, 0L, false);
        state.selectAction(GameState.Action.PRODUCTION);
        state.configureProduction("soldier", 70);
        state.selectProductionCategory("rockets");
        assertEquals(30, state.getSelectedProductionMaximumPercent());

        try {
            state.configureProduction("rockets", 31);
            fail("Expected allocation above the remaining share to be rejected");
        } catch (IllegalArgumentException expected) {
            assertEquals(70, state.getProductionPercent("soldier"));
            assertEquals(0, state.getProductionPercent("rockets"));
        }

        state.selectProductionCategory("soldier");
        state.configureProduction("soldier", 20);
        state.selectProductionCategory("rockets");
        assertEquals(80, state.getSelectedProductionMaximumPercent());
        state.configureProduction("rockets", 80);
        assertEquals(100, state.getSelectedProductionAllocatedPercent());
    }

    @Test
    public void productionReservationRoundsCombinedShareAndRefundsOnRemoval() {
        GameState state = new GameState(1, 0L, false);
        state.selectAction(GameState.Action.PRODUCTION);
        state.configureProduction("soldier", 10);
        state.configureProduction("rockets", 10);

        assertEquals(6, state.getSelectedProductionBudgetMillions());
        assertEquals(13, state.getSelectedProductionTotalBudgetMillions());
        assertTrue(state.acceptSelectedAction());
        assertEquals(52, state.getTurnMoneyMillions());

        state.removeQueuedAction(0);
        assertEquals(65, state.getTurnMoneyMillions());
    }

    @Test
    public void productionActionReservesAndResolvesEveryAllocatedCategory() {
        GameState state = new GameState(1, 0L, false);
        state.selectAction(GameState.Action.PRODUCTION);
        state.configureProduction("soldier", 50);
        state.configureProduction("rockets", 50);

        assertTrue(state.acceptSelectedAction());
        assertEquals(0, state.getTurnMoneyMillions());
        state.selectAction(GameState.Action.RESOURCES);
        assertTrue(state.acceptSelectedAction());
        state.confirmTurn();

        assertTrue(state.getWeaponStock(WeaponId.SOLDIER1) > 1);
        assertTrue(state.getWeaponStock(WeaponId.ROCKET1) > 1);
    }

    @Test
    public void removingReservedActionRestoresTheUnspentTurnBudget() {
        GameState state = new GameState(1, 0L);
        state.selectAction(GameState.Action.RESEARCH);
        assertTrue(state.selectResearchTechnology("soldier2"));
        assertTrue(state.acceptSelectedAction());
        assertEquals(55, state.getTurnMoneyMillions());

        state.removeQueuedAction(0);
        assertEquals(65, state.getTurnMoneyMillions());
        assertFalse(state.getHuman().hasTechnology("soldier2"));
    }

    @Test
    public void researchThenProductionUsesUnlockedUnitAndSourceCostOrder() {
        GameState state = new GameState(1, 0L);
        state.selectAction(GameState.Action.RESEARCH);
        assertTrue(state.selectResearchTechnology("soldier2"));
        assertTrue(state.acceptSelectedAction());
        state.selectAction(GameState.Action.PRODUCTION);
        state.configureProduction("soldier", 50);
        assertEquals(27, state.getSelectedProductionBudgetMillions());
        assertTrue(state.acceptSelectedAction());
        state.confirmTurn();

        assertTrue(state.getHuman().hasTechnology("soldier2"));
        assertTrue(state.isWeaponActive(0, WeaponId.SOLDIER2));
        assertEquals(30, state.getHuman().moneyMillions);
        assertTrue(state.getWeaponStock(WeaponId.SOLDIER1) + state.getWeaponStock(WeaponId.SOLDIER2) > 1);
        assertTrue(state.getHuman().score > 6004);
    }

    @Test
    public void startingPopulationIsDistributedAcrossFiveCitiesForEachPlayer() {
        GameState state = new GameState(1, 21L);
        for (GameState.PlayerState player : state.getPlayers()) {
            assertEquals(5, player.getCities().size());
            int total = 0;
            for (CityState city : player.getCities()) {
                assertEquals(player.id, city.ownerId);
                assertTrue(city.populationMillions > 0);
                total += city.populationMillions;
            }
            assertEquals(player.populationMillions, total);
        }
    }

    @Test
    public void directSoldierAttackConsumesStockAndDamagesSelectedCity() {
        GameState state = new GameState(1, 0L, false);
        int beforeCity = state.getCityPopulationMillions(1, 0);
        int beforePlayer = state.getPlayers()[1].populationMillions;
        state.selectAction(GameState.Action.ATTACK);
        assertTrue(state.configureAttack(1, 0, WeaponId.SOLDIER1));
        assertTrue(state.acceptSelectedAction());
        state.selectAction(GameState.Action.RESOURCES);
        assertTrue(state.acceptSelectedAction());
        state.confirmTurn();

        int casualties = beforeCity - state.getCityPopulationMillions(1, 0);
        assertTrue(casualties >= 2 && casualties <= 4);
        assertEquals(beforePlayer - casualties, state.getPlayers()[1].populationMillions);
        assertEquals(0, state.getWeaponStock(WeaponId.SOLDIER1));
        assertTrue(state.getHuman().score > 0);
        assertTrue(state.getMessages().contains("You KILLED " + casualties
                + ".000.000 citizens in battle."));
        assertTrue(state.getMessages(1).contains("You LOST " + casualties
                + ".000.000 citizens in battle."));
        assertFalse(state.getMessages().contains("You LOST " + casualties
                + ".000.000 citizens in battle."));
        assertFalse(state.getMessages(1).contains("You KILLED " + casualties
                + ".000.000 citizens in battle."));
        assertTrue(state.getMessages().stream()
                .anyMatch(message -> message.startsWith("You GAINED $ ")));
        assertFalse(state.getMessages(1).stream()
                .anyMatch(message -> message.startsWith("You GAINED $ ")));
    }

    @Test
    public void directAttackChangesMutualRegardAndFractionalCeasefireAllyRegard() {
        GameState state = new GameState(0, 74L, false);
        GameState.PlayerState human = state.getHuman();
        // Easy starts with no soldier stock; this test isolates attack diplomacy.
        human.getWeapons().get(WeaponId.SOLDIER1).inStock = 1;
        GameState.PlayerState defender = state.getPlayerState(1);
        GameState.PlayerState observer = state.getPlayerState(2);
        setRegard(human, defender.id, 80);
        setRegard(defender, human.id, 80);
        setRegard(observer, human.id, 70);
        setRegard(observer, defender.id, 80);
        setCeasefireTurns(observer, human.id, 2);
        int cityPopulationBefore = state.getCityPopulationMillions(defender.id, 0);

        state.selectAction(GameState.Action.ATTACK);
        assertTrue(state.configureAttack(defender.id, 0, WeaponId.SOLDIER1));
        assertTrue(state.acceptSelectedAction());
        state.selectAction(GameState.Action.RESOURCES);
        assertTrue(state.acceptSelectedAction());
        state.confirmTurn();

        int casualties = cityPopulationBefore
                - state.getCityPopulationMillions(defender.id, 0);
        assertTrue(casualties >= 2 && casualties <= 4);
        assertEquals(83 - casualties, human.getRegardTowardExact(defender.id), 0.0);
        // The normal turn-result path applies casualty loss after upkeep. The
        // separate Model.calcBattle penalty is covered by the helper tests below.
        assertEquals(83 - casualties, defender.getRegardTowardExact(human.id), 0.0);
        assertEquals(75 - casualties / 20.0d,
                observer.getRegardTowardExact(human.id), 0.000001);
    }

    @Test
    public void aiBattleParticipantsReceiveSourceHostilityPenaltyBeforeCasualtyLoss() {
        GameState state = new GameState(0, 750L, false);
        GameState.PlayerState attacker = state.getPlayerState(1);
        GameState.PlayerState defender = state.getPlayerState(2);
        setRegard(attacker, defender.id, 3);
        setRegard(defender, attacker.id, 3);

        state.applyBattleHostilityEffects(attacker, defender, 4);

        assertEquals(-9, attacker.getRegardTowardExact(defender.id), 0.0);
        assertEquals(-9, defender.getRegardTowardExact(attacker.id), 0.0);
    }

    @Test
    public void humanBattleParticipantDoesNotReceiveAiHostilityPenalty() {
        GameState state = new GameState(0, 751L, false);
        GameState.PlayerState human = state.getHuman();
        GameState.PlayerState ai = state.getPlayerState(1);
        setRegard(human, ai.id, 3);
        setRegard(ai, human.id, 3);

        state.applyBattleHostilityEffects(human, ai, 4);

        assertEquals(-1, human.getRegardTowardExact(ai.id), 0.0);
        assertEquals(-9, ai.getRegardTowardExact(human.id), 0.0);
    }

    @Test
    public void aiHostilityPenaltyRequiresPositiveRegardBeforeCasualtyLoss() {
        GameState state = new GameState(0, 752L, false);
        GameState.PlayerState attacker = state.getPlayerState(1);
        GameState.PlayerState human = state.getHuman();
        setRegard(attacker, human.id, 0);
        setRegard(human, attacker.id, 0);

        state.applyBattleHostilityEffects(attacker, human, 4);

        assertEquals(-4, attacker.getRegardTowardExact(human.id), 0.0);
        assertEquals(-4, human.getRegardTowardExact(attacker.id), 0.0);
    }

    @Test
    public void attackingSpecialLeaderWithAiPenalizesEveryLivingNationTowardAttacker() {
        GameState state = new GameState(0, 75L, false);
        GameState.PlayerState attacker = state.getPlayerState(1);
        GameState.PlayerState specialDefender = state.getPlayerState(2);
        GameState.PlayerState human = state.getHuman();
        GameState.PlayerState observer = state.getPlayerState(3);
        setSpecialPerson(specialDefender, true);
        setRegard(attacker, attacker.id, 70);
        setRegard(attacker, specialDefender.id, 80);
        setRegard(specialDefender, attacker.id, 80);
        setRegard(human, attacker.id, 70);
        setRegard(observer, attacker.id, 70);

        state.applyBattleHostilityEffects(attacker, specialDefender, 4);

        assertEquals(68, attacker.getRegardTowardExact(specialDefender.id), 0.0);
        assertEquals(61, specialDefender.getRegardTowardExact(attacker.id), 0.0);
        assertEquals(63, attacker.getRegardTowardExact(attacker.id), 0.0);
        assertEquals(63, human.getRegardTowardExact(attacker.id), 0.0);
        assertEquals(63, observer.getRegardTowardExact(attacker.id), 0.0);
    }

    @Test
    public void directAttackRejectsDeadTargetsEmptyCitiesAndUnavailableWeapons() {
        GameState state = new GameState(1, 4L);
        state.selectAction(GameState.Action.ATTACK);
        assertFalse(state.configureAttack(0, 0, WeaponId.SOLDIER1));
        assertFalse(state.configureAttack(1, 5, WeaponId.SOLDIER1));
        assertFalse(state.configureAttack(1, 0, WeaponId.SOLDIER2));
        assertTrue(state.configureAttack(1, 0, WeaponId.SPY1));
        assertTrue(state.configureAttack(1, 0, WeaponId.SOLDIER1));
        assertTrue(state.acceptSelectedAction());
        assertEquals(GameState.Action.ATTACK, state.getQueuedAction(0));
    }

    @Test
    public void directAttackEquipmentSelectionUpdatesTheActiveWeapon() {
        GameState state = new GameState(1, 4L);
        state.selectAction(GameState.Action.ATTACK);

        assertTrue(state.selectAttackWeapon(WeaponId.SPY1));
        assertEquals(WeaponId.SPY1, state.getSelectedAttackWeapon());
        assertFalse(state.selectAttackWeapon(WeaponId.ROCKET1));
        assertEquals("Unavailable equipment cannot replace the selected weapon",
                WeaponId.SPY1, state.getSelectedAttackWeapon());
    }

    @Test
    public void sameActionCanBeQueuedTwiceWhileEachUnitIsReserved() {
        GameState state = new GameState(1, 49L, false);
        GameState.WeaponState soldier = state.getHuman().getWeapons().get(WeaponId.SOLDIER1);
        soldier.active = true;
        soldier.inStock = 2;

        state.selectAction(GameState.Action.ATTACK);
        assertTrue(state.configureAttack(1, 0, WeaponId.SOLDIER1));
        assertTrue(state.acceptSelectedAction());
        assertTrue("one of two soldiers remains available",
                state.getAvailableAttackWeapons().contains(WeaponId.SOLDIER1));

        state.selectAction(GameState.Action.ATTACK);
        assertTrue(state.configureAttack(1, 1, WeaponId.SOLDIER1));
        assertTrue(state.acceptSelectedAction());
        assertEquals(2, state.getQueuedActionCount());
        assertEquals(GameState.Action.ATTACK, state.getQueuedAction(0));
        assertEquals(GameState.Action.ATTACK, state.getQueuedAction(1));
        assertFalse("both queued orders reserve the two available soldiers",
                state.getAvailableAttackWeapons().contains(WeaponId.SOLDIER1));
    }

    @Test
    public void removingQueuedActionReleasesItsWeaponReservation() {
        GameState state = new GameState(1, 50L, false);
        GameState.WeaponState soldier = state.getHuman().getWeapons().get(WeaponId.SOLDIER1);
        soldier.active = true;
        soldier.inStock = 1;

        state.selectAction(GameState.Action.ATTACK);
        assertTrue(state.configureAttack(1, 0, WeaponId.SOLDIER1));
        assertTrue(state.acceptSelectedAction());
        assertFalse(state.getAvailableAttackWeapons().contains(WeaponId.SOLDIER1));

        state.selectAction(GameState.Action.ATTACK);
        assertFalse(state.configureAttack(1, 0, WeaponId.SOLDIER1));
        state.cancelSelection();
        state.removeQueuedAction(0);
        state.selectAction(GameState.Action.ATTACK);
        assertTrue(state.getAvailableAttackWeapons().contains(WeaponId.SOLDIER1));
        assertTrue(state.configureAttack(1, 0, WeaponId.SOLDIER1));
    }

    @Test
    public void queuedDefenseReservesCounterStockUntilTheOrderIsRemoved() {
        GameState state = new GameState(1, 51L, false);
        GameState.WeaponState antiAir = state.getHuman().getWeapons().get(WeaponId.ANTI_AIR);
        antiAir.active = true;
        antiAir.inStock = 1;

        state.selectAction(GameState.Action.DEFENSE);
        assertTrue(state.configureDefense(WeaponId.ANTI_AIR));
        assertTrue(state.acceptSelectedAction());
        assertFalse(state.getAvailableDefenseWeapons(0).contains(WeaponId.ANTI_AIR));

        state.selectAction(GameState.Action.DEFENSE);
        assertFalse(state.configureDefense(WeaponId.ANTI_AIR));
        state.cancelSelection();
        state.removeQueuedAction(0);
        state.selectAction(GameState.Action.DEFENSE);
        assertTrue(state.getAvailableDefenseWeapons(0).contains(WeaponId.ANTI_AIR));
        assertTrue(state.configureDefense(WeaponId.ANTI_AIR));
    }

    @Test
    public void queuedCarrierAndPayloadReservePreparedStrikeStock() {
        GameState state = new GameState(1, 52L, false);
        GameState.PlayerState human = state.getHuman();
        GameState.WeaponState rocket = human.getWeapons().get(WeaponId.ROCKET1);
        GameState.WeaponState warhead = human.getWeapons().get(WeaponId.WARHEAD1);
        rocket.active = true;
        rocket.inStock = 1;
        warhead.active = true;
        warhead.inStock = 1;

        state.selectAction(GameState.Action.PREPARED_ATTACK);
        assertTrue(state.configurePreparedCarrier(WeaponId.ROCKET1));
        assertTrue(state.acceptSelectedAction());
        assertFalse(state.getAvailablePreparedCarriers(0).contains(WeaponId.ROCKET1));

        state.selectAction(GameState.Action.PREPARED_ATTACK);
        assertFalse(state.configurePreparedCarrier(WeaponId.ROCKET1));
        state.cancelSelection();
        state.selectAction(GameState.Action.RESOURCES);
        assertTrue(state.acceptSelectedAction());
        state.confirmTurn();
        assertEquals(WeaponId.ROCKET1, human.getPreparedCarrierName());

        state.selectAction(GameState.Action.PREPARED_ATTACK);
        assertTrue(state.configurePreparedLaunch(1, 0, WeaponId.WARHEAD1));
        assertTrue(state.acceptSelectedAction());
        assertFalse(state.getAvailablePreparedPayloads(0, WeaponId.ROCKET1)
                .contains(WeaponId.WARHEAD1));

        state.selectAction(GameState.Action.PREPARED_ATTACK);
        assertFalse(state.configurePreparedLaunch(1, 0, WeaponId.WARHEAD1));
    }

    @Test
    public void queuedShipStrikeReservesEverySelectedPayload() {
        GameState state = new GameState(1, 53L, false);
        GameState.PlayerState human = state.getHuman();
        GameState.WeaponState ship = human.getWeapons().get(WeaponId.SHIP);
        GameState.WeaponState warhead = human.getWeapons().get(WeaponId.WARHEAD1);
        ship.active = true;
        ship.inStock = 1;
        warhead.active = true;
        warhead.inStock = 3;

        state.selectAction(GameState.Action.PREPARED_ATTACK);
        assertTrue(state.configurePreparedCarrier(WeaponId.SHIP));
        assertTrue(state.acceptSelectedAction());
        state.selectAction(GameState.Action.RESOURCES);
        assertTrue(state.acceptSelectedAction());
        state.confirmTurn();

        state.selectAction(GameState.Action.PREPARED_ATTACK);
        assertTrue(state.configurePreparedShipStrike(1, 0, WeaponId.WARHEAD1));
        assertTrue(state.configurePreparedShipStrike(1, 1, WeaponId.WARHEAD1));
        assertTrue(state.configurePreparedShipStrike(1, 2, WeaponId.WARHEAD1));
        assertTrue(state.canAcceptPreparedAttack());
        assertTrue(state.acceptSelectedAction());
        assertFalse(state.getAvailablePreparedPayloads(0, WeaponId.SHIP)
                .contains(WeaponId.WARHEAD1));
    }

    @Test
    public void rocketStrikeConsumesCarrierWhenPreparedAndPayloadWhenLaunched() {
        GameState state = new GameState(1, 201L, false);
        GameState.PlayerState human = state.getHuman();
        human.getWeapons().get(WeaponId.WARHEAD1).inStock = 1;
        int cityBefore = state.getCityPopulationMillions(1, 0);

        state.selectAction(GameState.Action.PREPARED_ATTACK);
        assertTrue(state.getAvailablePreparedCarriers(0).contains(WeaponId.ROCKET1));
        assertTrue(state.configurePreparedCarrier(WeaponId.ROCKET1));
        assertTrue(state.acceptSelectedAction());
        state.selectAction(GameState.Action.RESOURCES);
        assertTrue(state.acceptSelectedAction());
        state.confirmTurn();

        assertEquals(0, state.getWeaponStock(0, WeaponId.ROCKET1));
        assertEquals(1, state.getWeaponStock(0, WeaponId.WARHEAD1));
        assertEquals(WeaponId.ROCKET1, human.getPreparedCarrierName());
        assertEquals(Collections.singletonList(0), state.getPreparedThreatPlayerIds(1));
        assertNull(state.getCounterWeaponForThreat(0, 0));
        assertEquals(WeaponId.ANTI_ROCKET, state.getCounterWeaponForPreparedThreat(1));
        assertEquals(WeaponId.ANTI_ROCKET, state.getCounterWeaponForThreat(1, 0));

        state.selectAction(GameState.Action.PREPARED_ATTACK);
        assertTrue(state.getAvailablePreparedPayloads(0, WeaponId.ROCKET1).contains(WeaponId.WARHEAD1));
        assertTrue(state.configurePreparedLaunch(1, 0, WeaponId.WARHEAD1));
        assertTrue(state.canAcceptPreparedAttack());
        assertTrue(state.acceptSelectedAction());
        state.selectAction(GameState.Action.RESOURCES);
        assertTrue(state.acceptSelectedAction());
        state.confirmTurn();

        int casualties = cityBefore - state.getCityPopulationMillions(1, 0);
        assertTrue("human rocket damage follows source 10..15M roll: " + casualties,
                casualties >= 10 && casualties <= 15);
        assertEquals(0, state.getWeaponStock(0, WeaponId.WARHEAD1));
        assertNull(human.getPreparedCarrierName());
    }

    @Test
    public void satelliteLaunchOnHumanDefeatSkipsStockAndScoreBonusSettlement() {
        GameState state = new GameState(1, 211L, false);
        GameState.PlayerState human = state.getHuman();
        for (WeaponId name : new WeaponId[]{WeaponId.SPACE, WeaponId.SPECIAL_LOAD}) {
            GameState.WeaponState weapon = human.getWeapons().get(name);
            weapon.active = true;
            weapon.inStock = 1;
        }
        state.selectAction(GameState.Action.PREPARED_ATTACK);
        assertTrue(state.configurePreparedCarrier(WeaponId.SPACE));
        assertTrue(state.acceptSelectedAction());
        state.selectAction(GameState.Action.RESOURCES);
        assertTrue(state.acceptSelectedAction());
        state.confirmTurn();

        // Source updatePlayerVars_1 performs elimination after the battle,
        // then skips updatePlayerVars_2 when no human population remains.
        for (CityState city : human.getCities()) {
            city.populationMillions = 0;
        }
        human.populationMillions = 0;
        state.selectAction(GameState.Action.PREPARED_ATTACK);
        assertTrue(state.configurePreparedLaunch(1, 0, WeaponId.SPECIAL_LOAD));
        assertTrue(state.acceptSelectedAction());
        state.selectAction(GameState.Action.RESOURCES);
        assertTrue(state.acceptSelectedAction());
        state.confirmTurn();

        assertEquals(GameState.MatchStatus.DEFEAT, state.getMatchStatus());
        assertEquals("the battle still resolves before the defeat check", 1,
                state.getLastTurnCombatEvents().size());
        assertEquals("the source skips the satellite bonus after defeat", 0,
                human.getSatellitesUsed());
        assertEquals(0, state.getFinalScoreBreakdown().getSatelliteCount());
        assertEquals("the same skipped phase preserves the launch payload", 1,
                state.getWeaponStock(0, WeaponId.SPECIAL_LOAD));
    }

    @Test
    public void spaceLaunchCountsSatelliteAndTerminalScoreIncludesSourceFlagBonus() {
        GameState state = new GameState(1, 211L, false);
        GameState.PlayerState human = state.getHuman();
        GameState.WeaponState space = human.getWeapons().get(WeaponId.SPACE);
        GameState.WeaponState specialLoad = human.getWeapons().get(WeaponId.SPECIAL_LOAD);
        space.active = true;
        space.inStock = 1;
        specialLoad.active = true;
        specialLoad.inStock = 1;

        state.selectAction(GameState.Action.PREPARED_ATTACK);
        assertTrue(state.configurePreparedCarrier(WeaponId.SPACE));
        assertTrue(state.acceptSelectedAction());
        state.selectAction(GameState.Action.RESOURCES);
        assertTrue(state.acceptSelectedAction());
        state.confirmTurn();
        assertEquals("preparing a carrier does not count as using a satellite",
                0, human.getSatellitesUsed());

        state.selectAction(GameState.Action.PREPARED_ATTACK);
        assertTrue(state.configurePreparedLaunch(1, 0, WeaponId.SPECIAL_LOAD));
        assertTrue(state.acceptSelectedAction());
        state.selectAction(GameState.Action.RESOURCES);
        assertTrue(state.acceptSelectedAction());
        state.confirmTurn();
        assertEquals(1, human.getSatellitesUsed());
        assertEquals(1, state.getLastTurnCombatEvents().size());
        GameState.CombatEvent satelliteEvent = state.getLastTurnCombatEvents().get(0);
        assertTrue(FlashBattleRoutes.supportsSatelliteStrike(satelliteEvent));
        assertEquals("explosion_warhead_4",
                SourceCombatAnimationMapping.linkageFor(satelliteEvent));

        human.score = 125;
        state.getPlayerState(1).lastAttackedByPlayerId = 2;
        for (int playerId = 1; playerId < 5; playerId++) {
            GameState.PlayerState rival = state.getPlayerState(playerId);
            rival.alive = false;
            for (CityState city : rival.getCities()) {
                city.populationMillions = 0;
            }
        }
        completeTurnWithResourcesAndMedia(state);

        assertEquals(GameState.MatchStatus.VICTORY, state.getMatchStatus());
        FinalScoreBreakdown breakdown = state.getFinalScoreBreakdown();
        assertEquals(human.score, breakdown.getBaseScore());
        assertTrue(breakdown.getBaseScore() > 125L);
        assertEquals(1, breakdown.getSatelliteCount());
        // No other nation's undefined source attribution counts as human credit.
        assertEquals(0, breakdown.getFlagBonusCount());
        assertEquals(breakdown.getBaseScore() * 2L
                        + FinalScoreBreakdown.calculateFlagBonusPoints(0),
                state.getFinalScore());
    }

    @Test
    public void casualtyAttributionResetsEachTurnBeforeComparingNewAttacks() {
        GameState state = new GameState(1, 212L, false);
        GameState.PlayerState human = state.getHuman();
        GameState.PlayerState target = state.getPlayerState(1);
        target.lastAttackedByPlayerId = 2;
        target.lastAttackedByCasualties = 100;

        state.selectAction(GameState.Action.ATTACK);
        assertTrue(state.configureAttack(1, 0, WeaponId.SOLDIER1));
        assertTrue(state.acceptSelectedAction());
        state.selectAction(GameState.Action.RESOURCES);
        assertTrue(state.acceptSelectedAction());
        state.confirmTurn();

        assertEquals(0, target.getLastAttackedByCasualties());
        assertEquals("this turn's attack replaces an earlier-turn attribution",
                0, target.getLastAttackedByPlayerId());
        assertTrue(human.score > 0);
    }

    @Test
    public void battleCasualtiesAssignTheNationFlagToTheAttacker() {
        GameState state = new GameState(1, 213L, false);
        GameState.PlayerState target = state.getPlayerState(1);
        state.getHuman().score = 3_000_000_000L;

        state.selectAction(GameState.Action.ATTACK);
        assertTrue(state.configureAttack(1, 0, WeaponId.SOLDIER1));
        assertTrue(state.acceptSelectedAction());
        state.selectAction(GameState.Action.RESOURCES);
        assertTrue(state.acceptSelectedAction());
        state.confirmTurn();

        assertEquals(0, target.getLastAttackedByCasualties());
        assertEquals(0, target.getLastAttackedByPlayerId());
        assertTrue(state.getHuman().score > 3_000_000_000L);
    }

    @Test
    public void eliminatingNationPreservesItsPriorVictimsFlagCredit() {
        GameState state = new GameState(1, 214L, false);
        GameState.PlayerState target = state.getPlayerState(1);
        GameState.PlayerState previouslyDefeated = state.getPlayerState(2);
        for (GameState.PlayerState rival : state.getPlayers()) {
            if (rival.id == 0) {
                continue;
            }
            for (CityState city : rival.getCities()) {
                city.populationMillions = 0;
            }
            rival.populationMillions = 0;
            if (rival.id != target.id) {
                rival.alive = false;
            }
        }
        target.getCities().get(0).populationMillions = 1;
        target.getCities().get(1).populationMillions = -5;
        target.populationMillions = 1;
        previouslyDefeated.lastAttackedByPlayerId = target.id;

        state.selectAction(GameState.Action.ATTACK);
        assertTrue(state.configureAttack(target.id, 0, WeaponId.SOLDIER1));
        assertTrue(state.acceptSelectedAction());
        state.selectAction(GameState.Action.RESOURCES);
        assertTrue(state.acceptSelectedAction());
        state.confirmTurn();

        assertFalse(target.alive);
        assertEquals(0, target.populationMillions);
        assertEquals(0, target.getCities().get(1).populationMillions);
        assertEquals(target.id, previouslyDefeated.getLastAttackedByPlayerId());
        assertEquals(1, state.getFinalScoreBreakdown().getFlagBonusCount());
    }

    @Test
    public void preparedLaunchRejectsIncompatiblePayload() {
        GameState state = new GameState(1, 202L, false);
        GameState.PlayerState human = state.getHuman();
        human.getWeapons().get(WeaponId.WARHEAD1).inStock = 1;
        human.getWeapons().get(WeaponId.PLANE1).inStock = 1;
        state.selectAction(GameState.Action.PREPARED_ATTACK);
        assertTrue(state.configurePreparedCarrier(WeaponId.ROCKET1));
        assertTrue(state.acceptSelectedAction());
        state.selectAction(GameState.Action.RESOURCES);
        assertTrue(state.acceptSelectedAction());
        state.confirmTurn();

        state.selectAction(GameState.Action.PREPARED_ATTACK);
        assertFalse(state.configurePreparedLaunch(1, 0, WeaponId.PLANE1));
        assertFalse(state.canAcceptPreparedAttack());
    }

    @Test
    public void preparedShipRequiresThreeSameNationPayloadCityPairsAndResolvesEach() {
        GameState state = new GameState(1, 207L, false);
        GameState.PlayerState human = state.getHuman();
        GameState.PlayerState target = state.getPlayerState(1);
        human.getWeapons().get(WeaponId.SHIP).active = true;
        human.getWeapons().get(WeaponId.SHIP).inStock = 1;
        human.getWeapons().get(WeaponId.WARHEAD1).inStock = 2;
        human.getWeapons().get(WeaponId.BIOLOAD1).inStock = 1;

        state.selectAction(GameState.Action.PREPARED_ATTACK);
        assertTrue(state.configurePreparedCarrier(WeaponId.SHIP));
        assertTrue(state.acceptSelectedAction());
        state.selectAction(GameState.Action.RESOURCES);
        assertTrue(state.acceptSelectedAction());
        state.confirmTurn();
        assertEquals(WeaponId.SHIP, human.getPreparedCarrierName());
        assertEquals(0, state.getWeaponStock(0, WeaponId.SHIP));

        int[] before = new int[3];
        for (int city = 1; city <= 3; city++) {
            before[city - 1] = target.getCity(city).populationMillions;
        }
        state.selectAction(GameState.Action.PREPARED_ATTACK);
        assertFalse(state.canAcceptPreparedAttack());
        assertTrue(state.configurePreparedShipStrike(1, 0, WeaponId.WARHEAD1));
        assertFalse("all three city selections must belong to one nation",
                state.configurePreparedShipStrike(2, 0, WeaponId.WARHEAD1));
        assertTrue(state.configurePreparedShipStrike(1, 1, WeaponId.WARHEAD1));
        assertTrue(state.configurePreparedShipStrike(1, 2, WeaponId.BIOLOAD1));
        assertEquals(3, state.getSelectedShipStrikeCount());
        assertTrue("selecting a fourth city replaces the oldest ship strike",
                state.configurePreparedShipStrike(1, 3, WeaponId.WARHEAD1));
        assertEquals(3, state.getSelectedShipStrikeCount());
        assertEquals(1, state.getSelectedShipStrikes().get(0).cityIndex);
        assertEquals(3, state.getSelectedShipStrikes().get(2).cityIndex);
        assertTrue(state.canAcceptPreparedAttack());
        assertTrue(state.acceptSelectedAction());
        state.selectAction(GameState.Action.RESOURCES);
        assertTrue(state.acceptSelectedAction());
        state.confirmTurn();

        assertNull(human.getPreparedCarrierName());
        assertEquals(0, state.getWeaponStock(0, WeaponId.WARHEAD1));
        assertEquals(0, state.getWeaponStock(0, WeaponId.BIOLOAD1));
        for (int city = 1; city <= 3; city++) {
            assertTrue("ship payload did not damage city " + city,
                    target.getCity(city).populationMillions < before[city - 1]);
        }
    }

    @Test
    public void shipCounterAndCasualtyRollsMatchSourceBoundaries() {
        for (int roll = 1; roll <= 3; roll++) {
            final int sourceRoll = roll;
            Random fixed = new Random(0L) {
                @Override
                public int nextInt(int bound) {
                    assertEquals(3, bound);
                    return sourceRoll - 1;
                }
            };
            assertEquals(roll == 2, GameState.shipCounterRollIntercepts(fixed));
        }
        Random minimum = new Random(0L) {
            @Override
            public double nextDouble() {
                return 0f;
            }
        };
        Random maximum = new Random(0L) {
            @Override
            public double nextDouble() {
                return 0.9999;
            }
        };
        assertEquals(8, GameState.sourceShipStrikeCasualties(15, minimum));
        assertEquals(16, GameState.sourceShipStrikeCasualties(15, maximum));
    }

    @Test
    public void soldierCasualtyRollFloorsSourceRandRangeBeforeRounding() {
        Random upperOffset = new Random(0L) {
            @Override
            public double nextDouble() {
                return 0.667;
            }
        };
        assertEquals(4, GameState.sourceDirectAttackCasualties(4, upperOffset));

        Random oddMaximum = new Random(0L) {
            @Override
            public double nextDouble() {
                return 0.9999;
            }
        };
        // The source's half-integer lower bound and inclusive roll can round
        // one above an odd maxKills value; preserve that original edge case.
        assertEquals(22, GameState.sourceDirectAttackCasualties(21, oddMaximum));
    }

    @Test
    public void defenseSelectionConsumesOneMatchingCounter() {
        GameState state = new GameState(1, 203L, false);
        assertTrue(state.getAvailableDefenseWeapons(0).contains(WeaponId.ANTI_ROCKET));
        state.selectAction(GameState.Action.DEFENSE);
        assertTrue(state.configureDefense(WeaponId.ANTI_ROCKET));
        assertTrue(state.acceptSelectedAction());
        state.selectAction(GameState.Action.RESOURCES);
        assertTrue(state.acceptSelectedAction());
        state.confirmTurn();

        assertEquals(1, state.getWeaponStock(0, WeaponId.ANTI_ROCKET));
        assertFalse(state.getMessages().stream().anyMatch(message -> message.contains("used antiRocket defense")));
        assertEquals(1, state.getTurn());
        assertEquals(0, state.getQueuedActionCount());
    }

    @Test
    public void carrierCounterMappingsAndPayloadLevelsMatchWeaponStock() {
        assertEquals(WeaponId.ANTI_ROCKET, WeaponCatalog.byId(WeaponId.ROCKET4).counteredBy);
        assertEquals(WeaponId.ANTI_AIR, WeaponCatalog.byId(WeaponId.PLANE1).counteredBy);
        assertEquals(WeaponId.ANTI_AIR, WeaponCatalog.byId(WeaponId.SHIP).counteredBy);
        assertEquals(2, WeaponCatalog.byId(WeaponId.PLANE1).level);
        assertEquals(4, WeaponCatalog.byId(WeaponId.PLANE2).level);

        GameState state = new GameState(1, 206L, false);
        GameState.PlayerState human = state.getHuman();
        human.getWeapons().get(WeaponId.PLANE1).inStock = 1;
        human.getWeapons().get(WeaponId.WARHEAD2).active = true;
        human.getWeapons().get(WeaponId.WARHEAD2).inStock = 1;
        assertTrue(state.getAvailablePreparedPayloads(0, WeaponId.PLANE1)
                .contains(WeaponId.WARHEAD2));
        human.getWeapons().get(WeaponId.SHIP).active = true;
        human.getWeapons().get(WeaponId.SHIP).inStock = 1;
        assertTrue(state.getAvailablePreparedCarriers(0).contains(WeaponId.SHIP));
    }

    @Test
    public void counterInterceptRuleBlocksEightOfNineSourceRolls() {
        for (int roll = 1; roll <= 9; roll++) {
            final int sourceRoll = roll;
            Random fixed = new Random(0L) {
                @Override
                public int nextInt(int bound) {
                    assertEquals(9, bound);
                    return sourceRoll - 1;
                }
            };
            assertEquals(roll != 5, GameState.counterIntercepts(fixed));
        }
    }

    @Test
    public void preparedStrikeCasualtyRangesMatchSourceAttackerAndTargetCases() {
        Random random = new Random(204L);
        for (int i = 0; i < 100; i++) {
            int humanToAi = GameState.sourceStrikeCasualties(15, true, false, random);
            assertTrue(humanToAi >= 10 && humanToAi <= 15);
            int aiToHuman = GameState.sourceStrikeCasualties(15, false, true, random);
            assertTrue(aiToHuman >= 15 && aiToHuman <= 18);
        }
    }

    @Test
    public void unusedPreparedStrikeExpiresAtEndOfTheFollowingTurn() {
        GameState state = new GameState(1, 205L, false);
        state.getHuman().getWeapons().get(WeaponId.WARHEAD1).inStock = 1;
        state.selectAction(GameState.Action.PREPARED_ATTACK);
        assertTrue(state.configurePreparedCarrier(WeaponId.ROCKET1));
        assertTrue(state.acceptSelectedAction());
        state.selectAction(GameState.Action.RESOURCES);
        assertTrue(state.acceptSelectedAction());
        state.confirmTurn();
        assertEquals(WeaponId.ROCKET1, state.getHuman().getPreparedCarrierName());
        assertFalse(state.getMessages().stream().anyMatch(message -> message.contains("prepared rocket1")));

        state.selectAction(GameState.Action.RESOURCES);
        assertTrue(state.acceptSelectedAction());
        state.selectAction(GameState.Action.MASS_MEDIA);
        assertTrue(state.acceptSelectedAction());
        state.confirmTurn();

        assertNull(state.getHuman().getPreparedCarrierName());
        assertFalse(state.getMessages().stream().anyMatch(message -> message.contains("unused prepared strike")));
    }

    @Test
    public void spyAttackStealsMoneyAndStockThenFollowsReadinessCooldown() {
        GameState state = new GameState(1, 11L, false);
        GameState.PlayerState attacker = state.getHuman();
        GameState.PlayerState defender = state.getPlayers()[1];
        attacker.getWeapons().get(WeaponId.SPY1).active = true;
        attacker.getWeapons().get(WeaponId.SPY1).inStock = 1;
        attacker.getWeapons().get(WeaponId.ROCKET1).active = true;
        attacker.getWeapons().get(WeaponId.ROCKET1).inStock = 0;
        attacker.getWeapons().get(WeaponId.SOLDIER1).inStock = 0;
        defender.moneyMillions = 100;
        for (GameState.WeaponState weapon : defender.getWeapons().values()) {
            weapon.inStock = 0;
        }
        defender.getWeapons().get(WeaponId.ROCKET1).active = true;
        defender.getWeapons().get(WeaponId.ROCKET1).inStock = 1;
        int attackerFundsBefore = attacker.moneyMillions;
        int defenderFundsBefore = defender.moneyMillions;
        int enemyCityBefore = defender.getCity(0).populationMillions;
        int attackerStarterStock = state.getWeaponStock(0, WeaponId.ROCKET1)
                + state.getWeaponStock(0, WeaponId.SOLDIER1);

        state.selectAction(GameState.Action.ATTACK);
        assertTrue(state.getAvailableAttackWeapons().contains(WeaponId.SPY1));
        assertFalse(state.getAvailableAttackWeapons().contains(WeaponId.SPY2));
        assertFalse(state.configureAttack(1, 0, WeaponId.SPY2));
        assertTrue(state.configureAttack(1, 0, WeaponId.SPY1));
        state.cycleSpyBuilding(1);
        assertEquals("tech", state.getSelectedSpyBuilding());
        assertTrue(state.canAcceptAttack());
        assertTrue(state.acceptSelectedAction());
        state.selectAction(GameState.Action.RESOURCES);
        assertTrue(state.acceptSelectedAction());
        state.confirmTurn();

        assertTrue(attacker.moneyMillions > attackerFundsBefore
                + state.getResourceIncomeMillions());
        assertTrue(defender.moneyMillions < defenderFundsBefore);
        assertEquals(enemyCityBefore, defender.getCity(0).populationMillions);
        assertEquals(0, state.getWeaponStock(0, WeaponId.SPY1));
        assertEquals(0, state.getSpyReadiness());
        assertEquals(attackerStarterStock + 1, state.getWeaponStock(0, WeaponId.ROCKET1)
                + state.getWeaponStock(0, WeaponId.SOLDIER1));
        assertEquals(0, state.getWeaponStock(1, WeaponId.ROCKET1));
        assertTrue(attacker.score > 0);

        attacker.getWeapons().get(WeaponId.SPY1).inStock = 1;
        assertFalse(state.getAvailableAttackWeapons().contains(WeaponId.SPY1));
        state.selectAction(GameState.Action.RESOURCES);
        assertTrue(state.acceptSelectedAction());
        state.selectAction(GameState.Action.MASS_MEDIA);
        assertTrue(state.acceptSelectedAction());
        state.confirmTurn();
        assertEquals(25, state.getSpyReadiness());
        assertTrue(state.getAvailableAttackWeapons().contains(WeaponId.SPY1));
    }

    @Test
    public void queuedSpyMissionResolvesWithoutRecheckingReadiness() {
        GameState state = new GameState(1, 933L, false);
        GameState.PlayerState attacker = state.getHuman();
        GameState.PlayerState defender = state.getPlayerState(1);
        GameState.WeaponState spy = attacker.getWeapons().get(WeaponId.SPY4);
        spy.active = true;
        spy.inStock = 1;
        attacker.spyReadiness = 100;
        defender.moneyMillions = 1_000;

        state.selectAction(GameState.Action.ATTACK);
        assertTrue(state.configureAttack(defender.id, 0, WeaponId.SPY4));
        assertTrue(state.acceptSelectedAction());
        // The source resolves submitted missions without checking readiness again.
        // Keep the queued order above the readiness available at turn resolution.
        attacker.spyReadiness = 0;
        state.selectAction(GameState.Action.RESOURCES);
        assertTrue(state.acceptSelectedAction());
        state.confirmTurn();

        assertEquals(0, spy.inStock);
        assertEquals(0, attacker.spyReadiness);
        assertTrue(defender.moneyMillions < 1_000);
        assertTrue(state.getMessages().stream()
                .anyMatch(message -> message.startsWith("YOUR SPY STOLE <br/> $")));
    }

    @Test
    public void spyStealsTechnologyWithoutRemovingEnemyUnitStock() {
        GameState state = new GameState(1, 14L, false);
        GameState.PlayerState attacker = state.getHuman();
        GameState.PlayerState defender = state.getPlayers()[1];
        GameState.WeaponState attackerSoldier = attacker.getWeapons().get(WeaponId.SOLDIER1);
        GameState.WeaponState defenderSoldier = defender.getWeapons().get(WeaponId.SOLDIER1);
        attackerSoldier.active = false;
        defender.moneyMillions = 0;
        for (GameState.WeaponState weapon : defender.getWeapons().values()) {
            weapon.inStock = 0;
        }
        defenderSoldier.inStock = 1;

        state.selectAction(GameState.Action.ATTACK);
        assertTrue(state.configureAttack(1, 0, WeaponId.SPY1));
        assertTrue(state.acceptSelectedAction());
        state.selectAction(GameState.Action.RESOURCES);
        assertTrue(state.acceptSelectedAction());
        state.confirmTurn();

        assertTrue(attackerSoldier.active);
        assertEquals(1, defenderSoldier.inStock);
        assertEquals(0, state.getWeaponStock(0, WeaponId.SPY1));
        assertTrue(attacker.score > 0);
        assertTrue(state.getMessages().contains("YOUR SPY STOLE <br/> TECHNOLOGY: SOLDIER <br/> "));
        assertTrue(state.getMessages(1).stream()
                .anyMatch(message -> message.startsWith("A ENEMY SPY STOLE")));
        assertFalse(state.getMessages(1).stream()
                .anyMatch(message -> message.startsWith("YOUR SPY STOLE")));
    }

    @Test
    public void spyMissionWithNoFundsOrAvailableItemKeepsSourceObjectiveHeading() {
        GameState state = new GameState(1, 15L, false);
        GameState.PlayerState attacker = state.getHuman();
        GameState.PlayerState defender = state.getPlayerState(1);
        defender.moneyMillions = 0;
        for (GameState.WeaponState weapon : defender.getWeapons().values()) {
            weapon.inStock = 0;
        }

        state.selectAction(GameState.Action.ATTACK);
        assertTrue(state.configureAttack(defender.id, 0, WeaponId.SPY1));
        assertTrue(state.acceptSelectedAction());
        state.selectAction(GameState.Action.RESOURCES);
        assertTrue(state.acceptSelectedAction());
        state.confirmTurn();

        assertTrue(state.getMessages().contains("YOUR SPY STOLE <br/>"));
        assertTrue(state.getMessages(1).contains("A ENEMY SPY STOLE <br/>"));
        assertEquals(0, state.getWeaponStock(0, WeaponId.SPY1));
        assertEquals(0, attacker.spyReadiness);
    }

    @Test
    public void spyCannotStealDefenseCountersOutsideSourceWeaponArray() {
        GameState state = new GameState(1, 16L, false);
        GameState.PlayerState attacker = state.getHuman();
        GameState.PlayerState defender = state.getPlayerState(1);
        attacker.spyReadiness = 100;
        attacker.getWeapons().get(WeaponId.SPY1).active = true;
        attacker.getWeapons().get(WeaponId.SPY1).inStock = 1;
        defender.moneyMillions = 0;
        for (GameState.WeaponState weapon : defender.getWeapons().values()) {
            weapon.inStock = 0;
        }
        defender.getWeapons().get(WeaponId.ANTI_AIR).inStock = 2;
        defender.getWeapons().get(WeaponId.ANTI_ROCKET).inStock = 2;

        state.selectAction(GameState.Action.ATTACK);
        assertTrue(state.configureAttack(defender.id, 0, WeaponId.SPY1));
        assertTrue(state.acceptSelectedAction());
        state.selectAction(GameState.Action.RESOURCES);
        assertTrue(state.acceptSelectedAction());
        state.confirmTurn();

        assertEquals(2, defender.getWeapons().get(WeaponId.ANTI_AIR).inStock);
        assertEquals(2, defender.getWeapons().get(WeaponId.ANTI_ROCKET).inStock);
        assertTrue(state.getMessages().contains("YOUR SPY STOLE <br/>"));
        assertTrue(state.getMessages(1).contains("A ENEMY SPY STOLE <br/>"));
    }

    @Test
    public void spyMissionReportPreservesSeparateMoneyAndItemLines() {
        assertEquals("YOUR SPY STOLE <br/> $25.000.000,<br/> WEAPON: FIGHTER JET <br/>  TECHNOLOGY: SEAL <br/> ",
                GameState.formatSpyMissionResult(true, 25, "WEAPON: FIGHTER JET <br/>  TECHNOLOGY: SEAL <br/> "));
        assertEquals("AN ENEMY SPY STOLE <br/> $25.000.000,<br/> STOLEN: FIGHTER JET <br/> ",
                GameState.formatSpyMissionResult(false, 25, "STOLEN: FIGHTER JET <br/> "));
    }

    @Test
    public void spyMissionReportShowsOnlyItemsVisibleToEachNation() {
        assertEquals("YOUR SPY STOLE <br/> TECHNOLOGY: SEAL <br/> ",
                GameState.formatSpyMissionResult(true, 0, " TECHNOLOGY: SEAL <br/> "));
        assertEquals("A ENEMY SPY STOLE <br/>", GameState.formatSpyMissionResult(false, 0, ""));
    }

    @Test
    public void spyMissionReportOmitsTheMoneyLineWhenTheVictimRunsOutOfFunds() {
        assertEquals("YOUR SPY STOLE <br/>WEAPON: SPECIAL UNIT <br/> ",
                GameState.formatSpyMissionResult(true, 0, "WEAPON: SPECIAL UNIT <br/> "));
        assertEquals("A ENEMY SPY STOLE <br/>STOLEN: SPECIAL UNIT <br/> ",
                GameState.formatSpyMissionResult(false, 0, "STOLEN: SPECIAL UNIT <br/> "));
    }

    @Test
    public void sourceSpyAndResearchTurnPlacesTheMoneyOnlyReportBeforeSummaries() {
        GameSetup setup = new GameSetup(129L);
        setup.setDifficulty(0);
        for (int leader = 0; leader < 4; leader++) {
            assertTrue(setup.toggleOpponent(leader));
        }
        GameState state = new GameState(setup);
        state.selectAction(GameState.Action.ATTACK);
        assertTrue(state.configureAttack(1, 4, WeaponId.SPY1));
        assertTrue(state.selectSpyBuilding("factory"));
        assertTrue(state.acceptSelectedAction());
        state.selectAction(GameState.Action.RESEARCH);
        assertTrue(state.selectResearchTechnology("spy3"));
        assertTrue(state.acceptSelectedAction());
        state.confirmTurn();

        assertEquals("YOUR SPY STOLE <br/> $8.000.000,<br/> ", state.getMessages().get(0));
        assertEquals("AN ENEMY SPY STOLE <br/> $8.000.000,<br/> ", state.getMessages(1).get(0));
        assertEquals(73, state.getHuman().moneyMillions);
        assertTrue(state.getHuman().hasTechnology("spy3"));
        assertTrue(state.getMessages().stream().anyMatch(message -> message.contains("invented")));
    }

    @Test
    public void sourceMixedPropagandaAndSpyResultsUseTheSameOrderInBothSlots() {
        for (boolean propagandaFirst : new boolean[]{false, true}) {
            // Original Easy seed 129 with both actions against nation 1, city 4.
            GameSetup setup = new GameSetup(129L);
            setup.setDifficulty(0);
            for (int leader = 0; leader < 4; leader++) {
                assertTrue(setup.toggleOpponent(leader));
            }
            GameState game = new GameState(setup);
            if (propagandaFirst) queueMixedReportPropaganda(game);
            game.selectAction(GameState.Action.ATTACK);
            assertTrue(game.configureAttack(1, 4, WeaponId.SPY1));
            assertTrue(game.selectSpyBuilding("factory"));
            assertTrue(game.acceptSelectedAction());
            if (!propagandaFirst) queueMixedReportPropaganda(game);

            game.confirmTurn();

            List<String> attacker = game.getMessages(0);
            List<String> defender = game.getMessages(1);
            assertTrue(attacker.toString(), attacker.get(0).startsWith("You gained 12.000.000 citizens from propaganda"));
            assertTrue(attacker.toString(), attacker.get(1).startsWith("YOUR SPY STOLE"));
            assertTrue(attacker.toString(), attacker.get(1).contains("$8.000.000"));
            assertTrue(defender.toString(), defender.get(0).startsWith("You lost 12.000.000 citizens from propaganda"));
            assertTrue(defender.toString(), defender.get(1).startsWith("AN ENEMY SPY STOLE"));
            assertTrue(defender.toString(), defender.get(1).contains("$8.000.000"));
            assertEquals(1, game.getLastTurnSpyMissions().size());
            assertEquals(12, game.getLastTurnPropagandaEvents().get(0).transferredMillions);
            assertEquals(88, game.getHuman().moneyMillions);
            assertEquals(510, game.getHuman().populationMillions);
            assertEquals(77, game.getPlayerState(1).moneyMillions);
            assertEquals(438, game.getPlayerState(1).populationMillions);
            assertEquals(0.40503046871963455, game.createPresentationRandomCopy().nextDouble(), 0d);
        }
    }

    private static void queueMixedReportPropaganda(GameState game) {
        game.selectAction(GameState.Action.PROPAGANDA);
        assertTrue(game.configurePropaganda(1, 4));
        assertTrue(game.acceptSelectedAction());
    }

    @Test
    public void spyTargetsPopulatedCityAndDifficultyCapsStolenFunds() {
        GameState state = new GameState(0, 47L, false);
        GameState.PlayerState attacker = state.getHuman();
        GameState.PlayerState defender = state.getPlayers()[1];
        defender.moneyMillions = 1000;
        int emptiedCityPopulation = defender.getCity(0).populationMillions;
        defender.getCity(0).populationMillions = 0;
        int defenderPopulationBefore = defender.populationMillions - emptiedCityPopulation;
        defender.populationMillions = defenderPopulationBefore;
        int attackerFundsBefore = attacker.moneyMillions;
        int resourceIncome = state.getResourceIncomeMillions();

        state.selectAction(GameState.Action.ATTACK);
        assertFalse(state.configureAttack(1, 0, WeaponId.SOLDIER1));
        assertTrue(state.configureAttack(1, 1, WeaponId.SPY1));
        assertTrue(state.canAcceptAttack());
        assertTrue(state.acceptSelectedAction());
        state.selectAction(GameState.Action.RESOURCES);
        assertTrue(state.acceptSelectedAction());
        state.confirmTurn();

        assertEquals(910, defender.moneyMillions);
        assertEquals(attackerFundsBefore + 90 + resourceIncome, attacker.moneyMillions);
        assertEquals(0, defender.getCity(0).populationMillions);
        assertEquals(defenderPopulationBefore, defender.populationMillions);
        assertEquals(0, state.getWeaponStock(0, WeaponId.SPY1));
        assertEquals(0, state.getSpyReadiness());
    }

    @Test
    public void spyCannotSelectAnEmptyCityEvenWhenTheNationStillHasPopulation() {
        GameState state = new GameState(0, 48L, false);
        GameState.PlayerState defender = state.getPlayerState(1);
        int firstCityPopulation = defender.getCity(0).populationMillions;
        defender.getCity(0).populationMillions = 0;
        defender.populationMillions -= firstCityPopulation;

        state.selectAction(GameState.Action.ATTACK);
        assertFalse(state.configureAttack(1, 0, WeaponId.SPY1));
        assertTrue(state.configureAttack(1, 1, WeaponId.SPY1));
        assertTrue(state.canAcceptAttack());

        int selectedCityPopulation = defender.getCity(1).populationMillions;
        defender.getCity(1).populationMillions = 0;
        defender.populationMillions -= selectedCityPopulation;
        assertFalse("a selected city emptied before acceptance is no longer a valid target",
                state.canAcceptAttack());
    }

    @Test
    public void specialOpponentUsesDifficultyMoneyCapAndOneLowLevelItem() {
        long seed = -1L;
        for (long candidate = 0; candidate < 500; candidate++) {
            GameState probe = new GameState(1, candidate, false);
            if (probe.getPlayerState(1).isSpecialPerson()) {
                seed = candidate;
                break;
            }
        }
        assertTrue("seed sweep should find a special first opponent", seed >= 0L);

        GameState state = new GameState(1, seed, false);
        GameState.PlayerState attacker = state.getHuman();
        GameState.PlayerState defender = state.getPlayerState(1);
        attacker.spyReadiness = 100;
        GameState.WeaponState spy = attacker.getWeapons().get(WeaponId.SPY4);
        spy.active = true;
        spy.inStock = 1;
        attacker.getWeapons().get(WeaponId.ROCKET1).active = true;
        defender.moneyMillions = 1000;
        defender.getWeapons().get(WeaponId.WARHEAD2).inStock = 1;
        defender.getWeapons().get(WeaponId.SOLDIER3).inStock = 1;
        // Keep one eligible level-one target so this test exercises the special
        // leader's one-item theft rule; defense counters are outside WeaponStock.weaponArr.
        defender.getWeapons().get(WeaponId.ROCKET1).inStock = 1;
        for (GameState.WeaponState weapon : defender.getWeapons().values()) {
            if (weapon.definition.level <= 1
                    && weapon.definition.id != WeaponId.ROCKET1) {
                weapon.inStock = 0;
            }
        }
        int attackerFundsBefore = attacker.moneyMillions;
        int attackerRocketBefore = attacker.getWeaponStockByName(WeaponId.ROCKET1);

        state.selectAction(GameState.Action.ATTACK);
        assertTrue(state.configureAttack(defender.id, 0, WeaponId.SPY4));
        assertTrue(state.acceptSelectedAction());
        state.selectAction(GameState.Action.MASS_MEDIA);
        assertTrue(state.acceptSelectedAction());
        state.confirmTurn();

        assertEquals(880, defender.moneyMillions);
        assertEquals(attackerFundsBefore + 120, attacker.moneyMillions);
        assertEquals(1, defender.getWeaponStockByName(WeaponId.WARHEAD2));
        assertEquals(1, defender.getWeaponStockByName(WeaponId.SOLDIER3));
        assertEquals(attackerRocketBefore + 1, attacker.getWeaponStockByName(WeaponId.ROCKET1));
        assertTrue(state.getMessages().contains(
                "YOUR SPY STOLE <br/> $120.000.000,<br/> WEAPON: ROCKET (10 MEG) <br/> "));
    }

    @Test
    public void sourcePropagandaOnlyReportsPositiveTransfersForEachNation() {
        for (boolean constrained : new boolean[]{false, true}) {
            GameSetup setup = new GameSetup(157L);
            setup.setDifficulty(0);
            for (int leader = 1; leader <= 4; leader++) {
                assertTrue(setup.toggleOpponent(leader));
            }
            GameState state = new GameState(setup);
            GameState.PlayerState rival = state.getPlayerState(1);
            if (constrained) {
                CityState city = rival.getCity(4);
                rival.populationMillions -= city.populationMillions - 1;
                city.setPopulationMillions(1);
            }

            state.selectAction(GameState.Action.PROPAGANDA);
            assertTrue(state.configurePropaganda(1, 4));
            assertTrue(state.acceptSelectedAction());
            state.selectAction(GameState.Action.RESOURCES);
            assertTrue(state.acceptSelectedAction());
            state.confirmTurn();

            GameState.PropagandaEvent mission = state.getLastTurnPropagandaEvents().stream()
                    .filter(event -> event.attackerPlayerId == 0).findFirst().orElseThrow();
            assertEquals(constrained ? 0 : 17, mission.transferredMillions);
            String humanReport = constrained ? "You lost 12.000.000 citizens from propaganda"
                    : "You gained 17.000.000 citizens from propaganda";
            String rivalReport = constrained ? "You gained 12.000.000 citizens from propaganda"
                    : "You lost 17.000.000 citizens from propaganda";
            assertEquals(List.of(humanReport), propagandaMessages(state, 0));
            assertEquals(List.of(rivalReport), propagandaMessages(state, 1));
            assertTrue(state.getMessages().indexOf(humanReport)
                    < state.getMessages().indexOf("You GAINED $ 56.000.000 from resources"));
            assertEquals(136, state.getHuman().moneyMillions);
            assertEquals(constrained ? 488 : 515, state.getHuman().populationMillions);
            assertEquals(constrained ? 82 : 103, rival.moneyMillions);
            assertEquals(constrained ? 275 : 433, rival.populationMillions);
            assertEquals(constrained ? 0.4587481870499983 : 0.30887358531706166,
                    state.createPresentationRandomCopy().nextDouble(), 0d);
        }
    }

    private static List<String> propagandaMessages(GameState state, int nation) {
        List<String> reports = new ArrayList<>();
        for (String message : state.getMessages(nation)) {
            if (message.toLowerCase(java.util.Locale.ROOT).contains("propaganda")) {
                reports.add(message);
            }
        }
        return reports;
    }

    @Test
    public void propagandaTransfersSourceCalculatedCitizensFromChosenCity() {
        GameState state = new GameState(1, 32L, false);
        GameState.PlayerState attacker = state.getHuman();
        GameState.PlayerState defender = state.getPlayers()[1];
        attacker.religion = 0;
        defender.religion = 0;
        int defenderPopulationBefore = defender.populationMillions;
        CityState targetCity = defender.getCity(0);
        int targetBefore = targetCity.populationMillions;
        int[] attackerCitiesBefore = new int[5];
        for (int i = 0; i < attackerCitiesBefore.length; i++) {
            attackerCitiesBefore[i] = attacker.getCity(i).populationMillions;
        }
        int transfer = state.getPropagandaTransferEstimate(1, 0);
        int expectedTransfer = Math.round(Math.round(targetBefore * 5f / 100f) / 2f);
        assertEquals(expectedTransfer, transfer);

        state.selectAction(GameState.Action.PROPAGANDA);
        assertTrue(state.configurePropaganda(1, 0));
        assertTrue(state.canAcceptPropaganda());
        assertTrue(state.acceptSelectedAction());
        state.selectAction(GameState.Action.RESOURCES);
        assertTrue(state.acceptSelectedAction());
        state.confirmTurn();

        assertEquals(targetBefore - transfer, targetCity.populationMillions);
        int expectedCityGain = Math.round(transfer / 5f);
        int expectedPlayerGain = 0;
        for (int i = 0; i < attackerCitiesBefore.length; i++) {
            assertEquals(attackerCitiesBefore[i] + expectedCityGain,
                    attacker.getCity(i).populationMillions);
            expectedPlayerGain += expectedCityGain;
        }
        assertEquals(450 + expectedPlayerGain, attacker.populationMillions);
        assertEquals(defenderPopulationBefore - transfer, defender.populationMillions);
        assertTrue(attacker.score > 0);
        assertEquals(1, state.getLastTurnPropagandaEvents().size());
        GameState.PropagandaEvent event = state.getLastTurnPropagandaEvents().get(0);
        assertEquals(attacker.id, event.attackerPlayerId);
        assertEquals(defender.id, event.targetPlayerId);
        assertEquals(0, event.targetCityIndex);
        assertEquals(transfer, event.transferredMillions);
        assertEquals(0, event.targetLossSequenceIndex);
    }

    @Test
    public void repeatedPropagandaOnOneCityRetainsSourceBeamOrderAndClearsNextTurn() {
        GameState state = new GameState(1, 329L, false);
        GameState.PlayerState defender = state.getPlayerState(1);

        for (int index = 0; index < 2; index++) {
            state.selectAction(GameState.Action.PROPAGANDA);
            assertTrue(state.configurePropaganda(defender.id, 2));
            assertTrue(state.acceptSelectedAction());
        }
        state.confirmTurn();

        assertEquals(2, state.getLastTurnPropagandaEvents().size());
        GameState.PropagandaEvent first = state.getLastTurnPropagandaEvents().get(0);
        GameState.PropagandaEvent second = state.getLastTurnPropagandaEvents().get(1);
        assertEquals(2, first.targetCityIndex);
        assertEquals(2, second.targetCityIndex);
        assertEquals(0, first.targetLossSequenceIndex);
        assertEquals(1, second.targetLossSequenceIndex);

        state.selectAction(GameState.Action.RESOURCES);
        assertTrue(state.acceptSelectedAction());
        state.selectAction(GameState.Action.RESOURCES);
        assertTrue(state.acceptSelectedAction());
        state.confirmTurn();
        assertTrue(state.getLastTurnPropagandaEvents().isEmpty());
    }

    @Test
    public void combatAndPropagandaUseTheUnchangedTurnStartPopulation() {
        GameState state = new GameState(1, 38L, false);
        GameState.PlayerState attacker = state.getHuman();
        GameState.PlayerState defender = state.getPlayerState(1);
        for (GameState.PlayerState player : state.getPlayers()) {
            player.religion = 11;
        }
        attacker.populationMillions = 470;
        for (CityState city : attacker.getCities()) {
            city.populationMillions = 94;
        }
        int[] defenderCities = {80, 100, 100, 85, 85};
        for (int index = 0; index < defenderCities.length; index++) {
            defender.getCity(index).populationMillions = defenderCities[index];
        }
        defender.populationMillions = 450;
        assertEquals(3, state.getPropagandaTransferEstimate(defender.id, 1));

        state.selectAction(GameState.Action.ATTACK);
        assertTrue(state.configureAttack(defender.id, 0, WeaponId.SOLDIER1));
        assertTrue(state.acceptSelectedAction());
        state.selectAction(GameState.Action.PROPAGANDA);
        assertTrue(state.configurePropaganda(defender.id, 1));
        assertTrue(state.acceptSelectedAction());
        state.confirmTurn();

        assertEquals("the 20M start-of-turn population gap has no source penalty",
                97, defender.getCity(1).populationMillions);
        assertTrue(defender.populationMillions < 447);
        assertEquals(475, attacker.populationMillions);
    }

    @Test
    public void propagandaUsesPreBattlePopulationEvenWhenAttackIsQueuedAfterIt() {
        GameState state = new GameState(1, 40L, false);
        GameState.PlayerState attacker = state.getHuman();
        GameState.PlayerState defender = state.getPlayerState(1);
        for (GameState.PlayerState player : state.getPlayers()) {
            player.religion = 11;
        }
        int originalCityPopulation = defender.getCity(0).populationMillions;
        defender.getCity(0).populationMillions = 91;
        defender.getCity(1).populationMillions += originalCityPopulation - 91;
        defender.populationMillions = 450;
        assertEquals(3, state.getPropagandaTransferEstimate(defender.id, 0));

        state.selectAction(GameState.Action.PROPAGANDA);
        assertTrue(state.configurePropaganda(defender.id, 0));
        assertTrue(state.acceptSelectedAction());
        state.selectAction(GameState.Action.ATTACK);
        assertTrue(state.configureAttack(defender.id, 0, WeaponId.SOLDIER1));
        assertTrue(state.acceptSelectedAction());
        state.confirmTurn();

        // Source Battle.createBattleScriptVars groups propaganda callbacks
        // before battle callbacks, independently of the queued action slots.
        assertEquals(3, state.getLastTurnPropagandaEvents().get(0).transferredMillions);
        int battleCasualties = state.getLastTurnCombatEvents().get(0).casualtiesMillions;
        assertTrue(battleCasualties >= 2 && battleCasualties <= 4);
        assertEquals(91 - battleCasualties - 3, defender.getCity(0).populationMillions);
        assertEquals(450 - battleCasualties - 3, defender.populationMillions);
        assertEquals("a three million transfer rounds to one in each of five cities",
                455, attacker.populationMillions);
    }

    @Test
    public void laterActionStillResolvesWhenEarlierAttackWillEliminateTargetCity() {
        GameState state = new GameState(1, 39L, false);
        GameState.PlayerState defender = state.getPlayerState(1);
        for (GameState.PlayerState player : state.getPlayers()) {
            player.religion = 11;
        }
        for (CityState city : defender.getCities()) {
            city.populationMillions = 0;
        }
        defender.getCity(0).populationMillions = 1;
        defender.populationMillions = 1;

        state.selectAction(GameState.Action.ATTACK);
        assertTrue(state.configureAttack(defender.id, 0, WeaponId.SOLDIER1));
        assertTrue(state.acceptSelectedAction());
        state.selectAction(GameState.Action.PROPAGANDA);
        assertTrue(state.configurePropaganda(defender.id, 0));
        assertTrue(state.acceptSelectedAction());
        state.confirmTurn();

        assertFalse(defender.alive);
        assertEquals(0, defender.populationMillions);
        assertEquals("The one-million city uses its source size-one ruin frame.",
                10, defender.getCity(0).getArtworkFrame());
        assertEquals(1, state.getLastTurnPropagandaEvents().size());
        assertEquals(0, state.getLastTurnPropagandaEvents().get(0).transferredMillions);
        assertTrue(propagandaMessages(state, 0).isEmpty());
        assertTrue(propagandaMessages(state, defender.id).isEmpty());
    }

    @Test
    public void propagandaDamagesMutualRegardAndMovesThirdPartyRegardFractionally() {
        boolean sawFractionalReaction = false;
        for (long seed = 0; seed < 30; seed++) {
            GameState state = new GameState(0, seed, false);
            GameState.PlayerState human = state.getHuman();
            GameState.PlayerState defender = state.getPlayerState(1);
            GameState.PlayerState observer = state.getPlayerState(2);
            setRegard(human, defender.id, 70);
            setRegard(defender, human.id, 70);
            setRegard(observer, human.id, 80);
            setRegard(observer, defender.id, 70);
            state.selectAction(GameState.Action.PROPAGANDA);
            assertTrue(state.configurePropaganda(defender.id, 0));
            assertTrue(state.acceptSelectedAction());
            state.selectAction(GameState.Action.RESOURCES);
            assertTrue(state.acceptSelectedAction());
            state.confirmTurn();

            double regardLoss = 73 - human.getRegardTowardExact(defender.id);
            assertTrue(regardLoss >= 5 && regardLoss <= 10);
            assertEquals(73 - regardLoss,
                    defender.getRegardTowardExact(human.id), 0.000001);
            assertEquals(83 + regardLoss / 5.0d,
                    observer.getRegardTowardExact(human.id), 0.000001);
            sawFractionalReaction |= Math.abs(regardLoss / 5.0d
                    - Math.rint(regardLoss / 5.0d)) > 0.000001;
        }
        assertTrue("source propaganda regard reactions retain fractional values",
                sawFractionalReaction);
    }

    @Test
    public void propagandaHonorsReligionCapAndRejectsInvalidTargets() {
        GameState state = new GameState(1, 19L);
        GameState.PlayerState attacker = state.getHuman();
        GameState.PlayerState defender = state.getPlayers()[1];
        attacker.religion = 11;
        defender.religion = 100;
        CityState targetCity = defender.getCity(0);
        int targetBefore = targetCity.populationMillions;
        int transfer = state.getPropagandaTransferEstimate(1, 0);
        assertEquals(Math.round(Math.round(targetBefore * 5f / 100f) / 2f), transfer);

        state.selectAction(GameState.Action.PROPAGANDA);
        assertFalse(state.configurePropaganda(0, 0));
        assertFalse(state.configurePropaganda(1, 5));
        assertTrue(state.configurePropaganda(1, 0));
        assertTrue(state.acceptSelectedAction());
        state.selectAction(GameState.Action.RESOURCES);
        assertTrue(state.acceptSelectedAction());
        state.confirmTurn();
        assertEquals(targetBefore - transfer, targetCity.populationMillions);
        assertEquals(450 - transfer, defender.populationMillions);
    }

    @Test
    public void propagandaUsesStrictPopulationThresholdsAndHumanReligionCap() {
        GameState state = new GameState(1, 7L);
        GameState.PlayerState attacker = state.getHuman();
        GameState.PlayerState defender = state.getPlayers()[1];
        CityState city = defender.getCity(0);
        city.populationMillions = 64;
        attacker.religion = 80;
        defender.religion = 60;
        defender.populationMillions = 450;

        int[] populationDifferences = {20, 21, 40, 41, 80, 81};
        int[] expectedTransfers = {7, 6, 6, 6, 6, 5};
        for (int i = 0; i < populationDifferences.length; i++) {
            attacker.populationMillions = 450 + populationDifferences[i];
            assertEquals(expectedTransfers[i], state.getPropagandaTransferEstimate(1, 0));
        }

        attacker.populationMillions = 450;
        attacker.religion = 100;
        defender.religion = 0;
        assertEquals(7, state.getPropagandaTransferEstimate(1, 0));

        attacker.religion = 99;
        defender.religion = 100;
        assertEquals(2, state.getPropagandaTransferEstimate(1, 0));
    }

    @Test
    public void eliminatingTheLastCityMarksOpponentDefeated() {
        GameState state = new GameState(1, 5L);
        GameState.PlayerState opponent = state.getPlayers()[1];
        for (CityState city : opponent.getCities()) {
            city.populationMillions = 0;
        }
        opponent.getCity(0).populationMillions = 1;
        opponent.populationMillions = 1;
        state.selectAction(GameState.Action.ATTACK);
        assertTrue(state.configureAttack(1, 0, WeaponId.SOLDIER1));
        assertTrue(state.acceptSelectedAction());
        state.selectAction(GameState.Action.RESOURCES);
        assertTrue(state.acceptSelectedAction());
        state.confirmTurn();

        assertEquals(0, opponent.populationMillions);
        assertFalse(opponent.alive);
    }

    @Test
    public void turnEndEliminatesZeroPopulationNationWithoutCombat() {
        GameState state = new GameState(1, 7L, false);
        GameState.PlayerState opponent = state.getPlayerState(1);
        for (CityState city : opponent.getCities()) {
            city.populationMillions = 0;
        }
        opponent.populationMillions = 0;
        assertTrue(opponent.alive);
        assertEquals(GameState.MatchStatus.ONGOING, state.getMatchStatus());

        state.selectAction(GameState.Action.RESOURCES);
        assertTrue(state.acceptSelectedAction());
        state.selectAction(GameState.Action.MASS_MEDIA);
        assertTrue(state.acceptSelectedAction());
        state.confirmTurn();

        assertFalse(opponent.alive);
        assertEquals(0, opponent.populationMillions);
        assertEquals(GameState.MatchStatus.ONGOING, state.getMatchStatus());
        assertTrue("Zero-population cleanup is not a combat outcome",
                state.getLastTurnCombatEvents().isEmpty());
        for (CityState city : opponent.getCities()) {
            assertEquals(0, city.populationMillions);
        }
        assertTrue(state.getMessages(1).isEmpty());
    }

    @Test
    public void matchEndsInVictoryAfterEveryRivalIsEliminated() {
        GameState state = new GameState(1, 8L);
        for (int playerId = 1; playerId < 5; playerId++) {
            GameState.PlayerState opponent = state.getPlayers()[playerId];
            for (CityState city : opponent.getCities()) {
                city.populationMillions = 0;
            }
            opponent.populationMillions = 0;
        }
        state.selectAction(GameState.Action.RESOURCES);
        assertTrue(state.acceptSelectedAction());
        state.selectAction(GameState.Action.MASS_MEDIA);
        assertTrue(state.acceptSelectedAction());
        state.confirmTurn();

        assertEquals(GameState.MatchStatus.VICTORY, state.getMatchStatus());
    }

    @Test
    public void matchEndsInDefeatWhenHumanPopulationReachesZero() {
        GameState state = new GameState(1, 12L);
        for (CityState city : state.getHuman().getCities()) {
            city.populationMillions = 0;
        }
        state.selectAction(GameState.Action.RESOURCES);
        assertTrue(state.acceptSelectedAction());
        state.selectAction(GameState.Action.MASS_MEDIA);
        assertTrue(state.acceptSelectedAction());
        state.confirmTurn();

        assertFalse(state.getHuman().alive);
        assertEquals(GameState.MatchStatus.DEFEAT, state.getMatchStatus());
    }

    @Test
    public void diplomacyOptionsMatchReferenceTableAndReserveOfferFunds() {
        GameState state = new GameState(1, 4L);
        assertEquals(65, state.getHuman().getRegardToward(1));
        assertEquals("offer", state.getDiplomacyOptionType(0));
        assertEquals(10, state.getDiplomacyOptionAmount(0));
        assertEquals(3, state.getDiplomacyOptionDuration(0));
        assertEquals("offer", state.getDiplomacyOptionType(1));
        assertEquals(50, state.getDiplomacyOptionAmount(1));
        assertEquals(6, state.getDiplomacyOptionDuration(1));
        assertEquals("offer", state.getDiplomacyOptionType(2));
        assertEquals(90, state.getDiplomacyOptionAmount(2));
        assertEquals(10, state.getDiplomacyOptionDuration(2));
        assertEquals("demand", state.getDiplomacyOptionType(3));

        state.selectAction(GameState.Action.DIPLOMACY);
        state.cycleDiplomacyOption(1);
        assertEquals(1, state.getSelectedDiplomacyOption());
        assertTrue(state.canAcceptDiplomacy());
        assertTrue(state.acceptSelectedAction());
        assertEquals(15, state.getTurnMoneyMillions());
        state.removeQueuedAction(0);
        assertEquals(65, state.getTurnMoneyMillions());

        state.selectAction(GameState.Action.DIPLOMACY);
        state.cycleDiplomacyOption(1);
        state.cycleDiplomacyOption(1);
        assertEquals(2, state.getSelectedDiplomacyOption());
        assertFalse(state.canAcceptDiplomacy());
    }

    @Test
    public void humanDefeatSkipsTheCeasefireResultCountdown() {
        GameState state = new GameState(1, 211L, false);
        setCeasefireTurns(state.getHuman(), 1, 1);
        setCeasefireTurns(state.getPlayerState(1), 0, 1);
        for (CityState city : state.getHuman().getCities()) {
            city.populationMillions = 0;
        }
        state.getHuman().populationMillions = 0;

        completeTurnWithResourcesAndMedia(state);

        assertEquals(GameState.MatchStatus.DEFEAT, state.getMatchStatus());
        assertEquals(1, state.getHuman().getCeasefireTurnsWith(1));
        assertEquals(1, state.getPlayerState(1).getCeasefireTurnsWith(0));
        assertTrue(state.getHuman().hasCeasefireWith(1));
    }

    @Test
    public void ceasefireRemainsActiveAtZeroUntilTheFollowingResultUpdate() {
        GameState state = new GameState(1, 551L, false);
        setCeasefireTurns(state.getHuman(), 1, 1);
        setCeasefireTurns(state.getPlayerState(1), 0, 1);

        completeTurnWithResourcesAndMedia(state);
        assertEquals(0, state.getHuman().getCeasefireTurnsWith(1));
        assertTrue("source _status stays true when _turnsLeft is decremented to zero",
                state.getHuman().hasCeasefireWith(1));
        assertTrue(state.getPlayerState(1).hasCeasefireWith(0));
        state.selectAction(GameState.Action.ATTACK);
        assertFalse(state.configureAttack(1, 0, WeaponId.SOLDIER1));
        assertFalse(state.submitDiplomacyProposal(0, 1, 0));

        completeTurnWithResourcesAndMedia(state);
        assertEquals(0, state.getHuman().getCeasefireTurnsWith(1));
        assertFalse(state.getHuman().hasCeasefireWith(1));
        assertFalse(state.getPlayerState(1).hasCeasefireWith(0));
    }

    @Test
    public void diplomacyOfferIsResolvedByAiAndCreatesTimedSymmetricCeasefire() {
        GameState state = new GameState(1, 18L, false);
        int opponentRegardBeforeOffer = state.getPlayerState(1).getRegardToward(0);
        state.selectAction(GameState.Action.DIPLOMACY);
        assertTrue(state.acceptSelectedAction());
        assertEquals(55, state.getTurnMoneyMillions());
        state.selectAction(GameState.Action.RESOURCES);
        assertTrue(state.acceptSelectedAction());
        state.confirmTurn();

        assertEquals(96, state.getHuman().moneyMillions);
        assertEquals(65, state.getPlayerState(1).moneyMillions);
        assertEquals(67, state.getHuman().getRegardToward(1));
        assertEquals("the offer remains pending until next-turn response; relation drift is +2",
                opponentRegardBeforeOffer + 2,
                state.getPlayerState(1).getRegardToward(0));
        assertEquals(0, state.getPendingDiplomacyProposal(1).proposerId);

        completeTurnWithResourcesAndMedia(state);
        assertEquals(75, state.getPlayerState(1).moneyMillions);
        assertEquals(2, state.getHuman().getCeasefireTurnsWith(1));
        assertEquals(2, state.getPlayerState(1).getCeasefireTurnsWith(0));

        state.selectAction(GameState.Action.ATTACK);
        assertFalse(state.configureAttack(1, 0, WeaponId.SOLDIER1));
        assertTrue(state.configureAttack(1, 0, WeaponId.SPY1));
        assertTrue(state.canAcceptAttack());

        completeTurnWithResourcesAndMedia(state);
        assertEquals(1, state.getHuman().getCeasefireTurnsWith(1));
        completeTurnWithResourcesAndMedia(state);
        assertEquals(0, state.getHuman().getCeasefireTurnsWith(1));
        assertTrue(state.getHuman().hasCeasefireWith(1));
        completeTurnWithResourcesAndMedia(state);
        assertFalse(state.getHuman().hasCeasefireWith(1));
    }

    @Test
    public void diplomacyRegardDriftAddsDifficultyBonusOnlyToAiRivalRelations() {
        for (int difficulty = 0; difficulty <= 2; difficulty++) {
            GameState state = new GameState(difficulty, 50L + difficulty, false);
            GameState.PlayerState ai = state.getPlayerState(1);
            setRegard(ai, 0, 70);
            setRegard(ai, 2, 70);

            completeTurnWithResourcesAndMedia(state);

            int baseDrift = difficulty == 0 ? 3 : difficulty == 1 ? 2 : 1;
            assertEquals(70 + baseDrift, ai.getRegardToward(0));
            assertEquals("the source applies the rival bonus once per regard entry",
                    70 + baseDrift + difficulty * state.getPlayers().length,
                    ai.getRegardToward(2));
        }
    }

    @Test
    public void diplomacyDriftSkipsDeadActorsButUpdatesRelationsTowardThem() {
        GameState state = new GameState(1, 52L, false);
        GameState.PlayerState eliminated = state.getPlayerState(4);
        eliminated.alive = false;
        setRegard(eliminated, 0, 70);
        setRegard(state.getHuman(), eliminated.id, 70);

        completeTurnWithResourcesAndMedia(state);

        assertEquals(70, eliminated.getRegardToward(0));
        assertEquals(72, state.getHuman().getRegardToward(eliminated.id));
    }

    @Test
    public void rejectedDiplomacyOfferRefundsItsFullCost() {
        GameState state = new GameState(1, 13L);
        GameState.PlayerState opponent = state.getPlayerState(1);
        for (int playerId = 2; playerId < state.getPlayers().length; playerId++) {
            state.getPlayerState(playerId).alive = false;
        }
        opponent.moneyMillions = 200;
        opponent.turnMoneyMillions = 200;
        setRegard(opponent, 0, 0);

        state.selectAction(GameState.Action.DIPLOMACY);
        assertTrue(state.acceptSelectedAction());
        state.selectAction(GameState.Action.RESOURCES);
        assertTrue(state.acceptSelectedAction());
        state.confirmTurn();
        int afterOfferAndIncome = state.getHuman().moneyMillions;
        assertEquals(65 - 10 + 41, afterOfferAndIncome);

        completeTurnWithResourcesAndMedia(state);
        assertEquals(afterOfferAndIncome + 10 + 41, state.getHuman().moneyMillions);
        assertFalse(state.getHuman().hasCeasefireWith(1));
        assertTrue(state.getMessages(0).contains("Diplomacy was rejected."));
        assertFalse(state.getMessages(1).contains("Diplomacy was rejected."));
    }

    @Test
    public void diplomacyDemandUsesAiAcceptanceRulesAndTransfersMoney() {
        GameState state = new GameState(1, 20L, false);
        GameState.PlayerState human = state.getHuman();
        GameState.PlayerState opponent = state.getPlayerState(1);
        human.moneyMillions = 1000;
        human.turnMoneyMillions = 1000;
        human.populationMillions = 500;
        opponent.moneyMillions = 10;
        opponent.turnMoneyMillions = 10;
        opponent.populationMillions = 400;

        state.selectAction(GameState.Action.DIPLOMACY);
        for (int i = 0; i < 3; i++) {
            state.cycleDiplomacyOption(1);
        }
        assertEquals(3, state.getSelectedDiplomacyOption());
        assertTrue(state.acceptSelectedAction());
        state.selectAction(GameState.Action.MASS_MEDIA);
        assertTrue(state.acceptSelectedAction());
        state.confirmTurn();

        completeTurnWithResourcesAndMedia(state);
        assertEquals(1051, human.moneyMillions);
        assertEquals(0, opponent.moneyMillions);
        assertTrue(human.hasCeasefireWith(1));
    }

    @Test
    public void incomingAiDemandsSpendTheRecipientBudgetInReverseArrivalOrder() {
        GameState state = new GameState(1, 21L, false);
        GameState.PlayerState receiver = state.getPlayerState(1);
        GameState.PlayerState firstProposer = state.getPlayerState(3);
        GameState.PlayerState secondProposer = state.getPlayerState(2);
        receiver.moneyMillions = 10;
        receiver.turnMoneyMillions = 10;
        receiver.populationMillions = 100;
        firstProposer.moneyMillions = 1_000;
        firstProposer.populationMillions = 500;
        secondProposer.moneyMillions = 1_000;
        secondProposer.populationMillions = 500;

        // Executed generated Model.doTurn with this fixture: pending is ASArray,
        // keys are ["1", "0"], and accepted/rejected leaders are [2]/[3].
        // Both demands qualify on score; only the last arrival fits the budget.
        assertTrue(state.submitDiplomacyProposal(firstProposer.id, receiver.id, 3));
        assertTrue(state.submitDiplomacyProposal(secondProposer.id, receiver.id, 3));
        setRegard(receiver, firstProposer.id, 80);
        setRegard(receiver, secondProposer.id, 80);

        completeTurnWithResourcesAndMedia(state);

        assertFalse(receiver.hasCeasefireWith(firstProposer.id));
        assertTrue(receiver.hasCeasefireWith(secondProposer.id));
        assertEquals(0, receiver.moneyMillions);
        assertEquals(1_000, firstProposer.moneyMillions);
        assertEquals(1_010, secondProposer.moneyMillions);
    }

    @Test
    public void threeIncomingAiDemandsReserveFundsInReverseArrivalOrder()
            throws ReflectiveOperationException {
        GameState state = new GameState(1, 23L, false);
        GameState.PlayerState receiver = state.getPlayerState(1);
        receiver.moneyMillions = 20;
        receiver.turnMoneyMillions = 20;
        receiver.populationMillions = 100;
        for (int proposerId : new int[]{2, 3, 4}) {
            GameState.PlayerState proposer = state.getPlayerState(proposerId);
            proposer.moneyMillions = 1_000;
            proposer.populationMillions = 500;
            assertTrue(state.submitDiplomacyProposal(proposerId, receiver.id, 3));
            setRegard(receiver, proposerId, 80);
        }

        List<String> feedback = DiplomacyFeedbackTrace.observe(state, 1, 2, 3, 4);
        completeTurnWithResourcesAndMedia(state);

        assertFalse(receiver.hasCeasefireWith(2));
        assertTrue(receiver.hasCeasefireWith(3));
        assertTrue(receiver.hasCeasefireWith(4));
        assertEquals(0, receiver.moneyMillions);
        assertEquals(1_000, state.getPlayerState(2).moneyMillions);
        assertEquals(1_010, state.getPlayerState(3).moneyMillions);
        assertEquals(1_010, state.getPlayerState(4).moneyMillions);
        // Executed Presenter.updatePlayerVars_2 applies this fixture as
        // rejected 2, accepted 4, accepted 3 after the source's two reversals.
        assertEquals(List.of("2: Diplomacy was rejected.",
                        "4: Diplomacy was accepted. $ 10.000.000 was added to you bank account.",
                        "3: Diplomacy was accepted. $ 10.000.000 was added to you bank account."),
                feedback);
    }

    @Test
    public void humanDiplomacyQueuePresentsProposalsInArrivalOrder() {
        GameState state = new GameState(1, 22L, false);

        assertTrue(state.submitDiplomacyProposal(3, 0, 0));
        assertTrue(state.submitDiplomacyProposal(2, 0, 0));
        assertEquals(3, state.getPendingHumanDiplomacyProposal().proposerId);

        assertTrue(state.respondToDiplomacyProposal(false));

        assertEquals(2, state.getPendingHumanDiplomacyProposal().proposerId);
    }

    @Test
    public void aiDiplomacyOfferRequiresStrictlyMoreAcceptanceThanRejectionAtRegardBoundary() {
        for (int regard : new int[]{50, 51}) {
            GameState state = new GameState(1, 10_000L + regard, false);
            GameState.PlayerState human = state.getHuman();
            GameState.PlayerState receiver = state.getPlayerState(1);
            for (int playerId = 2; playerId < state.getPlayers().length; playerId++) {
                state.getPlayerState(playerId).alive = false;
            }
            human.moneyMillions = 20;
            human.turnMoneyMillions = 20;
            human.populationMillions = 100;
            receiver.moneyMillions = 1_000;
            receiver.turnMoneyMillions = 1_000;
            receiver.populationMillions = 1_000;
            setRegard(human, receiver.id, regard);
            setRegard(receiver, human.id, regard);

            assertTrue(state.submitDiplomacyProposal(human.id, receiver.id, 0));
            completeTurnWithResourcesAndMedia(state);

            assertEquals("regard 50 is an acceptance tie and the source uses strict >",
                    regard > 50, human.hasCeasefireWith(receiver.id));
        }
    }

    @Test
    public void humanCanRespondToAiOfferAndDemandProposals() {
        GameState offerState = new GameState(1, 6L, false);
        GameState offerControl = new GameState(1, 6L, false);
        assertTrue(offerState.submitDiplomacyProposal(1, 0, 0));
        assertTrue(offerControl.submitDiplomacyProposal(1, 0, 0));
        assertEquals(55, offerState.getPlayerState(1).moneyMillions);
        assertTrue(offerState.respondToDiplomacyProposal(true));
        assertEquals(65, offerState.getHuman().moneyMillions);
        assertEquals(55, offerState.getPlayerState(1).moneyMillions);
        assertEquals(null, offerState.getPendingHumanDiplomacyProposal());
        assertFalse(offerState.getHuman().hasCeasefireWith(1));
        completeTurnWithResourcesAndMedia(offerState);
        completeTurnWithResourcesAndMedia(offerControl);
        assertEquals(offerControl.getHuman().moneyMillions + 10,
                offerState.getHuman().moneyMillions);
        // Source applies the answer in updatePlayerVars_2 and ticks the new
        // ceasefire once at the end of that same confirmed turn.
        assertEquals(2, offerState.getHuman().getCeasefireTurnsWith(1));

        GameState demandState = new GameState(1, 6L, false);
        GameState demandControl = new GameState(1, 6L, false);
        assertTrue(demandState.submitDiplomacyProposal(1, 0, 3));
        assertTrue(demandControl.submitDiplomacyProposal(1, 0, 3));
        int originalTurnMoney = demandState.getTurnMoneyMillions();
        assertTrue(demandState.respondToDiplomacyProposal(true));
        assertEquals(65, demandState.getHuman().moneyMillions);
        assertEquals(originalTurnMoney - 10, demandState.getTurnMoneyMillions());
        assertEquals(65, demandState.getPlayerState(1).moneyMillions);
        assertEquals(null, demandState.getPendingHumanDiplomacyProposal());
        completeTurnWithResourcesAndMedia(demandState);
        completeTurnWithResourcesAndMedia(demandControl);
        assertEquals(demandControl.getHuman().moneyMillions - 10,
                demandState.getHuman().moneyMillions);
        assertEquals(demandControl.getPlayerState(1).moneyMillions + 10,
                demandState.getPlayerState(1).moneyMillions);
        assertTrue(demandState.getPlayerState(1).hasCeasefireWith(0));
    }

    @Test
    public void diplomacyProposalCooldownBelongsToProposerAndTicksAtTurnStart() {
        GameState state = new GameState(1, 501L, false);
        assertTrue(state.submitDiplomacyProposal(1, 0, 5));
        assertTrue(state.respondToDiplomacyProposal(false));
        assertFalse("the AI proposer cannot immediately resend",
                state.submitDiplomacyProposal(1, 0, 5));

        completeTurnWithResourcesAndMedia(state);

        assertFalse("one start-of-turn tick leaves the cooldown active",
                state.submitDiplomacyProposal(1, 0, 5));

        completeTurnWithResourcesAndMedia(state);

        assertTrue("the proposer can resend after two source turn-start ticks",
                state.submitDiplomacyProposal(1, 0, 5));
    }

    @Test
    public void aiPlanningReadsSpyReadinessCooldownAndRegardBeforeTurnResultUpkeep() {
        PlanningSnapshotRandom random = new PlanningSnapshotRandom();
        GameState state = stateBeforeAiPlanning(random);
        random.captureOnDraw(state, 1);

        state.confirmTurn();

        assertTrue("AI planning should consume a random draw", random.captured);
        assertEquals(0, random.spyReadinessAtPlanning);
        assertEquals(2, random.diplomacyCooldownAtPlanning);
        assertEquals(20.0d, random.regardAtPlanning, 0.0d);
    }

    @Test
    public void aiPlanningUsesReligionBeforeTurnResultDecay() {
        PlanningSnapshotRandom random = new PlanningSnapshotRandom();
        GameState state = stateBeforeAiPlanning(random);
        state.getPlayerState(1).religion = 12;
        random.captureOnDraw(state, 2);

        state.confirmTurn();

        assertTrue("AI planning should consume at least two random draws", random.captured);
        assertEquals(12, random.religionAtPlanning);
    }

    @Test
    public void upkeepRetargetsBeforeReligionDrawAndSkipsEliminatedPlayers() {
        TurnUpkeepSequenceRandom random = new TurnUpkeepSequenceRandom();
        GameState state = new GameState(1, random, false);
        GameState.PlayerState ai = state.getPlayerState(1);
        GameState.PlayerState eliminated = state.getPlayerState(2);
        setEnemyPriorities(ai, 2, 3);
        ai.religion = 12;
        eliminated.alive = false;
        eliminated.religion = 20;
        setDiplomacyCooldown(eliminated, 0, 2);
        for (int playerId : new int[]{0, 3, 4}) {
            state.getPlayerState(playerId).religion = 0;
        }
        random.script(0, 5);
        completeTurnWithResourcesAndMedia(state);

        assertNotEquals("the dead primary enemy should be reassigned during upkeep",
                2, ai.getPrimaryEnemyId());
        assertEquals("the target-selection draw precedes AI religion decay", 2,
                ai.religion);
        assertEquals("eliminated nations are absent from source turn upkeep", 20,
                eliminated.religion);
        assertEquals("dead-player offer cooldowns do not tick", 2,
                eliminated.getDiplomacyOfferedLastTurn(0));
    }

    @Test
    public void sourceTurnUsesReverseUpkeepAndConsumesBattleTimerDrawsBeforeResults() {
        TurnUpkeepSequenceRandom random = new TurnUpkeepSequenceRandom();
        GameState state = new GameState(1, random, false);
        for (GameState.PlayerState player : state.getPlayers()) {
            player.religion = 60;
        }
        // Source active-player iteration decays p4..p1 first. The human then
        // initializes its unset primary/secondary target slots before decay.
        random.script(0, 1, 2, 3, 1, 2, 4);

        completeTurnWithResourcesAndMedia(state);

        assertEquals(55, state.getPlayerState(4).religion);
        assertEquals(54, state.getPlayerState(3).religion);
        assertEquals(53, state.getPlayerState(2).religion);
        assertEquals(52, state.getPlayerState(1).religion);
        List<Integer> expectedBounds = new ArrayList<>();
        Collections.addAll(expectedBounds, 6, 6, 6, 6, 4, 3, 6);
        for (int timerIndex = 0; timerIndex < 15; timerIndex++) {
            expectedBounds.add(11);
        }
        expectedBounds.add(51);
        expectedBounds.add(51);
        assertEquals(expectedBounds, random.bounds);
    }

    @Test
    public void targetEliminatedDuringResultPassIsRetargetedOnNextUpkeep() {
        GameState state = new GameState(1, 54L, false);
        GameState.PlayerState ai = state.getPlayerState(1);
        GameState.PlayerState target = state.getPlayerState(2);
        setEnemyPriorities(ai, 2, 3);
        for (int cityIndex = 0; cityIndex < target.getCities().size(); cityIndex++) {
            target.getCity(cityIndex).populationMillions = 0;
        }

        completeTurnWithResourcesAndMedia(state);

        assertFalse(target.alive);
        assertEquals("source upkeep retargets before this turn's elimination is applied",
                2, ai.getPrimaryEnemyId());

        completeTurnWithResourcesAndMedia(state);

        assertNotEquals("the eliminated target is reassigned at the next source upkeep",
                2, ai.getPrimaryEnemyId());
    }

    @Test
    public void acceptedAiOfferSettlesAfterTheRecipientPlansItsTurn() {
        GameSetup setup = new GameSetup();
        assertTrue(setup.toggleOpponent(3));
        boolean exercisedProduction = false;
        for (long seed = 0; seed < 24; seed++) {
            GameState withoutOffer = new GameState(setup, seed);
            GameState withOffer = new GameState(setup, seed);
            GameState.PlayerState baselineAi = withoutOffer.getPlayerState(1);
            GameState.PlayerState offerAi = withOffer.getPlayerState(1);
            for (GameState.WeaponState weapon : baselineAi.getWeapons().values()) {
                weapon.inStock = 0;
            }
            for (GameState.WeaponState weapon : offerAi.getWeapons().values()) {
                weapon.inStock = 0;
            }

            withoutOffer.getHuman().moneyMillions = 110;
            withoutOffer.getHuman().turnMoneyMillions = 110;
            withOffer.getHuman().moneyMillions = 200;
            assertTrue(withOffer.submitDiplomacyProposal(0, 1, 2));
            withOffer.getHuman().turnMoneyMillions = 110;
            setRegard(baselineAi, 0, 70);
            setRegard(withoutOffer.getHuman(), 1, 70);
            setRegard(offerAi, 0, 70);
            setRegard(withOffer.getHuman(), 1, 70);

            completeTurnWithResourcesAndMedia(withoutOffer);
            completeTurnWithResourcesAndMedia(withOffer);

            assertEquals("accepted offer should not influence turn plan at seed " + seed,
                    baselineAi.getLastTurnActions(), offerAi.getLastTurnActions());
            assertEquals("the offer should be accepted at seed " + seed,
                    withoutOffer.getHuman().moneyMillions,
                    withOffer.getHuman().moneyMillions);
            exercisedProduction |= baselineAi.getLastTurnActions()
                    .contains(GameState.Action.PRODUCTION);
            for (WeaponId weaponName : baselineAi.getWeapons().keySet()) {
                assertEquals("planned production should use pre-offer funds at seed " + seed
                                + " for " + weaponName,
                        baselineAi.getWeaponStockByName(weaponName),
                        offerAi.getWeaponStockByName(weaponName));
            }
        }
        assertTrue("the scenario should exercise an AI production plan",
                exercisedProduction);
    }

    private static void completeTurnWithResourcesAndMedia(GameState state) {
        state.selectAction(GameState.Action.RESOURCES);
        assertTrue(state.acceptSelectedAction());
        state.selectAction(GameState.Action.MASS_MEDIA);
        assertTrue(state.acceptSelectedAction());
        state.confirmTurn();
    }

    private static GameState stateBeforeAiPlanning(PlanningSnapshotRandom random) {
        GameState state = new GameState(1, random);
        for (GameState.PlayerState player : state.getPlayers()) {
            player.religion = 0;
        }
        GameState.PlayerState ai = state.getPlayerState(1);
        ai.spyReadiness = 0;
        assertTrue(state.submitDiplomacyProposal(ai.id, 0, 0));
        setRegard(ai, 0, 20);
        state.selectAction(GameState.Action.RESOURCES);
        assertTrue(state.acceptSelectedAction());
        state.selectAction(GameState.Action.MASS_MEDIA);
        assertTrue(state.acceptSelectedAction());
        return state;
    }

    private static final class PlanningSnapshotRandom extends Random {
        private GameState state;
        private int targetDraw;
        private int drawCount;
        private boolean captured;
        private int spyReadinessAtPlanning;
        private int diplomacyCooldownAtPlanning;
        private double regardAtPlanning;
        private int religionAtPlanning;

        void captureOnDraw(GameState state, int targetDraw) {
            this.state = state;
            this.targetDraw = targetDraw;
            this.drawCount = 0;
        }

        @Override
        public int nextInt(int bound) {
            if (bound <= 0) {
                throw new IllegalArgumentException("bound must be positive");
            }
            drawCount++;
            if (!captured && drawCount == targetDraw) {
                GameState.PlayerState ai = state.getPlayerState(1);
                spyReadinessAtPlanning = ai.spyReadiness;
                diplomacyCooldownAtPlanning = ai.getDiplomacyOfferedLastTurn(0);
                regardAtPlanning = ai.getRegardTowardExact(0);
                religionAtPlanning = ai.religion;
                captured = true;
            }
            return 0;
        }
    }

    private static void setRegard(GameState.PlayerState player, int opponentId, int value) {
        setRegard(player, opponentId, (double) value);
    }

    private static void setRegard(GameState.PlayerState player, int opponentId, double value) {
        try {
            java.lang.reflect.Field field = GameState.PlayerState.class
                    .getDeclaredField("regardToward");
            field.setAccessible(true);
            ((double[]) field.get(player))[opponentId] = value;
        } catch (ReflectiveOperationException exception) {
            throw new AssertionError(exception);
        }
    }

    private static void setCeasefireTurns(GameState.PlayerState player, int opponentId,
                                          int turns) {
        try {
            java.lang.reflect.Field field = GameState.PlayerState.class
                    .getDeclaredField("ceasefireTurns");
            field.setAccessible(true);
            ((int[]) field.get(player))[opponentId] = turns;
        } catch (ReflectiveOperationException exception) {
            throw new AssertionError(exception);
        }
    }

    private static void setEnemyPriorities(GameState.PlayerState player, int primary,
                                           int secondary) {
        try {
            java.lang.reflect.Field primaryField = GameState.PlayerState.class
                    .getDeclaredField("primaryEnemyId");
            java.lang.reflect.Field secondaryField = GameState.PlayerState.class
                    .getDeclaredField("secondaryEnemyId");
            primaryField.setAccessible(true);
            secondaryField.setAccessible(true);
            primaryField.setInt(player, primary);
            secondaryField.setInt(player, secondary);
        } catch (ReflectiveOperationException exception) {
            throw new AssertionError(exception);
        }
    }

    private static void setDiplomacyCooldown(GameState.PlayerState player, int opponentId,
                                              int turns) {
        try {
            java.lang.reflect.Field field = GameState.PlayerState.class
                    .getDeclaredField("diplomacyOfferedLastTurn");
            field.setAccessible(true);
            ((int[]) field.get(player))[opponentId] = turns;
        } catch (ReflectiveOperationException exception) {
            throw new AssertionError(exception);
        }
    }

    private static void setSpecialPerson(GameState.PlayerState player, boolean specialPerson) {
        try {
            java.lang.reflect.Field field = GameState.PlayerState.class
                    .getDeclaredField("specialPerson");
            field.setAccessible(true);
            field.setBoolean(player, specialPerson);
        } catch (ReflectiveOperationException exception) {
            throw new AssertionError(exception);
        }
    }

    private static final class FixedIndexRandom extends Random {
        private final int value;

        FixedIndexRandom(int value) {
            this.value = value;
        }

        @Override
        public int nextInt(int bound) {
            return value % bound;
        }
    }
    @Test
    public void everyPortedActionCanBeSelectedForThePlayerTurn() {
        GameState state = new GameState(1);
        for (GameState.Action action : GameState.Action.values()) {
            state.selectAction(action);
            assertEquals(action, state.getSelectedAction());
            state.cancelSelection();
        }
    }

    @Test
    public void cancellingCurrentSelectionPreservesAcceptedAction() {
        GameState state = new GameState(1);
        state.selectAction(GameState.Action.RESOURCES);
        assertEquals(true, state.acceptSelectedAction());
        state.selectAction(GameState.Action.MASS_MEDIA);

        state.cancelSelection();

        assertNull(state.getSelectedAction());
        assertEquals(1, state.getQueuedActionCount());
        assertEquals(GameState.Action.RESOURCES, state.getQueuedAction(0));
    }

    @Test
    public void cancellingAttackRestoresSourceTargetWeaponAndSpySelections() {
        GameState state = new GameState(1, 992L, false);
        GameState.PlayerState human = state.getHuman();
        for (GameState.WeaponState weapon : human.getWeapons().values()) {
            if (weapon.definition.id.isSoldier()
                    || weapon.definition.id.isSpy()) {
                weapon.active = true;
                weapon.inStock = 1;
            }
        }
        human.spyReadiness = 100;

        assertTrue(state.selectBattlefieldCity(2, 3));
        state.selectAction(GameState.Action.ATTACK);
        WeaponId expectedDefaultWeapon = state.getAvailableAttackWeapons().get(0);
        WeaponId spyWeapon = null;
        for (WeaponId weaponName : state.getAvailableAttackWeapons()) {
            if (weaponName.isSpy() && weaponName != expectedDefaultWeapon) {
                spyWeapon = weaponName;
                break;
            }
        }
        assertTrue("the active inventory should contain a spy distinct from its default",
                spyWeapon != null);
        assertTrue(state.configureAttack(1, 4, spyWeapon));
        state.cycleSpyBuilding(1);
        assertEquals("tech", state.getSelectedSpyBuilding());
        assertEquals(1, state.getSelectedTargetPlayer());
        assertEquals(4, state.getSelectedTargetCity());

        state.cancelSelection();

        assertNull(state.getSelectedAction());
        assertEquals(2, state.getSelectedTargetPlayer());
        assertEquals(3, state.getSelectedTargetCity());
        assertEquals(expectedDefaultWeapon, state.getSelectedAttackWeapon());
        assertEquals("spyCenter", state.getSelectedSpyBuilding());
    }

    @Test
    public void cancellingPreparedShipSelectionClearsStagedPayloadReservations() {
        GameState state = new GameState(1, 207L, false);
        GameState.PlayerState human = state.getHuman();
        human.getWeapons().get(WeaponId.SHIP).active = true;
        human.getWeapons().get(WeaponId.SHIP).inStock = 1;
        human.getWeapons().get(WeaponId.WARHEAD1).inStock = 3;

        state.selectAction(GameState.Action.PREPARED_ATTACK);
        assertTrue(state.configurePreparedCarrier(WeaponId.SHIP));
        assertTrue(state.acceptSelectedAction());
        state.selectAction(GameState.Action.RESOURCES);
        assertTrue(state.acceptSelectedAction());
        state.confirmTurn();

        state.selectAction(GameState.Action.PREPARED_ATTACK);
        for (int city = 0; city < 3; city++) {
            assertTrue(state.configurePreparedShipStrike(1, city, WeaponId.WARHEAD1));
        }
        assertEquals(3, state.getSelectedShipStrikeCount());

        state.cancelSelection();

        assertEquals(0, state.getSelectedShipStrikeCount());
        assertTrue(state.getAvailablePreparedPayloads(0, WeaponId.SHIP).contains(WeaponId.WARHEAD1));
        assertFalse(state.canAcceptPreparedAttack());
    }

    @Test
    public void hardMassMediaCannotRaiseInfluenceAboveOneHundred() {
        GameState state = new GameState(2, 0L, false);
        int startingMoney = state.getHuman().moneyMillions;
        int incomePerTurn = state.getResourceIncomeMillions();
        for (int turn = 0; turn < 5; turn++) {
            state.selectAction(GameState.Action.MASS_MEDIA);
            assertEquals(true, state.acceptSelectedAction());
            state.selectAction(GameState.Action.RESOURCES);
            assertEquals(true, state.acceptSelectedAction());
            state.confirmTurn();
        }

        assertEquals(100, state.getHuman().religion);
        assertEquals(startingMoney + incomePerTurn * 5, state.getHuman().moneyMillions);
        assertEquals(5, state.getTurn());
    }

    @Test
    public void confirmingHumanActionsAppliesSourceReligionDecayToOpponents() {
        GameState state = new GameState(1, 0L, false);
        GameState.PlayerState opponent = state.getPlayers()[1];
        int opponentMoney = opponent.moneyMillions;
        int opponentReligion = opponent.religion;

        state.selectAction(GameState.Action.RESOURCES);
        state.acceptSelectedAction();
        state.selectAction(GameState.Action.MASS_MEDIA);
        state.acceptSelectedAction();
        state.confirmTurn();

        assertEquals(opponentMoney, opponent.moneyMillions);
        assertTrue(opponent.religion <= opponentReligion - 5);
        assertTrue(opponent.religion >= opponentReligion - 10);
    }

    @Test
    public void sourceDifficultyTablesInitializeHumanAndOpponent() {
        int[] humanMoney = {80, 65, 55};
        int[] humanPopulation = {500, 450, 400};
        int[] humanReligion = {80, 65, 55};
        int[] enemyMoney = {50, 65, 60};
        int[] enemyReligion = {30, 40, 60};

        for (int difficulty = 0; difficulty < 3; difficulty++) {
            GameState state = new GameState(difficulty);
            GameState.PlayerState[] players = state.getPlayers();
            assertEquals(humanMoney[difficulty], players[0].moneyMillions);
            assertEquals(humanPopulation[difficulty], players[0].populationMillions);
            assertEquals(humanReligion[difficulty], players[0].religion);
            assertEquals(enemyMoney[difficulty], players[1].moneyMillions);
            assertEquals(450, players[1].populationMillions);
            assertEquals(enemyReligion[difficulty], players[1].religion);
        }
    }

    @Test
    public void sourceDifficultySetsStartingWeaponStockByPlayerAndDifficulty() {
        for (int difficulty = 0; difficulty < 3; difficulty++) {
            GameSetup setup = new GameSetup();
            setup.setDifficulty(difficulty);
            assertTrue(setup.toggleOpponent(0));
            assertTrue(setup.toggleOpponent(1));
            GameState state = new GameState(setup, 810L + difficulty);

            for (int playerId = 0; playerId < state.getPlayers().length; playerId++) {
                GameState.PlayerState player = state.getPlayerState(playerId);
                for (WeaponCatalog.Definition weapon : WeaponCatalog.all()) {
                    int constructorStock = weapon.id == WeaponId.SPY1 ? 1
                            : weapon.productionGroup == 8 ? 2 : 0;
                    int expectedStock = player.alive ? constructorStock : 0;
                    if (player.alive && weapon.productionGroup != 8) {
                        if (difficulty == 1 && weapon.level == 1) {
                            expectedStock = 1;
                        } else if (difficulty == 2 && playerId > 0) {
                            if (weapon.level == 1) {
                                expectedStock = 2;
                            } else if (weapon.level == 2) {
                                expectedStock = 1;
                            }
                        }
                    }
                    assertEquals("difficulty " + difficulty + ", player " + playerId
                                    + ", weapon " + weapon.id.sourceId(),
                            expectedStock, player.getWeaponStockByName(weapon.id));
                }
            }
        }
    }

    @Test
    public void sourceDifficultyInitializesTechnologiesOnlyForActivePlayers() {
        String[] sourceLevelOneTechnologies = {
                "rocket1", "warhead1", "bioload1", "soldier1", "spy1",
                "plane1", "antiAir", "antiRocket"
        };
        String[] sourceLevelTwoTechnologies = {
                "rocket2", "warhead2", "bioload2", "soldier2", "spy2", "plane2"
        };
        for (int difficulty = 0; difficulty < 3; difficulty++) {
            GameSetup setup = new GameSetup();
            setup.setDifficulty(difficulty);
            assertTrue(setup.toggleOpponent(0));
            GameState state = new GameState(setup, 820L + difficulty);

            for (int playerId = 0; playerId < state.getPlayers().length; playerId++) {
                GameState.PlayerState player = state.getPlayerState(playerId);
                Set<String> expected = new LinkedHashSet<>();
                if (player.alive) {
                    int maxLevel = (difficulty == 0 && playerId == 0)
                            || (difficulty == 2 && playerId > 0) ? 2 : 1;
                    Collections.addAll(expected, sourceLevelOneTechnologies);
                    if (maxLevel == 2) {
                        Collections.addAll(expected, sourceLevelTwoTechnologies);
                    }
                }
                assertEquals("difficulty " + difficulty + ", player " + playerId,
                        new ArrayList<>(expected), new ArrayList<>(player.getInventedTechnologies()));
                for (WeaponCatalog.Definition weapon : WeaponCatalog.all()) {
                    assertEquals(weapon.technology, expected.contains(weapon.technology),
                            player.hasTechnology(weapon.id));
                    assertEquals("difficulty " + difficulty + ", player " + playerId
                                    + ", active weapon " + weapon.id.sourceId(),
                            expected.contains(weapon.technology),
                            player.getWeapons().get(weapon.id).active);
                }
            }
        }
    }

    @Test
    public void difficultyOutsideSourceTableIsRejected() {
        for (int difficulty : new int[]{-1, 3}) {
            try {
                new GameState(difficulty);
                fail("Unsupported difficulty should be rejected: " + difficulty);
            } catch (IllegalArgumentException expected) {
                assertTrue(expected.getMessage().contains("Difficulty"));
            }
        }
    }

    @Test
    public void queuedResourcesDoNotChangeFundsBeforeTurnConfirmation() {
        GameState state = new GameState(1);
        int startingFunds = state.getHuman().moneyMillions;

        state.selectAction(GameState.Action.RESOURCES);
        state.acceptSelectedAction();
        assertEquals(startingFunds, state.getHuman().moneyMillions);
        state.selectAction(GameState.Action.MASS_MEDIA);
        assertEquals(startingFunds, state.getHuman().moneyMillions);
    }

    @Test
    public void clearingTurnActionsRemovesQueuedAndPendingActions() {
        GameState state = new GameState(1);
        state.selectAction(GameState.Action.RESOURCES);
        state.acceptSelectedAction();
        state.selectAction(GameState.Action.MASS_MEDIA);

        state.clearQueuedActions();

        assertEquals(0, state.getQueuedActionCount());
        assertNull(state.getSelectedAction());
        assertEquals(65, state.getHuman().moneyMillions);
        assertEquals(65, state.getHuman().religion);
    }

    @Test
    public void originalAiRunsFortyTurnsOrSourceBioloadLockoutAcrossSeedCases() {
        int[][] cases = {{0, 0}, {0, 9}, {1, 0}, {1, 9}, {2, 0}, {2, 9}};
        for (int[] testCase : cases) {
            int difficulty = testCase[0];
            long seed = testCase[1];
            GameState state = new GameState(difficulty, seed);
            int completedTurns = 0;
            boolean reachedSourceBioloadLockout = false;

            for (int turn = 0; turn < 40
                    && state.getHuman().alive
                    && state.getMatchStatus() == GameState.MatchStatus.ONGOING; turn++) {
                List<GameState.Action> humanActions = new ArrayList<>(2);
                for (int slot = 0; slot < 2; slot++) {
                    GameState.Action action = queueNextAvailableAction(state, humanActions);
                    if (action == null) {
                        assertEquals("the source lockout occurs after the first defense slot",
                                Collections.singletonList(GameState.Action.DEFENSE),
                                humanActions);
                        assertEquals("all six source-disabled actions remain locked",
                                6, state.getHuman().getBioloadedActions().size());
                        assertTrue("no direct attack weapon remains available",
                                state.getAvailableAttackWeapons().isEmpty());
                        reachedSourceBioloadLockout = true;
                        break;
                    }
                    humanActions.add(action);
                }
                if (reachedSourceBioloadLockout) {
                    break;
                }
                state.confirmTurn();
                completedTurns++;

                assertEquals(completedTurns, state.getTurn());
                for (GameState.PlayerState player : state.getPlayers()) {
                    int cityPopulation = 0;
                    for (CityState city : player.getCities()) {
                        assertTrue("city population must not be negative",
                                city.populationMillions >= 0);
                        cityPopulation += city.populationMillions;
                    }
                    assertEquals("nation population must equal its five cities",
                            cityPopulation, player.populationMillions);
                    assertEquals("only living nations retain population",
                            player.populationMillions > 0, player.alive);
                    assertTrue("AI should schedule at most two actions",
                            player.getLastTurnActions().size() <= 2);
                }
            }
            assertTrue("each case should run forty turns, reach a terminal result, "
                            + "or reproduce the source biological lockout",
                    completedTurns == 40
                            || state.getMatchStatus() != GameState.MatchStatus.ONGOING
                            || reachedSourceBioloadLockout);
        }
    }

    private static GameState.Action queueNextAvailableAction(
            GameState state, List<GameState.Action> alreadyQueued) {
        GameState.Action[] candidates = {
                GameState.Action.RESOURCES,
                GameState.Action.MASS_MEDIA,
                GameState.Action.PRODUCTION,
                GameState.Action.DIPLOMACY,
                GameState.Action.PROPAGANDA,
                GameState.Action.ATTACK,
                GameState.Action.DEFENSE,
                GameState.Action.RESEARCH
        };
        for (GameState.Action action : candidates) {
            if (alreadyQueued.contains(action) || state.isActionBioloaded(0, action)) {
                continue;
            }
            state.selectAction(action);
            if (configureStabilityAction(state, action)
                    && state.acceptSelectedAction()) {
                return action;
            }
            state.cancelSelection();
        }
        return null;
    }

    private static boolean configureStabilityAction(GameState state,
                                                    GameState.Action action) {
        if (action == GameState.Action.RESOURCES || action == GameState.Action.MASS_MEDIA
                || action == GameState.Action.PRODUCTION) {
            return true;
        }
        if (action == GameState.Action.DIPLOMACY) {
            return state.canAcceptDiplomacy();
        }
        if (action == GameState.Action.RESEARCH) {
            for (String technology : state.getResearchChoices()) {
                if (state.selectResearchTechnology(technology)) {
                    return true;
                }
            }
            return false;
        }
        if (action == GameState.Action.DEFENSE) {
            for (WeaponId weapon : state.getAvailableDefenseWeapons(0)) {
                if (state.configureDefense(weapon)) {
                    return true;
                }
            }
            return false;
        }
        if (action == GameState.Action.ATTACK) {
            for (WeaponId weapon : state.getAvailableAttackWeapons()) {
                for (int targetId = 1; targetId < 5; targetId++) {
                    GameState.PlayerState target = state.getPlayerState(targetId);
                    if (!target.alive) {
                        continue;
                    }
                    for (int cityIndex = 0; cityIndex < 5; cityIndex++) {
                        if (state.configureAttack(targetId, cityIndex, weapon)) {
                            return true;
                        }
                    }
                }
            }
            return false;
        }
        if (action == GameState.Action.PROPAGANDA) {
            for (int targetId = 1; targetId < 5; targetId++) {
                GameState.PlayerState target = state.getPlayerState(targetId);
                if (!target.alive) {
                    continue;
                }
                for (int cityIndex = 0; cityIndex < 5; cityIndex++) {
                    if (state.configurePropaganda(targetId, cityIndex)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private static final class CountingDoubleRandom extends Random {
        private int doubleDraws;

        @Override
        public double nextDouble() {
            doubleDraws++;
            return 0.5;
        }
    }

    private static final class SequenceRandom extends Random {
        private final int[] values;
        private int drawCount;

        SequenceRandom(int... values) {
            this.values = values.clone();
        }

        @Override
        public int nextInt(int bound) {
            if (bound <= 0) {
                throw new IllegalArgumentException("bound must be positive");
            }
            if (drawCount >= values.length) {
                throw new AssertionError("unexpected random draw");
            }
            int value = values[drawCount++];
            if (value < 0 || value >= bound) {
                throw new AssertionError("scripted random value outside bound");
            }
            return value;
        }
    }

    private static final class TurnUpkeepSequenceRandom extends Random {
        private int[] values = new int[0];
        private int drawCount;
        private final List<Integer> bounds = new ArrayList<>();

        void script(int... values) {
            this.values = values.clone();
            drawCount = 0;
            bounds.clear();
        }

        @Override
        public int nextInt(int bound) {
            if (bound <= 0) {
                throw new IllegalArgumentException("bound must be positive");
            }
            bounds.add(bound);
            if (drawCount >= values.length) {
                return 0;
            }
            return Math.floorMod(values[drawCount++], bound);
        }
    }

    private static final class SequenceDoubleRandom extends Random {
        private final double[] values;
        private int doubleDraws;

        SequenceDoubleRandom(double... values) {
            this.values = values.clone();
        }

        @Override
        public double nextDouble() {
            if (doubleDraws >= values.length) {
                throw new AssertionError("unexpected random draw");
            }
            return values[doubleDraws++];
        }
    }
}
