package com.example.worlddomination.game.rendering;

import com.example.worlddomination.testing.GameActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.PixmapIO;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;
import com.badlogic.gdx.utils.ScreenUtils;
import com.badlogic.gdx.utils.viewport.Viewport;
import com.example.worlddomination.MainActivity;
import com.example.worlddomination.game.WorldDominationGame;
import com.example.worlddomination.game.assets.OriginalFlashAnimationAssets;
import com.example.worlddomination.game.simulation.CityState;
import com.example.worlddomination.game.simulation.GameSetup;
import com.example.worlddomination.game.simulation.GameState;
import com.example.worlddomination.game.simulation.WeaponId;
import com.example.worlddomination.game.ui.EquipmentCatalog;
import com.example.worlddomination.game.ui.BattlefieldCityLayout;
import com.example.worlddomination.game.ui.ConfirmTurnAnimation;
import com.example.worlddomination.game.ui.MessageHistoryScrollState;
import com.example.worlddomination.game.ui.ResourceMenuText;
import com.example.worlddomination.game.ui.ScrollPaneState;
import com.example.worlddomination.game.ui.SourceActionInstruction;
import com.example.worlddomination.game.ui.TurnActionDisplay;
import com.example.worlddomination.game.ui.SourceActionMenuState;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.io.File;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import static org.junit.Assert.*;

/** Source infoLine prompts through real Android navigation, stock, map and Cancel touches. */
@RunWith(AndroidJUnit4.class)
public final class SourceActionInstructionsInstrumentedTest {
    @Test public void negativeBudgetResourcesAndMediaSettleFromTheLegalCheckpoint() throws Exception {
        JsonValue campaign = hardSeedZeroCampaign();
        JsonValue turns = campaign.get("turns");
        GameState game = replayFreeActionsToTurn17(campaign);
        JsonValue nextTurn = turns.get(17);

        SourceBattleCleanupInstrumentedTest.runInGame(app -> {
            SettingsSaveLoadInstrumentedTest.installMatch(app, game);
            JsonValue response = nextTurn.get("offersHandled").get(0);
            assertEquals("insufficient-accept-then-reject", response.getString("response"));
            assertPendingOffer(game, response);
            render(app);
            tap(app, (Rectangle) field("actionMapButton").get(app));
            sourceTap(app, 307f, 258f);
            assertTrue(menu(app).hasPendingError());
            SourceActionMenusInstrumentedTest.sourceControlTap(app, "diplomacy_error", "error_window/btnOK");
            assertFalse(menu(app).hasPendingError());
            sourceTap(app, 55f, 258f);
            assertNull(game.getPendingHumanDiplomacyProposal());

            JsonValue checkpoint = turns.get(16).get("state");
            assertSourceCheckpoint(game, checkpoint);
            assertEquals(-140, game.getTurnMoneyMillions());
            render(app);
            String priorReport = (String) field("cachedMessageText").get(app);
            assertTrue(priorReport, priorReport.contains("AN ENEMY SPY STOLE"));

            navigation(app, GameState.Action.RESOURCES);
            assertEquals(GameState.Action.RESOURCES, game.getSelectedAction());
            capture(app, "source-negative-budget-resources.png");
            ResourceMenuText resources = (ResourceMenuText) SourceBattleCleanupInstrumentedTest
                    .field(ResourceMenuRenderer.class, "text").get(field("resourceMenuRenderer").get(app));
            // Read-only RealTest callback replay of this exact checkpoint and dialog.
            assertEquals("Budget: $ 0", resources.getBudget());
            assertEquals("380.000.000", resources.getPopulation());
            assertEquals("29.000.000", resources.getIncome());
            tap(app, (Rectangle) field("modalCancel").get(app));
            assertNull(game.getSelectedAction());
            assertEquals(0, game.getQueuedActionCount());
            assertSourceCheckpoint(game, checkpoint);

            navigation(app, GameState.Action.RESOURCES);
            tap(app, (Rectangle) field("modalAccept").get(app));
            assertEquals(GameState.Action.RESOURCES, game.getQueuedAction(0));
            assertEquals(1, game.getQueuedActionCount());
            assertSourceCheckpoint(game, checkpoint);

            navigation(app, GameState.Action.MASS_MEDIA);
            assertEquals(GameState.Action.MASS_MEDIA, game.getSelectedAction());
            sourceTap(app, 307f, 258f);
            assertEquals(GameState.Action.RESOURCES, game.getQueuedAction(0));
            assertEquals(GameState.Action.MASS_MEDIA, game.getQueuedAction(1));
            assertEquals(2, game.getQueuedActionCount());
            assertSourceCheckpoint(game, checkpoint);

            advance(app, 11);
            ConfirmTurnAnimation confirm = (ConfirmTurnAnimation) field("confirmTurnAnimation").get(app);
            assertEquals(ConfirmTurnAnimation.OPEN_FRAME, confirm.getFrame());
            capture(app, "source-negative-budget-queued-free-actions.png");
            assertEquals(priorReport, field("cachedMessageText").get(app));
            tap(app, (Rectangle) field("confirmButton").get(app));
            assertTrue(confirm.isPending());
            assertEquals(17, game.getTurn());
            advance(app, 20);

            TurnPlaybackSequence playback = (TurnPlaybackSequence) field("turnPlaybackSequence").get(app);
            for (int tick = 0; tick < 6200 && playback.isBlockingInput(); tick += 24) advance(app, 24);
            assertFalse("Turn 18 hands off from battle to the report console", playback.isBlockingInput());
            assertSourceCheckpoint(game, nextTurn.get("state"));
            assertEquals(0, game.getQueuedActionCount());
            assertNull(game.getPendingHumanDiplomacyProposal());
            String sourceReport = "You GAINED $ 29.000.000 from resources";
            assertEquals(List.of(sourceReport), game.getMessages());
            capture(app, "source-negative-budget-settled-report.png");
            assertEquals(sourceReport, field("cachedMessageText").get(app));
        });
    }

