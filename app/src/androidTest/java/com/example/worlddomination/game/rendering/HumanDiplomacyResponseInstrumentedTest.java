package com.example.worlddomination.game.rendering;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.PixmapIO;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.utils.ScreenUtils;
import com.badlogic.gdx.utils.viewport.Viewport;
import com.example.worlddomination.MainActivity;
import com.example.worlddomination.game.WorldDominationGame;
import com.example.worlddomination.game.assets.OriginalFlashAnimationAssets;
import com.example.worlddomination.game.audio.OriginalAudio;
import com.example.worlddomination.game.persistence.GameSaveCodec;
import com.example.worlddomination.game.persistence.GameSaveStore;
import com.example.worlddomination.game.simulation.GameSetup;
import com.example.worlddomination.game.simulation.GameState;
import com.example.worlddomination.game.simulation.WeaponId;
import com.example.worlddomination.game.ui.ConfirmTurnAnimation;
import com.example.worlddomination.game.ui.GameSettingsMenu;
import com.example.worlddomination.game.ui.RivalPortraitLayout;
import com.example.worlddomination.game.ui.SourceHelpState;
import com.example.worlddomination.game.ui.SourceRivalRelationship;
import com.example.worlddomination.platform.persistence.AndroidGameSaveStore;
import com.example.worlddomination.testing.GameActivityScenario;
import java.io.File;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

