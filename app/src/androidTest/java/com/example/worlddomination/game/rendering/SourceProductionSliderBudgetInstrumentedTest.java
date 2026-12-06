package com.example.worlddomination.game.rendering;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.audio.Sound;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.PixmapIO;
import com.badlogic.gdx.utils.ScreenUtils;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.utils.viewport.Viewport;
import com.example.worlddomination.game.WorldDominationGame;
import com.example.worlddomination.game.audio.OriginalAudio;
import com.example.worlddomination.game.simulation.GameSetup;
import com.example.worlddomination.game.simulation.GameState;
import com.example.worlddomination.game.simulation.WeaponId;
import com.example.worlddomination.game.ui.EconomyWarningText;
import com.example.worlddomination.game.ui.SourceActionMenuState;
import com.example.worlddomination.game.ui.MessageHistoryScrollState;
import com.example.worlddomination.game.ui.ProductionScreenLayout;
import com.example.worlddomination.game.ui.ScrollPaneState;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.io.File;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.Assert.*;

/** Actual phone production controls against the seed-zero 65M source UI capture. */
@RunWith(AndroidJUnit4.class)
public final class SourceProductionSliderBudgetInstrumentedTest {
    @Test public void sliderTouchPreservesFractionThroughReservationAndTurn() throws Exception {
        verify(false);
    }
    @Test public void splitSlidersPreserveFractionsThroughReservationAndTurn() throws Exception {
        verify(true);
    }
    @Test public void defenseSliderUsesOriginalCandidatesAndRoundedUnusedAmounts() throws Exception {
        for (int percent : new int[]{20, 30}) {
            SourceBattleCleanupInstrumentedTest.runInGame(app -> {
                GameSetup setup=new GameSetup(0L);setup.setDifficulty(1);
                assertTrue(setup.toggleOpponent(0));assertTrue(setup.toggleOpponent(1));
                GameState game=new GameState(setup);field(WorldDominationGame.class,"game").set(app,game);
                field(WorldDominationGame.class,"modalOpen").setBoolean(app,false);
                BattlefieldCityRenderer cities=(BattlefieldCityRenderer)field(WorldDominationGame.class,"cityRenderer").get(app);
                cities.reset(game);navigation(app,GameState.Action.PRODUCTION);
                Rectangle modal=(Rectangle)field(WorldDominationGame.class,"modal").get(app);
                SourceProductionTrackTouch.tap(app, modal, 7, percent);
                assertEquals(percent,game.getProductionPercent("defense"));
                assertEquals(percent==20?13d:19.5d,game.getProductionSliderBudgetMillions("defense"),0d);
                assertEquals(percent==20?13:20,game.getSelectedProductionTotalBudgetMillions());
                evidence(app,game,"defense"+percent,"selection");
                tap(app,(Rectangle)field(WorldDominationGame.class,"modalAccept").get(app));
                assertEquals(GameState.Action.PRODUCTION,game.getQueuedAction(0));
                assertEquals(percent==20?52:45,game.getTurnMoneyMillions());
                assertEquals(65,game.getHuman().moneyMillions);
                evidence(app,game,"defense"+percent,"queued");
                navigation(app,GameState.Action.RESOURCES);
                tap(app,(Rectangle)field(WorldDominationGame.class,"modalAccept").get(app));
                call(app,"synchronizeTurnControls");advance(app,11);
                tap(app,(Rectangle)field(WorldDominationGame.class,"confirmButton").get(app));
                for(int i=0;i<40&&game.getTurn()==0;i++)advance(app,1);
                assertEquals(1,game.getTurn());
                assertEquals(percent==20?106:91,game.getHuman().moneyMillions);
                assertEquals(percent==20?106:91,game.getTurnMoneyMillions());
                assertEquals(2,game.getHuman().getWeapons().get(WeaponId.ANTI_AIR).inStock);
                assertEquals(percent==20?2:3,game.getHuman().getWeapons().get(WeaponId.ANTI_ROCKET).inStock);
                assertEquals(percent==20?9102:11122,game.getHuman().score);
                double canonical=percent==20?.18031790152968785:.5036365052098872;
                assertEquals(canonical,game.createPresentationRandomCopy().nextDouble(),0d);
                assertTrue(game.getMessages().contains("Money returned from production: "
                        +(percent==20?13:5)+".000.000"));
                assertTrue(cities.isBattleActive());
                int ticks=0;while(cities.isBattleActive()&&ticks++<1500){
                    advance(app,1);assertEquals(canonical,game.createPresentationRandomCopy().nextDouble(),0d);
                }
                assertFalse("source defense production handoff",cities.isBattleActive());
                evidence(app,game,"defense"+percent,"resolved");
            });
        }
    }
    @Test public void mixedProductionShowsTheSourceReportAndScrollsToItsRefund() throws Exception {
        SourceBattleCleanupInstrumentedTest.runInGame(app -> {
            GameSetup setup = new GameSetup(189L);
            setup.setDifficulty(0);
            for (int leader = 3; leader >= 0; leader--) {
                assertTrue(setup.toggleOpponent(leader));
            }
            GameState game = new GameState(setup);
            SettingsSaveLoadInstrumentedTest.installMatch(app, game);
            navigation(app, GameState.Action.PRODUCTION);

            Rectangle modal = (Rectangle) field(WorldDominationGame.class, "modal").get(app);
            SourceProductionTrackTouch.tap(app, modal, 1, 30);
            SourceProductionTrackTouch.tap(app, modal, 3, 30);
            SourceProductionTrackTouch.tap(app, modal, 7, 40);
            assertEquals(30, game.getProductionPercent("planes"));
            assertEquals(30, game.getProductionPercent("warhead"));
            assertEquals(40, game.getProductionPercent("defense"));
            tap(app, (Rectangle) field(WorldDominationGame.class, "modalAccept").get(app));
            navigation(app, GameState.Action.RESOURCES);
            tap(app, (Rectangle) field(WorldDominationGame.class, "modalAccept").get(app));
            call(app, "synchronizeTurnControls");
            advance(app, 11);
            tap(app, (Rectangle) field(WorldDominationGame.class, "confirmButton").get(app));

            for (int tick = 0; tick < 40 && game.getTurn() == 0; tick++) advance(app, 1);
            assertEquals(1, game.getTurn());
            BattlefieldCityRenderer cities = (BattlefieldCityRenderer)
                    field(WorldDominationGame.class, "cityRenderer").get(app);
            for (int tick = 0; tick < 1500 && cities.isBattleActive(); tick++) advance(app, 1);
            assertFalse("Battle must hand off to the result history", cities.isBattleActive());
            evidence(app, game, "mixed-stock", "report");
            String history = (String) field(WorldDominationGame.class, "cachedMessageText").get(app);
            String expected = "Weapons produced:  \n -- BOMBER x1 \n -- FIGHTER JET x2 \n"
                    + " -- WARHEAD (25 MEG) x1 \n -- WARHEAD (10 MEG) x2 \n"
                    + " -- Anti Aircraft x1 \n -- Anti Rocket x1 \n\n"
                    + "Money returned from production: 10.000.000\n"
                    + "You GAINED $ 56.000.000 from resources";
            assertTrue(history, history.startsWith(expected));

            MessageHistoryScrollState scroll = (MessageHistoryScrollState)
                    field(WorldDominationGame.class, "messageHistoryScroll").get(app);
            assertTrue("The list has more rows than the initial viewport", scroll.getMaxScroll() > 1);
            Rectangle well = (Rectangle) field(WorldDominationGame.class, "messageViewport").get(app);
            MessagePanelRenderer renderer = (MessagePanelRenderer)
                    field(WorldDominationGame.class, "messagePanelRenderer").get(app);
            float centerX = well.x + well.width / 2f;
            float centerY = well.y + well.height / 2f;
            float distance = (scroll.getMaxScroll() + 2f) * renderer.getFont().getLineHeight();
            int[] from = screen(app, centerX, centerY);
            int[] to = screen(app, centerX, centerY + distance);
            assertTrue(app.touchDown(from[0], from[1], 0, 0));
            assertTrue(app.touchDragged(to[0], to[1], 0));
            assertTrue(app.touchUp(to[0], to[1], 0, 0));
            assertEquals(scroll.getMaxScroll(), scroll.getScroll());
            evidence(app, game, "mixed-stock", "refund");
        });
    }