    private static JsonValue hardSeedZeroCampaign() throws Exception {
        // Android's asset packager expands the `.gz` fixture from the JVM source set.
        try (InputStream source = InstrumentationRegistry.getInstrumentation().getContext()
                .getAssets().open("source-accepted-campaigns.json")) {
            JsonValue matrix = new JsonReader().parse(source);
            assertEquals("source-accepted-campaigns-v1", matrix.getString("schema"));
            for (JsonValue campaign : matrix.get("campaigns")) {
                JsonValue setup = campaign.get("setup");
                if (setup.getLong("seed") == 0 && setup.getInt("difficulty") == 2) return campaign;
            }
        }
        throw new AssertionError("Missing legal source Hard seed-zero campaign");
    }

    private static GameState replayFreeActionsToTurn17(JsonValue campaign) {
        JsonValue recordedSetup = campaign.get("setup");
        GameSetup setup = new GameSetup(recordedSetup.getLong("seed"));
        setup.setDifficulty(recordedSetup.getInt("difficulty"));
        for (JsonValue rival : recordedSetup.get("opponents")) assertTrue(setup.toggleOpponent(rival.asInt()));
        GameState game = new GameState(setup);
        assertSourceCheckpoint(game, campaign.get("initial"));
        for (JsonValue turn : campaign.get("turns")) {
            for (JsonValue response : turn.get("offersHandled")) {
                assertPendingOffer(game, response);
                boolean accepted = "accepted".equals(response.getString("response"));
                assertEquals(accepted, game.respondToDiplomacyProposal(true));
                if (!accepted) assertTrue(game.respondToDiplomacyProposal(false));
                game.cancelSelection();
                assertEquals(response.get("afterFinalResponse").getInt("humanTurnMoney"),
                        game.getTurnMoneyMillions());
            }
            assertNull(game.getPendingHumanDiplomacyProposal());
            assertEquals("resources", turn.get("humanQueuedActions").getString(0));
            assertEquals("religion", turn.get("humanQueuedActions").getString(1));
            queueResources(game);
            game.selectAction(GameState.Action.MASS_MEDIA);
            assertTrue(game.acceptSelectedAction());
            game.confirmTurn();
            assertSourceCheckpoint(game, turn.get("state"));
            if (game.getTurn() == 17) return game;
        }
        throw new AssertionError("Source campaign did not reach the negative-budget checkpoint");
    }

    private static void assertPendingOffer(GameState game, JsonValue response) {
        GameState.DiplomacyProposal offer = game.getPendingHumanDiplomacyProposal();
        assertNotNull(offer);
        assertEquals(response.get("proposal").getInt("_leader"), offer.proposerId);
        assertEquals(response.get("proposal").getInt("_option"), offer.optionIndex);
    }

    private static void assertSourceCheckpoint(GameState game, JsonValue state) {
        JsonValue human = state.get("players").get(0);
        String turn = "Hard seed 0 turn " + state.getInt("turn");
        assertEquals(turn, state.getInt("turn"), game.getTurn());
        assertEquals(turn, human.getInt("money"), game.getHuman().moneyMillions);
        assertEquals(turn, human.getInt("turnMoney"), game.getTurnMoneyMillions());
        assertEquals(turn, human.getInt("religion"), game.getHuman().religion);
        assertEquals(turn, human.getInt("population"), game.getHuman().populationMillions);
        assertEquals(turn, human.getLong("score"), game.getHuman().score);
        assertEquals(turn, state.getDouble("canonicalRngNext"), game.createPresentationRandomCopy().nextDouble(), 0d);
    }

