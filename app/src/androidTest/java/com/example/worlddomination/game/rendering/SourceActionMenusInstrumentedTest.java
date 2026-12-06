package com.example.worlddomination.game.rendering;

import com.example.worlddomination.testing.GameActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.audio.Sound;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.PixmapIO;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.ScreenUtils;
import com.badlogic.gdx.utils.JsonValue;
import com.badlogic.gdx.utils.StreamUtils;
import com.badlogic.gdx.utils.viewport.Viewport;
import com.example.worlddomination.MainActivity;
import com.example.worlddomination.game.WorldDominationGame;
import com.example.worlddomination.game.persistence.GameSaveCodec;
import com.example.worlddomination.game.assets.OriginalFlashAnimationAssets;
import com.example.worlddomination.game.audio.OriginalAudio;
import com.example.worlddomination.game.simulation.GameState;
import com.example.worlddomination.game.simulation.WeaponId;
import com.example.worlddomination.game.simulation.GameSetup;
import com.example.worlddomination.game.ui.EquipmentCatalog;
import com.example.worlddomination.game.ui.BattlefieldCityLayout;
import com.example.worlddomination.game.ui.ConfirmTurnAnimation;
import com.example.worlddomination.game.ui.ScrollPaneState;
import com.example.worlddomination.game.ui.SourceActionInstruction;
import com.example.worlddomination.game.ui.SourceActionMenuState;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.io.File;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import static org.junit.Assert.*;

/** Runs original menu controls through the real phone viewport and touch dispatcher. */
@RunWith(AndroidJUnit4.class)
public final class SourceActionMenusInstrumentedTest {
    @Test public void rivalCanReceiveAnotherOfferWhileItsPreviousOfferAwaitsAnAnswer() throws Exception {
        SourceBattleCleanupInstrumentedTest.runInGame(app -> {
            GameState state = SettingsSaveLoadInstrumentedTest.newMatch();
            SettingsSaveLoadInstrumentedTest.installMatch(app, state);
            render(app);
            Rectangle firstRival = ((Rectangle[]) field("portraitCards").get(app))[0];
            assertEquals(0, state.getPlayerState(1).getLeaderId());
            assertEquals(1, state.getPlayerState(2).getLeaderId());

            for (int option = 0; option < 2; option++) {
                assertEquals(option, state.getTurn());
                assertFalse(state.getHuman().hasCeasefireWith(1));
                if (option == 1) {
                    GameState.DiplomacyProposal earlier = state.getPendingDiplomacyProposal(1);
                    assertNotNull(earlier);
                    assertEquals(0, earlier.optionIndex);
                }

                tap(app, firstRival);
                assertEquals(GameState.Action.DIPLOMACY, state.getSelectedAction());
                assertTrue("Rival portrait selects the leader on turn " + (option + 1),
                        menu(app).hasLeader());
                assertEquals(1, state.getSelectedTargetPlayer());
                sourceControlTap(app, "diplomacy", option == 0 ? "btn1" : "btn2");
                assertEquals(option, state.getSelectedDiplomacyOption());
                assertTrue(menu(app).isAcceptVisible());
                capture(app, "pending-diplomacy-offer-" + (option + 1) + ".png");
                accept(app, state, GameState.Action.DIPLOMACY);
                assertEquals(1, state.getQueuedTargetPlayer(0));

                begin(app, GameState.Action.RESOURCES);
                tap(app, (Rectangle) field("modalAccept").get(app));
                assertEquals(GameState.Action.RESOURCES, state.getQueuedAction(1));
                confirmAndFinishPlayback(app, state);
                assertEquals(option + 1, state.getTurn());
            }

            GameState.DiplomacyProposal replacement = state.getPendingDiplomacyProposal(1);
            assertNotNull(replacement);
            assertEquals(1, replacement.optionIndex);
            assertEquals(2, state.getHuman().getCeasefireTurnsWith(1));
            assertTrue(state.getMessages().contains("Diplomacy was accepted."));
            capture(app, "pending-diplomacy-after-turn-2.png");

            begin(app, GameState.Action.RESOURCES);
            tap(app, (Rectangle) field("modalAccept").get(app));
            begin(app, GameState.Action.MASS_MEDIA);
            showDetails(app);
            sourceTap(app, 307, 258);
            assertEquals(GameState.Action.RESOURCES, state.getQueuedAction(0));
            assertEquals(GameState.Action.MASS_MEDIA, state.getQueuedAction(1));
            confirmAndFinishPlayback(app, state);
            assertNull(state.getPendingDiplomacyProposal(1));
            assertEquals(5, state.getHuman().getCeasefireTurnsWith(1));
            capture(app, "pending-diplomacy-after-turn-3.png");
        });
    }

    private static void confirmAndFinishPlayback(WorldDominationGame app, GameState game)
            throws Exception {
        Method update = WorldDominationGame.class.getDeclaredMethod("fixedUpdate", float.class);
        update.setAccessible(true);
        ConfirmTurnAnimation confirm = (ConfirmTurnAnimation) field("confirmTurnAnimation").get(app);
        TurnPlaybackSequence playback = (TurnPlaybackSequence) field("turnPlaybackSequence").get(app);
        int turn = game.getTurn();
        for (int tick = 0; tick < 30; tick++) {
            update.invoke(app, 1f / 24f);
            if (confirm.getFrame() == ConfirmTurnAnimation.OPEN_FRAME && !confirm.isAnimating()) break;
        }
        assertEquals("Two queued actions open the hatch on turn " + (turn + 1),
                ConfirmTurnAnimation.OPEN_FRAME, confirm.getFrame());
        tap(app, (Rectangle) field("confirmButton").get(app));
        assertTrue("Confirm touch closes the hatch on turn " + (turn + 1), confirm.isPending());
        for (int tick = 0; tick < 2000 && (game.getTurn() == turn || playback.isBlockingInput()); tick++) {
            update.invoke(app, 1f / 24f);
        }
        assertEquals("The confirmed turn resolves", turn + 1, game.getTurn());
        assertFalse("Battle playback returns control", playback.isBlockingInput());
        render(app);
    }

    @Test
    public void propagandaConfirmationWrapsAndPlacesTheOriginalStrengthField() throws Exception {
        SourceBattleCleanupInstrumentedTest.runInGame(app -> {
            GameState state = fresh(app);
            begin(app, GameState.Action.PROPAGANDA);
            cityTap(app, 1, 2);
            assertEquals("propaganda2", menu(app).getKey());
            assertEquals(65, state.getHuman().religion);

            // Original phone pixels measured from the left and top of the selected
            // card's lower orange border, then converted to source units.
            capture(app, "source-propaganda-strength-65.png");
            assertPropagandaStrengthInk(app, 65, new float[]{7.02f, 103.53f, -28.12f, -19.77f},
                    new float[]{97.83f, 103.53f, -17.13f, -10.54f}, 7.02f, 102.48f, 25.48f);
            state.getHuman().religion = 0;
            capture(app, "source-propaganda-strength-0.png");
            assertPropagandaStrengthInk(app, 0, new float[]{11.84f, 103.53f, -28.12f, -19.77f},
                    new float[]{97.83f, 103.53f, -17.13f, -10.54f}, 11.23f, 102.48f, 17.66f);
            state.getHuman().religion = 100;
            capture(app, "source-propaganda-strength-100.png");
            assertPropagandaStrengthInk(app, 100, new float[]{19.3f, 103.97f, -28.12f, -19.77f},
                    new float[]{80.28f, 103.53f, -17.13f, -10.54f}, 19.65f, 96.87f, 40.58f);
        });
    }

    @Test @SuppressWarnings("unchecked")
    public void disabledResourcesTapKeepsProductionOpenAndAcceptable() throws Exception {
        SourceBattleCleanupInstrumentedTest.runInGame(app -> {
            GameState state = fresh(app);
            Field disabled = GameState.PlayerState.class.getDeclaredField("bioloadedActions");
            disabled.setAccessible(true);
            ((Set<GameState.Action>) disabled.get(state.getHuman())).add(GameState.Action.RESOURCES);
            state.selectAction(GameState.Action.MASS_MEDIA);
            assertTrue(state.acceptSelectedAction());
            int funds = state.getTurnMoneyMillions();

            begin(app, GameState.Action.PRODUCTION);
            Rectangle[] sliders = (Rectangle[]) field("productionSliderHitTargets").get(app);
            tap(app, sliders[5]); // Soldier slider.
            int investment = state.getProductionPercent("soldier");
            assertTrue("An investment was selected by touch", investment > 0);
            int reservedBudget = state.getSelectedProductionTotalBudgetMillions();

            Rectangle resources = ((Rectangle[]) field("navRows").get(app))[GameState.Action.RESOURCES.ordinal()];
            Rectangle navigation = (Rectangle) field("navViewport").get(app);
            assertTrue(navigation.contains(resources.x + resources.width / 2f,
                    resources.y + resources.height / 2f));
            tap(app, resources);
            assertTrue("Keep the production dialog open", field("modalOpen").getBoolean(app));
            assertEquals(GameState.Action.PRODUCTION, state.getSelectedAction());
            assertEquals(investment, state.getProductionPercent("soldier"));
            assertEquals(GameState.Action.MASS_MEDIA, state.getQueuedAction(0));
            assertEquals(funds, state.getTurnMoneyMillions());

            tap(app, (Rectangle) field("productionAccept").get(app));
            assertEquals(GameState.Action.PRODUCTION, state.getQueuedAction(1));
            assertFalse(field("modalOpen").getBoolean(app));
            assertEquals(funds - reservedBudget, state.getTurnMoneyMillions());

            List<String> queuedMessages = List.copyOf(state.getMessages());
            Rectangle technology = ((Rectangle[]) field("navRows").get(app))[GameState.Action.RESEARCH.ordinal()];
            assertTrue(navigation.contains(technology.x + technology.width / 2f,
                    technology.y + technology.height / 2f));
            tap(app, technology);
            WeaponId preview = (WeaponId) field("selectedEquipment").get(app);
            assertTrue("Test with stocked equipment", state.getAvailableWeaponStock(0, WeaponId.ROCKET1) > 0);
            equipment(app, "rocket1");
            assertEquals(preview, field("selectedEquipment").get(app));
            assertNull(state.getSelectedAction());
            assertEquals(GameState.Action.MASS_MEDIA, state.getQueuedAction(0));
            assertEquals(GameState.Action.PRODUCTION, state.getQueuedAction(1));
            assertEquals(funds - reservedBudget, state.getTurnMoneyMillions());
            assertEquals(queuedMessages, state.getMessages());

            Rectangle production = ((Rectangle[]) field("navRows").get(app))[GameState.Action.PRODUCTION.ordinal()];
            tap(app, production);
            assertEquals(GameState.Action.MASS_MEDIA, state.getQueuedAction(0));
            assertNull(state.getQueuedAction(1));
            assertEquals(funds, state.getTurnMoneyMillions());
        });
    }

    @Test @SuppressWarnings("unchecked")
    public void technologyControlAcceptsResearchWithCanonicalTechnologyHazard() throws Exception {
        SourceBattleCleanupInstrumentedTest.runInGame(app -> {
            GameState state = fresh(app);
            Field lockField = GameState.PlayerState.class.getDeclaredField("bioloadedActions");
            lockField.setAccessible(true);
            Set<GameState.Action> hazards = (Set<GameState.Action>) lockField.get(state.getHuman());
            hazards.add(GameState.Action.RESEARCH);
            hazards.add(GameState.Action.RESOURCES);
            int budget = state.getTurnMoneyMillions();

            begin(app, GameState.Action.RESEARCH);
            assertTrue(field("modalOpen").getBoolean(app));
            render(app);
            Rectangle[] cards = (Rectangle[]) field("technologyCards").get(app);
            String[] choices = (String[]) field("researchChoiceByCard").get(app);
            int soldierCard = Arrays.asList(choices).indexOf("soldier2");
            assertTrue("The soldier upgrade is visible", soldierCard >= 0);
            tap(app, cards[soldierCard]);
            assertEquals("soldier2", state.getSelectedTechnology());
            tap(app, (Rectangle) field("technologyAccept").get(app));

            assertEquals(GameState.Action.RESEARCH, state.getQueuedAction(0));
            assertEquals(budget - 10, state.getTurnMoneyMillions());
            assertTrue(state.isActionBioloaded(0, GameState.Action.RESEARCH));
            assertFalse(state.isHumanActionControlBioloaded(GameState.Action.RESEARCH));
            assertTrue(state.isHumanActionControlBioloaded(GameState.Action.RESOURCES));
        });
    }

    @Test public void navigationRowsPlaySourceSwitchCues() throws Exception {
        SourceBattleCleanupInstrumentedTest.runInGame(app -> {
            GameState state = fresh(app);
            OriginalAudio audio = (OriginalAudio) field("audio").get(app);
            Field soundField = OriginalAudio.class.getDeclaredField("sounds");
            soundField.setAccessible(true);
            @SuppressWarnings("unchecked")
            Map<OriginalAudio.Cue, Sound> sounds = (Map<OriginalAudio.Cue, Sound>) soundField.get(audio);
            Map<OriginalAudio.Cue, Sound> originals = new EnumMap<>(OriginalAudio.Cue.class);
            List<String> starts = new ArrayList<>();
            OriginalAudio.Cue[] navigationCues = {OriginalAudio.Cue.ACTION_SWITCH,
                    OriginalAudio.Cue.ACTION_SWITCH_OFF, OriginalAudio.Cue.ACTION_OPEN,
                    OriginalAudio.Cue.ACTION_CLOSE};
            for (OriginalAudio.Cue cue : navigationCues) {
                Sound recorder = (Sound) Proxy.newProxyInstance(Sound.class.getClassLoader(),
                        new Class<?>[]{Sound.class}, (proxy, method, args) -> {
                            if (method.getName().equals("play")) {
                                starts.add(cue.name() + "@" + args[2]);
                                return 1L;
                            }
                            return null;
                        });
                originals.put(cue, sounds.put(cue, recorder));
            }
            try {
                for (GameState.Action action : GameState.Action.navigationValues()) {
                    starts.clear();
                    begin(app, action);
                    assertEquals(action.label, Collections.singletonList("ACTION_SWITCH@-0.8"), starts);
                    if (action == GameState.Action.RESOURCES) {
                        starts.clear();
                        tapNavigationRow(app, action);
                        assertNull(state.getSelectedAction());
                        assertFalse(field("modalOpen").getBoolean(app));
                        assertEquals(Collections.singletonList("ACTION_SWITCH_OFF@-0.8"), starts);
                    }
                }
                begin(app, GameState.Action.RESOURCES);
                tap(app, (Rectangle) field("modalAccept").get(app));
                assertEquals(GameState.Action.RESOURCES, state.getQueuedAction(0));
                starts.clear();
                tapNavigationRow(app, GameState.Action.RESOURCES);
                assertEquals(Arrays.asList("ACTION_SWITCH_OFF@-0.8", "ACTION_OPEN@0.0"), starts);
                assertNull(state.getQueuedAction(0));
                assertNull(state.getSelectedAction());
            } finally {
                for (Map.Entry<OriginalAudio.Cue, Sound> original : originals.entrySet()) {
                    if (original.getValue() == null) sounds.remove(original.getKey());
                    else sounds.put(original.getKey(), original.getValue());
                }
            }
        });
    }