    @Test public void sourceSliderLatchesTrackAndSettlesTheLastMotionValue() throws Exception {
        SourceBattleCleanupInstrumentedTest.runInGame(app -> {
            GameSetup setup = new GameSetup(0L);
            assertTrue(setup.toggleOpponent(0));
            assertTrue(setup.toggleOpponent(1));
            GameState game = new GameState(setup);
            field(WorldDominationGame.class, "game").set(app, game);
            field(WorldDominationGame.class, "modalOpen").setBoolean(app, false);
            ((BattlefieldCityRenderer) field(WorldDominationGame.class, "cityRenderer").get(app)).reset(game);
            navigation(app, GameState.Action.PRODUCTION);
            Rectangle modal = (Rectangle) field(WorldDominationGame.class, "modal").get(app);
            OriginalAudio audio = (OriginalAudio) field(WorldDominationGame.class, "audio").get(app);
            @SuppressWarnings("unchecked")
            Map<OriginalAudio.Cue, Sound> sounds =
                    (Map<OriginalAudio.Cue, Sound>) field(OriginalAudio.class, "sounds").get(audio);
            AtomicInteger plays = new AtomicInteger();
            Sound recording = (Sound) Proxy.newProxyInstance(Sound.class.getClassLoader(),
                    new Class<?>[]{Sound.class}, (proxy, method, args) -> {
                        if ("play".equals(method.getName())) plays.incrementAndGet();
                        return method.getReturnType() == long.class ? 1L : null;
                    });
            Sound original = sounds.put(OriginalAudio.Cue.UNIT_SELECT, recording);
            try {
                int[] fifty = sliderPoint(app, modal, 0, 61.028f);
                int[] same = sliderPoint(app, modal, 0, 62.047f);
                int[] sixty = sliderPoint(app, modal, 0, 72.239f);
                int[] releaseOnly = sliderPoint(app, modal, 0, 93.642f);
                app.touchDown(fifty[0], fifty[1], 0, 0);
                assertSlider(game, "rockets", 50, plays, 1);
                app.touchDragged(same[0], same[1], 0);
                assertSlider(game, "rockets", 50, plays, 1);
                app.touchDragged(sixty[0], sixty[1], 0);
                assertSlider(game, "rockets", 60, plays, 2);
                app.touchUp(releaseOnly[0], releaseOnly[1], 0, 0);
                assertSlider(game, "rockets", 60, plays, 2);

                int[] usedHandle = handlePoint(app, 0);
                app.touchDown(usedHandle[0], usedHandle[1], 0, 0);
                assertSlider(game, "rockets", 60, plays, 3);
                app.touchUp(usedHandle[0], usedHandle[1], 0, 0);
                assertSlider(game, "rockets", 60, plays, 3);

                int[] newHandle = handlePoint(app, 5);
                int[] thirty = sliderPoint(app, modal, 5, 51.856f);
                int[] soldierRelease = sliderPoint(app, modal, 5, 85.489f);
                app.touchDown(newHandle[0], newHandle[1], 0, 0);
                assertSlider(game, "soldier", 0, plays, 3);
                app.touchDragged(thirty[0], thirty[1], 0);
                assertSlider(game, "soldier", 30, plays, 4);
                app.touchUp(soldierRelease[0], soldierRelease[1], 0, 0);
                assertSlider(game, "soldier", 30, plays, 4);

                int[] movedHandle = handlePoint(app, 5);
                app.touchDown(movedHandle[0], movedHandle[1], 0, 0);
                assertSlider(game, "soldier", 30, plays, 4);
                app.touchUp(movedHandle[0], movedHandle[1], 0, 0);
                assertSlider(game, "soldier", 0, plays, 4);
                assertArrayEquals("Mouse-up does not move the authored handle", movedHandle, handlePoint(app, 5));

                app.touchDown(movedHandle[0], movedHandle[1], 0, 0);
                // Keep the grabbed X fixed. One horizontal pixel can cross a step boundary.
                app.touchDragged(movedHandle[0], movedHandle[1] + 1, 0);
                assertSlider(game, "soldier", 20, plays, 5);
                app.touchUp(movedHandle[0], movedHandle[1] + 1, 0, 0);
                assertSlider(game, "soldier", 20, plays, 5);
                evidence(app, game, "gesture", "selection");
            } finally {
                if (original == null) sounds.remove(OriginalAudio.Cue.UNIT_SELECT);
                else sounds.put(OriginalAudio.Cue.UNIT_SELECT, original);
            }
        });
    }