    @Test public void promptsWarnRearmAndExpireOnlyOnGameplayTicks() throws Exception {
        try (GameActivityScenario scenario = GameActivityScenario.launch(MainActivity.class)) {
            CountDownLatch done = new CountDownLatch(1);
            AtomicReference<Throwable> failure = new AtomicReference<>();
            scenario.onActivity(activity -> Gdx.app.postRunnable(() -> {
                try {
                    WorldDominationGame app = (WorldDominationGame) Gdx.app.getApplicationListener();
                    invoke(app, "initializeGameplayAssets");
                    OriginalFlashAnimationAssets artwork = (OriginalFlashAnimationAssets)
                            field("flashAnimationAssets").get(app);
                    long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(30);
                    while (!artwork.areCenterUiAssetsLoaded() && System.nanoTime() < deadline) {
                        artwork.update();
                        Thread.sleep(10);
                    }
                    assertTrue("Original source menu artwork must load", artwork.areCenterUiAssetsLoaded());
                    assertNotNull(artwork.getCenterUiTimeline());
                    Object splash = field("splashState").get(app);
                    splash.getClass().getMethod("dismiss").invoke(splash);
                    GameSetup setup = new GameSetup(0L);
                    assertTrue(setup.toggleOpponent(0));
                    assertTrue(setup.toggleOpponent(4));
                    GameState state = new GameState(setup);
                    field("game").set(app, state);
                    field("modalOpen").setBoolean(app, false);
                    // Match the normal setup-to-game initialization before capturing.
                    ((BattlefieldCityRenderer) field("cityRenderer").get(app)).reset(state);
                    ((BattlefieldFlagRenderer) field("flagRenderer").get(app)).reset();
                    SourceActionInstruction instruction = (SourceActionInstruction)
                            field("sourceActionInstruction").get(app);

                    render(app);
                    assertOriginalStrip(app);
                    capture(app, "source-portrait-instruction-strip-idle.png");
                    navigation(app, GameState.Action.PROPAGANDA);
                    assertEquals("propaganda1", menu(app).getKey());
                    assertPrompt(instruction, SourceActionInstruction.SELECT_CITY, 108);
                    render(app);
                    GlyphLayout glyphs = (GlyphLayout) field("instructionLayout").get(app);
                    assertTrue("Wrapped source instruction needs positive glyph height", glyphs.height > 0f);
                    Rectangle viewport = (Rectangle) field("instructionViewport").get(app);
                    Rectangle modeButton = (Rectangle) field("actionMapButton").get(app);
                    assertEquals("The phone shows instructions in the portrait strip",
                            field("portraitStrip").get(app), viewport);
                    assertFalse("The center mode control clears the portrait strip",
                            viewport.overlaps(modeButton));
                    assertOriginalStrip(app);
                    capture(app, "source-propaganda-instruction.png");
                    assertFalse(field("modalOpen").getBoolean(app));
                    city(app, 0, 0);
                    assertPrompt(instruction, SourceActionInstruction.OWN_CITY, 108);
                    assertEquals("propaganda1", menu(app).getKey());
                    capture(app, "source-propaganda-own-city-warning.png");
                    navigation(app, GameState.Action.PROPAGANDA);
                    assertFalse("An invalid city keeps targeting active", field("modalOpen").getBoolean(app));
                    assertEquals(GameState.Action.PROPAGANDA, state.getSelectedAction());
                    assertEquals("propaganda1", menu(app).getKey());
                    assertPrompt(instruction, SourceActionInstruction.OWN_CITY, 108);
                    city(app, 1, 0);
                    assertEquals("propaganda2", menu(app).getKey());
                    assertTrue(field("modalOpen").getBoolean(app));
                    sourceTap(app, 55, 258);
                    assertNull(state.getSelectedAction());
                    advance(app, 108);
                    byte[] cleanOwnCityStrip = readInstructionStrip(app);
                    city(app, 0, 0); // Source citySelect warns even with no action selected.
                    assertNull(state.getSelectedAction());
                    assertPrompt(instruction, SourceActionInstruction.OWN_CITY, 108);
                    assertIdleWarningPixels(app, cleanOwnCityStrip, "Own-city warning must use the portrait strip");
                    capture(app, "source-idle-own-city-warning.png");
                    advance(app, 107);
                    assertPrompt(instruction, SourceActionInstruction.OWN_CITY, 1);
                    assertIdleWarningPixels(app, cleanOwnCityStrip, "Warning remains until the last source tick");
                    advance(app, 1);
                    assertNull(instruction.getText());
                    assertArrayEquals("Warning clears on tick 108", cleanOwnCityStrip, readInstructionStrip(app));

                    assertTrue("Fixture accepts source cease-fire proposal",
                            state.submitDiplomacyProposal(1, 0, 0));
                    assertTrue(state.respondToDiplomacyProposal(true));
                    assertFalse("Answer waits for the next source result phase",
                            state.getHuman().hasCeasefireWith(1));
                    state.selectAction(GameState.Action.RESOURCES);
                    assertTrue(state.acceptSelectedAction());
                    state.selectAction(GameState.Action.MASS_MEDIA);
                    assertTrue(state.acceptSelectedAction());
                    state.confirmTurn();
                    assertTrue(state.getHuman().hasCeasefireWith(1));
                    byte[] cleanCeasefireStrip = readInstructionStrip(app);
                    city(app, 1, 0);
                    assertNull(state.getSelectedAction());
                    assertPrompt(instruction, SourceActionInstruction.CEASEFIRE, 108);
                    assertIdleWarningPixels(app, cleanCeasefireStrip, "Ceasefire warning must use the portrait strip");
                    capture(app, "source-idle-ceasefire-warning.png");
                    navigation(app, GameState.Action.PROPAGANDA);
                    assertPrompt(instruction, SourceActionInstruction.SELECT_CITY, 108);
                    city(app, 1, 0);
                    assertPrompt(instruction, SourceActionInstruction.CEASEFIRE, 108);
                    assertEquals("propaganda1", menu(app).getKey());
                    capture(app, "source-propaganda-ceasefire-warning.png");
                    assertFalse("Ceasefire leaves the map visible", field("modalOpen").getBoolean(app));
                    assertEquals(GameState.Action.PROPAGANDA, state.getSelectedAction());
                    assertEquals("propaganda1", menu(app).getKey());
                    assertPrompt(instruction, SourceActionInstruction.CEASEFIRE, 108);

                    navigation(app, GameState.Action.DEFENSE);
                    assertEquals("defenseSelect", menu(app).getKey());
                    assertPrompt(instruction, SourceActionInstruction.SELECT_WEAPON, 108);
                    advance(app, 20);
                    assertPrompt(instruction, SourceActionInstruction.SELECT_WEAPON, 88);
                    double nextRandom = state.createPresentationRandomCopy().nextDouble();
                    render(app); render(app); render(app);
                    assertPrompt(instruction, SourceActionInstruction.SELECT_WEAPON, 88);
                    assertTrue("The longest prompt fits the original phone well",
                            glyphs.width < ((Rectangle) field("portraitStrip").get(app)).width - 2f);
                    assertEquals("Drawing must not consume game randomness", nextRandom,
                            state.createPresentationRandomCopy().nextDouble(), 0.0);
                    navigation(app, GameState.Action.PROPAGANDA);
                    assertPrompt(instruction, SourceActionInstruction.SELECT_CITY, 108);
                    navigation(app, GameState.Action.DEFENSE);
                    assertPrompt(instruction, SourceActionInstruction.SELECT_WEAPON, 108);

                    advance(app, 1);
                    showMap(app);
                    assertEquals(GameState.Action.DEFENSE, state.getSelectedAction());
                    assertPrompt(instruction, SourceActionInstruction.SELECT_WEAPON, 107);
                    showDetails(app);
                    assertPrompt(instruction, SourceActionInstruction.SELECT_WEAPON, 107);
                    sourceTap(app, 55, 258);
                    assertEquals(GameState.Action.DEFENSE, state.getSelectedAction());
                    assertEquals("defenseSelect", menu(app).getKey());
                    GameState.WeaponState antiAir = state.getHuman().getWeapons().get(WeaponId.ANTI_AIR);
                    antiAir.active = true;
                    antiAir.inStock = 1;
                    equipment(app, "antiAir");
                    assertEquals("defense-antiAir", menu(app).getKey());
                    sourceTap(app, 55, 258);
                    assertNull(state.getSelectedAction());
                    GameState.WeaponState soldier = state.getHuman().getWeapons().get(WeaponId.SOLDIER1);
                    assertNotNull(soldier);
                    soldier.active = true;
                    // The source stock handler requires inStock - inUse > 0 even
                    // when toggling off; retain a spare to exercise that branch.
                    soldier.inStock = 2;
                    equipment(app, "soldier1"); // Idle stock chooses Attack and its weapon.
                    assertEquals(GameState.Action.ATTACK, state.getSelectedAction());
                    assertEquals("attack1", menu(app).getKey());
                    assertPrompt(instruction, SourceActionInstruction.SELECT_WEAPON, 108);
                    advance(app, 20);
                    equipment(app, "soldier1");
                    assertEquals("attackSelect", menu(app).getKey());
                    assertPrompt(instruction, SourceActionInstruction.SELECT_WEAPON, 88);
                    equipment(app, "soldier1");
                    assertEquals("attack1", menu(app).getKey());
                    assertPrompt(instruction, SourceActionInstruction.SELECT_WEAPON, 108);

                    advance(app, 107);
                    assertPrompt(instruction, SourceActionInstruction.SELECT_WEAPON, 1);
                    render(app);
                    assertPrompt(instruction, SourceActionInstruction.SELECT_WEAPON, 1);
                    advance(app, 1);
                    assertNull("Source infoLine expires on tick 108", instruction.getText());
                    assertEquals(0, instruction.getTicksRemaining());
                    render(app);
                    assertTrue("History layout remains available after transient expires",
                            ((GlyphLayout) field("messageHistoryLayout").get(app)).height > 0f);
                    assertEquals("No GL error after action prompts", GL20.GL_NO_ERROR,
                            Gdx.gl.glGetError());
                } catch (Throwable error) { failure.set(error); }
                finally { done.countDown(); }
            }));
            assertTrue("Source action instruction integration timed out", done.await(90, TimeUnit.SECONDS));
            if (failure.get() != null) throw new AssertionError("Source action instructions", failure.get());
        }
    }