    @Test public void allNinePhoneNavigationRowsOpenTheirSourceViews() throws Exception {
        SourceBattleCleanupInstrumentedTest.runInGame(app -> {
            GameSetup setup = new GameSetup(0L);
            setup.setDifficulty(1);
            setup.setPlayerColor(1);
            setup.setStartingBuilding(2);
            for (int leader = 0; leader < 4; leader++) assertTrue(setup.toggleOpponent(leader));
            GameState state = new GameState(setup);
            Method activate = WorldDominationGame.class.getDeclaredMethod("activateGame", GameState.class);
            activate.setAccessible(true);
            activate.invoke(app, state);
            double initialRandom = state.createPresentationRandomCopy().nextDouble();
            int initialFunds = state.getTurnMoneyMillions();
            Rectangle modeButton = (Rectangle) field("actionMapButton").get(app);
            Rectangle messagePanel = (Rectangle) field("messagePanel").get(app);
            Rectangle modal = (Rectangle) field("modal").get(app);
            assertFalse("MAP clears the authored dialog and its budget", modeButton.overlaps(modal));
            assertFalse("The center control clears the console", modeButton.overlaps(messagePanel));
            Method fixedUpdate = WorldDominationGame.class.getDeclaredMethod("fixedUpdate", float.class);
            fixedUpdate.setAccessible(true);
            for (int tick = 0; tick < SourceActionInstruction.DURATION_TICKS; tick++) {
                fixedUpdate.invoke(app, 1f / 24f);
            }
            List<String> initialMessages = List.of("Welcome, commander. Select two actions.");
            assertEquals(initialMessages, state.getMessages());
            Method centerCaption = WorldDominationGame.class.getDeclaredMethod("centerViewButtonText");
            centerCaption.setAccessible(true);
            assertNull(centerCaption.invoke(app));
            byte[] idleConsole = readConsole(app);
            GameState.Action[] rows = GameState.Action.navigationValues();
            assertEquals(9, rows.length);
            // Seed-zero RealTest phone center frames 2, 6, 10, 14, 55, 18, 66, 72 and 79.
            String[] sourceMenus = {null, null, null, "religion-chr", "attackSelect",
                    "preAttackSelect", "defenseSelect", "propaganda1", "diplomacy"};
            for (GameState.Action action : rows) {
                begin(app, action);
                if (sourceMenus[action.ordinal()] != null) {
                    assertEquals(action.label, sourceMenus[action.ordinal()], menu(app).getKey());
                }
                String name = "nav-" + action.name().toLowerCase(java.util.Locale.ROOT);
                capture(app, name + "-entry.png");
                if (action == GameState.Action.PROPAGANDA) {
                    assertNull("A transparent target frame has no alternate details", centerCaption.invoke(app));
                    assertSelectedBattlefieldIsVisible(action.label, app);
                    tapFormerConsoleButtons(app);
                    assertEquals("propaganda1", menu(app).getKey());
                    cityTap(app, 1, 0);
                    assertEquals("propaganda2", menu(app).getKey());
                }
                assertTrue(action.label, field("modalOpen").getBoolean(app));
                assertEquals(action.label, "MAP", centerCaption.invoke(app));
                assertArrayEquals(action.label + " Details console", idleConsole, readConsole(app));
                tapFormerConsoleButtons(app);
                assertTrue(action.label, field("modalOpen").getBoolean(app));
                assertEquals(action, state.getSelectedAction());

                tap(app, modeButton);
                assertFalse(action.label, field("modalOpen").getBoolean(app));
                assertEquals(action.label, "DETAILS", centerCaption.invoke(app));
                assertEquals(action, state.getSelectedAction());
                assertSelectedBattlefieldIsVisible(action.label, app);
                assertArrayEquals(action.label + " Map console", idleConsole, readConsole(app));
                tapFormerConsoleButtons(app);
                assertFalse(action.label, field("modalOpen").getBoolean(app));
                assertEquals(action, state.getSelectedAction());
                if (action == GameState.Action.MASS_MEDIA || action == GameState.Action.DEFENSE) {
                    capture(app, name + "-map.png");
                }
                tap(app, modeButton);
                assertTrue(action.label, field("modalOpen").getBoolean(app));
                assertEquals(action, state.getSelectedAction());
                assertEquals(0, state.getQueuedActionCount());
                assertEquals(initialFunds, state.getTurnMoneyMillions());
                assertEquals(initialMessages, state.getMessages());
                assertEquals(initialRandom, state.createPresentationRandomCopy().nextDouble(), 0d);
            }
        });
    }


    @Test public void propagandaCityPressKeepsTargetThroughDragAndRelease() throws Exception {
        SourceBattleCleanupInstrumentedTest.runInGame(app -> {
            GameState state = installFourRivalTargetingMatch(app);
            begin(app, GameState.Action.PROPAGANDA);

            Viewport viewport = (Viewport) field("viewport").get(app);
            Rectangle map = (Rectangle) field("mapBounds").get(app);
            BattlefieldCityRenderer cities = (BattlefieldCityRenderer) field("cityRenderer").get(app);
            Vector2 own = cityTouch(viewport, map, cities, state, 0, 0);
            Vector2 rival = cityTouch(viewport, map, cities, state, 1, 0);
            Vector2 otherRival = cityTouch(viewport, map, cities, state, 2, 3);
            Vector2[] edge = adjacentBlankAndCity(viewport, map, cities, state, rival,
                    BattlefieldCityLayout.CITIES_PER_PLAYER);
            assertEquals(1f, edge[0].dst2(edge[1]), 0f);
            assertEquals(-1, cityAtTouch(viewport, map, cities, state, edge[0]));
            assertEquals(BattlefieldCityLayout.CITIES_PER_PLAYER,
                    cityAtTouch(viewport, map, cities, state, edge[1]));

            OriginalAudio audio = (OriginalAudio) field("audio").get(app);
            boolean restoreDisabled = !audio.isSoundEnabled();
            if (restoreDisabled) audio.toggleSound();
            try (SourceBattleAudioProbe cues = new SourceBattleAudioProbe(audio)) {
                cues.instrumentOneShot(OriginalAudio.Cue.UNIT_SELECT, "59_interface_select unit bleep.wav");
                cues.instrumentOneShot(OriginalAudio.Cue.ACTION_ACCEPT, "64_interface_Accept action bleep.wav");

                app.touchDown((int) edge[0].x, (int) edge[0].y, 0, 0);
                app.touchDragged((int) edge[1].x, (int) edge[1].y, 0);
                app.touchUp((int) edge[1].x, (int) edge[1].y, 0, 0);
                assertFalse("A blank press cannot acquire the city under its one-pixel release",
                        state.canAcceptPropaganda());
                assertTrue(menu(app).isMapSelection());
                assertTrue(cues.voices.isEmpty());

                app.touchDown((int) own.x, (int) own.y, 0, 0);
                assertFalse(state.canAcceptPropaganda());
                assertEquals("Own city still opens the population rollover", 0,
                        field("populationPopupCity").getInt(app));
                assertSingleCityCue(cues, 0);
                app.touchUp((int) own.x, (int) own.y, 0, 0);
                assertEquals("Own-city release is silent", 1, cues.voices.size());

                Vector2 cancel = screenTouch(viewport, sourcePoint(app, 55, 258));
                Vector2 accept = screenTouch(viewport, sourcePoint(app, 307, 258));
                for (Vector2 release : new Vector2[]{otherRival, cancel, accept}) {
                    int priorCues = cues.voices.size();
                    app.touchDown((int) rival.x, (int) rival.y, 0, 0);
                    assertTrue("An eligible rival must be selected on DOWN", state.canAcceptPropaganda());
                    assertSingleCityCue(cues, priorCues);
                    assertEquals("propaganda2", menu(app).getKey());
                    assertTrue(field("modalOpen").getBoolean(app));
                    render(app);

                    if (release == cancel || release == accept) {
                        SourceActionMenuRenderer renderer =
                                (SourceActionMenuRenderer) field("sourceActionMenuRenderer").get(app);
                        Vector2 world = viewport.unproject(new Vector2(release));
                        assertEquals(release == cancel ? "btnCancel" : "btnAccept",
                                renderer.controlAt((Rectangle) field("modal").get(app),
                                        world.x, world.y, state, menu(app)));
                    }
                    app.touchDragged((int) release.x, (int) release.y, 0);
                    app.touchUp((int) release.x, (int) release.y, 0, 0);
                    assertTrue("Release must leave the confirmation draft intact",
                            state.canAcceptPropaganda());
                    assertEquals(1, state.getSelectedTargetPlayer());
                    assertEquals(0, state.getSelectedTargetCity());
                    assertEquals(0, state.getQueuedActionCount());
                    assertEquals("Rival-city drag and release are silent", priorCues + 1, cues.voices.size());

                    if (release == otherRival) capture(app, "source-propaganda-target-after-drag.png");
                    if (release != accept) {
                        sourceControlTap(app, "propaganda2", "btnCancel");
                        assertNull(state.getSelectedAction());
                        begin(app, GameState.Action.PROPAGANDA);
                    }
                }

                int priorCues = cues.voices.size();
                app.touchDown((int) accept.x, (int) accept.y, 0, 0);
                assertEquals("The authored center Accept queues on press", 1, state.getQueuedActionCount());
                assertEquals(priorCues + 1, cues.voices.size());
                app.touchUp((int) accept.x, (int) accept.y, 0, 0);
                assertEquals(1, state.getQueuedActionCount());
                assertEquals(GameState.Action.PROPAGANDA, state.getQueuedAction(0));
                assertEquals(1, state.getQueuedTargetPlayer(0));
                assertEquals(0, state.getQueuedTargetCity(0));
                assertEquals("Separate Accept emits exactly one cue", priorCues + 1, cues.voices.size());
                assertEquals(OriginalAudio.Cue.ACTION_ACCEPT, cues.voices.get(priorCues).cue);
            } finally {
                if (restoreDisabled) audio.toggleSound();
            }
        });
    }


    @Test public void directAttackCityPressKeepsArmedTargetThroughDragAndRelease() throws Exception {
        SourceBattleCleanupInstrumentedTest.runInGame(app -> {
            GameState state = installFourRivalTargetingMatch(app);
            assertEquals("Seed zero starts with a usable Soldier", 1,
                    state.getAvailableWeaponStock(0, WeaponId.SOLDIER1));
            begin(app, GameState.Action.ATTACK);
            equipment(app, "soldier1");
            assertEquals("attack1", menu(app).getKey());
            assertEquals(WeaponId.SOLDIER1, state.getSelectedAttackWeapon());

            Viewport viewport = (Viewport) field("viewport").get(app);
            Rectangle map = (Rectangle) field("mapBounds").get(app);
            BattlefieldCityRenderer cities = (BattlefieldCityRenderer) field("cityRenderer").get(app);
            Vector2 rival = cityTouch(viewport, map, cities, state, 1, 0);
            Vector2 otherRival = cityTouch(viewport, map, cities, state, 2, 3);
            Vector2 accept = screenTouch(viewport, sourcePoint(app, 307, 258));
            String confirmation = "attack2-soldier1";

            for (Vector2 release : new Vector2[]{otherRival, accept}) {
                app.touchDown((int) rival.x, (int) rival.y, 0, 0);
                assertEquals("An armed Direct Attack chooses its city on DOWN",
                        confirmation, menu(app).getKey());
                assertTrue(menu(app).isAcceptVisible());
                assertEquals(1, state.getSelectedTargetPlayer());
                assertEquals(0, state.getSelectedTargetCity());
                render(app);
                if (release == accept) {
                    SourceActionMenuRenderer renderer =
                            (SourceActionMenuRenderer) field("sourceActionMenuRenderer").get(app);
                    Vector2 world = viewport.unproject(new Vector2(release));
                    assertEquals("btnAccept", renderer.controlAt((Rectangle) field("modal").get(app),
                            world.x, world.y, state, menu(app)));
                }

                app.touchDragged((int) release.x, (int) release.y, 0);
                app.touchUp((int) release.x, (int) release.y, 0, 0);
                assertEquals(confirmation, menu(app).getKey());
                assertEquals(1, state.getSelectedTargetPlayer());
                assertEquals(0, state.getSelectedTargetCity());
                assertEquals(0, state.getQueuedActionCount());

                if (release == otherRival) {
                    sourceControlTap(app, confirmation, "btnCancel");
                    assertNull(state.getSelectedAction());
                    begin(app, GameState.Action.ATTACK);
                    equipment(app, "soldier1");
                    assertEquals("attack1", menu(app).getKey());
                }
            }

            sourceControlTap(app, confirmation, "btnAccept");
            assertEquals(1, state.getQueuedActionCount());
            assertEquals(GameState.Action.ATTACK, state.getQueuedAction(0));
            assertEquals(1, state.getQueuedTargetPlayer(0));
            assertEquals(0, state.getQueuedTargetCity(0));
            assertEquals(WeaponId.SOLDIER1, state.getQueuedWeaponName(0));
        });
    }


    @Test public void preparedRocketCityPressKeepsOriginalTargetThroughDrag() throws Exception {
        SourceBattleCleanupInstrumentedTest.runInGame(app -> {
            GameState state = installFourRivalTargetingMatch(app);
            assertEquals(1, state.getAvailableWeaponStock(0, WeaponId.ROCKET1));
            assertEquals(1, state.getAvailableWeaponStock(0, WeaponId.WARHEAD1));
            begin(app, GameState.Action.PREPARED_ATTACK);
            equipment(app, "rocket1");
            sourceControlTap(app, "preAttack-rocket1", "btnAccept");
            assertTrue(state.isQueuedCarrierPreparation(0));
            begin(app, GameState.Action.RESOURCES);
            tap(app, (Rectangle) field("modalAccept").get(app));
            confirmAndFinishPlayback(app, state);
            while (state.getPendingHumanDiplomacyProposal() != null) {
                assertTrue(state.respondToDiplomacyProposal(false));
            }
            assertEquals(WeaponId.ROCKET1, state.getPreparedCarrierName(0));

            begin(app, GameState.Action.PREPARED_ATTACK);
            equipment(app, "warhead1");
            assertAutomaticCityTargeting(app, "preAttack4");
            Viewport viewport = (Viewport) field("viewport").get(app);
            Rectangle map = (Rectangle) field("mapBounds").get(app);
            BattlefieldCityRenderer cities = (BattlefieldCityRenderer) field("cityRenderer").get(app);
            Vector2 rival = cityTouch(viewport, map, cities, state, 1, 0);
            Vector2 otherRival = cityTouch(viewport, map, cities, state, 2, 3);
            Vector2 accept = screenTouch(viewport, sourcePoint(app, 307, 258));

            OriginalAudio audio = (OriginalAudio) field("audio").get(app);
            boolean restoreDisabled = !audio.isSoundEnabled();
            if (restoreDisabled) audio.toggleSound();
            try (SourceBattleAudioProbe cues = new SourceBattleAudioProbe(audio)) {
                cues.instrumentOneShot(OriginalAudio.Cue.UNIT_SELECT, "59_interface_select unit bleep.wav");
                app.touchDown((int) rival.x, (int) rival.y, 0, 0);
                assertEquals("preAttack3-warhead", menu(app).getKey());
                assertEquals(WeaponId.WARHEAD1, state.getSelectedPreparedPayload());
                assertTrue(menu(app).isAcceptVisible());
                assertSingleCityCue(cues, 0);
                assertEquals(1, state.getSelectedTargetPlayer());
                assertEquals(0, state.getSelectedTargetCity());
                render(app);
                SourceActionMenuRenderer renderer =
                        (SourceActionMenuRenderer) field("sourceActionMenuRenderer").get(app);
                Vector2 acceptWorld = viewport.unproject(new Vector2(accept));
                assertEquals("btnAccept", renderer.controlAt((Rectangle) field("modal").get(app),
                        acceptWorld.x, acceptWorld.y, state, menu(app)));

                app.touchDragged((int) otherRival.x, (int) otherRival.y, 0);
                app.touchDragged((int) accept.x, (int) accept.y, 0);
                app.touchUp((int) accept.x, (int) accept.y, 0, 0);
                assertEquals("preAttack3-warhead", menu(app).getKey());
                assertEquals(WeaponId.WARHEAD1, state.getSelectedPreparedPayload());
                assertSingleCityCue(cues, 0);
                assertEquals(1, state.getSelectedTargetPlayer());
                assertEquals(0, state.getSelectedTargetCity());
                assertEquals(0, state.getQueuedActionCount());
            } finally {
                if (restoreDisabled) audio.toggleSound();
            }

            sourceControlTap(app, "preAttack3-warhead", "btnAccept");
            assertEquals(1, state.getQueuedActionCount());
            assertEquals(GameState.Action.PREPARED_ATTACK, state.getQueuedAction(0));
            assertEquals(WeaponId.ROCKET1, state.getQueuedWeaponName(0));
            assertEquals(0, state.getAvailableWeaponStock(0, WeaponId.WARHEAD1));
            assertEquals(1, state.getQueuedTargetPlayer(0));
            assertEquals(0, state.getQueuedTargetCity(0));

            begin(app, GameState.Action.RESOURCES);
            tap(app, (Rectangle) field("modalAccept").get(app));
            confirmAndFinishPlayback(app, state);
            assertEquals(2, state.getTurn());
        });
    }