    @Test public void capturedProductionSliderFollowsSourcePhoneRouting() throws Exception {
        SourceBattleCleanupInstrumentedTest.runInGame(app -> {
            GameState game = openProductionFixture(app);
            Rectangle modal = (Rectangle) field(WorldDominationGame.class, "modal").get(app);
            Rectangle logo = (Rectangle) field(WorldDominationGame.class, "logoPanel").get(app);
            Rectangle[] cards = (Rectangle[]) field(WorldDominationGame.class, "portraitCards").get(app);
            Rectangle strip = (Rectangle) field(WorldDominationGame.class, "portraitStrip").get(app);
            int[] track = productionStagePoint(app, modal, 260f, 367f);
            int[] logoCenter = centerPoint(app, logo);
            int[] firstFace = centerPoint(app, cards[0]);
            int[] firstRegard = screen(app, cards[0].x + cards[0].width - 6f,
                    cards[0].y + cards[0].height - 26f);
            int[] leftStrip = screen(app, strip.x + strip.width * (9f / 360f),
                    strip.y + strip.height / 2f);
            int[] leftMargin = {1, track[1]};
            int[] rightMargin = {Gdx.graphics.getWidth() - 2, track[1]};

            assertTrue(app.touchDown(track[0], track[1], 0, 0));
            assertEquals(40, game.getProductionPercent("defense"));
            // The phone sends an unmapped motion to stage X 799, including the left margin.
            dragDefense(app, game, "left margin", leftMargin, 100);
            dragDefense(app, game, "logo crop center (stage X 91)", logoCenter, 0);
            dragDefense(app, game, "first face crop center (stage X 241.5)", firstFace, 20);
            dragDefense(app, game, "first regard crop center (stage X 282)", firstRegard, 70);
            dragDefense(app, game, "second face crop center (stage X 334.5)",
                    centerPoint(app, cards[1]), 100);
            dragDefense(app, game, "strip near its left edge (stage X 216)", leftStrip, 0);
            dragDefense(app, game, "strip center (stage X 387)", centerPoint(app, strip), 100);
            dragDefense(app, game, "right margin", rightMargin, 100);
            int[] reentry = productionStagePoint(app, modal, 270f, 357f);
            dragDefense(app, game, "reentry", reentry, 60);
            assertTrue(app.touchUp(logoCenter[0], logoCenter[1], 0, 0));
            assertEquals("Release over the logo keeps the last motion value",
                    60, game.getProductionPercent("defense"));
            assertEquals(GameState.Action.PRODUCTION, game.getSelectedAction());
            assertEquals(0, game.getQueuedActionCount());

            // Reopen to clear the row's authored track latch before grabbing its handle.
            tapProductionStage(app, modal, 255.7f, 394.5f);
            assertNull(game.getSelectedAction());
            navigation(app, GameState.Action.PRODUCTION);
            tapProductionStage(app, modal, 291.5f, 271f);
            assertEquals(80, game.getProductionPercent("soldier"));
            assertEquals(0, game.getProductionPercent("defense"));

            // The source defense handle spans X 214.85–226.35 and Y 361.35–371.8.
            int[] handle = productionStagePoint(app, modal, 225f, 367f);
            assertTrue(app.touchDown(handle[0], handle[1], 0, 0));
            assertEquals("Virgin handle press leaves the allocation unchanged",
                    0, game.getProductionPercent("defense"));
            dragDefense(app, game, "handle on left margin with only 20% unallocated",
                    leftMargin, 20);
            dragDefense(app, game, "handle over logo", logoCenter, 0);
            dragDefense(app, game, "handle keeps its grab offset over first face", firstFace, 10);
            dragDefense(app, game, "handle over first regard meter", firstRegard, 20);
            int[] leftTrackMargin = productionStagePoint(app, modal, 206f, 357f);
            assertTrue(app.touchUp(leftTrackMargin[0], leftTrackMargin[1], 0, 0));
            assertEquals("Release inside the panel does not sample its X",
                    20, game.getProductionPercent("defense"));
            assertEquals(80, game.getProductionPercent("soldier"));
            assertEquals(game.getTurnMoneyMillions(), game.getSelectedProductionTotalBudgetMillions());
            assertEquals(0, game.getQueuedActionCount());
            evidence(app, game, "pointer-routing", "settled");
        });
    }