    @Test public void spyMoneyOnlyReportUsesSourceLinesBeforeResearch() throws Exception {
        SourceBattleCleanupInstrumentedTest.runInGame(app -> {
            GameSetup setup = new GameSetup(129L);
            setup.setDifficulty(0);
            for (int leader = 0; leader < 4; leader++) {
                assertTrue(setup.toggleOpponent(leader));
            }
            GameState game = new GameState(setup);
            SettingsSaveLoadInstrumentedTest.installMatch(app, game);
            game.selectAction(GameState.Action.ATTACK);
            assertTrue(game.configureAttack(1, 4, WeaponId.SPY1));
            assertTrue(game.selectSpyBuilding("factory"));
            assertTrue(game.acceptSelectedAction());
            game.selectAction(GameState.Action.RESEARCH);
            assertTrue(game.selectResearchTechnology("spy3"));
            assertTrue(game.acceptSelectedAction());

            invoke(app, "synchronizeTurnControls");
            advance(app, 11);
            tap(app, (Rectangle) field("confirmButton").get(app));
            for (int tick = 0; tick < 40 && game.getTurn() == 0; tick++) advance(app, 1);
            assertEquals(1, game.getTurn());
            BattlefieldCityRenderer cities = (BattlefieldCityRenderer) field("cityRenderer").get(app);
            for (int tick = 0; tick < 1500 && cities.isBattleActive(); tick++) advance(app, 1);
            assertFalse("Battle must hand off to its settled results", cities.isBattleActive());

            capture(app, "source-spy-money-only-result.png");
            String history = (String) field("cachedMessageText").get(app);
            String spyReport = "YOUR SPY STOLE \n $8.000.000,\n ";
            assertTrue(history, history.startsWith(spyReport));
            assertTrue(history, history.indexOf("invented") >= spyReport.length());
            assertFalse(history, history.contains("Spy operation completed"));
            assertEquals(73, game.getHuman().moneyMillions);

            MessageHistoryScrollState scroll = (MessageHistoryScrollState) field("messageHistoryScroll").get(app);
            assertTrue("The remaining result lines can be revealed", scroll.scrollTo(scroll.getMaxScroll()));
            capture(app, "source-spy-money-only-research.png");
        });
    }