/** Checks the real pending-diplomacy modal and the next source turn boundary. */
@RunWith(AndroidJUnit4.class)
public final class HumanDiplomacyResponseInstrumentedTest {
    @Test public void naturalIncomingOfferBlocksHelpWithoutChangingTheMatch() throws Exception {
        SourceBattleCleanupInstrumentedTest.runInGame(app -> {
            GameSetup setup = new GameSetup(1L);
            assertTrue(setup.toggleOpponent(0));
            assertTrue(setup.toggleOpponent(1));
            GameState game = new GameState(setup);
            for (int turn = 0; turn < 15; turn++) {
                queue(game, GameState.Action.RESOURCES);
                queue(game, GameState.Action.MASS_MEDIA);
                game.confirmTurn();
            }
            assertEquals(15, game.getTurn());
            GameState.DiplomacyProposal proposal = game.getPendingHumanDiplomacyProposal();
            assertNotNull("Original seed 1 incoming offer", proposal);
            assertEquals(2, proposal.proposerId);
            assertEquals(1, proposal.optionIndex);
            assertEquals(0.31536636965384823, game.createPresentationRandomCopy().nextDouble(), 0d);
            SettingsSaveLoadInstrumentedTest.installMatch(app, game);

            byte[] pendingGame = GameSaveCodec.encode(game);
            SettingsSaveLoadInstrumentedTest.render(app);
            assertFalse("The first incoming offer leaves the battlefield visible", detailsOpen(app));
            byte[] pendingMap = responsePixels(app);
            SourceHelpState help = (SourceHelpState) field("helpState").get(app);
            Rectangle helpButton = (Rectangle) field("helpButton").get(app);
            assertFalse(detailsOpen(app));
            capture(app, "source-diplomacy-pending-map.png");
            SettingsSaveLoadInstrumentedTest.tap(app, helpButton);
            assertFalse("An unanswered offer blocks the Help button", help.isOpen());
            SettingsSaveLoadInstrumentedTest.tap(app, ((Rectangle[]) field("navRows").get(app))[0]);
            SettingsSaveLoadInstrumentedTest.tap(app, ((Rectangle[]) field("actionSlots").get(app))[0]);
            sourceTap(app, 307, 258); // The hidden Accept button is inert while the map is visible.
            assertTrue(app.keyDown(Input.Keys.BACK));
            assertSame(proposal, game.getPendingHumanDiplomacyProposal());
            assertArrayEquals(pendingGame, GameSaveCodec.encode(game));
            assertArrayEquals("The map and footer stay visible", pendingMap, responsePixels(app));

            tapMapDetails(app);
            assertTrue(detailsOpen(app));
            byte[] pendingDetails = responsePixels(app);
            assertFalse(java.util.Arrays.equals(pendingMap, pendingDetails));
            assertArrayEquals(pendingGame, GameSaveCodec.encode(game));

            Rectangle mute = (Rectangle) field("muteButton").get(app);
            OriginalAudio audio = (OriginalAudio) field("audio").get(app);
            boolean mutedBefore = audio.isOutputMuted();
            SettingsSaveLoadInstrumentedTest.tap(app, mute);
            assertEquals(!mutedBefore, audio.isOutputMuted());
            SettingsSaveLoadInstrumentedTest.tap(app, mute);
            assertEquals(mutedBefore, audio.isOutputMuted());
            GameSettingsMenu settings = SettingsSaveLoadInstrumentedTest.openSettings(app);
            SettingsSaveLoadInstrumentedTest.tap(app, settings.close);
            assertFalse(settings.isOpen());
            assertTrue(detailsOpen(app));
            assertArrayEquals(pendingGame, GameSaveCodec.encode(game));

            help.open(); // An already open Help page also yields to the response.
            assertArrayEquals(pendingDetails, responsePixels(app));
            help.close();
            capture(app, "source-diplomacy-pending-details.png");
            SettingsSaveLoadInstrumentedTest.tap(app, (Rectangle) field("actionMapButton").get(app));
            assertFalse(detailsOpen(app));
            assertArrayEquals(pendingMap, responsePixels(app));
            assertArrayEquals(pendingGame, GameSaveCodec.encode(game));

            tapMapDetails(app);
            assertTrue(app.keyDown(Input.Keys.BACK));
            assertFalse("Back returns Details to the map", detailsOpen(app));
            assertArrayEquals(pendingGame, GameSaveCodec.encode(game));
            tapMapDetails(app);
            assertTrue(detailsOpen(app));
            GameState restored = saveAndReloadThroughSettings(app);
            assertFalse("The restored offer leaves the battlefield visible", detailsOpen(app));
            assertArrayEquals(pendingGame, GameSaveCodec.encode(restored));
            assertEquals(2, restored.getPendingHumanDiplomacyProposal().proposerId);
            Rectangle firstRival = ((Rectangle[]) field("portraitCards").get(app))[0];
            Rectangle meter = new Rectangle();
            RivalPortraitLayout.regardMeterBounds(firstRival, meter);
            SettingsSaveLoadInstrumentedTest.tap(app, meter);
            SourceRivalRelationship relationship = (SourceRivalRelationship) field("rivalRelationship").get(app);
            assertEquals("The Python handset shows rival one's mood even with the offer pending",
                    32, relationship.getTextFrame());
            SettingsSaveLoadInstrumentedTest.tap(app, firstRival);
            assertFalse("A rival portrait cannot replace the unanswered offer", detailsOpen(app));
            assertEquals(2, restored.getPendingHumanDiplomacyProposal().proposerId);
            assertArrayEquals(pendingGame, GameSaveCodec.encode(restored));
            tapMapDetails(app);
            sourceTap(app, 307, 258);
            assertNull(restored.getPendingHumanDiplomacyProposal());
            assertFalse("The answer still settles on the next turn", restored.getHuman().hasCeasefireWith(2));
            byte[] answeredGame = GameSaveCodec.encode(restored);
            SettingsSaveLoadInstrumentedTest.tap(app, helpButton);
            assertEquals("help_index", help.getTopic());
            assertArrayEquals(answeredGame, GameSaveCodec.encode(restored));
        });
    }