    @Test public void sourceProductionSliderBoundsIncludeTheAuthoredEdges() throws Exception {
        SourceBattleCleanupInstrumentedTest.runInGame(app -> {
            GameState game = openProductionFixture(app);
            Rectangle modal = (Rectangle) field(WorldDominationGame.class, "modal").get(app);

            // Production's stage crop starts at (205, 135). These track samples
            // come from the live Flash sliderBG clips, above or beyond the old bands.
            tapProductionStage(app, modal, 248f, 174f);
            assertEquals("Above the left track", 0, game.getProductionPercent("rockets"));
            tapProductionStage(app, modal, 248f, 182f);
            assertEquals("Inside the left track's upper edge", 30, game.getProductionPercent("rockets"));
            tapProductionStage(app, modal, 481f, 182f);
            assertEquals("Inside the right track's upper edge", 30, game.getProductionPercent("warhead"));

            tapProductionStage(app, modal, 331f, 357f);
            assertEquals("Beyond the defense track's right edge", 0, game.getProductionPercent("defense"));
            tapProductionStage(app, modal, 260f, 375f);
            assertEquals("Below the defense track", 0, game.getProductionPercent("defense"));
            tapProductionStage(app, modal, 325f, 357f);
            assertEquals("Inside the defense track's right edge", 40, game.getProductionPercent("defense"));
            evidence(app, game, "pointer-bounds", "selection");

            tapProductionStage(app, modal, 365f, 182f);
            SourceActionMenuState menu = (SourceActionMenuState)
                    field(WorldDominationGame.class, "sourceActionMenu").get(app);
            assertTrue("The middle track reaches its locked-technology warning", menu.isEconomyWarning(game));
            assertEquals(EconomyWarningText.PRODUCTION_LOCKED, menu.getError());
            assertEquals(0, game.getProductionPercent("special"));
            assertEquals(30, game.getProductionPercent("rockets"));
            assertEquals(30, game.getProductionPercent("warhead"));
            assertEquals(40, game.getProductionPercent("defense"));
        });
    }