    @Test public void propagandaFooterKeepsGenuineTransfersAndOmitsZero() throws Exception {
        for (boolean constrained : new boolean[]{false, true}) {
            SourceBattleCleanupInstrumentedTest.runInGame(app -> {
                GameSetup setup = new GameSetup(157L);
                setup.setDifficulty(0);
                for (int leader = 1; leader <= 4; leader++) {
                    assertTrue(setup.toggleOpponent(leader));
                }
                GameState game = new GameState(setup);
                if (constrained) {
                    GameState.PlayerState rival = game.getPlayerState(1);
                    CityState city = rival.getCity(4);
                    rival.populationMillions -= city.populationMillions - 1;
                    city.populationMillions = 1;
                }
                SettingsSaveLoadInstrumentedTest.installMatch(app, game);
                navigation(app, GameState.Action.PROPAGANDA);
                city(app, 1, 4);
                assertTrue(field("modalOpen").getBoolean(app));
                sourceTap(app, 307, 258);
                assertEquals(GameState.Action.PROPAGANDA, game.getQueuedAction(0));
                navigation(app, GameState.Action.RESOURCES);
                tap(app, (Rectangle) field("modalAccept").get(app));
                advance(app, 11);
                tap(app, (Rectangle) field("confirmButton").get(app));
                for (int tick = 0; tick < 40 && game.getTurn() == 0; tick++) advance(app, 1);
                assertEquals(1, game.getTurn());
                BattlefieldCityRenderer cities = (BattlefieldCityRenderer) field("cityRenderer").get(app);
                SourceActionInstruction instruction =
                        (SourceActionInstruction) field("sourceActionInstruction").get(app);
                if (!constrained) {
                    advance(app, 230);
                    assertTrue(cities.isBattleActive());
                    assertEquals("The canonical handset keeps its instruction during private playback",
                            SourceActionInstruction.SELECT_CITY, instruction.getText());
                    TurnActionDisplay display = (TurnActionDisplay) field("turnActionDisplay").get(app);
                    assertEquals("The source keeps the last economic announcement until handoff",
                            GameState.Action.PROPAGANDA, display.getAction());
                    assertEquals(0.8f, display.getAlpha(), 0f);
                    capture(app, "source-propaganda-private-instruction.png");
                }
                for (int tick = 0; tick < 1500 && cities.isBattleActive(); tick++) advance(app, 1);
                assertFalse("Battle must hand off to its settled report", cities.isBattleActive());

                if (!constrained) {
                    assertEquals("The handoff frame still shows the source instruction",
                            SourceActionInstruction.SELECT_CITY, instruction.getText());
                    advance(app, 1);
                    assertNull("The first canonical tick dispatches the overdue timer", instruction.getText());
                }

                GameState.PropagandaEvent mission = game.getLastTurnPropagandaEvents().stream()
                        .filter(event -> event.attackerPlayerId == 0).findFirst().orElseThrow();
                assertEquals(constrained ? 0 : 17, mission.transferredMillions);
                capture(app, constrained ? "source-propaganda-zero-footer.png" : "source-propaganda-gain-footer.png");
                String summary = (String) field("cachedMessageText").get(app);
                String report = constrained ? "You lost 12.000.000 citizens from propaganda"
                        : "You gained 17.000.000 citizens from propaganda";
                assertTrue(summary, summary.startsWith(report + "\nYou GAINED $ 56.000.000 from resources"));
                assertFalse(summary, summary.contains("Propaganda had no effect"));
            });
        }
    }

