package com.example.worlddomination.game.rendering;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.PixmapIO;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;
import com.badlogic.gdx.utils.ScreenUtils;
import com.badlogic.gdx.utils.viewport.Viewport;
import com.example.worlddomination.game.WorldDominationGame;
import com.example.worlddomination.game.audio.OriginalAudio;
import com.example.worlddomination.game.simulation.CityState;
import com.example.worlddomination.game.simulation.GameSetup;
import com.example.worlddomination.game.simulation.GameState;
import com.example.worlddomination.game.simulation.ReferenceRandom;
import com.example.worlddomination.game.ui.ScrollPaneState;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.BufferedReader;
import java.io.File;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/** Legal source turn 17, including source private RNG and biological callback timing. */
@RunWith(AndroidJUnit4.class)
public final class SourceBiologicalPlaybackInstrumentedTest {
    private static final int CITY = 7;
    private static final int LAST_TICK = 641;

    @Test public void legalSubmarineBattleMatchesSourceThroughCanonicalHandoff()
            throws Exception {
        Row[] ticks = onePerTick("source-bio-sub-ticks.csv", LAST_TICK);
        Row[] units = namedUnit("source-bio-sub-units.csv", LAST_TICK, "unit1");
        List<Row>[] clouds = rowsByTick("source-bio-sub-clouds.csv", LAST_TICK);
        List<Row>[] smoke = rowsByTick("source-bio-sub-smoke.csv", LAST_TICK);
        List<Row>[] roles = rowsByTick("source-bio-sub-root-roles.csv", LAST_TICK);
        SourceBattleCleanupInstrumentedTest.runInGame(app -> withSourceSound(app, ignored -> {
            GameState game = gameReadyForSubmarine();
            field(WorldDominationGame.class, "game").set(app, game);
            BattlefieldCityRenderer cities = (BattlefieldCityRenderer)
                    field(WorldDominationGame.class, "cityRenderer").get(app);
            cities.reset(game);
            ((SourceBattleRecordClock) field(WorldDominationGame.class,
                    "battleRecordClock").get(app)).reset();
            invoke(app, "confirmTurnAndPreparePlayback");
            assertEquals("legal source turn", 17, game.getTurn());
            assertEquals("resolved source casualties", 43,
                    game.getLastTurnCombatEvents().get(0).casualtiesMillions);
            assertTrue(game.getLastTurnCombatEvents().get(0).bioload);

            @SuppressWarnings("unchecked")
            List<SourceRocketDisplayDepths> bindings = (List<SourceRocketDisplayDepths>)
                    field(WorldDominationGame.class, "sourceRocketBindings").get(app);
            assertEquals("one source submarine projectile", 1, bindings.size());
            SourceRocketDisplayDepths.Binding binding = bindings.get(0).binding();
            SourceRocketPlayback core = binding.animation.getSourcePlayback();
            assertNotNull(core);
            assertEquals("source direct clip parameter", 5, binding.sourceParameter);
            ReferenceRandom privateRandom = (ReferenceRandom)
                    field(WorldDominationGame.class, "battlePresentationRandom").get(app);
            assertNotNull(privateRandom);
            TurnPlaybackSequence playback = (TurnPlaybackSequence)
                    field(WorldDominationGame.class, "turnPlaybackSequence").get(app);
            assertTick(0, ticks[0], units[0], clouds[0], smoke[0], roles[0],
                    game, cities, binding, core, privateRandom, playback);
            for (int tick = 1; tick <= LAST_TICK; tick++) {
                advance(app);
                assertTick(tick, ticks[tick], units[tick], clouds[tick], smoke[tick],
                        roles[tick], game, cities, binding, core, privateRandom, playback);
            }
        }));
    }