    private static GameState openProductionFixture(WorldDominationGame app) throws Exception {
        GameSetup setup = new GameSetup(0L);
        for (int leader = 0; leader < 4; leader++) {
            assertTrue(setup.toggleOpponent(leader));
        }
        GameState game = new GameState(setup);
        SettingsSaveLoadInstrumentedTest.installMatch(app, game);
        navigation(app, GameState.Action.PRODUCTION);
        assertEquals(GameState.Action.PRODUCTION, game.getSelectedAction());
        return game;
    }

    private static void dragDefense(WorldDominationGame app, GameState game, String landmark,
                                    int[] point, int expected) {
        assertTrue(landmark, app.touchDragged(point[0], point[1], 0));
        assertEquals(landmark, expected, game.getProductionPercent("defense"));
        assertEquals(landmark, GameState.Action.PRODUCTION, game.getSelectedAction());
    }

    private static void tapProductionStage(WorldDominationGame app, Rectangle modal,
                                           float stageX, float stageY) throws Exception {
        int[] point = productionStagePoint(app, modal, stageX, stageY);
        assertTrue(app.touchDown(point[0], point[1], 0, 0));
        assertTrue(app.touchUp(point[0], point[1], 0, 0));
    }

    private static int[] productionStagePoint(WorldDominationGame app, Rectangle modal,
                                              float stageX, float stageY) throws Exception {
        return screen(app, modal.x + (stageX - 205f) * modal.width / 365f,
                modal.y + (410f - stageY) * modal.height / 275f);
    }

    private static int[] centerPoint(WorldDominationGame app, Rectangle bounds) throws Exception {
        return screen(app, bounds.x + bounds.width / 2f, bounds.y + bounds.height / 2f);
    }

    private static void assertSlider(GameState game, String category, int value,
                                     AtomicInteger plays, int expectedSounds) {
        assertEquals(category, value, game.getProductionPercent(category));
        assertEquals("Source slider bleep count", expectedSounds, plays.get());
    }

    private static int[] sliderPoint(WorldDominationGame app, Rectangle modal,
                                     int row, float sourceX) throws Exception {
        Rectangle track = ProductionScreenLayout.setSliderHitBounds(row, modal, new Rectangle());
        return screen(app, modal.x + sourceX * modal.width / ProductionScreenLayout.ART_WIDTH,
                track.y + track.height / 2f);
    }

    private static int[] handlePoint(WorldDominationGame app, int row) throws Exception {
        render(app);
        Rectangle handle = ((Rectangle[]) field(WorldDominationGame.class,
                "productionSliderMarkers").get(app))[row];
        return screen(app, handle.x + handle.width / 2f, handle.y + handle.height / 2f);
    }

    private static int[] screen(WorldDominationGame app, float x, float y) throws Exception {
        Viewport viewport = (Viewport) field(WorldDominationGame.class, "viewport").get(app);
        Vector2 p = viewport.project(new Vector2(x, y));
        return new int[]{Math.round(p.x), Gdx.graphics.getHeight() - Math.round(p.y)};
    }