    @Test public void defenseInterceptionPreservesTheOriginalBattleReport() throws Exception {
        SourceBattleCleanupInstrumentedTest.runInGame(app -> {
            // Source SetupMenu Easy seed 189, with the same five legal turns.
            GameSetup setup = new GameSetup(189L);
            setup.setDifficulty(0);
            for (int leader = 3; leader >= 0; leader--) {
                assertTrue(setup.toggleOpponent(leader));
            }
            GameState game = new GameState(setup);
            game.selectAction(GameState.Action.PRODUCTION);
            assertTrue(game.configureProductionSlider("planes", 30));
            assertTrue(game.configureProductionSlider("warhead", 30));
            assertTrue(game.configureProductionSlider("defense", 40));
            assertTrue(game.acceptSelectedAction());
            queueResources(game);
            game.confirmTurn();

            queuePreparation(game, WeaponId.PLANE2);
            queueResources(game);
            game.confirmTurn();
            assertEquals(WeaponId.PLANE2, game.getHuman().getPreparedCarrierName());
            assertEquals("You GAINED $ 56.000.000 from resources", game.getMessages().get(0));

            queueLaunch(game, 3, 0, WeaponId.WARHEAD2);
            queueResources(game);
            game.confirmTurn();
            GameState.DiplomacyProposal offer = game.getPendingHumanDiplomacyProposal();
            assertNotNull(offer);
            assertEquals(1, offer.proposerId);
            assertEquals(2, offer.optionIndex);
            assertTrue(game.respondToDiplomacyProposal(false));

            queuePreparation(game, WeaponId.PLANE1);
            queueDefense(game, WeaponId.ANTI_AIR);
            game.confirmTurn();
            assertEquals(WeaponId.PLANE1, game.getHuman().getPreparedCarrierName());

            queueLaunch(game, 1, 1, WeaponId.WARHEAD1);
            queueDefense(game, WeaponId.ANTI_ROCKET);
            SettingsSaveLoadInstrumentedTest.installMatch(app, game);
            advance(app, 11);
            tap(app, (Rectangle) field("confirmButton").get(app));
            for (int tick = 0; tick < 40 && game.getTurn() == 4; tick++) advance(app, 1);
            assertEquals(5, game.getTurn());
            assertTrue(game.getLastTurnCombatEvents().stream().anyMatch(event ->
                    event.type == GameState.CombatEventType.STRIKE_INTERCEPTED
                            && event.attackerPlayerId == 3 && event.defenderPlayerId == 0));
            assertEquals(0.39067642451607565, game.createPresentationRandomCopy().nextDouble(), 0d);

            BattlefieldCityRenderer cities = (BattlefieldCityRenderer) field("cityRenderer").get(app);
            for (int tick = 0; tick < 1500 && cities.isBattleActive(); tick++) advance(app, 1);
            assertFalse("Private playback must hand off", cities.isBattleActive());
            capture(app, "source-prepared-defense-result-footer.png");
            String history = (String) field("cachedMessageText").get(app);
            assertTrue(history, history.startsWith("You KILLED 10.000.000 citizens in battle."));
            assertFalse(history, history.contains("intercepted") || history.contains("defense"));
        });
    }

    private static void queueResources(GameState game) {
        game.selectAction(GameState.Action.RESOURCES);
        assertTrue(game.acceptSelectedAction());
    }

    private static void queuePreparation(GameState game, WeaponId weapon) {
        game.selectAction(GameState.Action.PREPARED_ATTACK);
        assertTrue(game.configurePreparedCarrier(weapon));
        assertTrue(game.acceptSelectedAction());
    }

    private static void queueLaunch(GameState game, int target, int city, WeaponId payload) {
        game.selectAction(GameState.Action.PREPARED_ATTACK);
        assertTrue(game.configurePreparedLaunch(target, city, payload));
        assertTrue(game.acceptSelectedAction());
    }

    private static void queueDefense(GameState game, WeaponId counter) {
        game.selectAction(GameState.Action.DEFENSE);
        assertTrue(game.configureDefense(counter));
        assertTrue(game.acceptSelectedAction());
    }