    @Test public void modalAnswersWaitForNextTurnWhileDemandReservesMoney() throws Exception {
        try (GameActivityScenario scenario = GameActivityScenario.launch(MainActivity.class)) {
            CountDownLatch done = new CountDownLatch(1);
            AtomicReference<Throwable> failure = new AtomicReference<>();
            scenario.onActivity(activity -> Gdx.app.postRunnable(() -> {
                try {
                    WorldDominationGame app = (WorldDominationGame) Gdx.app.getApplicationListener();
                    invoke(app, "initializeGameplayAssets");
                    Object splash = field("splashState").get(app);
                    splash.getClass().getMethod("dismiss").invoke(splash);
                    OriginalFlashAnimationAssets assets = (OriginalFlashAnimationAssets)
                            field("flashAnimationAssets").get(app);
                    long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(45);
                    while (!assets.update() && System.nanoTime() < deadline) Thread.sleep(5);
                    assertTrue("Original modal artwork ready", assets.isLoaded());

                    Constructor<GameState> constructor = GameState.class.getDeclaredConstructor(
                            int.class, long.class, boolean.class);
                    constructor.setAccessible(true);
                    GameState game = constructor.newInstance(1, 22L, false);
                    field("game").set(app, game);
                    field("modalOpen").setBoolean(app, false);
                    ((BattlefieldCityRenderer) field("cityRenderer").get(app)).reset(game);
                    game.getHuman().moneyMillions = 200;
                    game.getHuman().turnMoneyMillions = 200;
                    assertTrue(game.submitDiplomacyProposal(1, 0, 0));
                    assertTrue(game.submitDiplomacyProposal(2, 0, 0));
                    assertTrue(game.submitDiplomacyProposal(3, 0, 5));
                    int firstMoney = game.getPlayerState(1).moneyMillions;
                    int secondMoney = game.getPlayerState(2).moneyMillions;
                    int thirdMoney = game.getPlayerState(3).moneyMillions;
                    double firstRegard = game.getPlayerState(1).getRegardTowardExact(0);
                    double secondRegard = game.getPlayerState(2).getRegardTowardExact(0);
                    double thirdRegard = game.getPlayerState(3).getRegardTowardExact(0);

                    assertEquals(1, game.getPendingHumanDiplomacyProposal().proposerId);
                    assertFalse(detailsOpen(app));
                    tapMapDetails(app);
                    assertTrue(detailsOpen(app));
                    capture(app, "source-diplomacy-deferred-offer.png");
                    sourceTap(app, 307, 258); // authored btnAccept
                    assertEquals(2, game.getPendingHumanDiplomacyProposal().proposerId);
                    assertTrue("The next offer keeps Details open", detailsOpen(app));
                    assertFalse(game.getHuman().hasCeasefireWith(1));
                    assertEquals(200, game.getHuman().moneyMillions);
                    assertEquals(firstMoney, game.getPlayerState(1).moneyMillions);
                    assertEquals(firstRegard,
                            game.getPlayerState(1).getRegardTowardExact(0), 0d);

                    sourceTap(app, 55, 258); // authored btnCancel
                    assertEquals(3, game.getPendingHumanDiplomacyProposal().proposerId);
                    assertTrue("Rejecting also keeps Details open while another response waits",
                            detailsOpen(app));
                    assertEquals(secondMoney, game.getPlayerState(2).moneyMillions);
                    assertEquals(secondRegard,
                            game.getPlayerState(2).getRegardTowardExact(0), 0d);

                    capture(app, "source-diplomacy-deferred-demand.png");
                    sourceTap(app, 307, 258);
                    assertNull("All pending modals close on tap",
                            game.getPendingHumanDiplomacyProposal());
                    assertFalse(detailsOpen(app));
                    assertEquals("Demand reserves only turn spending", 110,
                            game.getTurnMoneyMillions());
                    assertEquals(200, game.getHuman().moneyMillions);
                    assertEquals(thirdMoney, game.getPlayerState(3).moneyMillions);
                    assertEquals(thirdRegard,
                            game.getPlayerState(3).getRegardTowardExact(0), 0d);
                    assertFalse(game.getHuman().hasCeasefireWith(3));
                    capture(app, "source-diplomacy-answers-queued.png");

                    game.selectAction(GameState.Action.RESOURCES);
                    assertTrue(game.acceptSelectedAction());
                    game.selectAction(GameState.Action.MASS_MEDIA);
                    assertTrue(game.acceptSelectedAction());
                    invoke(app, "synchronizeTurnControls");
                    advance(app, 10);
                    Rectangle button = (Rectangle) field("confirmButton").get(app);
                    tap(app, button.x + button.width / 2, button.y + button.height / 2);
                    ConfirmTurnAnimation confirm = (ConfirmTurnAnimation)
                            field("confirmTurnAnimation").get(app);
                    assertTrue("Real confirm touch starts turn closure", confirm.isPending());
                    assertEquals(0, game.getTurn());
                    advance(app, 20);
                    assertEquals(1, game.getTurn());
                    assertTrue(game.getHuman().hasCeasefireWith(1));
                    assertFalse(game.getHuman().hasCeasefireWith(2));
                    assertTrue(game.getHuman().hasCeasefireWith(3));
                    assertTrue(game.getMessages(2).contains("Diplomacy was rejected."));
                    assertTrue(game.getMessages(1).contains("Diplomacy was accepted."));
                    assertTrue(game.getMessages(3).contains(
                            "Diplomacy was accepted. $ 90.000.000 was added to you bank account."));
                    assertFalse(game.getMessages(0).stream()
                            .anyMatch(message -> message.toLowerCase(java.util.Locale.ROOT)
                                    .contains("diplomacy")));
                    capture(app, "source-diplomacy-answers-settled.png");
                } catch (Throwable error) {
                    failure.set(error);
                } finally { done.countDown(); }
            }));
            assertTrue("Diplomacy UI integration timed out", done.await(120, TimeUnit.SECONDS));
            if (failure.get() != null) throw new AssertionError("Diplomacy UI integration", failure.get());
        }
    }