    @Test public void productionFooterUsesAuthoredBoundsAndCancelCue() throws Exception {
        SourceBattleCleanupInstrumentedTest.runInGame(app -> {
            GameSetup setup = new GameSetup(0L);
            assertTrue(setup.toggleOpponent(0));
            assertTrue(setup.toggleOpponent(1));
            GameState game = new GameState(setup);
            field(WorldDominationGame.class, "game").set(app, game);
            field(WorldDominationGame.class, "modalOpen").setBoolean(app, false);
            ((BattlefieldCityRenderer) field(WorldDominationGame.class, "cityRenderer").get(app)).reset(game);
            navigation(app, GameState.Action.PRODUCTION);
            Rectangle modal = (Rectangle) field(WorldDominationGame.class, "modal").get(app);
            Rectangle accept = sourceFooterButton(modal, 274.2f);
            Rectangle cancel = sourceFooterButton(modal, 23.2f);
            int[] initialAccept = footerInk(app, accept);
            int[] initialCancel = footerInk(app, cancel);
            tapFooterEdge(app, cancel);
            assertEquals("The initial empty frame has no Cancel callback", GameState.Action.PRODUCTION,
                    game.getSelectedAction());

            OriginalAudio audio = (OriginalAudio) field(WorldDominationGame.class, "audio").get(app);
            @SuppressWarnings("unchecked")
            Map<OriginalAudio.Cue, Sound> sounds = (Map<OriginalAudio.Cue, Sound>)
                    field(OriginalAudio.class, "sounds").get(audio);
            Map<OriginalAudio.Cue, Sound> originals = new EnumMap<>(OriginalAudio.Cue.class);
            List<OriginalAudio.Cue> plays = new ArrayList<>();
            for (OriginalAudio.Cue cue : new OriginalAudio.Cue[]{
                    OriginalAudio.Cue.ACTION_ACCEPT, OriginalAudio.Cue.ACTION_CLOSE}) {
                Sound recorder = (Sound) Proxy.newProxyInstance(Sound.class.getClassLoader(),
                        new Class<?>[]{Sound.class}, (proxy, method, args) -> {
                            if ("play".equals(method.getName())) plays.add(cue);
                            return method.getReturnType() == long.class ? 1L : null;
                        });
                originals.put(cue, sounds.put(cue, recorder));
            }
            try {
                dragSoldierHandle(app, modal);
                assertEquals(30, game.getProductionPercent("soldier"));
                assertOriginalFooterInk(footerInk(app, accept));
                assertOriginalFooterInk(footerInk(app, cancel));
                evidence(app, game, "footer", "selected");

                int[] settledHandle = handlePoint(app, 5);
                app.touchDown(settledHandle[0], settledHandle[1], 0, 0);
                assertEquals("Press with no motion leaves the allocation until release",
                        30, game.getProductionPercent("soldier"));
                app.touchUp(settledHandle[0], settledHandle[1], 0, 0);
                assertEquals(0, game.getProductionPercent("soldier"));
                assertOriginalFooterInk(footerInk(app, accept));
                assertOriginalFooterInk(footerInk(app, cancel));
                evidence(app, game, "footer", "released-zero");
                tapFooterEdge(app, accept);
                assertEquals(GameState.Action.PRODUCTION, game.getSelectedAction());
                assertEquals(0, game.getQueuedActionCount());
                assertEquals(65, game.getTurnMoneyMillions());
                assertTrue("Accepting zero is silent", plays.isEmpty());
                tapFooterEdge(app, cancel);
                assertNull("The still-visible Cancel closes Production", game.getSelectedAction());
                assertEquals(Collections.singletonList(OriginalAudio.Cue.ACTION_ACCEPT), plays);

                plays.clear();
                navigation(app, GameState.Action.PRODUCTION);
                assertArrayEquals(initialAccept, footerInk(app, accept));
                assertArrayEquals(initialCancel, footerInk(app, cancel));
                dragSoldierHandle(app, modal);
                tapFooterEdge(app, accept);
                assertEquals(GameState.Action.PRODUCTION, game.getQueuedAction(0));
                assertEquals(45, game.getTurnMoneyMillions());
                assertEquals(Collections.singletonList(OriginalAudio.Cue.ACTION_ACCEPT), plays);
            } finally {
                for (Map.Entry<OriginalAudio.Cue, Sound> entry : originals.entrySet()) {
                    if (entry.getValue() == null) sounds.remove(entry.getKey());
                    else sounds.put(entry.getKey(), entry.getValue());
                }
            }
        });
    }

    private static Rectangle sourceFooterButton(Rectangle modal, float sourceX) {
        float sx = modal.width / 365f, sy = modal.height / 275f;
        return new Rectangle(modal.x + sourceX * sx, modal.y + 3.5f * sy, 55f * sx, 24f * sy);
    }

    private static void tapFooterEdge(WorldDominationGame app, Rectangle button) throws Exception {
        tap(app, button.x + button.width / 2f, button.y + button.height * .075f);
    }

    private static int[] footerInk(WorldDominationGame app, Rectangle button) throws Exception {
        render(app);
        Viewport viewport = (Viewport) field(WorldDominationGame.class, "viewport").get(app);
        Vector2 point = viewport.project(new Vector2(button.x + .08f * button.width,
                button.y + .46f * button.height));
        byte[] pixel = ScreenUtils.getFrameBufferPixels((int) point.x, (int) point.y, 1, 1, false);
        return new int[]{pixel[0] & 255, pixel[1] & 255, pixel[2] & 255};
    }