    private static void assertSingleCityCue(SourceBattleAudioProbe cues, int priorCues) {
        assertEquals("City gesture emits one cue", priorCues + 1, cues.voices.size());
        SourceBattleAudioProbe.Voice voice = cues.voices.get(priorCues);
        assertEquals(OriginalAudio.Cue.UNIT_SELECT, voice.cue);
        assertEquals("City bleep is centered", 0f, voice.initialPan, 0f);
    }

    private static GameState installFourRivalTargetingMatch(WorldDominationGame app) throws Exception {
        GameSetup setup = new GameSetup(0L);
        setup.setDifficulty(1);
        for (int leader = 0; leader < 4; leader++) assertTrue(setup.toggleOpponent(leader));
        GameState state = new GameState(setup);
        SettingsSaveLoadInstrumentedTest.installMatch(app, state);
        return state;
    }


    private static Vector2 cityTouch(Viewport viewport, Rectangle map, BattlefieldCityRenderer cities,
                                     GameState state, int player, int city) {
        int address = player * BattlefieldCityLayout.CITIES_PER_PLAYER + city;
        Vector2 anchor = screenTouch(viewport, new Vector2(BattlefieldCityLayout.x(map, player, city),
                BattlefieldCityLayout.y(map, player, city)));
        for (int up = 0; up < 12; up++) {
            Vector2 point = new Vector2(anchor.x, anchor.y - up);
            if (cityAtTouch(viewport, map, cities, state, point) == address) return point;
        }
        throw new AssertionError("No playable sprite at city " + address);
    }

    private static Vector2[] adjacentBlankAndCity(Viewport viewport, Rectangle map,
                                                  BattlefieldCityRenderer cities, GameState state,
                                                  Vector2 origin, int address) {
        for (Vector2 direction : new Vector2[]{Vector2.X, new Vector2(-1, 0), Vector2.Y, new Vector2(0, -1)}) {
            Vector2 inside = new Vector2(origin);
            Vector2 next = new Vector2(origin).add(direction);
            for (int step = 0; step < viewport.getScreenHeight() / 6; step++) {
                int hit = cityAtTouch(viewport, map, cities, state, next);
                if (hit == -1) return new Vector2[]{next, inside};
                if (hit != address) break;
                inside.set(next);
                next.add(direction);
            }
        }
        throw new AssertionError("No adjacent blank pixel inside the battlefield");
    }

    private static int cityAtTouch(Viewport viewport, Rectangle map, BattlefieldCityRenderer cities,
                                   GameState state, Vector2 screen) {
        Vector2 world = viewport.unproject(new Vector2(screen));
        return map.contains(world) ? cities.hitTest(world.x, world.y, map, state) : -2;
    }

    private static Vector2 screenTouch(Viewport viewport, Vector2 world) {
        Vector2 screen = viewport.project(world);
        return screen.set(Math.round(screen.x), Gdx.graphics.getHeight() - Math.round(screen.y));
    }

    @Test public void diplomacyCenterControlsOwnEachPressAcrossPanelChanges() throws Exception {
        SourceBattleCleanupInstrumentedTest.runInGame(app -> {
            GameState game = installFourRivalTargetingMatch(app);
            begin(app, GameState.Action.DIPLOMACY);
            Viewport viewport = (Viewport) field("viewport").get(app);
            Vector2 leader = screenTouch(viewport, sourcePoint(app, 50, 80));
            Vector2 offer = screenTouch(viewport, sourcePoint(app, 70, 169));
            Vector2 accept = screenTouch(viewport, sourcePoint(app, 307, 258));
            Vector2 cancel = screenTouch(viewport, sourcePoint(app, 55, 258));
            app.touchDown((int) leader.x, (int) leader.y, 0, 0);
            assertTrue("The portrait chooses the rival on press", menu(app).hasLeader());
            assertEquals(1, game.getSelectedTargetPlayer());
            app.touchDragged((int) offer.x, (int) offer.y, 0);
            app.touchUp((int) offer.x, (int) offer.y, 0, 0);
            assertFalse(menu(app).hasOption());

            app.touchDown((int) offer.x, (int) offer.y, 0, 0);
            assertTrue("The offer is selected on press", menu(app).hasOption());
            assertEquals(0, game.getSelectedDiplomacyOption());
            app.touchUp((int) accept.x, (int) accept.y, 0, 0);
            assertEquals(0, game.getQueuedActionCount());

            int budget = game.getHuman().turnMoneyMillions;
            app.touchDown((int) accept.x, (int) accept.y, 0, 0);
            assertEquals(GameState.Action.DIPLOMACY, game.getQueuedAction(0));
            assertEquals(1, game.getQueuedTargetPlayer(0));
            assertEquals(budget - 10, game.getHuman().turnMoneyMillions);
            byte[] settled = GameSaveCodec.encode(game);
            app.touchDragged((int) cancel.x, (int) cancel.y, 0);
            app.touchUp((int) cancel.x, (int) cancel.y, 0, 0);
            assertArrayEquals("Releasing over Cancel cannot change the accepted offer",
                    settled, GameSaveCodec.encode(game));
        });
    }


    @Test public void showingMapDuringNonTargetingActionsKeepsCityButtonsInactive() throws Exception {
        SourceBattleCleanupInstrumentedTest.runInGame(app -> {
            GameState state = installFourRivalTargetingMatch(app);
            Viewport viewport = (Viewport) field("viewport").get(app);
            Rectangle map = (Rectangle) field("mapBounds").get(app);
            BattlefieldCityRenderer cities = (BattlefieldCityRenderer) field("cityRenderer").get(app);
            Vector2 own = cityTouch(viewport, map, cities, state, 0, 0);
            Vector2 rival = cityTouch(viewport, map, cities, state, 1, 0);
            SourceActionInstruction instruction = (SourceActionInstruction) field("sourceActionInstruction").get(app);
            OriginalAudio audio = (OriginalAudio) field("audio").get(app);
            try (SourceBattleAudioProbe cues = new SourceBattleAudioProbe(audio)) {
                cues.instrumentOneShot(OriginalAudio.Cue.UNIT_SELECT, "59_interface_select unit bleep.wav");
                for (GameState.Action action : new GameState.Action[]{
                        GameState.Action.PRODUCTION, GameState.Action.RESEARCH, GameState.Action.MASS_MEDIA}) {
                    begin(app, action);
                    showMap(app);
                    int before = cues.voices.size();
                    byte[] draft = GameSaveCodec.encode(state);
                    String message = instruction.getText();
                    for (Vector2 city : new Vector2[]{own, rival}) {
                        int x = Math.round(city.x), y = Math.round(city.y);
                        app.mouseMoved(x, y);
                        assertEquals(action + " map has no city rollover", -1, field("populationPopupCity").getInt(app));
                        app.touchDown(x, y, 0, 0);
                        app.touchUp(x, y, 0, 0);
                        assertEquals(action + " map cannot play the city cue", before, cues.voices.size());
                        assertEquals(message, instruction.getText());
                        assertArrayEquals(action + " map cannot select an island or target", draft,
                                GameSaveCodec.encode(state));
                    }
                    showDetails(app);
                }
            }
        });
    }

    @Test public void phoneMapAndDetailsKeepDraftsAndRestoreBattlefield() throws Exception {
        SourceBattleCleanupInstrumentedTest.runInGame(app -> {
            GameState state = fresh(app);
            Rectangle modeButton = (Rectangle) field("actionMapButton").get(app);
            int initialFunds = state.getTurnMoneyMillions();
            double nextRandom = state.createPresentationRandomCopy().nextDouble();

            begin(app, GameState.Action.PROPAGANDA);
            assertSelectedBattlefieldIsVisible("Propaganda targeting", app);
            cityTap(app, 1, 0);
            assertTrue(field("modalOpen").getBoolean(app));
            byte[][] detailsPixels = readBattlefieldMargins(app);
            showMap(app);
            byte[][] mapPixels = readBattlefieldMargins(app);
            assertFalse("DETAILS covers the left island margin",
                    Arrays.equals(mapPixels[0], detailsPixels[0]));
            assertFalse("DETAILS covers the right island margin",
                    Arrays.equals(mapPixels[1], detailsPixels[1]));
            showDetails(app);

            TurnPlaybackSequence playback = (TurnPlaybackSequence) field("turnPlaybackSequence").get(app);
            playback.begin(Collections.emptyList());
            assertBattlefieldMargins("Turn playback takes priority over DETAILS", mapPixels, app);
            playback.reset();
            assertBattlefieldMargins("DETAILS returns after playback", detailsPixels, app);
            showMap(app);
            assertEquals(GameState.Action.PROPAGANDA, state.getSelectedAction());
            assertBattlefieldMargins("MAP restores both battlefield margins", mapPixels, app);

            begin(app, GameState.Action.RESEARCH);
            assertTrue(field("modalOpen").getBoolean(app));
            render(app);
            Rectangle[] cards = (Rectangle[]) field("technologyCards").get(app);
            String[] choices = (String[]) field("researchChoiceByCard").get(app);
            int available = 0;
            while (available < choices.length && (choices[available] == null
                    || !state.isResearchAvailable(choices[available]))) available++;
            assertTrue(available < choices.length);
            tap(app, cards[available]);
            List<String> draft = state.getSelectedResearchTechnologies();
            assertEquals(1, draft.size());
            int cost = state.getSelectedResearchCostMillions();
            assertTrue(cost > 0);
            showMap(app);
            tap(app, (Rectangle) field("technologyAccept").get(app));
            assertEquals(0, state.getQueuedActionCount());
            assertEquals(draft, state.getSelectedResearchTechnologies());
            assertEquals(initialFunds, state.getTurnMoneyMillions());
            begin(app, GameState.Action.RESEARCH);
            assertTrue("The selected row also restores Details", field("modalOpen").getBoolean(app));
            assertEquals(draft, state.getSelectedResearchTechnologies());
            tap(app, (Rectangle) field("technologyAccept").get(app));
            assertEquals(GameState.Action.RESEARCH, state.getQueuedAction(0));
            assertEquals(initialFunds - cost, state.getTurnMoneyMillions());
            assertEquals(nextRandom, state.createPresentationRandomCopy().nextDouble(), 0d);

            state = fresh(app);
            begin(app, GameState.Action.PRODUCTION);
            tap(app, (Rectangle) field("helpButton").get(app));
            assertBattlefieldMargins("Help DETAILS uses the phone panel", detailsPixels, app);
            BattlefieldFlagRenderer flags = (BattlefieldFlagRenderer) field("flagRenderer").get(app);
            int flagFrame = flags.getFrameIndex();
            Method fixedUpdate = WorldDominationGame.class.getDeclaredMethod("fixedUpdate", float.class);
            fixedUpdate.setAccessible(true);
            fixedUpdate.invoke(app, 1f / 24f);
            assertNotEquals("The battlefield clock continues behind DETAILS", flagFrame, flags.getFrameIndex());
            tap(app, modeButton);
            byte[][] helpMapPixels = readBattlefieldMargins(app);
            assertFalse("Help MAP exposes the battlefield over the existing draft",
                    Arrays.deepEquals(detailsPixels, helpMapPixels));
            tap(app, modeButton);
            assertBattlefieldMargins("Reopening Help DETAILS covers the battlefield", detailsPixels, app);
            tap(app, modeButton);
            assertBattlefieldMargins("Help MAP restores both battlefield margins", helpMapPixels, app);
            app.keyDown(com.badlogic.gdx.Input.Keys.BACK);
            assertEquals(GameState.Action.PRODUCTION, state.getSelectedAction());
            assertTrue(field("modalOpen").getBoolean(app));

            state = fresh(app);
            stock(state, WeaponId.SOLDIER1, 1);
            begin(app, GameState.Action.ATTACK);
            equipment(app, "soldier1");
            assertAutomaticCityTargeting(app, "attack1");
            byte[][] targetingPixels = readBattlefieldMargins(app);
            cityTap(app, 0, 0);
            assertEquals("attack1", menu(app).getKey());
            assertFalse(state.hasSelectedActionCityTarget());
            cityTap(app, 1, 0);
            assertTrue(field("modalOpen").getBoolean(app));
            assertEquals("attack2-soldier1", menu(app).getKey());
            assertFalse("The authored confirmation replaces the live map",
                    Arrays.deepEquals(targetingPixels, readBattlefieldMargins(app)));
            cityTap(app, 2, 0);
            assertEquals(1, state.getSelectedTargetPlayer());
            showMap(app);
            begin(app, GameState.Action.ATTACK);
            assertTrue(field("modalOpen").getBoolean(app));
            assertEquals(1, state.getSelectedTargetPlayer());
            sourceTap(app, 55, 258);
            assertNull(state.getSelectedAction());
            assertEquals(1, state.getAvailableWeaponStock(0, WeaponId.SOLDIER1));
            assertEquals(0, state.getQueuedActionCount());
        });
    }

    @Test public void stockShortcutsRetargetQueuedSoldierAndLastPayload() throws Exception {
        JsonValue source;
        try (InputStream fixture = InstrumentationRegistry.getInstrumentation().getContext()
                .getAssets().open("source-stock-shortcut-reselection.json")) {
            source = new JsonReader().parse(fixture);
        }
        SourceBattleCleanupInstrumentedTest.runInGame(app -> {
            retargetFromStock(app, source.get("direct"), GameState.Action.ATTACK, WeaponId.SOLDIER1);
            JsonValue prepared = source.get("prepared");
            retargetFromStock(app, prepared, GameState.Action.PREPARED_ATTACK,
                    WeaponId.fromSourceId(prepared.getString("weapon")));
        });
    }