    @Test public void mixedActionFooterShowsPropagandaBeforeSpyInBothSlots() throws Exception {
        for (boolean propagandaFirst : new boolean[]{false, true}) {
            SourceBattleCleanupInstrumentedTest.runInGame(app -> {
                GameSetup setup = new GameSetup(129L);
                setup.setDifficulty(0);
                for (int leader = 0; leader < 4; leader++) {
                    assertTrue(setup.toggleOpponent(leader));
                }
                GameState game = new GameState(setup);
                SettingsSaveLoadInstrumentedTest.installMatch(app, game);
                if (propagandaFirst) queueMixedReportPropaganda(app);
                game.selectAction(GameState.Action.ATTACK);
                assertTrue(game.configureAttack(1, 4, WeaponId.SPY1));
                assertTrue(game.selectSpyBuilding("factory"));
                assertTrue(game.acceptSelectedAction());
                if (!propagandaFirst) queueMixedReportPropaganda(app);
                assertEquals(propagandaFirst ? GameState.Action.PROPAGANDA : GameState.Action.ATTACK,
                        game.getQueuedAction(0));

                advance(app, 11);
                tap(app, (Rectangle) field("confirmButton").get(app));
                for (int tick = 0; tick < 40 && game.getTurn() == 0; tick++) advance(app, 1);
                assertEquals(1, game.getTurn());
                BattlefieldCityRenderer cities = (BattlefieldCityRenderer) field("cityRenderer").get(app);
                for (int tick = 0; tick < 1500 && cities.isBattleActive(); tick++) advance(app, 1);
                assertFalse("Private playback must hand off to the footer", cities.isBattleActive());

                capture(app, propagandaFirst ? "source-mixed-footer-propaganda-first.png"
                        : "source-mixed-footer-spy-first.png");
                String history = (String) field("cachedMessageText").get(app);
                assertTrue(history, history.startsWith("You gained 12.000.000 citizens from propaganda"));
                int spyLine = history.indexOf("YOUR SPY STOLE");
                assertTrue(history, spyLine > 0 && history.indexOf("$8.000.000") > spyLine);
                assertEquals(88, game.getHuman().moneyMillions);
                assertEquals(510, game.getHuman().populationMillions);
                assertEquals(0.40503046871963455, game.createPresentationRandomCopy().nextDouble(), 0d);
            });
        }
    }

    private static void queueMixedReportPropaganda(WorldDominationGame app) throws Exception {
        navigation(app, GameState.Action.PROPAGANDA);
        city(app, 1, 4);
        assertTrue(field("modalOpen").getBoolean(app));
        sourceTap(app, 307, 258);
    }

    private static byte[] readInstructionStrip(WorldDominationGame app) throws Exception {
        render(app);
        Rectangle strip = (Rectangle) field("portraitStrip").get(app);
        Viewport viewport = (Viewport) field("viewport").get(app);
        Vector2 start = viewport.project(new Vector2(strip.x + 1f, strip.y + 1f));
        Vector2 end = viewport.project(new Vector2(strip.x + strip.width - 1f,
                strip.y + strip.height - 1f));
        int x = Math.round(start.x);
        int y = Math.round(start.y);
        return ScreenUtils.getFrameBufferPixels(x, y, Math.round(end.x) - x,
                Math.round(end.y) - y, false);
    }

    private static void assertIdleWarningPixels(WorldDominationGame app, byte[] before,
                                                String description) throws Exception {
        byte[] rgba = readInstructionStrip(app);
        assertEquals(before.length, rgba.length);
        int warningPixels = 0;
        for (int offset = 0; offset < rgba.length; offset += 4) {
            int previousRed = before[offset] & 255;
            int redGain = (rgba[offset] & 255) - previousRed;
            if (redGain < 16) continue;
            // At the 640 x 320 CI resolution the glyphs are mostly antialiased.
            // Recover coverage from the red channel, then check the other channels
            // against the original #ff3f06 blended over the actual clean strip.
            float coverage = redGain / (255f - previousRed);
            int previousGreen = before[offset + 1] & 255;
            int previousBlue = before[offset + 2] & 255;
            float green = previousGreen + (63 - previousGreen) * coverage;
            float blue = previousBlue + (6 - previousBlue) * coverage;
            float deviation = Math.abs((rgba[offset + 1] & 255) - green)
                    + Math.abs((rgba[offset + 2] & 255) - blue);
            if (deviation <= 12f) warningPixels++;
        }
        assertTrue(description + " (" + warningPixels + " pixels)", warningPixels >= 20);
    }

    private static void assertOriginalStrip(WorldDominationGame app) throws Exception {
        Rectangle header = (Rectangle) field("centerHeader").get(app);
        Viewport viewport = (Viewport) field("viewport").get(app);
        float width = Math.min(360f * 10f / 17f, header.width - 12f);
        float height = width * 17f / 360f;
        float x = header.x + header.width / 2f + width * .28f;
        float y = header.y + 7f;
        // Colors sampled from the read-only Python stage at (488, 97/102/108).
        float[] relativeRows = {.12f, .45f, .80f};
        int[][] source = {{84, 106, 104}, {54, 62, 65}, {14, 16, 15}};
        for (int row = 0; row < relativeRows.length; row++) {
            Vector2 at = viewport.project(new Vector2(x, y + (.5f - relativeRows[row]) * height));
            // The projected point lies inside a pixel whose center is at index + 0.5.
            // Rounding the index can step outside this thin strip on small displays.
            byte[] color = ScreenUtils.getFrameBufferPixels((int) Math.floor(at.x), (int) Math.floor(at.y),
                    1, 1, false);
            int deviation = 0;
            for (int channel = 0; channel < 3; channel++) {
                deviation += Math.abs((color[channel] & 255) - source[row][channel]);
            }
            assertTrue("Original portrait strip tone at row " + row + ": "
                    + java.util.Arrays.toString(color) + " vs " + java.util.Arrays.toString(source[row]),
                    deviation < 45);
        }
        Rectangle strip = (Rectangle) field("portraitStrip").get(app);
        assertEquals("Uniform source crop width", width, strip.width, .001f);
        assertEquals("Centered source crop", header.x + header.width / 2f,
                strip.x + strip.width / 2f, .001f);
    }