    private static void assertOriginalFooterInk(int[] pixel) {
        // Independently rendered off clip at (16, 50) in the 220 x 96 source crop.
        assertTrue("Original button fill " + java.util.Arrays.toString(pixel),
                Math.abs(pixel[0] - 41) + Math.abs(pixel[1] - 73) + Math.abs(pixel[2] - 102) <= 21);
    }

    private static void dragSoldierHandle(WorldDominationGame app, Rectangle modal) throws Exception {
        Rectangle start = ProductionScreenLayout.setHandleBounds(5, 0, modal, new Rectangle());
        float y = start.y + start.height / 2f;
        int[] from = screen(app, start.x + start.width / 2f, y);
        int[] to = screen(app, modal.x + 49.5f * modal.width / 365f, y);
        app.touchDown(from[0], from[1], 0, 0);
        app.touchDragged(to[0], to[1], 0);
        app.touchUp(to[0], to[1], 0, 0);
    }

    private static void verify(boolean split) throws Exception {
        SourceBattleCleanupInstrumentedTest.runInGame(app -> {
            GameSetup setup=new GameSetup(0L);setup.setDifficulty(1);
            assertTrue(setup.toggleOpponent(0));assertTrue(setup.toggleOpponent(1));
            GameState game=new GameState(setup);field(WorldDominationGame.class,"game").set(app,game);
            field(WorldDominationGame.class,"modalOpen").setBoolean(app,false);
            ((BattlefieldCityRenderer)field(WorldDominationGame.class,"cityRenderer").get(app)).reset(game);
            assertEquals(65,game.getTurnMoneyMillions());assertEquals(65,game.getHuman().moneyMillions);
            assertEquals(.8050278270130223,game.createPresentationRandomCopy().nextDouble(),0d);
            navigation(app,GameState.Action.PRODUCTION);
            assertEquals(GameState.Action.PRODUCTION,game.getSelectedAction());
            Rectangle modal=(Rectangle)field(WorldDominationGame.class,"modal").get(app);
            SourceProductionTrackTouch.tap(app, modal, 0, 50);
            assertEquals("physical slider stepped to 50%",50,game.getProductionPercent("rockets"));
            assertEquals(32.5d,game.getProductionSliderBudgetMillions("rockets"),0d);
            if(split) {
                SourceProductionTrackTouch.tap(app, modal, 5, 50);
                assertEquals("soldier slider stepped to 50%",50,game.getProductionPercent("soldier"));
                assertEquals(32.5d,game.getProductionSliderBudgetMillions("soldier"),0d);
            }
            assertEquals(split?65:33,game.getSelectedProductionTotalBudgetMillions());
            String[] summaries=(String[])field(WorldDominationGame.class,"productionSummaryAmounts").get(app);
            assertEquals("50 % ( $ 32.500.000 )",summaries[0]);
            if(split)assertEquals("50 % ( $ 32.500.000 )",summaries[1]);
            evidence(app,game,split,"selection");
            assertEquals(65,game.getTurnMoneyMillions());assertEquals(65,game.getHuman().moneyMillions);
            int[] accept = centerPoint(app, (Rectangle) field(WorldDominationGame.class, "productionAccept").get(app));
            assertTrue(app.touchDown(accept[0], accept[1], 0, 0));
            assertEquals(GameState.Action.PRODUCTION,game.getQueuedAction(0));
            assertEquals(split?0:32,game.getTurnMoneyMillions());assertEquals(65,game.getHuman().moneyMillions);
            assertTrue(app.touchUp(accept[0], accept[1], 0, 0));
            assertEquals(1, game.getQueuedActionCount());
            assertEquals(split ? 0 : 32, game.getTurnMoneyMillions());
            @SuppressWarnings("unchecked") List<Object> queued=(List<Object>)field(GameState.class,"queuedActions").get(game);
            Object order=queued.get(0);Field slider=order.getClass().getDeclaredField("sliderProductionBudgets");slider.setAccessible(true);
            @SuppressWarnings("unchecked") Map<String,Double> amounts=(Map<String,Double>)slider.get(order);
            assertEquals(32.5d,amounts.get("rockets"),0d);
            if(split)assertEquals(32.5d,amounts.get("soldier"),0d);
            evidence(app,game,split,"queued");
            navigation(app,GameState.Action.RESOURCES);
            tap(app,(Rectangle)field(WorldDominationGame.class,"modalAccept").get(app));
            assertEquals(GameState.Action.RESOURCES,game.getQueuedAction(1));
            call(app,"synchronizeTurnControls");advance(app,11);
            tap(app,(Rectangle)field(WorldDominationGame.class,"confirmButton").get(app));
            for(int i=0;i<40&&game.getTurn()==0;i++)advance(app,1);
            assertEquals("physical confirm completed",1,game.getTurn());
            assertEquals(split?66:86,game.getHuman().moneyMillions);assertEquals(split?66:86,game.getTurnMoneyMillions());
            assertEquals(5,game.getHuman().getWeapons().get(WeaponId.ROCKET1).inStock);
            if(split)assertEquals(5,game.getHuman().getWeapons().get(WeaponId.SOLDIER1).inStock);
            assertEquals(split?25254:17181,game.getHuman().score);
            double canonical=split?.46689223535252355:.24013040782635398;
            assertEquals(canonical,game.createPresentationRandomCopy().nextDouble(),0d);
            String returned=split?"26.000.000":"13.000.000";
            assertTrue("source rounded unused production message",game.getMessages().stream()
                    .anyMatch(message->message.contains(returned) && message.toLowerCase().contains("production")));
            BattlefieldCityRenderer cities=(BattlefieldCityRenderer)field(WorldDominationGame.class,"cityRenderer").get(app);
            assertTrue("private battle presentation started",cities.isBattleActive());
            int ticks=0;while(cities.isBattleActive() && ticks++<1500) {
                advance(app,1);assertEquals("canonical random frozen during private playback",canonical,
                        game.createPresentationRandomCopy().nextDouble(),0d);
            }
            assertFalse("source battle handed off",cities.isBattleActive());
            evidence(app,game,split,"resolved");
        });
    }
    private static void evidence(WorldDominationGame app,GameState game,boolean split,String stage)throws Exception {
        evidence(app,game,split?"split":"half",stage);
    }
    private static void evidence(WorldDominationGame app,GameState game,String scenario,String stage)throws Exception {
        double before=game.createPresentationRandomCopy().nextDouble();
        render(app);
        assertEquals("screenshot does not consume canonical RNG",before,game.createPresentationRandomCopy().nextDouble(),0d);
        int w=Gdx.graphics.getBackBufferWidth(),h=Gdx.graphics.getBackBufferHeight();
        Pixmap image=new Pixmap(w,h,Pixmap.Format.RGBA8888);
        try {
            image.getPixels().put(ScreenUtils.getFrameBufferPixels(0,0,w,h,true)).position(0);
            File dir=InstrumentationRegistry.getInstrumentation().getTargetContext().getExternalFilesDir("beta-ui-evidence");
            assertNotNull(dir);assertTrue(dir.isDirectory()||dir.mkdirs());
            PixmapIO.writePNG(Gdx.files.absolute(new File(dir,"source-production-"+scenario+"-"+stage+".png").getAbsolutePath()),image);
        } finally {image.dispose();}
    }
    private static void navigation(WorldDominationGame app,GameState.Action action)throws Exception {
        ScrollPaneState scroll=(ScrollPaneState)field(WorldDominationGame.class,"navigationScroll").get(app);
        scroll.moveBy(-scroll.getOffset());render(app);
        Rectangle viewport=(Rectangle)field(WorldDominationGame.class,"navViewport").get(app);
        Rectangle row=((Rectangle[])field(WorldDominationGame.class,"navRows").get(app))[action.ordinal()];
        scroll.moveBy(viewport.y+viewport.height/2f-(row.y+row.height/2f));render(app);
        tap(app,((Rectangle[])field(WorldDominationGame.class,"navRows").get(app))[action.ordinal()]);
    }
    private static void tap(WorldDominationGame app,Rectangle r)throws Exception{tap(app,r.x+r.width/2f,r.y+r.height/2f);}
    private static void tap(WorldDominationGame app,float x,float y)throws Exception{
        int[] p=screen(app,x,y);
        app.touchDown(p[0],p[1],0,0);app.touchUp(p[0],p[1],0,0);
    }
    private static void render(WorldDominationGame app)throws Exception{
        field(WorldDominationGame.class,"skipNextFrameDelta").setBoolean(app,true);app.render();
    }
    private static void advance(WorldDominationGame app,int n)throws Exception{
        Method m=WorldDominationGame.class.getDeclaredMethod("fixedUpdate",float.class);m.setAccessible(true);
        for(int i=0;i<n;i++)m.invoke(app,1f/24f);
    }
    private static void call(Object app,String name)throws Exception{Method m=app.getClass().getDeclaredMethod(name);m.setAccessible(true);m.invoke(app);}
    private static Field field(Class<?> c,String name)throws Exception{Field f=c.getDeclaredField(name);f.setAccessible(true);return f;}
}