    private static void retargetFromStock(WorldDominationGame app, JsonValue trace,
                                          GameState.Action action, WeaponId stockName) throws Exception {
        GameSetup setup = new GameSetup(trace.getLong("seed"));
        setup.setDifficulty(trace.getInt("difficulty"));
        for (JsonValue leader : trace.get("opponents")) assertTrue(setup.toggleOpponent(leader.asInt()));
        GameState state = new GameState(setup);
        state.selectAction(GameState.Action.PRODUCTION);
        boolean prepared = action == GameState.Action.PREPARED_ATTACK;
        if (prepared) {
            int allocation = trace.getInt("allocation");
            assertTrue(state.configureProductionSlider("warhead", allocation));
            assertTrue(state.configureProductionSlider("rockets", allocation));
        } else {
            assertTrue(state.configureProductionSlider("soldier", 100));
        }
        assertTrue(state.acceptSelectedAction());
        state.selectAction(GameState.Action.MASS_MEDIA);
        assertTrue(state.acceptSelectedAction());
        state.confirmTurn();
        if (prepared) {
            rejectStockTraceOffers(state, trace.get("priorOffers"));
            state.selectAction(GameState.Action.PREPARED_ATTACK);
            assertTrue(state.configurePreparedCarrier(WeaponId.ROCKET1));
            assertTrue(state.acceptSelectedAction());
            state.selectAction(GameState.Action.RESOURCES);
            assertTrue(state.acceptSelectedAction());
            state.confirmTurn();
        }
        rejectStockTraceOffers(state, trace.get("offers"));
        Method activate = WorldDominationGame.class.getDeclaredMethod("activateGame", GameState.class);
        activate.setAccessible(true);
        activate.invoke(app, state);
        assertStockTrace(app, state, trace.get("initial"), stockName, null, null);

        int target = trace.getInt("target");
        int firstCity = trace.get("cities").getInt(0);
        equipment(app, stockName.sourceId());
        assertAutomaticCityTargeting(app, prepared ? "preAttack4" : "attack1");
        cityTap(app, target, firstCity);
        assertTrue(field("modalOpen").getBoolean(app));
        sourceTap(app, 307, 258);
        assertStockTrace(app, state, trace.get("first"), stockName, null, action);
        assertEquals(target, state.getQueuedTargetPlayer(0));
        assertEquals(firstCity, state.getQueuedTargetCity(0));

        equipment(app, stockName.sourceId());
        assertStockTrace(app, state, trace.get("reselected"), stockName, action, null);
        assertEquals(stockName, menu(app).getSelectedEquipment());
        assertEquals(-1, state.getSelectedMapCityIndex());
        assertFalse(state.hasSelectedActionCityTarget());
        assertFalse(menu(app).isAcceptVisible());
        if (prepared) assertEquals(WeaponId.ROCKET1, state.getPreparedCarrierName(0));

        int newCity = trace.get("cities").getInt(1);
        assertAutomaticCityTargeting(app, prepared ? "preAttack4" : "attack1");
        cityTap(app, target, newCity);
        assertTrue(field("modalOpen").getBoolean(app));
        sourceTap(app, 307, 258);
        assertStockTrace(app, state, trace.get("replaced"), stockName, null, action);
        assertEquals(target, state.getQueuedTargetPlayer(0));
        assertEquals(newCity, state.getQueuedTargetCity(0));
    }

    private static void rejectStockTraceOffers(GameState state, JsonValue offers) {
        for (JsonValue offer : offers) {
            GameState.DiplomacyProposal proposal = state.getPendingHumanDiplomacyProposal();
            assertNotNull(proposal);
            assertEquals(offer.getInt("leader"), proposal.proposerId);
            assertEquals(offer.getInt("option"), proposal.optionIndex);
            assertTrue(state.respondToDiplomacyProposal(false));
        }
        assertNull(state.getPendingHumanDiplomacyProposal());
    }

    private static void assertStockTrace(WorldDominationGame app, GameState state, JsonValue frame,
                                         WeaponId equipment, GameState.Action draft, GameState.Action firstSlot)
            throws Exception {
        assertEquals(frame.name, draft, state.getSelectedAction());
        assertEquals(frame.name, firstSlot, state.getQueuedAction(0));
        assertNull(frame.name, state.getQueuedAction(1));
        assertEquals(frame.name, frame.getInt("funds"), state.getHuman().moneyMillions);
        assertEquals(frame.name, frame.getInt("inStock"), state.getWeaponStock(0, equipment));
        assertEquals(frame.name, frame.getInt("displayStock"), menu(app).availableStock(state, equipment));
        assertEquals(frame.name, frame.getDouble("rng"), state.createPresentationRandomCopy().nextDouble(), 0d);
    }

    @Test public void readyPlaneQueuesBiologicalPayloadForTheTouchedCity() throws Exception {
        SourceBattleCleanupInstrumentedTest.runInGame(app -> {
            GameState state = activateMenuVariantGame(app);
            stock(state, WeaponId.PLANE1, 1);
            stock(state, WeaponId.BIOLOAD1, 1);
            begin(app, GameState.Action.PREPARED_ATTACK);
            equipment(app, "plane1");
            sourceControlTap(app, "preAttack-plane1", "btnAccept");
            assertTrue(state.isQueuedCarrierPreparation(0));
            begin(app, GameState.Action.RESOURCES);
            tap(app, (Rectangle) field("modalAccept").get(app));
            assertEquals(GameState.Action.RESOURCES, state.getQueuedAction(1));
            state.confirmTurn();
            assertEquals(WeaponId.PLANE1, state.getPreparedCarrierName(0));
            assertNull(state.getPendingHumanDiplomacyProposal());

            begin(app, GameState.Action.PREPARED_ATTACK);
            equipment(app, "bioload1");
            assertAutomaticCityTargeting(app, "preAttack4");
            assertEquals(WeaponId.BIOLOAD1, menu(app).getSelectedEquipment());
            assertEquals(0, state.getQueuedActionCount());
            assertEquals(1, state.getAvailableWeaponStock(0, WeaponId.BIOLOAD1));

            cityTap(app, 1, 1);
            assertEquals("preAttack3-bioload", menu(app).getKey());
            assertEquals(WeaponId.BIOLOAD1, state.getSelectedPreparedPayload());
            assertEquals(1, state.getSelectedTargetPlayer());
            assertEquals(1, state.getSelectedTargetCity());
            assertEquals(0, state.getQueuedActionCount());
            capture(app, "source-prepared-bioload-confirmation.png");
            assertEquals("10 megaton", renderedActionText(app, "text1"));
            sourceControlTap(app, "preAttack3-bioload", "btnAccept");
            assertEquals(1, state.getQueuedActionCount());
            assertEquals(GameState.Action.PREPARED_ATTACK, state.getQueuedAction(0));
            assertEquals(1, state.getQueuedTargetPlayer(0));
            assertEquals(1, state.getQueuedTargetCity(0));
            assertEquals(WeaponId.PLANE1, state.getQueuedWeaponName(0));
            assertFalse(state.isQueuedCarrierPreparation(0));
            assertEquals(0, state.getAvailableWeaponStock(0, WeaponId.BIOLOAD1));
            assertEquals(1, state.getWeaponStock(0, WeaponId.BIOLOAD1));
        });
    }

    @Test public void selectedAntiRocketPaintsTheTwoSourceDefenseIcons() throws Exception {
        SourceBattleCleanupInstrumentedTest.runInGame(app -> {
            GameState state = activateMenuVariantGame(app);
            stock(state, WeaponId.ANTI_ROCKET, 1);
            stock(state, WeaponId.ANTI_AIR, 1);
            begin(app, GameState.Action.DEFENSE);
            equipment(app, "antiRocket");
            assertEquals(WeaponId.ANTI_ROCKET, state.getSelectedDefenseWeapon());
            assertEquals("defense-antiRocket", menu(app).getKey());
            capture(app, "source-defense-antiRocket.png");
            try (InputStream input = InstrumentationRegistry.getInstrumentation().getContext()
                    .getAssets().open("source-action-menu-variants/antiRocket.png")) {
                byte[] encoded = StreamUtils.copyStreamToByteArray(input);
                Pixmap oracle = new Pixmap(encoded, 0, encoded.length);
                try {
                    Rectangle selectedIcon = new Rectangle(26, 69, 65, 44);
                    Rectangle noteIcon = new Rectangle(198, 142, 62, 41);
                    double selectedCard = defenseArtworkError(app, oracle, new Rectangle(155, 34, 16, 18), 0);
                    double noteCard = defenseArtworkError(app, oracle, new Rectangle(327, 109, 14, 16), 0);
                    assertTrue("Selected card corner source error " + selectedCard, selectedCard < 10);
                    assertTrue("Note card corner source error " + noteCard, noteCard < 10);
                    double selected = defenseArtworkError(app, oracle, selectedIcon, 0);
                    double note = defenseArtworkError(app, oracle, noteIcon, 0);
                    assertTrue("Selected Anti Rocket icon source error " + selected, selected < 12);
                    assertTrue("Anti Air note icon source error " + note, note < 12);
                    assertTrue("A five-unit shift of the selected icon relative to its card fails",
                            defenseArtworkError(app, oracle, selectedIcon, 5) > 20);

                    equipment(app, "antiAir");
                    assertEquals("defense-antiAir", menu(app).getKey());
                    capture(app, "source-defense-antiRocket-wrong-equipment.png");
                    assertTrue("Swapped selection fails the same source icon comparison",
                            defenseArtworkError(app, oracle, selectedIcon, 0) > 20);
                    assertTrue("Swapped note fails the same source icon comparison",
                            defenseArtworkError(app, oracle, noteIcon, 0) > 20);
                } finally {
                    oracle.dispose();
                }
            }
        });
    }

    private static GameState activateMenuVariantGame(WorldDominationGame app) throws Exception {
        GameSetup setup = new GameSetup(0L);
        setup.setDifficulty(1);
        setup.setStartingBuilding(2);
        assertTrue(setup.toggleOpponent(0));
        GameState state = new GameState(setup);
        Method activate = WorldDominationGame.class.getDeclaredMethod("activateGame", GameState.class);
        activate.setAccessible(true);
        activate.invoke(app, state);
        return state;
    }

    private static double defenseArtworkError(WorldDominationGame app, Pixmap expected, Rectangle region,
            float simulatedShiftX) throws Exception {
        Rectangle fit = SourceActionMenuRenderer.fit((Rectangle) field("modal").get(app), new Rectangle());
        Viewport viewport = (Viewport) field("viewport").get(app);
        Vector2 origin = viewport.project(new Vector2(fit.x, fit.y + fit.height));
        Vector2 end = viewport.project(new Vector2(fit.x + fit.width, fit.y));
        float scaleX = (end.x - origin.x) / 365f;
        float scaleY = (origin.y - end.y) / 275f;
        // The source renderer puts the unit-scale center clip at (200.05, 136.05) on stage.
        // The oracle starts at (205, 135). The atlas draws the clip in its local coordinates.
        // Use one fixed registration for card corners and icons, with no pixel-dependent alignment.
        float offsetX = 4.95f + simulatedShiftX;
        int left = (int) Math.floor(origin.x + (region.x + offsetX) * scaleX);
        int bottom = (int) Math.floor(origin.y - (region.y + region.height - 1.05f) * scaleY);
        int width = (int) Math.ceil(origin.x + (region.x + region.width + offsetX) * scaleX) - left;
        int height = (int) Math.ceil(origin.y - (region.y - 1.05f) * scaleY) - bottom;
        byte[] actual = ScreenUtils.getFrameBufferPixels(left, bottom, width, height, false);
        long error = 0;
        int channels = 0;
        for (int y = 0; y < height; y++) {
            int sourceY = (int) ((origin.y - (bottom + y + 0.5f)) / scaleY + 1.05f);
            for (int x = 0; x < width; x++) {
                int sourceX = (int) ((left + x + 0.5f - origin.x) / scaleX - offsetX);
                int rgb = expected.getPixel(sourceX, sourceY);
                int pixel = (y * width + x) * 4;
                error += Math.abs((actual[pixel] & 255) - (rgb >>> 24));
                error += Math.abs((actual[pixel + 1] & 255) - (rgb >>> 16 & 255));
                error += Math.abs((actual[pixel + 2] & 255) - (rgb >>> 8 & 255));
                channels += 3;
            }
        }
        return error / (double) channels;
    }