    @Test public void acceptedHumanDemandAppearsInTheBattlefieldResults() throws Exception {
        SourceBattleCleanupInstrumentedTest.runInGame(app -> {
            GameSetup setup = new GameSetup(129L);
            setup.setDifficulty(0);
            for (int leader = 0; leader < 4; leader++) assertTrue(setup.toggleOpponent(leader));
            GameState game = new GameState(setup);
            game.selectAction(GameState.Action.ATTACK);
            assertTrue(game.configureAttack(1, 4, WeaponId.SPY1));
            assertTrue(game.selectSpyBuilding("factory"));
            assertTrue(game.acceptSelectedAction());
            game.selectAction(GameState.Action.RESEARCH);
            assertTrue(game.selectResearchTechnology("spy3"));
            assertTrue(game.acceptSelectedAction());
            game.confirmTurn();

            queue(game, GameState.Action.RESOURCES);
            game.selectAction(GameState.Action.DIPLOMACY);
            assertTrue(game.selectDiplomacyTarget(2));
            assertTrue(game.selectDiplomacyOption(5));
            assertTrue(game.acceptSelectedAction());
            game.confirmTurn();
            assertEquals(129, game.getHuman().moneyMillions);
            assertNotNull(game.getPendingDiplomacyProposal(2));

            SettingsSaveLoadInstrumentedTest.installMatch(app, game);
            queue(game, GameState.Action.SKIP);
            queue(game, GameState.Action.SKIP);
            invoke(app, "synchronizeTurnControls");
            advance(app, 10);
            Rectangle confirm = (Rectangle) field("confirmButton").get(app);
            tap(app, confirm.x + confirm.width / 2, confirm.y + confirm.height / 2);
            assertTrue(((ConfirmTurnAnimation) field("confirmTurnAnimation").get(app)).isPending());
            advance(app, 225);
            assertEquals(3, game.getTurn());
            assertEquals(219, game.getHuman().moneyMillions);
            assertTrue(game.getHuman().hasCeasefireWith(2));
            String answer = "Diplomacy was accepted. $ 90.000.000 was added to you bank account.";
            assertTrue(game.getMessages().contains(answer));
            assertFalse(game.getMessages(2).contains(answer));
            capture(app, "source-diplomacy-demand-answer-footer.png");
            assertTrue(((String) field("cachedMessageText").get(app)).contains(answer));
        });
    }

    private static void queue(GameState game, GameState.Action action) {
        game.selectAction(action);
        assertTrue(game.acceptSelectedAction());
    }

    private static void sourceTap(WorldDominationGame app, float x, float y) throws Exception {
        Rectangle modal = (Rectangle) field("modal").get(app);
        Rectangle fit = SourceActionMenuRenderer.fit(modal, new Rectangle());
        tap(app, fit.x + x * fit.width / 365, fit.y + fit.height - y * fit.height / 275);
    }