    private static void assertPrompt(SourceActionInstruction state, String text, int ticks) {
        assertEquals(text, state.getText());
        assertEquals(ticks, state.getTicksRemaining());
    }

    private static SourceActionMenuState menu(WorldDominationGame app) throws Exception {
        return (SourceActionMenuState) field("sourceActionMenu").get(app);
    }

    private static void navigation(WorldDominationGame app, GameState.Action action) throws Exception {
        ScrollPaneState scroll = (ScrollPaneState) field("navigationScroll").get(app);
        scroll.moveBy(-scroll.getOffset());
        render(app);
        Rectangle viewport = (Rectangle) field("navViewport").get(app);
        Rectangle row = ((Rectangle[]) field("navRows").get(app))[action.ordinal()];
        scroll.moveBy(viewport.y + viewport.height / 2f - (row.y + row.height / 2f));
        render(app);
        tap(app, ((Rectangle[]) field("navRows").get(app))[action.ordinal()]);
    }

    private static void equipment(WorldDominationGame app, String name) throws Exception {
        int index = EquipmentCatalog.rowIndex(WeaponId.fromSourceId(name));
        assertTrue("Fixture weapon must have a stock row", index >= 0);
        ScrollPaneState scroll = (ScrollPaneState) field("equipmentScroll").get(app);
        scroll.moveBy(-scroll.getOffset());
        render(app);
        Rectangle viewport = (Rectangle) field("equipmentViewport").get(app);
        Rectangle row = ((Rectangle[]) field("equipmentRows").get(app))[index];
        scroll.moveBy(viewport.y + viewport.height / 2f - (row.y + row.height / 2f));
        render(app);
        row = ((Rectangle[]) field("equipmentRows").get(app))[index];
        assertTrue("Stock row must be in its viewport",
                viewport.contains(row.x + row.width / 2f, row.y + row.height / 2f));
        tap(app, row);
    }

    private static void city(WorldDominationGame app, int player, int city) throws Exception {
        Rectangle map = (Rectangle) field("mapBounds").get(app);
        tap(app, BattlefieldCityLayout.x(map, player, city),
                BattlefieldCityLayout.y(map, player, city));
    }

    private static void showMap(WorldDominationGame app) throws Exception {
        tap(app, (Rectangle) field("actionMapButton").get(app));
        assertFalse(field("modalOpen").getBoolean(app));
    }

    private static void showDetails(WorldDominationGame app) throws Exception {
        tap(app, (Rectangle) field("actionMapButton").get(app));
        assertTrue(field("modalOpen").getBoolean(app));
    }

    private static void sourceTap(WorldDominationGame app, float x, float y) throws Exception {
        Rectangle fit = SourceActionMenuRenderer.fit((Rectangle) field("modal").get(app), new Rectangle());
        tap(app, fit.x + x * fit.width / 365f, fit.y + fit.height - y * fit.height / 275f);
    }

    private static void tap(WorldDominationGame app, Rectangle bounds) throws Exception {
        tap(app, bounds.x + bounds.width / 2f, bounds.y + bounds.height / 2f);
    }

    private static void tap(WorldDominationGame app, float x, float y) throws Exception {
        Vector2 screen = ((Viewport) field("viewport").get(app)).project(new Vector2(x, y));
        int sx = Math.round(screen.x), sy = Gdx.graphics.getHeight() - Math.round(screen.y);
        app.touchDown(sx, sy, 0, 0);
        app.touchUp(sx, sy, 0, 0);
    }

    private static Field field(String name) throws Exception {
        Field result = WorldDominationGame.class.getDeclaredField(name);
        result.setAccessible(true);
        return result;
    }

    private static void invoke(WorldDominationGame app, String name) throws Exception {
        Method method = WorldDominationGame.class.getDeclaredMethod(name);
        method.setAccessible(true);
        method.invoke(app);
    }

    private static void advance(WorldDominationGame app, int ticks) throws Exception {
        Method method = WorldDominationGame.class.getDeclaredMethod("fixedUpdate", float.class);
        method.setAccessible(true);
        for (int tick = 0; tick < ticks; tick++) method.invoke(app, 1f / 24f);
    }

    private static void render(WorldDominationGame app) throws Exception {
        field("skipNextFrameDelta").setBoolean(app, true);
        app.render();
    }

    private static void capture(WorldDominationGame app, String name) throws Exception {
        render(app);
        int width = Gdx.graphics.getBackBufferWidth(), height = Gdx.graphics.getBackBufferHeight();
        Pixmap image = new Pixmap(width, height, Pixmap.Format.RGBA8888);
        image.getPixels().put(ScreenUtils.getFrameBufferPixels(0, 0, width, height, true));
        File directory = InstrumentationRegistry.getInstrumentation().getTargetContext()
                .getExternalFilesDir("beta-ui-evidence");
        assertNotNull(directory);
        try { PixmapIO.writePNG(Gdx.files.absolute(new File(directory, name).getAbsolutePath()), image); }
        finally { image.dispose(); }
    }
}