    @Test public void originalMenusSelectTargetsEquipmentAndQueueAllFiveActions() throws Exception {
        try (GameActivityScenario scenario = GameActivityScenario.launch(MainActivity.class)) {
            CountDownLatch done = new CountDownLatch(1);
            AtomicReference<Throwable> failure = new AtomicReference<>();
            scenario.onActivity(activity -> Gdx.app.postRunnable(() -> {
                try {
                    WorldDominationGame app = (WorldDominationGame) Gdx.app.getApplicationListener();
                    invoke(app, "initializeGameplayAssets");
                    Object splash = field("splashState").get(app);
                    splash.getClass().getMethod("dismiss").invoke(splash);
                    GameState state = fresh(app);
                    begin(app, GameState.Action.MASS_MEDIA);
                    assertEquals("religion-chr", menu(app).getKey());
                    assertEquals(65, state.getHuman().religion);
                    assertEquals(20, state.getMassMediaPreviewGain());
                    assertTrue(field("modalOpen").getBoolean(app));
                    capture(app, "source-mass-media.png");
                    sourceTap(app, 307, 258);
                    assertEquals(GameState.Action.MASS_MEDIA, state.getQueuedAction(0));
                    state = fresh(app);
                    begin(app, GameState.Action.DIPLOMACY);
                    assertSourceDiplomacyPortraits(app);
                    sourceTap(app, 50, 80);
                    assertSelectionAudio(app, 70, 169, OriginalAudio.Cue.UNIT_SELECT);
                    assertTrue(menu(app).hasLeader()); assertTrue(menu(app).hasOption());
                    assertEquals(1, state.getSelectedTargetPlayer());
                    capture(app, "source-diplomacy.png"); accept(app, state, GameState.Action.DIPLOMACY);

                    state = fresh(app); begin(app, GameState.Action.PROPAGANDA);
                    assertEquals("propaganda1", menu(app).getKey());
                    assertSelectedBattlefieldIsVisible("Select a propaganda city", app);
                    cityTap(app, 1, 2);
                    assertEquals("propaganda2", menu(app).getKey());
                    assertTrue(field("modalOpen").getBoolean(app));
                    capture(app, "source-propaganda.png"); accept(app, state, GameState.Action.PROPAGANDA);

                    state = fresh(app);
                    stock(state, WeaponId.ANTI_AIR, 1);
                    stock(state, WeaponId.ANTI_ROCKET, 1);
                    begin(app, GameState.Action.DEFENSE);
                    assertEquals("defenseSelect", menu(app).getKey());
                    sourceTap(app, 55, 258);
                    sourceTap(app, 307, 258);
                    assertEquals(GameState.Action.DEFENSE, state.getSelectedAction());
                    assertEquals(0, state.getQueuedActionCount());

                    equipment(app, "antiRocket");
                    assertEquals("defense-antiRocket", menu(app).getKey());
                    assertTrue(field("modalOpen").getBoolean(app));
                    sourceTap(app, 55, 258);
                    assertNull(state.getSelectedAction());
                    assertEquals(1, state.getAvailableWeaponStock(0, WeaponId.ANTI_ROCKET));
                    assertEquals(0, state.getQueuedActionCount());

                    begin(app, GameState.Action.DEFENSE);
                    equipment(app, "antiAir");
                    assertEquals("defense-antiAir", menu(app).getKey());
                    showMap(app);
                    assertEquals(WeaponId.ANTI_AIR, state.getSelectedDefenseWeapon());
                    showDetails(app);
                    assertTrue(field("modalOpen").getBoolean(app));
                    assertEquals(WeaponId.ANTI_AIR, state.getSelectedDefenseWeapon());
                    capture(app, "source-defense.png");
                    sourceTap(app, 307, 258);
                    assertEquals(GameState.Action.DEFENSE, state.getQueuedAction(0));
                    assertEquals(1, state.getWeaponStock(0, WeaponId.ANTI_AIR));
                    assertEquals(0, state.getAvailableWeaponStock(0, WeaponId.ANTI_AIR));
                    assertEquals(1, state.getAvailableWeaponStock(0, WeaponId.ANTI_ROCKET));

                    state = fresh(app); stock(state, WeaponId.SOLDIER1, 1); begin(app, GameState.Action.ATTACK);
                    assertEquals("attackSelect", menu(app).getKey()); equipment(app, "soldier1");
                    assertAutomaticCityTargeting(app, "attack1");
                    capture(app, "source-direct-attack-targeting.png");
                    cityTap(app, 1, 0);
                    assertEquals("attack2-soldier1", menu(app).getKey());
                    assertTrue(field("modalOpen").getBoolean(app));
                    capture(app, "source-direct-attack.png"); accept(app, state, GameState.Action.ATTACK);

                    state = fresh(app); begin(app, GameState.Action.ATTACK); equipment(app, "spy1");
                    assertAutomaticCityTargeting(app, "attack1");
                    capture(app, "source-spy-targeting.png");
                    cityTap(app, 1, 0);
                    assertTrue(field("modalOpen").getBoolean(app));
                    assertSelectionAudio(app, 313, 138, OriginalAudio.Cue.UNIT_SELECT);
                    assertEquals("factory", state.getSelectedSpyBuilding());
                    assertTrue(menu(app).getKey().startsWith("attack-spy-"));
                    capture(app, "source-spy.png");

                    state = fresh(app); stock(state, WeaponId.ROCKET1, 1); stock(state, WeaponId.WARHEAD1, 1);
                    begin(app, GameState.Action.PREPARED_ATTACK); equipment(app, "rocket1");
                    assertEquals("preAttack-rocket1", menu(app).getKey());
                    showDetails(app);
                    capture(app, "source-prepared-step-one.png");
                    accept(app, state, GameState.Action.PREPARED_ATTACK);
                    state.selectAction(GameState.Action.RESOURCES); assertTrue(state.acceptSelectedAction());
                    state.confirmTurn();
                    while (state.getPendingHumanDiplomacyProposal() != null) assertTrue(state.respondToDiplomacyProposal(false));
                    begin(app, GameState.Action.PREPARED_ATTACK);
                    equipment(app, "warhead1");
                    assertAutomaticCityTargeting(app, "preAttack4");
                    app.keyDown(com.badlogic.gdx.Input.Keys.BACK);
                    assertEquals("preCancel", menu(app).getKey());
                    assertTrue(field("modalOpen").getBoolean(app));
                    sourceTap(app, 55, 258);
                    assertNull(state.getSelectedAction());
                    assertEquals(WeaponId.ROCKET1, state.getPreparedCarrierName(0));
                    begin(app, GameState.Action.PREPARED_ATTACK);
                    equipment(app, "warhead1");
                    assertAutomaticCityTargeting(app, "preAttack4");
                    capture(app, "source-prepared-attack-targeting.png");
                    cityTap(app, 1, 1); assertEquals("preAttack3-warhead", menu(app).getKey());
                    assertTrue(field("modalOpen").getBoolean(app));
                    capture(app, "source-prepared-step-two.png");
                    accept(app, state, GameState.Action.PREPARED_ATTACK);

                    state = fresh(app); stock(state, WeaponId.SOLDIER1, 2);
                    equipment(app, "soldier1");
                    assertEquals(GameState.Action.ATTACK, state.getSelectedAction());
                    assertEquals("attack1", menu(app).getKey());
                    equipment(app, "soldier1"); assertEquals("attackSelect", menu(app).getKey());
                    assertNull(menu(app).getSelectedEquipment());
                    assertNull(field("selectedEquipment").get(app));
                    equipment(app, "soldier1");
                    assertAutomaticCityTargeting(app, "attack1");
                    app.keyDown(com.badlogic.gdx.Input.Keys.BACK);
                    assertNull(state.getSelectedAction());

                    state = fresh(app); stock(state, WeaponId.SHIP, 1); stock(state, WeaponId.WARHEAD1, 1);
                    begin(app, GameState.Action.PREPARED_ATTACK); equipment(app, "ship");
                    accept(app, state, GameState.Action.PREPARED_ATTACK);
                    state.selectAction(GameState.Action.RESOURCES); assertTrue(state.acceptSelectedAction());
                    state.confirmTurn();
                    while (state.getPendingHumanDiplomacyProposal() != null) assertTrue(state.respondToDiplomacyProposal(false));
                    begin(app, GameState.Action.RESOURCES);
                    Rectangle resourceAccept = (Rectangle) field("modalAccept").get(app);
                    tap(app, resourceAccept.x + resourceAccept.width / 2,
                            resourceAccept.y + resourceAccept.height / 2);
                    assertEquals(GameState.Action.RESOURCES, state.getQueuedAction(0));
                    assertNull(state.getQueuedAction(1));
                    int shipTurnFunds = state.getHuman().moneyMillions;
                    int shipTurnBudget = state.getHuman().turnMoneyMillions;
                    // Match the source callback diagnostic's injection boundaries;
                    // this exercises UI settlement, not legal stock acquisition.
                    stock(state, WeaponId.WARHEAD1, 2);
                    begin(app, GameState.Action.PREPARED_ATTACK);
                    showMap(app);
                    equipment(app, "warhead1");
                    assertAutomaticCityTargeting(app, "preAttack4-ship");
                    assertPaintedShipTargetingControls(app, state);
                    assertEquals(WeaponId.SHIP, state.getPreparedCarrierName(0));
                    assertEquals(2, state.getAvailableWeaponStock(0, WeaponId.WARHEAD1));
                    Viewport shipViewport = (Viewport) field("viewport").get(app);
                    Rectangle shipMap = (Rectangle) field("mapBounds").get(app);
                    BattlefieldCityRenderer shipCities = (BattlefieldCityRenderer) field("cityRenderer").get(app);
                    Vector2 shipTarget = cityTouch(shipViewport, shipMap, shipCities, state, 1, 0);
                    Vector2 otherShipTarget = cityTouch(shipViewport, shipMap, shipCities, state, 1, 1);
                    app.touchDown((int) shipTarget.x, (int) shipTarget.y, 0, 0);
                    assertEquals("ship1-1", menu(app).getKey());
                    assertTrue(menu(app).isAcceptVisible());
                    assertEquals("One city press records one armed strike", 1, state.getSelectedShipStrikeCount());
                    assertEquals(1, state.getSelectedShipPayloadUseCount(WeaponId.WARHEAD1));
                    app.touchDragged((int) otherShipTarget.x, (int) otherShipTarget.y, 0);
                    app.touchUp((int) otherShipTarget.x, (int) otherShipTarget.y, 0, 0);
                    assertEquals(1, state.getSelectedShipStrikeCount());
                    assertEquals(1, state.getSelectedShipPayloadUseCount(WeaponId.WARHEAD1));
                    GameState.ShipStrike selectedStrike = state.getSelectedShipStrikes().get(0);
                    assertEquals(1, selectedStrike.targetPlayerId);
                    assertEquals(0, selectedStrike.cityIndex);
                    assertEquals(WeaponId.WARHEAD1, selectedStrike.payloadName);
                    assertEquals("The release leaves only Resources queued", 1, state.getQueuedActionCount());
                    capture(app, "source-ship-one-payload.png");
                    equipment(app, "warhead1");
                    assertAutomaticCityTargeting(app, "preAttack4-ship");
                    assertPaintedShipTargetingControls(app, state);
                    capture(app, "source-ship-targeting-with-orders.png");
                    SourceActionMenuRenderer shipRenderer =
                            (SourceActionMenuRenderer) field("sourceActionMenuRenderer").get(app);
                    Rectangle shipModal = (Rectangle) field("modal").get(app);
                    for (float staleFooterX : new float[]{55f, 307f}) {
                        Vector2 staleFooter = sourcePoint(app, staleFooterX, 258);
                        assertNull("Armed targeting has no footer hit at " + staleFooterX,
                                shipRenderer.controlAt(shipModal, staleFooter.x, staleFooter.y, state, menu(app)));
                        tap(app, staleFooter.x, staleFooter.y);
                        assertEquals("Stale footer taps leave Prepared Attack open",
                                GameState.Action.PREPARED_ATTACK, state.getSelectedAction());
                        assertEquals("No launch queues while the spare payload is armed",
                                1, state.getQueuedActionCount());
                        assertEquals(GameState.Action.RESOURCES, state.getQueuedAction(0));
                        assertNull(state.getQueuedAction(1));
                        assertEquals("preAttack4-ship", menu(app).getKey());
                        assertEquals(WeaponId.WARHEAD1, menu(app).getSelectedEquipment());
                        assertEquals(1, state.getSelectedShipStrikeCount());
                        assertEquals(1, state.getSelectedShipPayloadUseCount(WeaponId.WARHEAD1));
                        GameState.ShipStrike retained = state.getSelectedShipStrikes().get(0);
                        assertEquals(selectedStrike.targetPlayerId, retained.targetPlayerId);
                        assertEquals(selectedStrike.cityIndex, retained.cityIndex);
                        assertEquals(selectedStrike.payloadName, retained.payloadName);
                    }

                    equipment(app, "warhead1");
                    assertEquals("ship1-1", menu(app).getKey());
                    assertNull(menu(app).getSelectedEquipment());
                    assertTrue("Disarming the spare restores Accept", menu(app).isAcceptVisible());
                    assertEquals(1, state.getSelectedShipStrikeCount());
                    assertEquals(1, state.getSelectedShipPayloadUseCount(WeaponId.WARHEAD1));
                    assertEquals(1, state.getQueuedActionCount());
                    render(app);
                    Vector2 shipAccept = screenTouch(shipViewport, sourcePoint(app, 307, 258));
                    app.touchDown((int) shipAccept.x, (int) shipAccept.y, 0, 0);
                    assertEquals("Authored ship Accept queues on DOWN", 2, state.getQueuedActionCount());
                    assertEquals(1, state.getQueuedShipStrikeCount(1));
                    byte[] acceptedShip = GameSaveCodec.encode(state);
                    app.touchUp((int) shipAccept.x, (int) shipAccept.y, 0, 0);
                    assertArrayEquals("Ship Accept release is inert", acceptedShip, GameSaveCodec.encode(state));
                    assertEquals(2, state.getQueuedActionCount());
                    assertEquals(GameState.Action.RESOURCES, state.getQueuedAction(0));
                    assertEquals(GameState.Action.PREPARED_ATTACK, state.getQueuedAction(1));
                    assertEquals(1, state.getQueuedShipStrikeCount(1));
                    assertEquals(1, state.getQueuedShipStrikePlayer(1, 0));
                    assertEquals(0, state.getQueuedShipStrikeCity(1, 0));
                    assertEquals(1, state.getAvailableWeaponStock(0, WeaponId.WARHEAD1));
                    assertEquals(WeaponId.SHIP, state.getPreparedCarrierName(0));
                    assertEquals(0, state.getWeaponStock(0, WeaponId.SHIP));
                    assertEquals(2, state.getWeaponStock(0, WeaponId.WARHEAD1));
                    assertEquals(shipTurnFunds, state.getHuman().moneyMillions);
                    assertEquals(shipTurnBudget, state.getHuman().turnMoneyMillions);

                    // Use the real viewport/tube hit path, not removeQueuedAction.
                    render(app);
                    Rectangle secondTube = ((Rectangle[]) field("actionSlots").get(app))[1];
                    tap(app, secondTube.x + secondTube.width / 2,
                            secondTube.y + secondTube.height / 2);
                    assertEquals(1, state.getQueuedActionCount());
                    assertEquals(GameState.Action.RESOURCES, state.getQueuedAction(0));
                    assertNull(state.getQueuedAction(1));
                    assertEquals(1, state.getNextActionSlot());
                    assertEquals(WeaponId.SHIP, state.getPreparedCarrierName(0));
                    assertEquals(0, state.getWeaponStock(0, WeaponId.SHIP));
                    assertEquals(0, state.getSelectedShipStrikeCount());
                    assertEquals(0, state.getQueuedShipStrikeCount(1));
                    assertEquals(2, state.getWeaponStock(0, WeaponId.WARHEAD1));
                    assertEquals(2, state.getAvailableWeaponStock(0, WeaponId.WARHEAD1));
                    assertEquals(shipTurnFunds, state.getHuman().moneyMillions);
                    assertEquals(shipTurnBudget, state.getHuman().turnMoneyMillions);

                    begin(app, GameState.Action.PREPARED_ATTACK);
                    stock(state, WeaponId.WARHEAD2, 1);
                    equipment(app, "warhead2"); cityTap(app, 2, 0);
                    equipment(app, "warhead1");
                    assertAutomaticCityTargeting(app, "preAttack4-ship");
                    equipment(app, "warhead1");
                    assertEquals("ship1-1", menu(app).getKey());
                    assertNull(menu(app).getSelectedEquipment());
                    assertTrue("Disarming restores the authored Cancel", menu(app).isCancelVisible());
                    assertEquals(1, state.getSelectedShipPayloadUseCount(WeaponId.WARHEAD2));
                    render(app);
                    Vector2 shipCancel = screenTouch(shipViewport, sourcePoint(app, 55, 258));
                    app.touchDown((int) shipCancel.x, (int) shipCancel.y, 0, 0);
                    assertNull("Authored ship Cancel closes the draft on DOWN", state.getSelectedAction());
                    assertEquals(0, state.getSelectedShipStrikeCount());
                    assertEquals(1, state.getQueuedActionCount());
                    assertEquals(WeaponId.SHIP, state.getPreparedCarrierName(0));
                    assertEquals(1, state.getAvailableWeaponStock(0, WeaponId.WARHEAD2));
                    byte[] cancelledShip = GameSaveCodec.encode(state);
                    app.touchUp((int) shipCancel.x, (int) shipCancel.y, 0, 0);
                    assertArrayEquals("Ship Cancel release is inert", cancelledShip, GameSaveCodec.encode(state));

                    begin(app, GameState.Action.PREPARED_ATTACK);
                    equipment(app, "warhead2"); cityTap(app, 2, 0);
                    assertEquals("ship1-1", menu(app).getKey());
                    assertTrue(menu(app).isAcceptVisible());
                    assertEquals(2, state.getSelectedShipTargetPlayerId());
                    sourceTap(app, 307, 258);
                    assertEquals(2, state.getQueuedActionCount());
                    assertEquals(GameState.Action.RESOURCES, state.getQueuedAction(0));
                    assertEquals(GameState.Action.PREPARED_ATTACK, state.getQueuedAction(1));
                    assertEquals(1, state.getQueuedShipStrikeCount(1));
                    assertEquals(2, state.getQueuedShipStrikePlayer(1, 0));
                    assertEquals(0, state.getQueuedShipStrikeCity(1, 0));
                    assertEquals(WeaponId.SHIP, state.getPreparedCarrierName(0));
                    assertEquals(0, state.getWeaponStock(0, WeaponId.SHIP));
                    assertEquals(2, state.getAvailableWeaponStock(0, WeaponId.WARHEAD1));
                    assertEquals(1, state.getWeaponStock(0, WeaponId.WARHEAD2));
                    assertEquals(0, state.getAvailableWeaponStock(0, WeaponId.WARHEAD2));
                    assertEquals(shipTurnFunds, state.getHuman().moneyMillions);
                    assertEquals(shipTurnBudget, state.getHuman().turnMoneyMillions);
                    // Let the real presentation clock reveal both accepted labels.
                    Method tick = WorldDominationGame.class.getDeclaredMethod("fixedUpdate", float.class);
                    tick.setAccessible(true);
                    for (int frame = 0; frame < 11; frame++) tick.invoke(app, 1f / 24f);
                    com.example.worlddomination.game.ui.ActionSlotAnimation tubes =
                            (com.example.worlddomination.game.ui.ActionSlotAnimation)
                                    field("actionSlotAnimation").get(app);
                    assertEquals(GameState.Action.RESOURCES, tubes.getDisplayedAction(0));
                    assertEquals(GameState.Action.PREPARED_ATTACK, tubes.getDisplayedAction(1));
                    assertEquals(1f, tubes.getLabelAlpha(0), 0f);
                    assertEquals(1f, tubes.getLabelAlpha(1), 0f);
                    capture(app, "source-ship-tube-reselected.png");

                    state = fresh(app); begin(app, GameState.Action.DIPLOMACY);
                    state.getHuman().turnMoneyMillions = 0;
                    render(app);
                    assertEquals("Budget: $ 0", renderedActionText(app, "textFunds"));
                    assertEquals(0, state.getHuman().turnMoneyMillions);
                    capture(app, "source-diplomacy-zero-budget.png");
                    state.getHuman().turnMoneyMillions = -10;
                    render(app);
                    assertEquals("Budget: $ 0", renderedActionText(app, "textFunds"));
                    assertEquals(-10, state.getHuman().turnMoneyMillions);
                    state.getHuman().turnMoneyMillions = 0;
                    sourceTap(app, 50, 80);
                    assertSelectionAudio(app, 70, 169);
                    assertEquals("diplomacy_error", menu(app).getKey()); assertFalse(menu(app).hasOption());
                    capture(app, "source-diplomacy-unaffordable-option.png");
                    sourceControlTap(app, "diplomacy_error", "error_window/btnOK");
                    assertEquals("diplomacy", menu(app).getKey()); assertTrue(menu(app).hasLeader());
                    app.keyDown(com.badlogic.gdx.Input.Keys.BACK); assertNull(state.getSelectedAction());

                    state = fresh(app); assertTrue(state.submitDiplomacyProposal(1, 0, 0));
                    Rectangle modeButton = (Rectangle) field("actionMapButton").get(app);
                    tap(app, modeButton);
                    capture(app, "source-diplomacy-offer.png"); sourceTap(app, 307, 258);
                    assertNull(state.getPendingHumanDiplomacyProposal());
                    assertFalse("The source settles the answer on the next turn",
                            state.getHuman().hasCeasefireWith(1));
                    state = fresh(app); assertTrue(state.submitDiplomacyProposal(1, 0, 3));
                    state.getHuman().turnMoneyMillions = 0;
                    tap(app, modeButton);
                    capture(app, "source-diplomacy-demand.png");
                    tap(app, modeButton);
                    assertTrue(field("pendingDiplomacyMapOpen").getBoolean(app));
                    byte[] unpaid = GameSaveCodec.encode(state);
                    tapFormerConsoleButtons(app);
                    sourceTap(app, 307, 258);
                    sourceTap(app, 55, 258);
                    assertArrayEquals(unpaid, GameSaveCodec.encode(state));
                    assertFalse(menu(app).hasPendingError());

                    tap(app, modeButton);
                    assertFalse(field("pendingDiplomacyMapOpen").getBoolean(app));
                    sourceTap(app, 307, 258);
                    assertTrue(menu(app).hasPendingError());
                    assertArrayEquals(unpaid, GameSaveCodec.encode(state));
                    capture(app, "source-diplomacy-warning.png");
                    tap(app, modeButton);
                    assertTrue(field("pendingDiplomacyMapOpen").getBoolean(app));
                    assertTrue(menu(app).hasPendingError());
                    tap(app, modeButton);
                    sourceTap(app, 307, 258); assertTrue(menu(app).hasPendingError());
                    sourceControlTap(app, "diplomacy_error", "error_window/btnOK");
                    assertFalse(menu(app).hasPendingError());
                    assertFalse(field("pendingDiplomacyMapOpen").getBoolean(app));
                    sourceTap(app, 55, 258); assertNull(state.getPendingHumanDiplomacyProposal());
                } catch (Throwable error) {
                    failure.set(error);
                    android.util.Log.e("SourceMenuTest", "Original failure", error);
                    try {
                        WorldDominationGame app = (WorldDominationGame) Gdx.app.getApplicationListener();
                        com.badlogic.gdx.graphics.g2d.SpriteBatch batch =
                                (com.badlogic.gdx.graphics.g2d.SpriteBatch) field("batch").get(app);
                        if (batch.isDrawing()) batch.end();
                        field("game").set(app, null);
                    } catch (Exception cleanup) { error.addSuppressed(cleanup); }
                }
                finally { done.countDown(); }
            }));
            assertTrue("Source menu integration timed out", done.await(90, TimeUnit.SECONDS));
            if (failure.get() != null) throw new AssertionError("Original action menu integration", failure.get());
        }
    }
    private static void assertSelectionAudio(WorldDominationGame app, float x, float y,
                                             OriginalAudio.Cue... expected) throws Exception {
        OriginalAudio audio = (OriginalAudio) field("audio").get(app);
        Field soundField = OriginalAudio.class.getDeclaredField("sounds");
        soundField.setAccessible(true);
        @SuppressWarnings("unchecked")
        Map<OriginalAudio.Cue, Sound> sounds = (Map<OriginalAudio.Cue, Sound>) soundField.get(audio);
        Map<OriginalAudio.Cue, Sound> previous = new EnumMap<>(OriginalAudio.Cue.class);
        List<OriginalAudio.Cue> emitted = new ArrayList<>();
        for (OriginalAudio.Cue cue : new OriginalAudio.Cue[]{
                OriginalAudio.Cue.UNIT_SELECT, OriginalAudio.Cue.STOCK_SELECT}) {
            Sound recording = (Sound) Proxy.newProxyInstance(Sound.class.getClassLoader(),
                    new Class<?>[]{Sound.class}, (proxy, call, args) -> {
                        if ("play".equals(call.getName())) emitted.add(cue);
                        return call.getReturnType() == long.class ? 1L : null;
                    });
            previous.put(cue, sounds.put(cue, recording));
        }
        try {
            sourceTap(app, x, y);
            assertEquals("Original details-control audio", Arrays.asList(expected), emitted);
        } finally {
            for (Map.Entry<OriginalAudio.Cue, Sound> entry : previous.entrySet()) {
                if (entry.getValue() == null) sounds.remove(entry.getKey());
                else sounds.put(entry.getKey(), entry.getValue());
            }
        }
    }