    private static byte[] responsePixels(WorldDominationGame app) throws Exception {
        SettingsSaveLoadInstrumentedTest.render(app);
        Rectangle modal = (Rectangle) field("modal").get(app);
        Viewport viewport = (Viewport) field("viewport").get(app);
        Vector2 bottomLeft = viewport.project(new Vector2(modal.x, modal.y));
        Vector2 topRight = viewport.project(new Vector2(modal.x + modal.width, modal.y + modal.height));
        return ScreenUtils.getFrameBufferPixels(Math.round(bottomLeft.x), Math.round(bottomLeft.y),
                Math.round(topRight.x - bottomLeft.x), Math.round(topRight.y - bottomLeft.y), true);
    }

    private static boolean detailsOpen(WorldDominationGame app) throws Exception {
        GameState game = (GameState) field("game").get(app);
        return game.getPendingHumanDiplomacyProposal() != null
                && !field("pendingDiplomacyMapOpen").getBoolean(app);
    }

    private static GameState saveAndReloadThroughSettings(WorldDominationGame app) throws Exception {
        File directory = SettingsSaveLoadInstrumentedTest.createStoreDirectory();
        GameSaveStore priorStore = (GameSaveStore) field("gameSaveStore").get(app);
        try {
            app.setGameSaveStore(AndroidGameSaveStore.create(directory));
            GameSettingsMenu settings = SettingsSaveLoadInstrumentedTest.openSettings(app);
            SettingsSaveLoadInstrumentedTest.tap(app, settings.save);
            assertEquals("Game saved. Turn 15.", settings.getStatus());
            assertTrue(detailsOpen(app));
            SettingsSaveLoadInstrumentedTest.tap(app, settings.load);
            assertTrue(settings.isConfirmingLoad());
            SettingsSaveLoadInstrumentedTest.tap(app, settings.confirm);
            assertEquals("Loaded turn 15.", settings.getStatus());
            SettingsSaveLoadInstrumentedTest.tap(app, settings.close);
            assertFalse(settings.isOpen());
            return SettingsSaveLoadInstrumentedTest.game(app);
        } finally {
            app.setGameSaveStore(priorStore);
            SettingsSaveLoadInstrumentedTest.removeStoreDirectory(directory);
        }
    }

    private static void tapMapDetails(WorldDominationGame app) throws Exception {
        SettingsSaveLoadInstrumentedTest.tap(app, (Rectangle) field("actionMapButton").get(app));
        SettingsSaveLoadInstrumentedTest.render(app);
    }

    private static void tap(WorldDominationGame app, float x, float y) throws Exception {
        Viewport viewport = (Viewport) field("viewport").get(app);
        Vector2 screen = viewport.project(new Vector2(x, y));
        int sx = Math.round(screen.x);
        int sy = Gdx.graphics.getHeight() - Math.round(screen.y);
        app.touchDown(sx, sy, 0, 0);
        app.touchUp(sx, sy, 0, 0);
    }

    private static void capture(WorldDominationGame app, String name) throws Exception {
        field("skipNextFrameDelta").setBoolean(app, true);
        app.render();
        int width = Gdx.graphics.getBackBufferWidth();
        int height = Gdx.graphics.getBackBufferHeight();
        Pixmap image = new Pixmap(width, height, Pixmap.Format.RGBA8888);
        image.getPixels().put(ScreenUtils.getFrameBufferPixels(0, 0, width, height, true));
        File directory = InstrumentationRegistry.getInstrumentation().getTargetContext()
                .getExternalFilesDir("beta-ui-evidence");
        assertNotNull(directory);
        try {
            PixmapIO.writePNG(Gdx.files.absolute(new File(directory, name).getAbsolutePath()), image);
        } finally { image.dispose(); }
    }

    private static void advance(WorldDominationGame app, int ticks) throws Exception {
        Method update = WorldDominationGame.class.getDeclaredMethod("fixedUpdate", float.class);
        update.setAccessible(true);
        for (int tick = 0; tick < ticks; tick++) update.invoke(app, 1f / 24f);
    }

    private static void invoke(WorldDominationGame app, String name) throws Exception {
        Method method = WorldDominationGame.class.getDeclaredMethod(name);
        method.setAccessible(true);
        method.invoke(app);
    }

    private static Field field(String name) throws Exception {
        Field result = WorldDominationGame.class.getDeclaredField(name);
        result.setAccessible(true);
        return result;
    }
}
