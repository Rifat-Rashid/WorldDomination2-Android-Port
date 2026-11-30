package com.example.worlddomination.game.rendering;

import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;

import org.junit.Test;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.zip.GZIPInputStream;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public final class FlashAnimationTimelineTest {
    @Test
    public void reconstructsFlashMoveAndRemovalTagsAcrossFrames() {
        JsonValue symbol = new JsonReader().parse("{\"id\":7,\"linkage\":\"fixture\","
                + "\"timeline\":{\"frames\":["
                + "[{\"depth\":1,\"values\":{\"character_id\":41,"
                + "\"matrix\":{\"a\":1,\"b\":0,\"c\":0,\"d\":1,"
                + "\"tx\":12,\"ty\":18}},\"move\":false,\"remove\":false}],"
                + "[{\"depth\":1,\"values\":{\"character_id\":42},"
                + "\"move\":true,\"remove\":false}],[],"
                + "[{\"depth\":1,\"values\":{},\"move\":false,\"remove\":true}]]}}");

        FlashAnimationTimeline timeline = FlashAnimationTimeline.fromSymbol(symbol, 24f);

        assertEquals(4, timeline.getFrameCount());
        assertEquals(41, timeline.getFrame(0).shapeId);
        assertEquals(42, timeline.getFrame(1).shapeId);
        assertEquals(42, timeline.getFrame(2).shapeId);
        assertEquals(12f, timeline.getFrame(1).tx, 0f);
        assertEquals(18f, timeline.getFrame(2).ty, 0f);
        assertNull(timeline.getFrame(3));
        assertEquals(4f / 24f, timeline.getDurationSeconds(), 0.0001f);
    }

    @Test
    public void preservesMultipleDisplayListDepthsAndTheirIndependentTransforms() {
        JsonValue symbol = new JsonReader().parse("{\"id\":8,\"linkage\":\"layered\","
                + "\"timeline\":{\"frames\":["
                + "[{\"depth\":1,\"values\":{\"character_id\":41,"
                + "\"matrix\":{\"a\":1,\"b\":0,\"c\":0,\"d\":1,"
                + "\"tx\":12,\"ty\":18}},\"remove\":false},"
                + "{\"depth\":2,\"values\":{\"character_id\":42,"
                + "\"matrix\":{\"a\":2,\"b\":0,\"c\":0,\"d\":2,"
                + "\"tx\":-4,\"ty\":6}},\"remove\":false}],"
                + "[{\"depth\":2,\"remove\":true}],[]]}}");

        FlashAnimationTimeline timeline = FlashAnimationTimeline.fromSymbol(symbol, 24f);

        assertEquals(2, timeline.getFrame(0).layers.length);
        assertEquals(41, timeline.getFrame(0).layers[0].shapeId);
        assertEquals(42, timeline.getFrame(0).layers[1].shapeId);
        assertEquals(12f, timeline.getFrame(0).layers[0].tx, 0f);
        assertEquals(18f, timeline.getFrame(0).layers[0].ty, 0f);
        assertEquals(-4f, timeline.getFrame(0).layers[1].tx, 0f);
        assertEquals(6f, timeline.getFrame(0).layers[1].ty, 0f);
        assertEquals(1, timeline.getFrame(1).layers.length);
        assertEquals(41, timeline.getFrame(1).layers[0].shapeId);
        assertEquals(1, timeline.getFrame(2).layers.length);
    }

    @Test
    public void packagedStrikeAndInterceptionSymbolsMatchSourceTimelines() throws IOException {
        JsonValue scene = loadSourceScene();
        assertEquals(24f, scene.getFloat("fps"), 0f);

        Map<String, Integer> expectedFrameCounts = new LinkedHashMap<>();
        expectedFrameCounts.put("explosion_warhead_1", 59);
        expectedFrameCounts.put("explosion_warhead_2", 52);
        expectedFrameCounts.put("explosion_warhead_3", 60);
        expectedFrameCounts.put("explosion_warhead_4", 93);
        expectedFrameCounts.put("explosion_bioload_1", 61);
        expectedFrameCounts.put("explosion_bioload_2", 61);
        expectedFrameCounts.put("explosion_bioload_3", 61);
        expectedFrameCounts.put("explosion_bioload_4", 87);
        expectedFrameCounts.put("explosion002", 51);
        expectedFrameCounts.put("explosion003", 22);
        expectedFrameCounts.put("explosion001", 21);
        expectedFrameCounts.put("chinook", 37);
        expectedFrameCounts.put("chinook_shadow", 1);
        expectedFrameCounts.put("tankBase", 18);
        expectedFrameCounts.put("tank_noshade", 18);
        expectedFrameCounts.put("tankNoShade_shadow", 1);
        expectedFrameCounts.put("tankTop_blue", 37);
        expectedFrameCounts.put("tankTop_red", 37);
        expectedFrameCounts.put("tankTop_orange", 37);
        expectedFrameCounts.put("tankTop_yellow", 37);
        expectedFrameCounts.put("tankTop_green", 36);
        expectedFrameCounts.put("apache", 37);
        expectedFrameCounts.put("apache_tint", 37);
        expectedFrameCounts.put("apache_shadow", 1);
        expectedFrameCounts.put("marine", 432);
        expectedFrameCounts.put("soldier001_tint", 217);
        expectedFrameCounts.put("soldier001_shoot", 73);
        expectedFrameCounts.put("soldier001_shoot_tint", 73);
        expectedFrameCounts.put("suicide_bomber", 216);
        expectedFrameCounts.put("suicide_bomber_tint", 432);

        Map<Integer, String> sourceSymbolsById = new LinkedHashMap<>();
        JsonValue sourceSymbols = scene.get("symbols");
        for (JsonValue sourceSymbol = sourceSymbols.child; sourceSymbol != null;
             sourceSymbol = sourceSymbol.next) {
            sourceSymbolsById.put(sourceSymbol.getInt("id"),
                    sourceSymbol.getString("linkage", ""));
        }

        for (Map.Entry<String, Integer> expected : expectedFrameCounts.entrySet()) {
            JsonValue symbol = findSymbol(scene, expected.getKey());
            assertNotNull("Missing source timeline " + expected.getKey(), symbol);
            FlashAnimationTimeline timeline = FlashAnimationTimeline.fromSymbol(symbol, 24f);
            assertEquals(expected.getKey(), expected.getValue().intValue(),
                    timeline.getFrameCount());
            assertEquals(expected.getValue() / 24f,
                    timeline.getDurationSeconds(), 0.0001f);

            int visibleFrames = 0;
            for (int i = 0; i < timeline.getFrameCount(); i++) {
                FlashAnimationTimeline.Frame frame = timeline.getFrame(i);
                if (frame == null) {
                    continue;
                }
                visibleFrames++;
                for (FlashAnimationTimeline.Layer layer : frame.layers) {
                    float determinant = layer.a * layer.d - layer.b * layer.c;
                    assertTrue("Unexpected singular source frame in " + expected.getKey(),
                            Math.abs(determinant) > 0.0001f);
                    assertEquals("Source artwork uses rotation and reflection transforms only: "
                                    + expected.getKey(),
                            0f, layer.a * layer.c + layer.b * layer.d, 0.01f);
                    if (!Files.isRegularFile(shapeAsset(layer.shapeId))) {
                        String nestedLinkage = sourceSymbolsById.get(layer.shapeId);
                        assertNotNull("Missing original shape or nested symbol "
                                + layer.shapeId, nestedLinkage);
                        if (!nestedLinkage.isEmpty()) {
                            assertTrue("Nested movie clip is not loaded: " + nestedLinkage,
                                    expectedFrameCounts.containsKey(nestedLinkage));
                        }
                    }
                }
            }
            assertTrue("Source animation has no visible frames: " + expected.getKey(),
                    visibleFrames > 0);
        }
        FlashAnimationTimeline chinook = FlashAnimationTimeline.fromSymbol(
                findSymbol(scene, "chinook"), 24f);
        int maximumLayerCount = 0;
        for (int i = 0; i < chinook.getFrameCount(); i++) {
            FlashAnimationTimeline.Frame frame = chinook.getFrame(i);
            if (frame != null) {
                maximumLayerCount = Math.max(maximumLayerCount, frame.layers.length);
            }
        }
        assertEquals("The original Chinook uses two simultaneous artwork layers", 2,
                maximumLayerCount);
    }

    @Test
    public void rocketAndTrailUseThePackagedFlashTimelinesAndNestedSourceArtwork()
            throws IOException {
        JsonValue scene = loadSourceScene();
        FlashAnimationTimeline rocket = FlashAnimationTimeline.fromSymbol(
                findSymbol(scene, "rocket"), scene.getFloat("fps"));
        FlashAnimationTimeline trail = FlashAnimationTimeline.fromSymbol(
                findSymbol(scene, "trail"), scene.getFloat("fps"));
        assertEquals(3, rocket.getFrameCount());
        assertEquals(1, trail.getFrameCount());
        assertTrue("Rocket body art is part of the original source symbol",
                containsShape(rocket, 792));
        assertTrue(Files.isRegularFile(shapeAsset(792)));

        JsonValue smokeSymbol = findSymbolById(scene, 4937);
        assertNotNull(smokeSymbol);
        assertTrue(containsShape(FlashAnimationTimeline.fromSymbol(
                smokeSymbol, scene.getFloat("fps")), 4936));
        assertTrue("The trail uses its original Flash smoke puff artwork",
                Files.isRegularFile(shapeAsset(4936)));
    }

    @Test
    public void carrierAircraftUsesItsPackaged24FrameFlashTimelineAndShapes()
            throws IOException {
        JsonValue scene = loadSourceScene();
        FlashAnimationTimeline carrierPlane = FlashAnimationTimeline.fromSymbol(
                findSymbol(scene, "ship_plane"), scene.getFloat("fps"));
        JsonValue takeoffSound = scene.get("sound_metadata").get("76");

        assertEquals(24, carrierPlane.getFrameCount());
        assertEquals("ship_plane", carrierPlane.linkage);
        assertNotNull("Missing original carrier takeoff sound metadata", takeoffSound);
        assertEquals("Carrier takeoff sound timing is rounded to source ticks", 37,
                Math.round(takeoffSound.getFloat("sample_count")
                        / takeoffSound.getFloat("rate") * scene.getFloat("fps")));
        for (int frameIndex = 0; frameIndex < carrierPlane.getFrameCount(); frameIndex++) {
            FlashAnimationTimeline.Frame frame = carrierPlane.getFrame(frameIndex);
            assertNotNull("Missing carrier aircraft frame " + frameIndex, frame);
            assertTrue("Carrier aircraft frame must contain original source artwork",
                    frame.layers.length > 0);
            for (FlashAnimationTimeline.Layer layer : frame.layers) {
                assertTrue("Missing source aircraft shape " + layer.shapeId,
                        Files.isRegularFile(shapeAsset(layer.shapeId)));
            }
        }
    }

    @Test
    public void satelliteFlashLabelsSelectTheFiveOriginalReligionFrames() throws IOException {
        JsonValue scene = loadSourceScene();
        FlashAnimationTimeline satellite = FlashAnimationTimeline.fromSymbol(
                findSymbol(scene, "satellite"), scene.getFloat("fps"));

        assertEquals(25, satellite.getFrameCount());
        assertEquals(1, satellite.getFrameNumberForLabel("mus"));
        assertEquals(5, satellite.getFrameNumberForLabel("jew"));
        assertEquals(10, satellite.getFrameNumberForLabel("com"));
        assertEquals(15, satellite.getFrameNumberForLabel("chr"));
        assertEquals(20, satellite.getFrameNumberForLabel("bhu"));
        assertNull(satellite.getFrameByLabel("unknown"));
        for (String religion : new String[]{"mus", "jew", "com", "chr", "bhu"}) {
            assertNotNull("Missing source satellite frame for " + religion,
                    satellite.getFrameByLabel(religion));
        }
        assertTrue("Satellite body is original source artwork",
                Files.isRegularFile(shapeAsset(2430)));
    }

    @Test
    public void satelliteReligionClipsLoadTheirAnimatedBodyAndLaserAnchorFrames()
            throws IOException {
        JsonValue scene = loadSourceScene();
        FlashAnimationTimeline satellite = FlashAnimationTimeline.fromSymbol(
                findSymbol(scene, "satellite"), scene.getFloat("fps"));
        int[] nestedSymbolIds = {2494, 2557, 2620, 2683, 2746};
        int[] expectedFrameCounts = {32, 32, 33, 32, 33};
        String[] religions = {"mus", "jew", "com", "chr", "bhu"};

        for (int index = 0; index < religions.length; index++) {
            FlashAnimationTimeline.Frame religionFrame =
                    satellite.getFrameByLabel(religions[index]);
            assertNotNull(religionFrame);
            assertEquals(2430, religionFrame.layers[0].shapeId);
            assertEquals(nestedSymbolIds[index], religionFrame.layers[1].shapeId);

            FlashAnimationTimeline nested = FlashAnimationTimeline.fromSymbol(
                    findSymbolById(scene, nestedSymbolIds[index]), scene.getFloat("fps"));
            assertEquals(expectedFrameCounts[index], nested.getFrameCount());
            FlashAnimationTimeline.Layer firstMarker = null;
            FlashAnimationTimeline.Layer lastMarker = null;
            for (int frameIndex = 0; frameIndex < nested.getFrameCount(); frameIndex++) {
                FlashAnimationTimeline.Frame frame = nested.getFrame(frameIndex);
                assertNotNull("Missing nested satellite frame " + frameIndex, frame);
                assertTrue("Missing original satellite body frame " + frame.layers[0].shapeId,
                        Files.isRegularFile(shapeAsset(frame.layers[0].shapeId)));
                FlashAnimationTimeline.Layer marker = findLayer(frame, "laserStartMC");
                assertNotNull("Missing animated laser anchor in frame " + frameIndex, marker);
                assertEquals("The source laser marker is invisible art", 0f,
                        marker.alpha, 0f);
                if (frameIndex == 0) {
                    firstMarker = marker;
                }
                if (frameIndex == nested.getFrameCount() - 1) {
                    lastMarker = marker;
                }
            }
            assertNotNull(firstMarker);
            assertNotNull(lastMarker);
            assertTrue("Laser anchor follows the satellite animation",
                    firstMarker.tx != lastMarker.tx || firstMarker.ty != lastMarker.ty);
        }
    }

    @Test
    public void setupPortraitTimelineContainsEverySelectableOriginalLeaderPortrait()
            throws IOException {
        JsonValue scene = loadSourceScene();
        FlashAnimationTimeline faces = FlashAnimationTimeline.fromSymbol(
                findSymbolById(scene, 3191), scene.getFloat("fps"));

        assertEquals(26, faces.getFrameCount());
        for (int frameIndex = 0; frameIndex < 19; frameIndex++) {
            FlashAnimationTimeline.Frame frame = faces.getFrame(frameIndex);
            assertNotNull("Missing original leader portrait frame " + frameIndex, frame);
            for (FlashAnimationTimeline.Layer layer : frame.layers) {
                assertTrue("Missing original leader portrait shape " + layer.shapeId,
                        Files.isRegularFile(shapeAsset(layer.shapeId)));
            }
        }
    }

    @Test
    public void antiAirTrackingTimelineContainsOriginalDirectionalTurretArtwork()
            throws IOException {
        JsonValue scene = loadSourceScene();
        FlashAnimationTimeline antiAirBuildings = FlashAnimationTimeline.fromSymbol(
                findSymbol(scene, "buildings_antiAir"), scene.getFloat("fps"));
        int[] expectedReligionSymbols = {5107, 5072, 4349, 5035, 4998};

        assertEquals(expectedReligionSymbols.length, antiAirBuildings.getFrameCount());
        for (int frameIndex = 0; frameIndex < expectedReligionSymbols.length; frameIndex++) {
            FlashAnimationTimeline.Frame frame = antiAirBuildings.getFrame(frameIndex);
            assertNotNull("Missing anti-air religion wrapper frame " + frameIndex, frame);
            assertEquals(expectedReligionSymbols[frameIndex], frame.layers[0].shapeId);

            JsonValue religionSymbol = findSymbolById(scene, expectedReligionSymbols[frameIndex]);
            FlashAnimationTimeline religion = FlashAnimationTimeline.fromSymbol(
                    religionSymbol, scene.getFloat("fps"));
            assertTrue("The turret must cover 18 source directions",
                    religion.getFrameCount() >= 36);
            for (int direction = 0; direction < 18; direction++) {
                FlashAnimationTimeline.Frame directionFrame = religion.getFrame(direction * 2);
                assertNotNull("Missing turret direction " + direction, directionFrame);
                assertTrue(directionFrame.layers.length > 0);
                for (FlashAnimationTimeline.Layer layer : directionFrame.layers) {
                    assertTrue("Missing original Flash anti-air shape " + layer.shapeId,
                            Files.isRegularFile(shapeAsset(layer.shapeId)));
                }
            }
        }
    }

    @Test
    public void antiRocketFireSoundRunsForThirtyTwoSourceTicks() throws IOException {
        JsonValue scene = loadSourceScene();
        JsonValue rocketFire = scene.get("sound_metadata").get("90");
        double sourceTicks = rocketFire.getDouble("sample_count")
                / rocketFire.getDouble("rate") * scene.getDouble("fps");

        assertEquals(32, (int) Math.ceil(sourceTicks));
    }

    @Test
    public void smokePuffFlashShapeIsPackagedAsVectorArtForNativeRasterization()
            throws IOException {
        String smokeSvg = loadShapeSvg(4936);
        assertFalse(smokeSvg.contains("data:image/webp;base64,"));
        assertTrue("Smoke puff keeps its source SVG path", smokeSvg.contains("<path "));
        assertTrue("Smoke puff keeps its source radial gradient",
                smokeSvg.contains("<radialGradient"));
    }

    @Test
    public void sequencesHonorSourceTickDelaysAndFinishAfterTheLastFrame() {
        JsonValue symbol = new JsonReader().parse("{\"id\":1,\"linkage\":\"two_frames\","
                + "\"timeline\":{\"frames\":["
                + "[{\"depth\":1,\"values\":{\"character_id\":9},"
                + "\"move\":false,\"remove\":false}],[]]}}");
        FlashAnimationTimeline timeline = FlashAnimationTimeline.fromSymbol(symbol, 24f);
        BattleAnimationSequence sequence = new BattleAnimationSequence(timeline, 2, 3, 2, null);

        assertFalse(sequence.tick());
        assertNull(sequence.getCurrentFrame());
        assertFalse(sequence.tick());
        assertTrue(sequence.tick());
        assertEquals(9, sequence.getCurrentFrame().shapeId);
        assertFalse(sequence.tick());
        assertEquals(9, sequence.getCurrentFrame().shapeId);
        assertFalse(sequence.tick());
        assertTrue(sequence.isFinished());
        assertNull(sequence.getCurrentFrame());
    }

    @Test
    public void satelliteImpactStopsOnAuthoredFrameUntilItsOwnerIsDetached() throws IOException {
        FlashAnimationTimeline timeline = FlashAnimationTimeline.fromSymbol(
                findSymbol(loadSourceScene(), "explosion_warhead_4"), 24f);
        FlashSatelliteAnimation satellite = new FlashSatelliteAnimation(
                FlashBattleRoutes.createSatelliteStrike(0, 1, 3, 1, "mus"), 0);
        BattleAnimationSequence impact = BattleAnimationSequence.satelliteImpact(timeline, satellite);
        assertTrue(impact.isStarted());
        assertEquals(251.25f, impact.sourceX, 0f);
        for (int frame = 1; frame < 10; frame++) {
            assertNull(impact.getCurrentFrame());
            impact.tick();
        }
        assertEquals(1581, impact.getCurrentFrame().shapeId);
        for (int frame = 11; frame <= 150; frame++) {
            impact.tick();
            if (frame >= 91) assertEquals(1661, impact.getCurrentFrame().shapeId);
        }
        satellite.detach();
        impact.tick();
        assertTrue(impact.isFinished());
        assertNull(impact.getCurrentFrame());
    }

    @Test
    public void diplomacyCoverageShapesRemainMasksAtEverySourceStyle() throws IOException {
        FlashAnimationTimeline timeline = FlashAnimationTimeline.fromSymbol(
                findSymbolById(loadSourceScene(), 5171), 24f);
        int[] coverage = {5158, 5162, 5165, 5168, 5170};
        for (int frame = 0; frame < coverage.length; frame++) {
            FlashAnimationTimeline.Layer[] layers = timeline.getFrame(frame).layers;
            assertEquals(3, layers.length);
            assertEquals(1, layers[0].depth);
            assertEquals(0, layers[0].clipDepth);
            assertEquals(coverage[frame], layers[1].shapeId);
            assertEquals(2, layers[1].depth);
            assertEquals(5, layers[1].clipDepth);
            assertEquals(3, layers[2].depth);
            assertEquals(5159, layers[2].shapeId);
        }
    }

    @Test
    public void newNonMovePlacementResetsPriorMaskTransformNameAndAlpha() {
        JsonValue symbol = new JsonReader().parse("{id:7,linkage:fixture,timeline:{frames:["
                + "[{depth:2,values:{character_id:41,clip_depth:5,name:mask,"
                + "matrix:{tx:12,ty:18},color:{mult:[1,1,1,0.5]}}}],"
                + "[{depth:2,move:false,values:{character_id:42}}]]}}");
        FlashAnimationTimeline timeline = FlashAnimationTimeline.fromSymbol(symbol, 24f);
        FlashAnimationTimeline.Layer replacement = timeline.getFrame(1).layers[0];
        assertEquals(0, replacement.clipDepth);
        assertEquals(0f, replacement.tx, 0f);
        assertEquals(0f, replacement.ty, 0f);
        assertEquals("", replacement.name);
        assertEquals(1f, replacement.alpha, 0f);
        assertEquals(5, timeline.getFrame(0).layers[0].clipDepth);
    }

    @Test
    public void sourceAlphaAdditionIsInByteUnitsAndClampedAfterConversion() {
        JsonValue symbol = new JsonReader().parse("{id:7,linkage:fixture,timeline:{frames:["
                + "[{depth:1,values:{character_id:41,color:{mult:[1,1,1,0.5],"
                + "add:[0,0,0,-64]}}}],"
                + "[{depth:1,move:true,values:{color:{mult:[1,1,1,0],add:[0,0,0,128]}}}]]}}");
        FlashAnimationTimeline timeline = FlashAnimationTimeline.fromSymbol(symbol, 24f);
        assertEquals(0.5f - 64f / 255f, timeline.getFrame(0).layers[0].alpha, 0.00001f);
        assertEquals(128f / 255f, timeline.getFrame(1).layers[0].alpha, 0.00001f);
    }

    private static JsonValue loadSourceScene() throws IOException {
        Path asset = projectAsset("original/runtime/scene.json.gz");
        try (InputStream file = Files.newInputStream(asset);
             InputStream gzip = new GZIPInputStream(file);
             InputStreamReader reader = new InputStreamReader(gzip, StandardCharsets.UTF_8)) {
            StringBuilder json = new StringBuilder();
            char[] buffer = new char[8192];
            int count;
            while ((count = reader.read(buffer)) != -1) {
                json.append(buffer, 0, count);
            }
            return new JsonReader().parse(json.toString());
        }
    }

    private static JsonValue findSymbol(JsonValue scene, String linkage) {
        JsonValue symbols = scene.get("symbols");
        for (JsonValue symbol = symbols.child; symbol != null; symbol = symbol.next) {
            if (linkage.equals(symbol.getString("linkage", ""))) {
                return symbol;
            }
        }
        return null;
    }

    private static JsonValue findSymbolById(JsonValue scene, int id) {
        JsonValue symbols = scene.get("symbols");
        for (JsonValue symbol = symbols.child; symbol != null; symbol = symbol.next) {
            if (symbol.getInt("id") == id) {
                return symbol;
            }
        }
        return null;
    }

    private static boolean containsShape(FlashAnimationTimeline timeline, int shapeId) {
        for (int frameIndex = 0; frameIndex < timeline.getFrameCount(); frameIndex++) {
            FlashAnimationTimeline.Frame frame = timeline.getFrame(frameIndex);
            if (frame != null) {
                for (FlashAnimationTimeline.Layer layer : frame.layers) {
                    if (layer.shapeId == shapeId) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private static FlashAnimationTimeline.Layer findLayer(
            FlashAnimationTimeline.Frame frame, String name) {
        for (FlashAnimationTimeline.Layer layer : frame.layers) {
            if (name.equals(layer.name)) {
                return layer;
            }
        }
        return null;
    }

    private static Path shapeAsset(int shapeId) {
        return projectAsset("original/runtime/shapes/" + shapeId + ".svgz");
    }

    private static String loadShapeSvg(int shapeId) throws IOException {
        try (InputStream file = Files.newInputStream(shapeAsset(shapeId));
             InputStream gzip = new GZIPInputStream(file);
             InputStreamReader reader = new InputStreamReader(gzip, StandardCharsets.UTF_8)) {
            StringBuilder svg = new StringBuilder();
            char[] buffer = new char[4096];
            int count;
            while ((count = reader.read(buffer)) != -1) {
                svg.append(buffer, 0, count);
            }
            return svg.toString();
        }
    }

    private static Path projectAsset(String relative) {
        Path modulePath = Paths.get("app", "src", "main", "assets", relative);
        if (Files.isRegularFile(modulePath)) {
            return modulePath;
        }
        return Paths.get("src", "main", "assets", relative);
    }
}