    @Test public void authoredCancelPlaysCueInCenterAndPreparedPrompt() throws Exception {
        SourceBattleCleanupInstrumentedTest.runInGame(app -> {
            OriginalAudio audio = (OriginalAudio) field("audio").get(app);
            Field soundField = OriginalAudio.class.getDeclaredField("sounds");
            soundField.setAccessible(true);
            @SuppressWarnings("unchecked")
            Map<OriginalAudio.Cue, Sound> sounds = (Map<OriginalAudio.Cue, Sound>) soundField.get(audio);
            Map<OriginalAudio.Cue, Sound> previous = new EnumMap<>(OriginalAudio.Cue.class);
            List<OriginalAudio.Cue> played = new ArrayList<>();
            for (OriginalAudio.Cue cue : new OriginalAudio.Cue[]{
                    OriginalAudio.Cue.ACTION_ACCEPT, OriginalAudio.Cue.ACTION_OPEN,
                    OriginalAudio.Cue.ACTION_CLOSE}) {
                Sound recording = (Sound) Proxy.newProxyInstance(Sound.class.getClassLoader(),
                        new Class<?>[]{Sound.class}, (proxy, method, args) -> {
                            if ("play".equals(method.getName())) played.add(cue);
                            return method.getReturnType() == long.class ? 1L : null;
                        });
                previous.put(cue, sounds.put(cue, recording));
            }
            try {
                GameState game = fresh(app);
                begin(app, GameState.Action.RESOURCES);
                played.clear();
                Viewport viewport = (Viewport) field("viewport").get(app);
                Rectangle resourceCancel = (Rectangle) field("modalCancel").get(app);
                Vector2 cancel = screenTouch(viewport, resourceCancel.getCenter(new Vector2()));
                app.touchDown((int) cancel.x, (int) cancel.y, 0, 0);
                assertNull(game.getSelectedAction());
                assertCancelCue("Resources Details", played);
                app.touchUp((int) cancel.x, (int) cancel.y, 0, 0);
                assertTrue("Release after cancelling Resources is silent", played.isEmpty());

                begin(app, GameState.Action.MASS_MEDIA);
                played.clear();
                showMap(app);
                tapFormerConsoleButtons(app);
                sourceTap(app, 55, 258);
                sourceTap(app, 307, 258);
                assertEquals(GameState.Action.MASS_MEDIA, game.getSelectedAction());
                assertEquals(0, game.getQueuedActionCount());
                assertTrue("MAP and console taps are silent", played.isEmpty());
                showDetails(app);
                cancel = screenTouch(viewport, sourcePoint(app, 55, 258));
                app.touchDown((int) cancel.x, (int) cancel.y, 0, 0);
                assertNull(game.getSelectedAction());
                assertEquals(0, game.getQueuedActionCount());
                assertCancelCue("Mass Media Details", played);
                app.touchUp((int) cancel.x, (int) cancel.y, 0, 0);
                assertTrue("Release after cancelling Mass Media is silent", played.isEmpty());

                begin(app, GameState.Action.PROPAGANDA);
                played.clear();
                begin(app, GameState.Action.PROPAGANDA);
                assertFalse(field("modalOpen").getBoolean(app));
                begin(app, GameState.Action.PROPAGANDA);
                assertFalse(field("modalOpen").getBoolean(app));
                assertTrue("Reselecting Propaganda keeps the targeting map silently", played.isEmpty());

                begin(app, GameState.Action.DIPLOMACY);
                sourceTap(app, 50f, 80f);
                sourceTap(app, 70f, 169f);
                assertTrue(menu(app).isCancelVisible());
                played.clear();
                sourceTap(app, 50f, 259f);
                assertNull(game.getSelectedAction());
                assertCancelCue("Diplomacy Details", played);

                assertPreparedCancelCues(app, played);
                assertIncomingCancelCue(app, played);
            } finally {
                for (Map.Entry<OriginalAudio.Cue, Sound> entry : previous.entrySet()) {
                    if (entry.getValue() == null) sounds.remove(entry.getKey());
                    else sounds.put(entry.getKey(), entry.getValue());
                }
            }
        });
    }

    private static void assertPreparedCancelCues(WorldDominationGame app, List<OriginalAudio.Cue> played)
            throws Exception {
        GameState game = fresh(app);
        stock(game, WeaponId.ROCKET1, 1);
        game.selectAction(GameState.Action.PREPARED_ATTACK);
        assertTrue(game.configurePreparedCarrier(WeaponId.ROCKET1));
        assertTrue(game.acceptSelectedAction());
        game.selectAction(GameState.Action.RESOURCES);
        assertTrue(game.acceptSelectedAction());
        game.confirmTurn();
        while (game.getPendingHumanDiplomacyProposal() != null) {
            assertTrue(game.respondToDiplomacyProposal(false));
        }
        begin(app, GameState.Action.PREPARED_ATTACK);
        assertEquals("preAttack2", menu(app).getKey());
        played.clear();
        sourceTap(app, 55, 258);
        assertEquals("preCancel", menu(app).getKey());
        assertTrue(field("modalOpen").getBoolean(app));
        assertEquals(WeaponId.ROCKET1, game.getPreparedCarrierName(0));
        assertCancelCue("Prepared carrier discard prompt", played);

        sourceTap(app, 50f, 259f);
        assertNull(game.getSelectedAction());
        assertEquals(WeaponId.ROCKET1, game.getPreparedCarrierName(0));
        assertEquals(0, game.getQueuedActionCount());
        assertCancelCue("Decline carrier discard", played);
    }

    private static void assertIncomingCancelCue(WorldDominationGame app, List<OriginalAudio.Cue> played)
            throws Exception {
        GameSetup setup = new GameSetup(11L);
        setup.setDifficulty(0);
        for (int leader : new int[]{5, 9, 13, 18}) assertTrue(setup.toggleOpponent(leader));
        GameState game = new GameState(setup);
        game.selectAction(GameState.Action.RESOURCES);
        assertTrue(game.acceptSelectedAction());
        game.selectAction(GameState.Action.MASS_MEDIA);
        assertTrue(game.acceptSelectedAction());
        game.confirmTurn();
        GameState.DiplomacyProposal proposal = game.getPendingHumanDiplomacyProposal();
        assertNotNull(proposal);
        assertEquals(2, proposal.proposerId);
        assertEquals(4, proposal.optionIndex);
        field("game").set(app, game);
        ((BattlefieldCityRenderer) field("cityRenderer").get(app)).reset(game);
        render(app);
        tap(app, (Rectangle) field("actionMapButton").get(app));
        played.clear();
        Viewport viewport = (Viewport) field("viewport").get(app);
        Vector2 cancel = screenTouch(viewport, sourcePoint(app, 55, 258));
        app.touchDown((int) cancel.x, (int) cancel.y, 0, 0);
        assertNull(game.getPendingHumanDiplomacyProposal());
        assertFalse(game.getHuman().hasCeasefireWith(2));
        assertCancelCue("Reject incoming diplomacy", played);
        app.touchUp((int) cancel.x, (int) cancel.y, 0, 0);
        assertTrue("Releasing an answered proposal is silent", played.isEmpty());
    }

    private static void assertCancelCue(String control, List<OriginalAudio.Cue> played) {
        assertEquals(control, Collections.singletonList(OriginalAudio.Cue.ACTION_ACCEPT), played);
        played.clear();
    }

    @Test public void unusableEquipmentTapsAreSilentAndKeepTheDraft() throws Exception {
        SourceBattleCleanupInstrumentedTest.runInGame(app -> {
            GameState state = fresh(app);
            assertEquals(0, state.getHuman().getWeapons().get(WeaponId.PLANE1).inStock);
            assertFalse(state.getHuman().getWeapons().get(WeaponId.ROCKET4).active);
            assertTrue(state.getHuman().getWeapons().get(WeaponId.ROCKET1).inStock > 0);

            OriginalAudio audio = (OriginalAudio) field("audio").get(app);
            Field soundField = OriginalAudio.class.getDeclaredField("sounds");
            soundField.setAccessible(true);
            @SuppressWarnings("unchecked")
            Map<OriginalAudio.Cue, Sound> sounds = (Map<OriginalAudio.Cue, Sound>) soundField.get(audio);
            int[] selections = {0};
            Sound recorder = (Sound) Proxy.newProxyInstance(Sound.class.getClassLoader(),
                    new Class<?>[]{Sound.class}, (proxy, method, args) -> {
                        if (method.getName().equals("play")) {
                            assertEquals(0.8f, (Float) args[2], 0f);
                            selections[0]++;
                            return 1L;
                        }
                        return null;
                    });
            OriginalAudio.Cue cue = OriginalAudio.Cue.STOCK_SELECT;
            Sound original = sounds.put(cue, recorder);
            try {
                equipment(app, "plane1");
                assertEquals("An empty aircraft row makes no selection", 0, selections[0]);
                equipment(app, "rocket4");
                assertEquals("A locked rocket row makes no selection", 0, selections[0]);
                assertNull(state.getSelectedAction());
                assertNull(menu(app).getSelectedEquipment());

                begin(app, GameState.Action.PRODUCTION);
                equipment(app, "rocket1");
                assertEquals("A stocked rocket cannot be selected in Production", 0, selections[0]);
                assertEquals(GameState.Action.PRODUCTION, state.getSelectedAction());
                assertTrue(field("modalOpen").getBoolean(app));

                begin(app, GameState.Action.PREPARED_ATTACK);
                equipment(app, "soldier1");
                assertEquals("Infantry is not a prepared carrier", 0, selections[0]);
                assertNull(menu(app).getSelectedEquipment());
                equipment(app, "rocket1");
                assertEquals("The eligible rocket uses the source stock cue", 1, selections[0]);
                assertEquals(WeaponId.ROCKET1, menu(app).getSelectedEquipment());
            } finally {
                if (original == null) sounds.remove(cue);
                else sounds.put(cue, original);
            }
        });
    }