    @Test public void legalSubmarineIdleAndNextConfirmKeepCanonicalCloudsAbsent()
            throws Exception {
        JSONObject fixture;
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                InstrumentationRegistry.getInstrumentation().getContext().getAssets()
                        .open("source-bio-sub-idle-handoff.json"), StandardCharsets.UTF_8))) {
            StringBuilder text = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) text.append(line);
            fixture = new JSONObject(text.toString());
        }
        assertEquals("source-bio-sub-idle-handoff-v1", fixture.getString("schema"));
        assertEquals(17, fixture.getJSONArray("schedule").length());
        assertEquals("resources", fixture.getJSONArray("nextActions").getString(0));
        assertEquals("religion", fixture.getJSONArray("nextActions").getString(1));
        SourceBattleCleanupInstrumentedTest.runInGame(app -> withSourceSound(app, ignored -> {
            GameState game = gameReadyForSubmarine();
            field(WorldDominationGame.class, "game").set(app, game);
            BattlefieldCityRenderer cities = (BattlefieldCityRenderer)
                    field(WorldDominationGame.class, "cityRenderer").get(app);
            cities.reset(game);
            ((SourceBattleRecordClock) field(WorldDominationGame.class,
                    "battleRecordClock").get(app)).reset();
            assertFalse(game.getPlayerState(1).isBioloaded());
            byte[] beforeContamination = captureRivalBadge(app, null);
            invoke(app, "confirmTurnAndPreparePlayback");
            assertEquals(17, game.getTurn());
            assertEquals(43, game.getLastTurnCombatEvents().get(0).casualtiesMillions);
            assertTrue(game.getLastTurnCombatEvents().get(0).bioload);
            for (int tick = 1; tick <= LAST_TICK; tick++) advance(app);
            TurnPlaybackSequence sequence = (TurnPlaybackSequence)
                    field(WorldDominationGame.class, "turnPlaybackSequence").get(app);
            assertEquals(TurnPlaybackSequence.Phase.IDLE, sequence.getPhase());
            assertTrue("Source rival remains affected after the scene clears", game.getPlayerState(1).isBioloaded());
            byte[] active = captureRivalBadge(app, "source-rival-contamination-active.png");
            assertTrue("Original contamination badge must add lime-colored pixels to the rival card",
                    newLimePixels(beforeContamination, active) >= 30);
            JSONArray samples = fixture.getJSONArray("idleSamples");
            JSONObject invariant = fixture.getJSONObject("idleInvariant");
            assertEquals("source observed every idle tick", 120, fixture.getInt("verifiedIdleTicks"));
            int anchor = 0;
            for (int idleTick = 1; idleTick <= fixture.getInt("verifiedIdleTicks"); idleTick++) {
                if (idleTick > 1) advance(app);
                assertCanonicalIdle(invariant, game, cities);
                assertEquals("idle playback phase at " + idleTick,
                        TurnPlaybackSequence.Phase.IDLE, sequence.getPhase());
                if (anchor < samples.length()
                        && samples.getJSONObject(anchor).getInt("idleTick") == idleTick) {
                    assertCanonicalIdle(samples.getJSONObject(anchor), game, cities);
                    anchor++;
                }
            }
            assertEquals("all source anchors visited", samples.length(), anchor);
            rejectDiplomacy(game);
            resources(game);
            game.selectAction(GameState.Action.MASS_MEDIA);
            assertTrue(game.acceptSelectedAction());
            invoke(app, "confirmTurnAndPreparePlayback");
            assertEquals(18, game.getTurn());
            assertFalse("The next turn clears the prior rival status", game.getPlayerState(1).isBioloaded());
            byte[] cleared = captureRivalBadge(app, "source-rival-contamination-cleared.png");
            assertEquals("The icon clears from the actual portrait", 0,
                    newLimePixels(beforeContamination, cleared));
            JSONObject next = fixture.getJSONObject("nextConfirm");
            assertCanonicalIdle(next.getJSONObject("canonical"), game, cities);
            assertTrue("next isolated city state active", cities.isBattleActive());
            ReferenceRandom nextRandom = (ReferenceRandom) field(WorldDominationGame.class,
                    "battlePresentationRandom").get(app);
            assertNotNull(nextRandom);
            assertEquals("next private battle RNG", next.getDouble("nextBattleRngNext"),
                    nextRandom.copy().nextDouble(), 0d);
            GameState.BattleCitySnapshot snapshot = game.getBattlePresentationCity(1, 2);
            assertEquals(next.getBoolean("nextBattleBioloaded"), snapshot.bioloaded);
            assertEquals(next.getBoolean("nextBattleFlag"), snapshot.bioloadInBattle);
            assertEquals(next.getInt("nextBattleCloudCount"), cities.getSourceCloudCount(CITY));
            assertFalse("next isolated city has no attached source cloud",
                    cities.isSourceCloudAttached(CITY));
            assertEquals(next.getJSONObject("nextBattleImage").getInt("frame"),
                    cities.getSourceCityFrame(CITY));
        }));
    }

    @Test public void incomingContaminationKeepsTheLockAndOriginalFooter() throws Exception {
        JsonValue capture;
        try (InputStream stream = InstrumentationRegistry.getInstrumentation().getContext()
                .getAssets().open("parity/source-incoming-contamination-report.json")) {
            capture = new JsonReader().parse(stream);
        }
        SourceBattleCleanupInstrumentedTest.runInGame(app -> {
            GameSetup setup = new GameSetup(capture.getLong("seed"));
            setup.setDifficulty(capture.getInt("difficulty"));
            for (JsonValue rival : capture.get("roster")) {
                assertTrue(setup.toggleOpponent(rival.asInt()));
            }
            GameState game = new GameState(setup);
            for (JsonValue turn : capture.get("turns")) {
                rejectDiplomacy(game);
                resources(game);
                game.selectAction(GameState.Action.MASS_MEDIA);
                assertTrue(game.acceptSelectedAction());
                if (turn.next != null) game.confirmTurn();
            }
            assertEquals(19, game.getTurn());
            assertFalse(game.getHuman().isBioloaded());
            field(WorldDominationGame.class, "game").set(app, game);
            ((BattlefieldCityRenderer) field(WorldDominationGame.class, "cityRenderer").get(app)).reset(game);
            ((BattlefieldFlagRenderer) field(WorldDominationGame.class, "flagRenderer").get(app)).reset();

            GameState.Action action = GameState.Action.valueOf(capture.getString("disabledAction"));
            renderStill(app);
            ScrollPaneState scroll = (ScrollPaneState) field(WorldDominationGame.class,
                    "navigationScroll").get(app);
            Rectangle panel = (Rectangle) field(WorldDominationGame.class, "navViewport").get(app);
            Rectangle row = ((Rectangle[]) field(WorldDominationGame.class, "navRows").get(app))[action.ordinal()];
            scroll.moveBy(panel.y + panel.height / 2f - (row.y + row.height / 2f));
            renderStill(app);
            assertTrue("Diplomacy row must be visible", panel.contains(row.x + 11f, row.y + row.height / 2f));
            Viewport viewport = (Viewport) field(WorldDominationGame.class, "viewport").get(app);
            byte[] unlocked = readLeftLockMarker(row, viewport);

            invoke(app, "confirmTurnAndPreparePlayback");
            TurnPlaybackSequence playback = (TurnPlaybackSequence)
                    field(WorldDominationGame.class, "turnPlaybackSequence").get(app);
            for (int tick = 0; tick < 2400 && playback.isBlockingInput(); tick++) {
                advance(app);
            }
            assertEquals(TurnPlaybackSequence.Phase.IDLE, playback.getPhase());
            assertEquals(20, game.getTurn());
            assertTrue("The original locked control remains disabled", game.isHumanActionControlBioloaded(action));
            // Wait for the bright authored phase before sampling the actual row.
            for (int tick = 0; tick < 14; tick++) advance(app);
            renderStill(app);
            byte[] locked = readLeftLockMarker(row, viewport);
            int changed = newLimePixels(unlocked, locked);
            int sampledPixels = locked.length / 4;
            int minimum = Math.max(2, Math.round(sampledPixels * 0.025f));
            assertTrue("Contamination marker changes " + changed + " of " + sampledPixels + " pixels",
                    changed >= minimum);

            String footer = (String) field(WorldDominationGame.class, "cachedMessageText").get(app);
            assertFalse(footer, footer.contains("contaminated nation"));
            for (JsonValue report : capture.get("finalReports")) {
                assertTrue("Missing source footer line: " + report.asString(), footer.contains(report.asString()));
            }
            captureEvidence("source-incoming-contamination-footer.png");

            Vector2 position = viewport.project(new Vector2(row.x + row.width / 2f,
                    row.y + row.height / 2f));
            int x = Math.round(position.x);
            int y = Gdx.graphics.getHeight() - Math.round(position.y);
            assertFalse("Final replay is outside battle input lock", playback.isBlockingInput());
            app.touchDown(x, y, 0, 0);
            app.touchUp(x, y, 0, 0);
            assertNull("Blocked Diplomacy tap cannot select an action", game.getSelectedAction());
        });
    }

    private static void renderStill(WorldDominationGame app) throws Exception {
        field(WorldDominationGame.class, "skipNextFrameDelta").setBoolean(app, true);
        app.render();
    }

    private static byte[] readLeftLockMarker(Rectangle row, Viewport viewport) {
        float center = row.y + row.height / 2f;
        float xCenter = row.x + row.width * 21.95f / 135f;
        Vector2 lower = viewport.project(new Vector2(xCenter - 17f, center - 12f));
        Vector2 upper = viewport.project(new Vector2(xCenter + 17f, center + 12f));
        int x = Math.round(lower.x), y = Math.round(lower.y);
        return ScreenUtils.getFrameBufferPixels(x, y,
                Math.round(upper.x) - x, Math.round(upper.y) - y, false);
    }

    private static byte[] captureRivalBadge(WorldDominationGame app, String evidence) throws Exception {
        renderStill(app);
        Rectangle card = ((Rectangle[]) field(WorldDominationGame.class, "portraitCards").get(app))[0];
        assertEquals(1, ((int[]) field(WorldDominationGame.class, "portraitPlayerIds").get(app))[0]);
        Viewport viewport = (Viewport) field(WorldDominationGame.class, "viewport").get(app);
        float scale = Math.min((card.width - 10f) / 61f, (card.height - 6f) / 65f);
        float left = card.x + (card.width - 61f * scale) / 2f;
        Vector2 lowerLeft = viewport.project(new Vector2(left, card.y + 3f));
        Vector2 upperRight = viewport.project(new Vector2(left + 23f * scale,
                card.y + 3f + 24f * scale));
        int x = Math.round(lowerLeft.x), y = Math.round(lowerLeft.y);
        if (evidence != null) captureEvidence(evidence);
        return ScreenUtils.getFrameBufferPixels(x, y, Math.round(upperRight.x) - x,
                Math.round(upperRight.y) - y, false);
    }

    private static void captureEvidence(String evidence) {
        int width = Gdx.graphics.getBackBufferWidth();
        int height = Gdx.graphics.getBackBufferHeight();
        Pixmap screenshot = new Pixmap(width, height, Pixmap.Format.RGBA8888);
        try {
            screenshot.getPixels().put(ScreenUtils.getFrameBufferPixels(0, 0, width, height, true));
            File directory = InstrumentationRegistry.getInstrumentation().getTargetContext()
                    .getExternalFilesDir("beta-ui-evidence");
            assertNotNull(directory);
            PixmapIO.writePNG(Gdx.files.absolute(new File(directory, evidence).getAbsolutePath()), screenshot);
        } finally {
            screenshot.dispose();
        }
    }

    private static int newLimePixels(byte[] baseline, byte[] after) {
        assertEquals(baseline.length, after.length);
        int changed = 0;
        for (int i = 0; i < after.length; i += 4) {
            int red = after[i] & 255, green = after[i + 1] & 255, blue = after[i + 2] & 255;
            int oldGreen = baseline[i + 1] & 255;
            if (green >= 150 && green - red >= 35 && green - blue >= 80
                    && green - oldGreen >= 30) changed++;
        }
        return changed;
    }

    private static void assertCanonicalIdle(JSONObject expected, GameState game,
                                             BattlefieldCityRenderer cities) throws Exception {
        CityState city = game.getPlayerState(1).getCity(2);
        assertEquals(expected.getBoolean("bioloaded"), city.bioloaded);
        assertEquals(expected.getBoolean("bioload_in_battle"), city.bioloadInBattle);
        assertEquals(expected.getBoolean("targetPlayerBioloaded"),
                game.getPlayerState(1).isBioloaded());
        assertEquals(expected.getInt("cloudCount"), canonicalCloudCount(cities));
        assertEquals("source model image frame", expected.getInt("modelImageFrame"),
                canonicalCity(cities).getFrameNumber());
        assertEquals("canonical RNG next", expected.getDouble("rngNext"),
                game.createPresentationRandomCopy().nextDouble(), 0d);
        Object clouds = field(BattlefieldCityRenderer.class, "bioloadCloudRenderer").get(cities);
        Object canonical = field(clouds.getClass(), "canonicalState").get(clouds);
        boolean[] attached = (boolean[]) field(canonical.getClass(), "sourceAttached").get(canonical);
        List<?> cohorts = (List<?>) field(canonical.getClass(), "retainedClouds").get(canonical);
        assertEquals("canonical source attachment", !expected.isNull("sceneCloudContainer"),
                attached[CITY]);
        assertEquals("canonical retained source cloud children", expected.getInt("cloudCount"),
                ((List<?>) cohorts.get(CITY)).size() * BioloadCloudAnimation.CLOUD_COUNT);
        if (!cities.isBattleActive()) {
            assertEquals("canonical source cloud count", 0, cities.getSourceCloudCount(CITY));
            assertFalse("canonical source cloud detached", cities.isSourceCloudAttached(CITY));
        }
    }

    static void withSourceSound(WorldDominationGame app,
                                SourceBattleCleanupInstrumentedTest.GameCheck check) throws Exception {
        OriginalAudio audio = (OriginalAudio) field(WorldDominationGame.class, "audio").get(app);
        boolean restoreMuted = !audio.isSoundEnabled();
        if (restoreMuted) audio.toggleSound();
        try {
            check.run(app);
        } finally {
            if (restoreMuted) audio.toggleSound();
        }
    }

    private static void assertTick(int tick, Row source, Row unit,
                                   List<Row> cloudRows, List<Row> smokeRows,
                                   List<Row> roleRows, GameState game,
                                   BattlefieldCityRenderer cities,
                                   SourceRocketDisplayDepths.Binding binding,
                                   SourceRocketPlayback core,
                                   ReferenceRandom privateRandom,
                                   TurnPlaybackSequence playback) {
        assertNotNull("source tick " + tick, source);
        CityState canonical = game.getPlayerState(1).getCity(2);
        assertEquals("canonical city cloud flag at " + tick,
                source.bool("canonicalBioloaded"), canonical.bioloaded);
        assertEquals("canonical retained battle flag at " + tick,
                source.bool("canonicalBattleFlag"), canonical.bioloadInBattle);
        assertEquals("canonical city never owns cloud children at " + tick,
                source.integer("canonicalCloudCount"), canonicalCloudCount(cities));
        assertEquals("canonical city frame stays resolved at " + tick,
                source.integer("canonicalModelImageFrame"),
                canonicalCity(cities).getFrameNumber());
        assertEquals("canonical city has no shrink callback at " + tick,
                100, canonicalCity(cities).getSourceAlpha());
        assertEquals("canonical presentation RNG at " + tick,
                source.number("canonicalRngNext"),
                game.createPresentationRandomCopy().nextDouble(), 0d);
        if (source.has("canonicalTargetPlayerBioloaded")) {
            assertEquals("temporary player hazard at " + tick,
                    source.bool("canonicalTargetPlayerBioloaded"),
                    game.getPlayerState(1).isBioloaded());
        }

        if (tick < 640) {
            assertTrue("isolated battle active at " + tick, cities.isBattleActive());
            assertEquals("isolated city artwork at " + tick,
                    source.integer("isolatedImageFrame"), cities.getSourceCityFrame(CITY));
            assertEquals("isolated city raw alpha at " + tick,
                    source.number("isolatedImageAlpha"),
                    cities.getSourceCityAlpha(CITY), 0.001d);
            assertEquals("isolated city cloud model flag at " + tick,
                    source.bool("isolatedBioloaded"),
                    cities.isSourceCityBioloaded(CITY));
            assertEquals("retained cloud children at " + tick,
                    source.integer("isolatedCloudCount"),
                    cities.getSourceCloudCount(CITY));
        } else {
            assertFalse("battle city bundle discarded at " + tick,
                    cities.isBattleActive());
            assertEquals("canonical image restored at " + tick,
                    source.integer("canonicalModelImageFrame"),
                    cities.getSourceCityFrame(CITY));
            assertEquals("canonical city has no source cloud at " + tick,
                    0, cities.getSourceCloudCount(CITY));
            assertFalse(cities.isSourceCloudAttached(CITY));
        }
        if (source.has("isolatedRngNext")) {
            assertEquals("held private battle RNG at " + tick,
                    source.number("isolatedRngNext"),
                    privateRandom.copy().nextDouble(), 0d);
        }

        if (unit != null) {
            String label = "unit1 at " + tick;
            assertFalse("active source wrapper " + label, core.isRemoved());
            assertEquals("action " + label, unit.text("action"), core.getAction());
            assertEquals("logical X " + label, unit.number("curX"), core.getX(), 0.02d);
            assertEquals("logical Y " + label, unit.number("curY"), core.getY(), 0.02d);
            assertEquals("render X " + label, unit.number("mcX"), core.getRenderX(), 0.02d);
            assertEquals("render Y " + label, unit.number("mcY"), core.getRenderY(), 0.02d);
            assertEquals("frame " + label, unit.integer("mcFrame"), core.getSourceFrame());
            assertEquals("body membership " + label,
                    unit.bool("mcRootAttached"), core.isBodyAttached());
            assertEquals("horizontal step " + label,
                    unit.number("xStep"), core.getXStep(), 0.02d);
            assertEquals("vertical step " + label,
                    unit.number("yStep"), core.getYStep(), 0.02d);
            assertEquals("ellipse angle " + label,
                    unit.number("ellipseAngle"), core.getEllipseAngle(), 0.02d);
            assertEquals("trail children " + label,
                    unit.integer("attachedTrailChildren"), core.getAttachedTrailCount());
        } else if (tick >= 578) {
            assertTrue("unit wrapper removed after dying callback at " + tick,
                    core.isRemoved());
        }
        for (Row row : smokeRows) assertSmoke(tick, row, binding, core);
        for (Row row : roleRows) assertRole(tick, row, binding);
        if (tick >= 577 && tick < 640) assertClouds(tick, cloudRows, cities);
        if (tick == 577) {
            assertTrue("source cloud born on impact", cities.isSourceCloudAttached(CITY));
            assertEquals(30, cities.getSourceCloudDepth(CITY));
        }
        if (tick == 585) {
            assertFalse("frame seek detaches cloud container", cities.isSourceCloudAttached(CITY));
            assertEquals("source retains orphan child references", 17,
                    cities.getSourceCloudCount(CITY));
        }
        if (tick == 640 || tick == 641) {
            assertEquals("source battle handoff", TurnPlaybackSequence.Phase.IDLE,
                    playback.getPhase());
            assertFalse("stopped explosion absent after parent handoff",
                    binding.explosion().isAttached());
        }
    }

    private static void assertClouds(int tick, List<Row> rows,
                                     BattlefieldCityRenderer cities) {
        assertEquals("17 source children at " + tick, 17, rows.size());
        BioloadCloudAnimation field = cities.getSourceCloudCohort(CITY, 0);
        for (Row row : rows) {
            int index = row.integer("index");
            String label = "tick " + tick + " cloud " + index;
            assertEquals(label + " child depth", index, row.integer("depth"));
            assertEquals(label + " parent attachment", row.bool("rootAttached"),
                    cities.isSourceCloudAttached(CITY));
            assertEquals(label + " x", row.number("x"), field.getSourceX(index), 1e-9);
            assertEquals(label + " y", row.number("y"), field.getSourceY(index), 1e-9);
            assertEquals(label + " alpha", row.number("alpha"),
                    field.getSourceAlpha(index), 1e-9);
            assertEquals(label + " x scale", row.number("xscale"),
                    field.getSourceScalePercent(index), 1e-8);
            assertEquals(label + " y scale", row.number("yscale"),
                    field.getSourceScalePercent(index), 1e-8);
            assertEquals(label + " alpha decay", row.integer("alphaDecay"),
                    field.getSourceAlphaDecay(index));
            assertEquals(label + " size decay", row.integer("sizeDecay"),
                    field.getSourceSizeDecay(index));
            assertEquals(label + " horizontal offset", row.integer("horizontalOffset"),
                    field.getSourceHorizontalTicks(index));
            assertEquals(label + " horizontal direction",
                    row.integer("horizontalMultiplier"),
                    field.getSourceHorizontalDirection(index));
        }
    }

    private static void assertSmoke(int tick, Row row,
                                    SourceRocketDisplayDepths.Binding binding,
                                    SourceRocketPlayback core) {
        String name = row.text("name");
        int slot = Integer.parseInt(name.substring(name.lastIndexOf("trail") + 5));
        String label = "tick " + tick + " smoke " + slot;
        assertTrue(label, core.isTrailCreated(slot));
        assertEquals(label + " x", row.number("x"), core.getTrailX(slot), 0.02d);
        assertEquals(label + " y", row.number("y"), core.getTrailY(slot), 0.02d);
        assertEquals(label + " alpha", row.number("alpha"),
                core.getTrailAlpha(slot), 0.02d);
        SourceDisplayList.Entry<BattlefieldDisplayState.Item> entry = binding.smoke(slot);
        assertNotNull(label + " entry", entry);
        assertEquals(label + " depth", row.integer("depth"), entry.getDepth());
        assertEquals(label + " attachment", row.bool("rootAttached"),
                entry.isAttached());
    }

    private static void assertRole(int tick, Row row,
                                   SourceRocketDisplayDepths.Binding binding) {
        String role = row.text("role");
        if ("tint".equals(role)) return; // Nested in the source body, not a root entry.
        SourceDisplayList.Entry<BattlefieldDisplayState.Item> entry =
                "body".equals(role) ? binding.body()
                : "dot".equals(role) ? binding.dot()
                : "explosion".equals(role) ? binding.explosion() : null;
        assertNotNull("tick " + tick + " " + role + " source role", entry);
        if (tick == 640) return; // Source's isolated parent survives in held probe state.
        assertEquals("tick " + tick + " " + role + " depth",
                row.integer("depth"), entry.getDepth());
        assertEquals("tick " + tick + " " + role + " attachment",
                row.bool("rootAttached"), entry.isAttached());
        if ("explosion".equals(role) && row.bool("rootAttached")) {
            assertEquals("source effect autoplay at " + tick,
                    row.integer("frame") - 1, binding.getExplosionFrameIndex());
        }
    }

    /** Source-reachable setup through 16 legal turns; the final launch is queued. */
    static GameState gameReadyForSubmarine() {
        GameSetup setup = new GameSetup(0L);
        setup.setDifficulty(1);
        assertTrue(setup.toggleOpponent(0));
        assertTrue(setup.toggleOpponent(1));
        GameState game = new GameState(setup);
        for (String group : new String[]{"rocket", "warhead", "bioload", "soldier"}) {
            for (int level = 2; level <= 4; level++) {
                rejectDiplomacy(game);
                research(game, group + level); resources(game); game.confirmTurn();
            }
        }
        rejectDiplomacy(game);
        research(game, "sub"); resources(game); game.confirmTurn();
        rejectDiplomacy(game);
        produce(game, "special"); resources(game); game.confirmTurn();
        rejectDiplomacy(game);
        produce(game, "bioload"); resources(game); game.confirmTurn();
        rejectDiplomacy(game);
        game.selectAction(GameState.Action.PREPARED_ATTACK);
        assertTrue(game.configurePreparedCarrier("sub"));
        assertTrue(game.acceptSelectedAction());
        resources(game); game.confirmTurn();
        rejectDiplomacy(game);
        assertEquals(16, game.getTurn());
        assertEquals("sub", game.getHuman().getPreparedCarrierName());
        game.selectAction(GameState.Action.PREPARED_ATTACK);
        assertTrue(game.configurePreparedLaunch(1, 2, "bioload3"));
        assertTrue(game.acceptSelectedAction());
        resources(game);
        assertEquals(2, game.getQueuedActionCount());
        return game;
    }

    private static void rejectDiplomacy(GameState game) {
        while (game.getPendingHumanDiplomacyProposal() != null)
            assertTrue(game.respondToDiplomacyProposal(false));
    }

    private static void research(GameState game, String technology) {
        game.selectAction(GameState.Action.RESEARCH);
        assertTrue(game.selectResearchTechnology(technology));
        assertTrue(game.acceptSelectedAction());
    }

    private static void produce(GameState game, String category) {
        game.selectAction(GameState.Action.PRODUCTION);
        assertTrue(game.configureProduction(category, 100));
        assertTrue(game.acceptSelectedAction());
    }

    private static void resources(GameState game) {
        game.selectAction(GameState.Action.RESOURCES);
        assertTrue(game.acceptSelectedAction());
    }

    private static void advance(WorldDominationGame app) throws Exception {
        Method method = WorldDominationGame.class.getDeclaredMethod("fixedUpdate", float.class);
        method.setAccessible(true);
        method.invoke(app, 1f / 24f);
    }

    private static void invoke(WorldDominationGame app, String name) throws Exception {
        Method method = WorldDominationGame.class.getDeclaredMethod(name);
        method.setAccessible(true);
        method.invoke(app);
    }

    private static Field field(Class<?> owner, String name) throws Exception {
        Field field = owner.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }

    private static CityShrinkSequence canonicalCity(BattlefieldCityRenderer cities) {
        try {
            Object state = field(BattlefieldCityRenderer.class, "canonicalState").get(cities);
            CityShrinkSequence[] sequences = (CityShrinkSequence[])
                    field(state.getClass(), "citySequences").get(state);
            return sequences[CITY];
        } catch (Exception error) {
            throw new AssertionError("canonical city bundle", error);
        }
    }

    private static int canonicalCloudCount(BattlefieldCityRenderer cities) {
        try {
            Object clouds = field(BattlefieldCityRenderer.class,
                    "bioloadCloudRenderer").get(cities);
            Object state = field(clouds.getClass(), "canonicalState").get(clouds);
            Object[] fields = (Object[]) field(state.getClass(), "cityClouds").get(state);
            return fields[CITY] == null ? 0 : BioloadCloudAnimation.CLOUD_COUNT;
        } catch (Exception error) {
            throw new AssertionError("canonical cloud bundle", error);
        }
    }

    private static Row[] onePerTick(String file, int lastTick) throws Exception {
        Row[] rows = new Row[lastTick + 1];
        for (Row row : read(file)) rows[row.integer("tick")] = row;
        for (int tick = 0; tick <= lastTick; tick++) assertNotNull(file + " tick " + tick, rows[tick]);
        return rows;
    }

    private static Row[] namedUnit(String file, int lastTick, String unitName)
            throws Exception {
        Row[] rows = new Row[lastTick + 1];
        for (Row row : read(file)) {
            if (unitName.equals(row.text("unitName"))) rows[row.integer("tick")] = row;
        }
        return rows;
    }

    @SuppressWarnings("unchecked")
    private static List<Row>[] rowsByTick(String file, int lastTick) throws Exception {
        List<Row>[] result = new List[lastTick + 1];
        for (int tick = 0; tick <= lastTick; tick++) result[tick] = new ArrayList<>();
        for (Row row : read(file)) result[row.integer("tick")].add(row);
        return result;
    }

    private static List<Row> read(String file) throws Exception {
        List<Row> rows = new ArrayList<>();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                InstrumentationRegistry.getInstrumentation().getContext().getAssets().open(file),
                StandardCharsets.UTF_8))) {
            String headerLine = reader.readLine();
            assertNotNull(file + " header", headerLine);
            List<String> headers = parseCsv(headerLine);
            String line;
            while ((line = reader.readLine()) != null) {
                List<String> values = parseCsv(line);
                assertEquals(file + " CSV columns", headers.size(), values.size());
                Map<String, String> cells = new HashMap<>();
                for (int index = 0; index < headers.size(); index++)
                    cells.put(headers.get(index), values.get(index));
                rows.add(new Row(cells));
            }
        }
        return rows;
    }

    /** RFC 4180 field quoting, including escaped quotes in fixture JSON columns. */
    private static List<String> parseCsv(String line) {
        List<String> fields = new ArrayList<>();
        StringBuilder field = new StringBuilder();
        boolean quoted = false;
        for (int index = 0; index < line.length(); index++) {
            char ch = line.charAt(index);
            if (ch == '"') {
                if (quoted && index + 1 < line.length() && line.charAt(index + 1) == '"') {
                    field.append('"'); index++;
                } else quoted = !quoted;
            } else if (ch == ',' && !quoted) {
                fields.add(field.toString()); field.setLength(0);
            } else field.append(ch);
        }
        fields.add(field.toString());
        assertFalse("unterminated quoted CSV field", quoted);
        return fields;
    }

    private static final class Row {
        private final Map<String, String> values;
        Row(Map<String, String> values) { this.values = values; }
        String text(String key) { return values.get(key); }
        boolean has(String key) { return values.containsKey(key) && !values.get(key).isEmpty(); }
        boolean bool(String key) { return "True".equals(text(key)); }
        int integer(String key) { return (int) Double.parseDouble(text(key)); }
        double number(String key) { return Double.parseDouble(text(key)); }
    }
}