    @Test public void fullShipIgnoresSparePayloadTapsAndQueuesItsOriginalTargets() throws Exception {
        SourceBattleCleanupInstrumentedTest.runInGame(app -> {
            GameState state = fresh(app);
            stock(state, WeaponId.SHIP, 1);
            state.selectAction(GameState.Action.PREPARED_ATTACK);
            assertTrue(state.configurePreparedCarrier(WeaponId.SHIP));
            assertTrue(state.acceptSelectedAction());
            state.selectAction(GameState.Action.RESOURCES);
            assertTrue(state.acceptSelectedAction());
            state.confirmTurn();
            while (state.getPendingHumanDiplomacyProposal() != null) {
                assertTrue(state.respondToDiplomacyProposal(false));
            }
            assertEquals(WeaponId.SHIP, state.getPreparedCarrierName(0));
            stock(state, WeaponId.WARHEAD1, 4);
            stock(state, WeaponId.BIOLOAD1, 1);
            begin(app, GameState.Action.PREPARED_ATTACK);

            OriginalAudio audio = (OriginalAudio) field("audio").get(app);
            Field soundField = OriginalAudio.class.getDeclaredField("sounds");
            soundField.setAccessible(true);
            @SuppressWarnings("unchecked")
            Map<OriginalAudio.Cue, Sound> sounds = (Map<OriginalAudio.Cue, Sound>) soundField.get(audio);
            int[] starts = {0};
            Sound recorder = (Sound) Proxy.newProxyInstance(Sound.class.getClassLoader(),
                    new Class<?>[]{Sound.class}, (proxy, method, args) -> {
                        if (method.getName().equals("play")) {
                            assertEquals(0.8f, (Float) args[2], 0f);
                            starts[0]++;
                            return 1L;
                        }
                        return null;
                    });
            OriginalAudio.Cue cue = OriginalAudio.Cue.STOCK_SELECT;
            Sound original = sounds.put(cue, recorder);
            try {
                for (int city = 0; city < 3; city++) {
                    equipment(app, "warhead1");
                    assertAutomaticCityTargeting(app, "preAttack4-ship");
                    if (city > 0) {
                        cityTap(app, 2, city);
                        assertEquals("The previous strikes keep their target nation",
                                city, state.getSelectedShipStrikeCount());
                    }
                    cityTap(app, 1, city);
                    assertEquals(city + 1, state.getSelectedShipStrikeCount());
                }
                assertEquals(3, starts[0]);
                assertEquals("ship2", menu(app).getKey());
                equipment(app, "warhead1");
                equipment(app, "bioload1");
                assertEquals("Spare payloads stay silent after the third strike", 3, starts[0]);
                assertNull(menu(app).getSelectedEquipment());
                cityTap(app, 1, 3);
                assertEquals("ship2", menu(app).getKey());
                assertTrue(field("modalOpen").getBoolean(app));
                sourceTap(app, 307, 258);
                assertEquals(GameState.Action.PREPARED_ATTACK, state.getQueuedAction(0));
                assertEquals(3, state.getQueuedShipStrikeCount(0));
                for (int city = 0; city < 3; city++) {
                    assertEquals(1, state.getQueuedShipStrikePlayer(0, city));
                    assertEquals(city, state.getQueuedShipStrikeCity(0, city));
                }
                assertEquals(1, state.getAvailableWeaponStock(0, WeaponId.WARHEAD1));
                assertEquals(1, state.getAvailableWeaponStock(0, WeaponId.BIOLOAD1));
            } finally {
                if (original == null) sounds.remove(cue);
                else sounds.put(cue, original);
            }
        });
    }

    @Test public void spyWarningKeepsMapAndSurvivesUntilItsOwnOk() throws Exception {
        SourceBattleCleanupInstrumentedTest.runInGame(app -> {
            GameState state = fresh(app);
            stock(state, WeaponId.SPY1, 1);
            state.getHuman().spyReadiness = 0;

            OriginalAudio audio = (OriginalAudio) field("audio").get(app);
            Field soundField = OriginalAudio.class.getDeclaredField("sounds");
            soundField.setAccessible(true);
            @SuppressWarnings("unchecked")
            Map<OriginalAudio.Cue, Sound> sounds = (Map<OriginalAudio.Cue, Sound>) soundField.get(audio);
            Map<OriginalAudio.Cue, Sound> originals = new EnumMap<>(OriginalAudio.Cue.class);
            List<OriginalAudio.Cue> played = new ArrayList<>();
            for (OriginalAudio.Cue cue : new OriginalAudio.Cue[]{OriginalAudio.Cue.ACTION_SWITCH,
                    OriginalAudio.Cue.STOCK_SELECT, OriginalAudio.Cue.UNIT_SELECT,
                    OriginalAudio.Cue.ACTION_OPEN, OriginalAudio.Cue.ACTION_CLOSE}) {
                Sound recorder = (Sound) Proxy.newProxyInstance(Sound.class.getClassLoader(),
                        new Class<?>[]{Sound.class}, (proxy, method, args) -> {
                            if ("play".equals(method.getName())) played.add(cue);
                            return method.getReturnType() == long.class ? 1L : null;
                        });
                originals.put(cue, sounds.put(cue, recorder));
            }
            try {
                begin(app, GameState.Action.PRODUCTION);
                played.clear();
                equipment(app, "spy1");
                assertEquals(GameState.Action.PRODUCTION, state.getSelectedAction());
                assertTrue(field("modalOpen").getBoolean(app));
                assertTrue(played.isEmpty());
                begin(app, GameState.Action.ATTACK);
                assertEquals("spy_error", menu(app).getKey());
                assertTrue(field("modalOpen").getBoolean(app));
                showMap(app);
                played.clear();
                equipment(app, "spy1");
                assertFalse(field("modalOpen").getBoolean(app));
                assertTrue(played.isEmpty());

                showDetails(app);
                assertTrue(field("modalOpen").getBoolean(app));
                capture(app, "source-spy-readiness-warning.png");
                showMap(app);
                assertFalse(field("modalOpen").getBoolean(app));
                assertTrue(played.isEmpty());

                state.getHuman().spyReadiness = 25;
                equipment(app, "spy1");
                assertEquals(Collections.singletonList(OriginalAudio.Cue.STOCK_SELECT), played);
                assertEquals("spy_error", menu(app).getKey());
                assertEquals(WeaponId.SPY1, menu(app).getSelectedEquipment());
                played.clear();
                cityTap(app, 1, 0);
                assertFalse(state.hasSelectedActionCityTarget());
                showDetails(app);
                sourceControlTap(app, "spy_error", "error_window/btnOK");
                assertAutomaticCityTargeting(app, "attack1");
                assertEquals(WeaponId.SPY1, menu(app).getSelectedEquipment());
                assertTrue(played.isEmpty());

                state.cancelSelection();
                field("modalOpen").setBoolean(app, false);
                state.getHuman().spyReadiness = 0;
                equipment(app, "spy1");
                assertEquals(Arrays.asList(OriginalAudio.Cue.ACTION_SWITCH, OriginalAudio.Cue.STOCK_SELECT), played);
                assertEquals("spy_error", menu(app).getKey());
                assertTrue(field("modalOpen").getBoolean(app));
                assertEquals(0, state.getQueuedActionCount());
            } finally {
                for (Map.Entry<OriginalAudio.Cue, Sound> entry : originals.entrySet()) {
                    if (entry.getValue() == null) sounds.remove(entry.getKey());
                    else sounds.put(entry.getKey(), entry.getValue());
                }
            }
        });
    }

    @Test public void spyWarningDrawsOnlyTheTwoAuthoredVisibleLines() throws Exception {
        SourceBattleCleanupInstrumentedTest.runInGame(app -> {
            GameState state = fresh(app);
            state.getHuman().spyReadiness = 0;
            stock(state, WeaponId.SPY1, 1);
            begin(app, GameState.Action.ATTACK);
            assertFalse(menu(app).chooseEquipment(state, WeaponId.SPY1));
            assertEquals("spy_error", menu(app).getKey());
            if (!field("modalOpen").getBoolean(app)) showDetails(app);
            render(app);

            Rectangle fit = SourceActionMenuRenderer.fit(
                    (Rectangle) field("modal").get(app), new Rectangle());
            // Source EditText 3842 paints at y=86 and y=98. The 38.3-unit
            // field displays two whole lines, leaving the area above the meter blank.
            assertEquals("No additional warning copy reaches the meter",
                    0, countSpyWarningInk(app, fit, 110f, 123f));
            assertTrue("First original line is visible",
                    countSpyWarningInk(app, fit, 85f, 96f) > 2);
            assertTrue("Second original line is visible",
                    countSpyWarningInk(app, fit, 97f, 108f) > 2);
            SourceBattleCleanupInstrumentedTest.capture(app, "source-spy-warning-text.png");
            sourceControlTap(app, "spy_error", "error_window/btnOK");
            assertNull(menu(app).getError());
        });
    }

    private static int countSpyWarningInk(WorldDominationGame app, Rectangle fit,
                                           float top, float bottom) throws Exception {
        Viewport viewport = (Viewport) field("viewport").get(app);
        Vector2 low = viewport.project(new Vector2(fit.x + 114f * fit.width / 365f,
                fit.y + fit.height - bottom * fit.height / 275f));
        Vector2 high = viewport.project(new Vector2(fit.x + 255f * fit.width / 365f,
                fit.y + fit.height - top * fit.height / 275f));
        int x = (int) Math.ceil(low.x), y = (int) Math.ceil(low.y);
        Pixmap sample = ScreenUtils.getFrameBufferPixmap(x, y, (int) high.x - x, (int) high.y - y);
        try {
            int total = 0;
            for (int row = 0; row < sample.getHeight(); row++) {
                for (int column = 0; column < sample.getWidth(); column++) {
                    int rgba = sample.getPixel(column, row);
                    if ((rgba >>> 24) >= 137 && (rgba >>> 16 & 255) >= 137
                            && (rgba >>> 8 & 255) >= 137) total++;
                }
            }
            return total;
        } finally {
            sample.dispose();
        }
    }

    private static GameState fresh(WorldDominationGame app) throws Exception {
        GameSetup setup = new GameSetup();
        for (int leader = 0; leader < 4; leader++) {
            setup.toggleOpponent(leader);
        }
        GameState state = new GameState(setup, 17L);
        field("game").set(app, state); field("modalOpen").setBoolean(app, false);
        field("pendingDiplomacyMapOpen").setBoolean(app, true);
        // Match the production new-game path before dispatching touches to visible frames.
        ((BattlefieldCityRenderer) field("cityRenderer").get(app)).reset(state);
        return state;
    }
    private static void stock(GameState game, WeaponId name, int count) {
        GameState.WeaponState stock = game.getHuman().getWeapons().get(name);
        stock.active = true; stock.inStock = count;
    }
    private static SourceActionMenuState menu(WorldDominationGame app) throws Exception {
        return (SourceActionMenuState) field("sourceActionMenu").get(app);
    }
    private static String renderedActionText(WorldDominationGame app, String name) throws Exception {
        SourceActionMenuRenderer renderer = (SourceActionMenuRenderer)
                field("sourceActionMenuRenderer").get(app);
        Field fields = SourceActionMenuRenderer.class.getDeclaredField("fields");
        fields.setAccessible(true);
        for (Object item : (Object[]) fields.get(renderer)) {
            Field source = item.getClass().getDeclaredField("source");
            source.setAccessible(true);
            if (!name.equals(((JsonValue) source.get(item)).getString("name"))) continue;
            Field glyph = item.getClass().getDeclaredField("glyph");
            glyph.setAccessible(true);
            StringBuilder result = new StringBuilder();
            for (GlyphLayout.GlyphRun run : ((GlyphLayout) glyph.get(item)).runs)
                for (BitmapFont.Glyph character : run.glyphs)
                    result.append((char) character.id);
            return result.toString();
        }
        throw new AssertionError("Missing rendered source field " + name);
    }
    private static void begin(WorldDominationGame app, GameState.Action action) throws Exception {
        tapNavigationRow(app, action);
        assertEquals(action, ((GameState) field("game").get(app)).getSelectedAction());
    }

    private static void tapNavigationRow(WorldDominationGame app, GameState.Action action) throws Exception {
        ScrollPaneState scroll = (ScrollPaneState) field("navigationScroll").get(app);
        scroll.moveBy(-scroll.getOffset()); render(app);
        Rectangle viewport = (Rectangle) field("navViewport").get(app);
        Rectangle row = ((Rectangle[]) field("navRows").get(app))[action.ordinal()];
        scroll.moveBy(viewport.y + viewport.height / 2 - (row.y + row.height / 2));
        render(app); row = ((Rectangle[]) field("navRows").get(app))[action.ordinal()];
        tap(app, row.x + row.width / 2, row.y + row.height / 2);
    }
    private static void equipment(WorldDominationGame app, String name) throws Exception {
        int index = EquipmentCatalog.rowIndex(WeaponId.fromSourceId(name));
        assertTrue(index >= 0);
        ScrollPaneState scroll = (ScrollPaneState) field("equipmentScroll").get(app);
        scroll.moveBy(-scroll.getOffset()); render(app);
        Rectangle viewport = (Rectangle) field("equipmentViewport").get(app);
        Rectangle row = ((Rectangle[]) field("equipmentRows").get(app))[index];
        scroll.moveBy(viewport.y + viewport.height / 2 - (row.y + row.height / 2));
        render(app); row = ((Rectangle[]) field("equipmentRows").get(app))[index];
        assertTrue(viewport.contains(row.x + row.width / 2, row.y + row.height / 2));
        tap(app, row.x + row.width / 2, row.y + row.height / 2);
    }
    private static void cityTap(WorldDominationGame app, int player, int city) throws Exception {
        Rectangle map = (Rectangle) field("mapBounds").get(app);
        tap(app, BattlefieldCityLayout.x(map, player, city), BattlefieldCityLayout.y(map, player, city));
    }
    static void sourceControlTap(WorldDominationGame app, String key, String name) throws Exception {
        com.badlogic.gdx.utils.JsonValue controls = new com.badlogic.gdx.utils.JsonReader()
                .parse(Gdx.files.internal("original/ui/action-menus/menus.json")).get(key).get("controls");
        for (com.badlogic.gdx.utils.JsonValue control : controls) {
            if (!control.getString("name").equals(name)) continue;
            com.badlogic.gdx.utils.JsonValue bounds = control.get("bounds");
            sourceTap(app, bounds.getFloat(0) + bounds.getFloat(2) / 2,
                    bounds.getFloat(1) + bounds.getFloat(3) / 2);
            return;
        }
        fail("Missing source control " + name);
    }
    private static void sourceTap(WorldDominationGame app, float x, float y) throws Exception {
        Vector2 point = sourcePoint(app, x, y);
        tap(app, point.x, point.y);
    }

    private static Vector2 sourcePoint(WorldDominationGame app, float x, float y) throws Exception {
        Rectangle modal = (Rectangle) field("modal").get(app);
        Rectangle fit = SourceActionMenuRenderer.fit(modal, new Rectangle());
        return new Vector2(fit.x + x * fit.width / 365, fit.y + fit.height - y * fit.height / 275);
    }

    private static void assertSourceDiplomacyPortraits(WorldDominationGame app) throws Exception {
        OriginalFlashAnimationAssets art =
                (OriginalFlashAnimationAssets) field("flashAnimationAssets").get(app);
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(25);
        while (!art.areSetupPortraitsLoaded() && System.nanoTime() < deadline) {
            art.update();
            Thread.sleep(10);
        }
        assertTrue("Load the original portrait timeline", art.areSetupPortraitsLoaded());
        render(app);

        Rectangle fit = SourceActionMenuRenderer.fit((Rectangle) field("modal").get(app), new Rectangle());
        // Independent 2400x1080 Python phone capture, at source-canvas sample
        // points where the old framed header renders markedly different RGB.
        float[][] facePoints = {{24.25f, 97.85f}, {118.85f, 67.85f},
                {234.45f, 100.85f}, {345.15f, 103.85f}};
        int[] sourceFaces = {0x83592e, 0xcbedfc, 0xae9187, 0x0d0925};
        for (int i = 0; i < facePoints.length; i++) {
            int actual = sourcePixel(app, fit, facePoints[i][0], facePoints[i][1]);
            int expected = sourceFaces[i];
            int distance = Math.abs((actual >>> 24 & 255) - (expected >>> 16 & 255))
                    + Math.abs((actual >>> 16 & 255) - (expected >>> 8 & 255))
                    + Math.abs((actual >>> 8 & 255) - (expected & 255));
            assertTrue("Diplomacy face " + (i + 1) + " has original crop and colors: " + distance,
                    distance <= 70);
        }
        // These points lie inside the visible face as well as on the corner.
        // A draw that paints the clean face after the corner hides this artwork.
        for (float[] point : new float[][] {{30.45f, 52.05f},
                {214.15f, 113.75f}, {349.25f, 113.75f}}) {
            int color = sourcePixel(app, fit, point[0], point[1]);
            assertTrue("The authored corner draws over the face",
                    Math.min(color >>> 24 & 255,
                            Math.min(color >>> 16 & 255, color >>> 8 & 255)) >= 165);
        }
    }

    private static int sourcePixel(WorldDominationGame app, Rectangle fit, float x, float y)
            throws Exception {
        Viewport viewport = (Viewport) field("viewport").get(app);
        Vector2 point = viewport.project(new Vector2(fit.x + x * fit.width / 365f,
                fit.y + fit.height - y * fit.height / 275f));
        Pixmap pixel = ScreenUtils.getFrameBufferPixmap((int) point.x, (int) point.y, 1, 1);
        try {
            return pixel.getPixel(0, 0);
        } finally {
            pixel.dispose();
        }
    }
    private static void accept(WorldDominationGame app, GameState game, GameState.Action action) throws Exception {
        showDetails(app);
        sourceTap(app, 307, 258);
        assertEquals(action, game.getQueuedAction(0));
    }

    private static void showDetails(WorldDominationGame app) throws Exception {
        if (!field("modalOpen").getBoolean(app)) {
            tap(app, (Rectangle) field("actionMapButton").get(app));
        }
        assertTrue(field("modalOpen").getBoolean(app));
    }

    private static void showMap(WorldDominationGame app) throws Exception {
        if (field("modalOpen").getBoolean(app)) {
            tap(app, (Rectangle) field("actionMapButton").get(app));
        }
        assertFalse(field("modalOpen").getBoolean(app));
    }

    private static void tap(WorldDominationGame app, float x, float y) throws Exception {
        Viewport viewport = (Viewport) field("viewport").get(app);
        Vector2 screen = viewport.project(new Vector2(x, y));
        int sx = Math.round(screen.x), sy = Gdx.graphics.getHeight() - Math.round(screen.y);
        app.touchDown(sx, sy, 0, 0); app.touchUp(sx, sy, 0, 0);
    }
    private static void tap(WorldDominationGame app, Rectangle bounds) throws Exception {
        tap(app, bounds.x + bounds.width / 2f, bounds.y + bounds.height / 2f);
    }
    private static Field field(String name) throws Exception {
        Field field = WorldDominationGame.class.getDeclaredField(name); field.setAccessible(true); return field;
    }
    private static void invoke(WorldDominationGame app, String name) throws Exception {
        Method method = WorldDominationGame.class.getDeclaredMethod(name); method.setAccessible(true); method.invoke(app);
    }
    private static void render(WorldDominationGame app) throws Exception {
        field("skipNextFrameDelta").setBoolean(app, true); app.render();
    }

    private static byte[] readConsole(WorldDominationGame app) throws Exception {
        render(app);
        Viewport viewport = (Viewport) field("viewport").get(app);
        Rectangle console = (Rectangle) field("messagePanel").get(app);
        Vector2 lower = viewport.project(new Vector2(console.x, console.y));
        Vector2 upper = viewport.project(new Vector2(console.x + console.width, console.y + console.height));
        int left = (int) Math.ceil(lower.x);
        int bottom = (int) Math.ceil(lower.y);
        return ScreenUtils.getFrameBufferPixels(left, bottom,
                (int) Math.floor(upper.x) - left, (int) Math.floor(upper.y) - bottom, false);
    }

    private static void tapFormerConsoleButtons(WorldDominationGame app) throws Exception {
        Rectangle console = (Rectangle) field("messagePanel").get(app);
        float step = (console.width - 18f) / 3f;
        for (int index = 0; index < 3; index++) {
            tap(app, console.x + 8f + (index + 0.5f) * step, console.y + 20f);
        }
    }

    private static void assertBattlefieldMargins(String message, byte[][] expected, WorldDominationGame app)
            throws Exception {
        byte[][] pixels = readBattlefieldMargins(app);
        assertArrayEquals(message + " (left)", expected[0], pixels[0]);
        assertArrayEquals(message + " (right)", expected[1], pixels[1]);
    }

    private static void assertSelectedBattlefieldIsVisible(String label, WorldDominationGame app) throws Exception {
        byte[][] actual = readBattlefieldMargins(app);
        // Target highlights depend on the selected action. Paint the expected map with the same draft.
        drawCenterBackdrop(app, true);
        byte[][] expected = sampleBattlefieldMargins(app);
        assertArrayEquals(label + " left island", expected[0], actual[0]);
        assertArrayEquals(label + " right island", expected[1], actual[1]);
    }

    private static void assertAutomaticCityTargeting(WorldDominationGame app, String frame) throws Exception {
        assertEquals(frame, menu(app).getKey());
        assertTrue(menu(app).isMapSelection());
        Method caption = WorldDominationGame.class.getDeclaredMethod("centerViewButtonText");
        caption.setAccessible(true);
        assertNull("The target frame already exposes the battlefield", caption.invoke(app));
        assertSelectedBattlefieldIsVisible(frame, app);
    }

    private static void drawCenterBackdrop(WorldDominationGame app, boolean mapVisible) throws Exception {
        Method drawMap = WorldDominationGame.class.getDeclaredMethod("drawPanelsAndMap", boolean.class);
        drawMap.setAccessible(true);
        drawMap.invoke(app, mapVisible);
    }

    private static byte[][] readBattlefieldMargins(WorldDominationGame app) throws Exception {
        render(app);
        return sampleBattlefieldMargins(app);
    }

    private static void assertPropagandaStrengthInk(WorldDominationGame app, int strength,
                                                    float[] first, float[] second,
                                                    float compactFirstLeft, float compactFirstRight,
                                                    float compactNumberCoverage) throws Exception {
        Rectangle fit = SourceActionMenuRenderer.fit((Rectangle) field("modal").get(app), new Rectangle());
        Viewport viewport = (Viewport) field("viewport").get(app);
        Vector2 topLeft = viewport.project(new Vector2(fit.x, fit.y + fit.height));
        Vector2 bottomRight = viewport.project(new Vector2(fit.x + fit.width, fit.y));
        float scaleX = (bottomRight.x - topLeft.x) / 365f;
        float scaleY = (topLeft.y - bottomRight.y) / 275f;
        int left = Math.round(topLeft.x + 24f * scaleX);
        int right = Math.round(topLeft.x + 189f * scaleX);
        int bottom = Math.round(topLeft.y - 164f * scaleY);
        int top = Math.round(topLeft.y - 119f * scaleY);
        int width = right - left;
        boolean compact = Math.min(scaleX, scaleY) < 1f;
        byte[] pixels = ScreenUtils.getFrameBufferPixels(left, bottom, width, top - bottom, false);
        float[][] redCoverage = new float[2][width];
        float[][] bounds = {
                {189f, 24f, 164f, 119f}, {189f, 24f, 164f, 119f}, {189f, 24f, 164f, 119f}
        };
        for (int row = 0; row < top - bottom; row++) {
            float y = (topLeft.y - (bottom + row + .5f)) / scaleY;
            boolean border = y >= 147f;
            int lineIndex = border ? 2 : y < 134.4f ? 0 : 1;
            float[] line = bounds[lineIndex];
            for (int column = 0; column < width; column++) {
                float x = (left + column + .5f - topLeft.x) / scaleX;
                if (!border && x > 143f) continue;
                int index = (row * width + column) * 4;
                int red = pixels[index] & 255, green = pixels[index + 1] & 255, blue = pixels[index + 2] & 255;
                if (compact && !border) {
                    if (red < 64 || red <= green || red <= blue) continue;
                    redCoverage[lineIndex][column] += red / 255f;
                } else if (red <= 150 || green <= 50 || green >= 180 || blue >= 90 || red <= green * 1.4f) {
                    continue;
                }
                line[0] = Math.min(line[0], x);
                line[1] = Math.max(line[1], x);
                line[2] = Math.min(line[2], y);
                line[3] = Math.max(line[3], y);
            }
        }
        float[] border = bounds[2];
        assertTrue("The selected card's lower border is visible", border[1] - border[0] > 140f);
        if (compact) {
            float xTolerance = 365f / 260f + 1f / scaleX;
            float yTolerance = 275f / 196f + 1f / scaleY;
            // The original 640x320 Details crop is 260x196. Its pixel samples and our pixel
            // samples can each quantize the letter and the border independently.
            float[][] compactBounds = {
                    {compactFirstLeft, compactFirstRight, -28.06f, -19.64f},
                    {strength == 100 ? 81.42f : 98.27f, 102.48f, -16.84f, -11.22f}
            };
            int numberLine = strength == 100 ? 1 : 0;
            float numberLeft = strength == 100 ? 80f : strength == 65 ? 91f : 97f;
            float numberRight = strength == 100 ? 96f : 104f;
            float coverage = 0f;
            for (int column = 0; column < width; column++) {
                float relativeX = (left + column + .5f - topLeft.x) / scaleX - border[0];
                if (relativeX >= numberLeft && relativeX <= numberRight) {
                    coverage += redCoverage[numberLine][column];
                }
            }
            // Preserve at least half the original numeral's visible stroke area
            // even when the two rasters sample opposite sides of a pixel edge.
            assertTrue(strength + "% number remains visibly painted", coverage / (scaleX * scaleY)
                    >= compactNumberCoverage * .5f);
            for (int i = 0; i < 2; i++) {
                float[] reference = compactBounds[i];
                float[] line = bounds[i];
                assertEquals("Compact strength line left", reference[0], line[0] - border[0], xTolerance);
                float rightEdge = line[1] - border[0];
                // The compact reference can lose the colon's last pixel at 100%.
                float maxRight = i == 0 ? first[1] : second[1];
                assertTrue("Compact strength line right remains within its authored envelope",
                        rightEdge >= reference[1] - xTolerance && rightEdge <= maxRight + xTolerance);
                assertEquals("Compact strength line top", reference[2], line[2] - border[2], yTolerance);
                assertEquals("Compact strength line bottom", reference[3], line[3] - border[2], yTolerance);
            }
            return;
        }
        for (int i = 0; i < 2; i++) {
            float[] line = bounds[i];
            float[] relative = {line[0] - border[0], line[1] - border[0],
                    line[2] - border[2], line[3] - border[2]};
            assertArrayEquals("Strength line relative to the card border [left, right, top, bottom]",
                    i == 0 ? first : second, relative, 1.5f);
        }
    }

    private static byte[][] sampleBattlefieldMargins(WorldDominationGame app) throws Exception {
        Rectangle map = (Rectangle) field("mapBounds").get(app);
        Viewport viewport = (Viewport) field("viewport").get(app);
        // Read inside the battlefield but outside the authored drawer on either side.
        Vector2 left = viewport.project(new Vector2(map.x + 0.05f * map.width, map.y + 0.68f * map.height));
        Vector2 right = viewport.project(new Vector2(map.x + 0.95f * map.width, map.y + 0.32f * map.height));
        return new byte[][]{
                ScreenUtils.getFrameBufferPixels(Math.round(left.x) - 4, Math.round(left.y) - 4, 8, 8, false),
                ScreenUtils.getFrameBufferPixels(Math.round(right.x) - 4, Math.round(right.y) - 4, 8, 8, false)
        };
    }

    private static void assertPaintedShipTargetingControls(WorldDominationGame app, GameState state)
            throws Exception {
        assertFalse("Armed ship targeting has no Cancel", menu(app).isCancelVisible());
        assertFalse("Armed ship targeting has no Accept", menu(app).isAcceptVisible());
        render(app);
        Rectangle fit = SourceActionMenuRenderer.fit((Rectangle) field("modal").get(app), new Rectangle());
        Rectangle map = (Rectangle) field("mapBounds").get(app);
        float cityX = BattlefieldCityLayout.x(map, 0, 1);
        float cityY = BattlefieldCityLayout.y(map, 0, 1);
        assertTrue("The sampled city is inside the transparent center frame", fit.contains(cityX, cityY));
        BattlefieldCityRenderer cities = (BattlefieldCityRenderer) field("cityRenderer").get(app);
        assertEquals("The sample anchor hits the rendered city", 1, cities.hitTest(cityX, cityY, map, state));
        Viewport viewport = (Viewport) field("viewport").get(app);
        Vector2 city = viewport.project(new Vector2(cityX, cityY));
        int left = Math.round(city.x) - 4, bottom = Math.round(city.y) - 4;
        byte[] actualCity = ScreenUtils.getFrameBufferPixels(left, bottom, 8, 8, false);
        int[] actualCancel = sampleShipControl(app, fit, 55f);
        int[] actualAccept = sampleShipControl(app, fit, 307f);
        drawCenterBackdrop(app, true);
        assertArrayEquals("The city stays visible through the center artwork",
                ScreenUtils.getFrameBufferPixels(left, bottom, 8, 8, false), actualCity);
        assertArrayEquals("Armed ship targeting leaves the Cancel position unpainted",
                sampleShipControl(app, fit, 55f), actualCancel);
        assertArrayEquals("Armed ship targeting leaves the Accept position unpainted",
                sampleShipControl(app, fit, 307f), actualAccept);
        drawCenterBackdrop(app, false);
        assertFalse("The same sample rejects the empty center backdrop",
                Arrays.equals(ScreenUtils.getFrameBufferPixels(left, bottom, 8, 8, false), actualCity));
        render(app);
    }

    private static int[] sampleShipControl(WorldDominationGame app, Rectangle fit, float centerX)
            throws Exception {
        return new int[]{sourcePixel(app, fit, centerX - 12f, 253f),
                sourcePixel(app, fit, centerX, 258f), sourcePixel(app, fit, centerX + 12f, 262f)};
    }

    private static void capture(WorldDominationGame app, String name) throws Exception {
        render(app);
        int width = Gdx.graphics.getBackBufferWidth(), height = Gdx.graphics.getBackBufferHeight();
        Pixmap image = new Pixmap(width, height, Pixmap.Format.RGBA8888);
        image.getPixels().put(ScreenUtils.getFrameBufferPixels(0, 0, width, height, true));
        File directory = InstrumentationRegistry.getInstrumentation().getTargetContext().getExternalFilesDir("beta-ui-evidence");
        assertNotNull(directory);
        try { PixmapIO.writePNG(Gdx.files.absolute(new File(directory, name).getAbsolutePath()), image); }
        finally { image.dispose(); }
    }
}
