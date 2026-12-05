package com.example.worlddomination.game.assets;

import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;
import com.example.worlddomination.game.rendering.FlashAnimationTimeline;
import com.example.worlddomination.game.simulation.GameSetup;

import org.junit.Test;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.zip.GZIPInputStream;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

public final class OriginalFlashAnimationAssetsTest {
    @Test
    public void rivalContaminationBadgeKeepsTheOriginalSvgAndRegistration() throws Exception {
        int shape = OriginalFlashAnimationAssets.RIVAL_CONTAMINATION_BADGE_SHAPE_ID;
        assertEquals(3194, shape);
        Path path = Paths.get("src/main/assets/original/runtime/shapes/" + shape + ".svgz");
        byte[] svg;
        try (InputStream input = new GZIPInputStream(Files.newInputStream(path))) {
            svg = input.readAllBytes();
        }
        byte[] digest = java.security.MessageDigest.getInstance("SHA-256").digest(svg);
        StringBuilder hex = new StringBuilder();
        for (byte value : digest) hex.append(String.format("%02x", value & 255));
        assertEquals("43de9151411b5dcf4f70b355f3c17a2375026a121c6eb0bd982645a8ea27da61",
                hex.toString());
        float[] registration = new float[2];
        OriginalFlashAnimationAssets.parseRegistrationOrigin(
                new String(svg, StandardCharsets.UTF_8), registration);
        assertEquals(-17.95f, registration[0], .001f);
        assertEquals(-18f, registration[1], .001f);
    }

    @Test
    public void sourcePortraitInstructionCropRemainsInTheOriginalPanel() throws Exception {
        int shape = OriginalFlashAnimationAssets.PORTRAIT_INSTRUCTION_PANEL_SHAPE_ID;
        assertEquals(4456, shape);
        Path path = Paths.get("src/main/assets/original/runtime/shapes/" + shape + ".svgz");
        byte[] svg;
        try (InputStream input = new GZIPInputStream(Files.newInputStream(path))) {
            svg = input.readAllBytes();
        }
        byte[] digest = java.security.MessageDigest.getInstance("SHA-256").digest(svg);
        StringBuilder hex = new StringBuilder();
        for (byte value : digest) hex.append(String.format("%02x", value & 255));
        assertEquals("920234182e8b05d58e7b75984bc8bd08294ec74d6a454bda29f9e96c0c602420",
                hex.toString());
    }

    @Test
    public void rivalCeasefireBadgeUsesTheOriginalWhiteVector() throws Exception {
        int shapeId = OriginalFlashAnimationAssets.RIVAL_CEASEFIRE_BADGE_SHAPE_ID;
        assertEquals(3108, shapeId);
        Path path = Paths.get("src/main/assets/original/runtime/shapes/" + shapeId + ".svgz");
        byte[] svg;
        try (InputStream shape = new GZIPInputStream(Files.newInputStream(path))) {
            svg = shape.readAllBytes();
        }
        byte[] digest = java.security.MessageDigest.getInstance("SHA-256").digest(svg);
        StringBuilder hex = new StringBuilder();
        for (byte value : digest) hex.append(String.format("%02x", value & 255));
        assertEquals("b65c61704731106b6f083bf6ebaa8f210a40a4f8ceb2a6637ed0e4b487ddf03c",
                hex.toString());
        float[] registration = new float[2];
        OriginalFlashAnimationAssets.parseRegistrationOrigin(
                new String(svg, StandardCharsets.UTF_8), registration);
        assertEquals(.1f, registration[0], 0f);
        assertEquals(-.55f, registration[1], 0f);
    }

    @Test
    public void battlefieldFramePreservesTheSourceTransparentBitmap() throws Exception {
        Path path = Paths.get("src/main/assets/original/ui/battlefield-frame.png");
        byte[] bytes = Files.readAllBytes(path);
        byte[] digest = java.security.MessageDigest.getInstance("SHA-256").digest(bytes);
        StringBuilder hex = new StringBuilder();
        for (byte value : digest) hex.append(String.format("%02x", value & 255));
        assertEquals("f12203872b0981cf7cd3a90132ec673d4c7888dd893f6439b57b62457b534ae6",
                hex.toString());
        java.nio.ByteBuffer header = java.nio.ByteBuffer.wrap(bytes);
        assertEquals(413, header.getInt(16));
        assertEquals(304, header.getInt(20));
        assertEquals("Keep 8-bit channels", 8, bytes[24]);
        assertEquals("Keep RGBA rather than flattening the transparent frame", 6, bytes[25]);
    }

    @Test
    public void firstStageContainsEverySourcePortraitAndRemovalButNoMarkers()
            throws IOException {
        JsonValue scene = loadScene();
        FlashAnimationTimeline portraits = OriginalFlashAnimationAssets.loadTimelineBySymbolId(
                scene, OriginalFlashAnimationAssets.LEADER_PORTRAITS_SYMBOL_ID);
        Set<Integer> firstStage = OriginalFlashAnimationAssets.collectPortraitShapeIds(
                portraits, shape -> Files.isRegularFile(shapeAsset(shape)));
        assertEquals("Nineteen distinct source portraits plus the remove button", 20,
                firstStage.size());
        assertTrue(firstStage.contains(OriginalFlashAnimationAssets.SETUP_REMOVE_LEADER_SHAPE_ID));
        for (GameSetup.Leader leader : GameSetup.leaders()) {
            int expected = 3150 + leader.id * 2;
            assertEquals(expected, portraits.getFrame(leader.portraitFrame - 1).shapeId);
            assertTrue("First-stage portrait " + leader.name, firstStage.contains(expected));
        }
        for (int firstPage = 0; firstPage < 6; firstPage++) {
            GameSetup.Leader leader = GameSetup.leaders().get(firstPage);
            assertTrue("Initial carousel portrait " + leader.name,
                    firstStage.contains(portraits.getFrame(leader.portraitFrame - 1).shapeId));
        }
        Set<Integer> markers = Set.of(2218, 2221, 2224, 2227, 2230, 2233);
        for (int marker : markers) assertFalse("Marker belongs to stage two", firstStage.contains(marker));

        Set<Integer> combined = OriginalFlashAnimationAssets.collectSetupPortraitShapeIds(
                OriginalFlashAnimationAssets.loadTimelines(scene),
                shape -> Files.isRegularFile(shapeAsset(shape)));
        assertTrue(combined.containsAll(firstStage));
        combined.removeAll(firstStage);
        assertTrue("Stage two still has all city markers", combined.containsAll(markers));
        Set<Integer> battleCandidates = new java.util.LinkedHashSet<>(firstStage);
        battleCandidates.addAll(combined);
        battleCandidates.add(9999);
        assertEquals(Set.of(9999), OriginalFlashAnimationAssets.excludeAlreadyPackedShapes(
                battleCandidates, firstStage, combined));
    }

    @Test
    public void defeatedRivalsUseEveryAuthoredPortraitFrameAndPackagedShape() throws Exception {
        JsonValue source;
        try (InputStream fixture = getClass().getResourceAsStream("/source-defeated-portrait-frames.json")) {
            assertNotNull(fixture);
            source = new JsonReader().parse(fixture);
        }
        JsonValue scene = loadScene();
        FlashAnimationTimeline defeated = OriginalFlashAnimationAssets.loadTimelines(scene)
                .get(OriginalFlashAnimationAssets.DEFEATED_LEADER_PORTRAITS_TIMELINE);
        assertNotNull(defeated);
        assertEquals(19, source.get("frames").size);
        Set<Integer> packed = OriginalFlashAnimationAssets.collectPortraitShapeIds(
                defeated, shape -> Files.isRegularFile(shapeAsset(shape)));
        assertEquals("Nineteen defeated portraits plus the shared removal shape", 20, packed.size());
        java.security.MessageDigest sha = java.security.MessageDigest.getInstance("SHA-256");
        for (JsonValue observed : source.get("frames")) {
            int shape = observed.getInt("shape");
            int frame = observed.getInt("frame");
            assertEquals(shape, defeated.getFrame(frame - 1).shapeId);
            assertTrue(packed.contains(shape));
            try (InputStream original = new GZIPInputStream(Files.newInputStream(shapeAsset(shape)))) {
                byte[] digest = sha.digest(original.readAllBytes());
                StringBuilder hex = new StringBuilder();
                for (byte value : digest) hex.append(String.format("%02x", value & 255));
                assertEquals("Original Flash shape " + shape, observed.getString("sha256"), hex.toString());
            }
        }
    }

    @Test
    public void rivalMeterAndCountryStripsUseOriginalSourceShapes() throws Exception {
        JsonValue source;
        try (InputStream fixture = getClass().getResourceAsStream("/source-rival-status-seed1.json")) {
            assertNotNull(fixture);
            source = new JsonReader().parse(fixture);
        }
        String[] colors = {"blue", "red", "orange", "yellow", "green"};
        for (int i = 0; i < colors.length; i++) {
            JsonValue strip = source.get("strips").get(colors[i]);
            int shape = OriginalFlashAnimationAssets.rivalStripShapeId(i + 1);
            assertEquals(strip.getInt("shape"), shape);
            assertSvgHash(shape, strip.getString("sha256"));
        }
        assertSvgHash(OriginalFlashAnimationAssets.RIVAL_REGARD_MASK, source.getString("maskSha256"));
        assertEquals(0, OriginalFlashAnimationAssets.rivalStripShapeId(0));
    }

    private static void assertSvgHash(int shape, String expected) throws Exception {
        try (InputStream svg = new GZIPInputStream(Files.newInputStream(shapeAsset(shape)))) {
            byte[] digest = java.security.MessageDigest.getInstance("SHA-256").digest(svg.readAllBytes());
            StringBuilder hex = new StringBuilder();
            for (byte value : digest) hex.append(String.format("%02x", value & 255));
            assertEquals("Original SVG " + shape, expected, hex.toString());
        }
    }

    @Test
    public void firstStageRejectsAnyMissingSelectablePortrait() throws IOException {
        FlashAnimationTimeline portraits = OriginalFlashAnimationAssets.loadTimelineBySymbolId(
                loadScene(), OriginalFlashAnimationAssets.LEADER_PORTRAITS_SYMBOL_ID);
        try {
            OriginalFlashAnimationAssets.collectPortraitShapeIds(portraits,
                    shape -> shape != 3150 && Files.isRegularFile(shapeAsset(shape)));
            fail("Missing first selectable portrait must fail before publication");
        } catch (IllegalStateException expected) {
            assertTrue(expected.getMessage().contains("nineteen"));
        }
    }

    @Test
    public void apacheShadowResolvesItsBodyChildAndAuthoredColorTransform() throws IOException {
        JsonValue scene = loadScene();
        Map<String, FlashAnimationTimeline> roots =
                OriginalFlashAnimationAssets.loadTimelines(scene);
        FlashAnimationTimeline shadow = roots.get("apache_shadow");
        assertNotNull(shadow);
        assertEquals(1, shadow.getFrameCount());
        FlashAnimationTimeline.Layer placement = shadow.getFrame(0).layers[0];
        assertEquals(787, placement.shapeId);
        assertEquals(-1f, placement.colorTransform.redMultiplier, 0f);
        assertEquals(-1f, placement.colorTransform.redAdd, 0f);
        assertEquals(0.44921875f, placement.colorTransform.alphaMultiplier, 0f);
        Map<Integer, FlashAnimationTimeline> children =
                OriginalFlashAnimationAssets.loadNestedTimelines(scene, shadow);
        FlashAnimationTimeline body = children.get(787);
        assertNotNull(body);
        assertEquals(roots.get("apache").getFrameCount(), body.getFrameCount());
        assertEquals(728, body.getFrame(6).shapeId);
        assertTrue(Files.isRegularFile(shapeAsset(728)));
    }

    @Test
    public void setupRemovalButtonRetainsEmptyAndVisibleSourceFramesAndEarlyArtwork()
            throws IOException {
        JsonValue scene = loadScene();
        FlashAnimationTimeline remove = OriginalFlashAnimationAssets.loadTimelineBySymbolId(scene, 5826);
        assertEquals("Unoccupied source slots have no removal artwork", null, remove.getFrame(0));
        assertEquals(5825, remove.getFrame(1).shapeId);
        Set<Integer> early = OriginalFlashAnimationAssets.collectSetupPortraitShapeIds(
                OriginalFlashAnimationAssets.loadTimelines(scene),
                shape -> Files.isRegularFile(shapeAsset(shape)));
        assertTrue("Removal art must be available with the setup portraits", early.contains(5825));
        assertTrue(Files.isRegularFile(shapeAsset(5825)));
    }

    @Test
    public void sourceCityOrderClipsAreOneFrameAndTheirShapesArePackaged() throws IOException {
        Map<String, FlashAnimationTimeline> timelines =
                OriginalFlashAnimationAssets.loadTimelines(loadScene());
        String[] linkages = {"map_icon_crosshair", "map_icon_rocket",
                "map_icon_propaganda", "map_icon_plane", "map_icon_special",
                "map_icon_soldier"};
        int[] shapes = {2218, 2221, 2224, 2227, 2230, 2233};
        for (int i = 0; i < linkages.length; i++) {
            FlashAnimationTimeline timeline = timelines.get(linkages[i]);
            assertNotNull(linkages[i], timeline);
            assertEquals(linkages[i], 1, timeline.getFrameCount());
            assertEquals(linkages[i], shapes[i], timeline.getFrame(0).shapeId);
            assertEquals(1f, timeline.getFrame(0).a, 0f);
            assertEquals(1f, timeline.getFrame(0).d, 0f);
            assertEquals(0f, timeline.getFrame(0).b, 0f);
            assertEquals(0f, timeline.getFrame(0).c, 0f);
            assertEquals(0f, timeline.getFrame(0).tx, 0f);
            assertEquals(0f, timeline.getFrame(0).ty, 0f);
            assertTrue(linkages[i], Files.isRegularFile(shapeAsset(shapes[i])));
        }
    }

    @Test
    public void cityOrderMarkerShapesUseEarlyAtlasWithoutDuplicateBattlePacking()
            throws IOException {
        Map<String, FlashAnimationTimeline> timelines =
                OriginalFlashAnimationAssets.loadTimelines(loadScene());
        Set<Integer> early = OriginalFlashAnimationAssets.collectSetupPortraitShapeIds(
                timelines, shape -> Files.isRegularFile(shapeAsset(shape)));
        Set<Integer> markers = Set.of(2218, 2221, 2224, 2227, 2230, 2233);
        assertTrue("All six source marker shapes must be cached early",
                early.containsAll(markers));
        Set<Integer> battleCandidates = new java.util.LinkedHashSet<>(markers);
        battleCandidates.add(9999);
        assertEquals(Set.of(9999), OriginalFlashAnimationAssets.excludeAlreadyPackedShapes(
                battleCandidates, early, Collections.emptySet()));
    }

    @Test
    public void packagedSceneCollectorsPreserveOrderedIdsWithCachedExistenceChecks()
            throws IOException {
        JsonValue scene = loadScene();
        Map<String, FlashAnimationTimeline> timelines =
                OriginalFlashAnimationAssets.loadTimelines(scene);
        Map<Integer, FlashAnimationTimeline> children =
                OriginalFlashAnimationAssets.loadNestedTimelines(scene, timelines.get("flag_pole"));
        Map<Integer, Integer> uncachedCalls = new LinkedHashMap<>();
        java.util.function.IntPredicate uncached = id -> {
            uncachedCalls.merge(id, 1, Integer::sum);
            return Files.isRegularFile(shapeAsset(id));
        };
        Map<Integer, Integer> cachedCalls = new LinkedHashMap<>();
        CachedAssetPredicate cached = new CachedAssetPredicate(id -> {
            cachedCalls.merge(id, 1, Integer::sum);
            return Files.isRegularFile(shapeAsset(id));
        });
        for (int pass = 0; pass < 2; pass++) {
            Set<Integer> expected = OriginalFlashAnimationAssets.collectShapeIds(
                    timelines, children, uncached);
            Set<Integer> actual = OriginalFlashAnimationAssets.collectShapeIds(
                    timelines, children, cached);
            assertEquals(new java.util.ArrayList<>(expected), new java.util.ArrayList<>(actual));
        }
        assertEquals(uncachedCalls.keySet(), cachedCalls.keySet());
        assertTrue("Expected repeated scene references",
                uncachedCalls.values().stream().anyMatch(count -> count > 2));
        assertTrue("Expected packaged shapes",
                cachedCalls.keySet().stream().anyMatch(id -> Files.isRegularFile(shapeAsset(id))));
        assertTrue("Expected missing shape candidates, including nested clips",
                cachedCalls.keySet().stream().anyMatch(id -> !Files.isRegularFile(shapeAsset(id))));
        for (Map.Entry<Integer, Integer> entry : cachedCalls.entrySet()) {
            assertEquals("Each present or missing ID should be probed once: " + entry.getKey(),
                    Integer.valueOf(1), entry.getValue());
        }
    }

    @Test
    public void flagPoleFamilyUsesEarlyAtlasWithoutDuplicateBattlePacking()
            throws IOException {
        JsonValue scene = loadScene();
        Map<String, FlashAnimationTimeline> timelines =
                OriginalFlashAnimationAssets.loadTimelines(scene);
        Map<Integer, FlashAnimationTimeline> flagChildren =
                OriginalFlashAnimationAssets.loadNestedTimelines(scene,
                        timelines.get("flag_pole"));
        assertEquals("Source flag cloth and tint clips", Set.of(4888, 4925),
                flagChildren.keySet());
        Set<Integer> flagShapes = OriginalFlashAnimationAssets.collectFlagFamilyShapeIds(
                timelines, flagChildren, shape -> Files.isRegularFile(shapeAsset(shape)));
        assertEquals("All source flag frames must be available before battle loading",
                49, flagShapes.size());
        for (int shapeId : flagShapes) {
            assertTrue("Missing original flag art " + shapeId,
                    Files.isRegularFile(shapeAsset(shapeId)));
        }

        Set<Integer> early = OriginalFlashAnimationAssets.collectSetupPortraitShapeIds(
                timelines, shape -> Files.isRegularFile(shapeAsset(shape)));
        early.addAll(flagShapes);
        Set<Integer> all = OriginalFlashAnimationAssets.collectShapeIds(
                timelines, flagChildren, shape -> Files.isRegularFile(shapeAsset(shape)));
        assertTrue(all.containsAll(flagShapes));
        Set<Integer> late = OriginalFlashAnimationAssets.excludeAlreadyPackedShapes(
                all, early, Collections.emptySet());
        assertFalse("Unrelated battle art must remain in the late atlas", late.isEmpty());
        for (int shapeId : flagShapes) {
            assertFalse("Flag art must not be packed again: " + shapeId,
                    late.contains(shapeId));
        }
    }

    @Test
    public void propagandaFrameAndEmbeddedFontKeepAlphaFormatAndDynamicGlyphs() throws IOException {
        Path ui = shapeAsset(3886).getParent().getParent().getParent().resolve("ui");
        byte[] frame = Files.readAllBytes(ui.resolve("propaganda-frame.png"));
        java.nio.ByteBuffer header = java.nio.ByteBuffer.wrap(frame);
        assertEquals(0x89504e470d0a1a0aL, header.getLong(0));
        assertEquals(365 * 3, header.getInt(16));
        assertEquals(275 * 3, header.getInt(20));
        assertEquals("The source glass requires RGBA transparency", 6, frame[25]);
        com.badlogic.gdx.graphics.g2d.BitmapFont.BitmapFontData font =
                new com.badlogic.gdx.graphics.g2d.BitmapFont.BitmapFontData(
                        new com.badlogic.gdx.files.FileHandle(ui.resolve(
                                "fonts/propaganda-source-36.fnt").toFile()), false);
        for (char glyph : "Propaganda strength: 0123456789%".toCharArray()) {
            assertNotNull("Missing dynamic propaganda glyph " + glyph, font.getGlyph(glyph));
        }
        assertTrue(Files.isRegularFile(ui.resolve("fonts/propaganda-source-36.png")));
    }

    @Test
    public void propagandaConfirmationArtworkIsAvailableBeforeBattleLoading() throws IOException {
        JsonValue scene = loadScene();
        FlashAnimationTimeline centerScreen = OriginalFlashAnimationAssets.loadTimelineBySymbolId(
                scene, OriginalFlashAnimationAssets.CENTER_UI_SYMBOL_ID);
        int propagandaFrame = centerScreen.getFrameNumberForLabel("propaganda2") - 1;
        assertEquals(74, propagandaFrame);
        int[] sourceFrames = {9, 13, propagandaFrame};
        Map<Integer, FlashAnimationTimeline> nested =
                OriginalFlashAnimationAssets.loadNestedTimelines(scene, centerScreen, sourceFrames);
        Set<Integer> initial = OriginalFlashAnimationAssets.collectInitialCenterUiArtworkIds(
                centerScreen, nested, sourceFrames, shapeId -> Files.isRegularFile(shapeAsset(shapeId))
                        || Files.isRegularFile(textAsset(shapeId)));
        for (int id : new int[]{3278, 3280, 3281, 3284, 3285, 3880, 3881, 3882,
                3883, 3884, 3886, 3889}) {
            assertTrue("Missing original propaganda panel artwork " + id, initial.contains(id));
        }
        for (FlashAnimationTimeline.Layer layer : centerScreen.getFrame(propagandaFrame).layers) {
            if ("text1".equals(layer.name)) {
                assertEquals(3887, layer.shapeId);
                assertEquals(37f, layer.tx, 0.001f);
                assertEquals(122f, layer.ty, 0.001f);
                return;
            }
        }
        throw new AssertionError("Original propaganda strength field is missing");
    }

    @Test
    public void setupAndGameplayPortraitsFollowTheSourceLeaderCardOrder() throws IOException {
        JsonValue scene = loadScene();
        Map<String, FlashAnimationTimeline> timelines =
                OriginalFlashAnimationAssets.loadTimelines(scene);
        FlashAnimationTimeline portraits = timelines.get(
                OriginalFlashAnimationAssets.LEADER_PORTRAITS_TIMELINE);
        // leadersTopMC.aliveMC is the clip addressed by the original menu's
        // leader frame numbers. The separate "faces" library has a different order.
        FlashAnimationTimeline cards = FlashAnimationTimeline.fromSymbol(
                findSymbol(scene, "leadersTopMC"), scene.getFloat("fps"));
        boolean sourceUsesPortraits = false;
        for (FlashAnimationTimeline.Layer layer : cards.getFrame(0).layers) {
            if ("aliveMC".equals(layer.name)) {
                assertEquals(portraits.symbolId, layer.shapeId);
                sourceUsesPortraits = true;
            }
        }
        assertTrue(sourceUsesPortraits);
        Set<Integer> earlyAtlas = OriginalFlashAnimationAssets.collectSetupPortraitShapeIds(
                timelines, shapeId -> Files.isRegularFile(shapeAsset(shapeId)));
        for (GameSetup.Leader leader : GameSetup.leaders()) {
            FlashAnimationTimeline.Frame frame = portraits.getFrame(leader.portraitFrame - 1);
            assertNotNull("Missing portrait for " + leader.name, frame);
            assertEquals("Wrong source portrait for " + leader.name,
                    3150 + leader.id * 2, frame.shapeId);
            assertTrue("Portrait not loaded before setup: " + leader.name,
                    earlyAtlas.contains(frame.shapeId));
            assertTrue(Files.isRegularFile(shapeAsset(frame.shapeId)));
        }
    }

    @Test
    public void binLoaderIsSelectableWithHisOriginalPortraitOnTheFirstCarouselPage()
            throws IOException {
        GameSetup setup = new GameSetup();
        int leaderId = com.example.worlddomination.game.ui.SetupScreenLayout.leaderIdAt(
                0, 4, GameSetup.leaders().size());
        setup.selectCandidateLeader(leaderId);
        assertEquals("Asama Bin Loader", setup.getCandidateLeader().name);
        assertTrue(setup.toggleOpponent(leaderId));
        assertTrue(setup.canStart());
        assertEquals(leaderId, setup.getSelectedOpponents().get(0).id);
        FlashAnimationTimeline portraits = OriginalFlashAnimationAssets.loadTimelines(loadScene())
                .get(OriginalFlashAnimationAssets.LEADER_PORTRAITS_TIMELINE);
        assertEquals(3158, portraits.getFrame(
                setup.getSelectedOpponents().get(0).portraitFrame - 1).shapeId);
    }

    @Test
    public void animatedBuildingClipsRetainAllSourceFramesAndCachedArtwork() throws IOException {
        JsonValue scene = loadScene();
        Map<String, FlashAnimationTimeline> timelines = OriginalFlashAnimationAssets.loadTimelines(scene);
        Map<Integer, FlashAnimationTimeline> nested = OriginalFlashAnimationAssets.loadNestedTimelines(
                scene, timelines.get(OriginalFlashAnimationAssets.ACTION_BUILDINGS_TIMELINE));
        Set<Integer> cached = OriginalFlashAnimationAssets.collectShapeIds(
                Collections.emptyMap(), nested,
                shapeId -> Files.isRegularFile(shapeAsset(shapeId)));
        int[][] expected = {{5334, 31}, {3707, 25}, {3996, 50}};
        for (int[] clip : expected) {
            FlashAnimationTimeline timeline = nested.get(clip[0]);
            assertNotNull("Missing original animated building " + clip[0], timeline);
            assertEquals(clip[1], timeline.getFrameCount());
            for (int frameIndex = 0; frameIndex < clip[1]; frameIndex++) {
                FlashAnimationTimeline.Frame frame = timeline.getFrame(frameIndex);
                if (frame == null) {
                    continue;
                }
                for (FlashAnimationTimeline.Layer layer : frame.layers) {
                    assertTrue("Animated art missing from cached atlas: " + layer.shapeId,
                            cached.contains(layer.shapeId) || nested.containsKey(layer.shapeId));
                }
            }
        }
        for (JsonValue symbol : scene.get("symbols")) {
            int id = symbol.getInt("id");
            if (id == 5334 || id == 3707) {
                assertEquals("Autoplay clips must not contain a scripted stop", 0,
                        symbol.get("timeline").get("action_frames").size);
            } else if (id == 3996) {
                JsonValue scripts = symbol.get("timeline").get("action_frames");
                assertEquals(2, scripts.size);
                assertEquals(1, scripts.getInt(0));
                assertEquals(41, scripts.getInt(1));
            }
        }
    }

    @Test
    public void technologyCostAlignmentUsesTheOriginalEditTextFieldBounds() throws IOException {
        JsonValue scene = loadScene();
        FlashAnimationTimeline center = OriginalFlashAnimationAssets.loadTimelineBySymbolId(scene, 4444);
        int[] sourceCardNames = {1, 2, 6, 7, 3, 4, 5};
        for (int card = 0; card < sourceCardNames.length; card++) {
            FlashAnimationTimeline.Layer placement = null;
            for (FlashAnimationTimeline.Layer layer : center.getFrame(9).layers) {
                if (("tech" + sourceCardNames[card]).equals(layer.name)) {
                    placement = layer;
                }
            }
            assertNotNull(placement);
            FlashAnimationTimeline clip = OriginalFlashAnimationAssets.loadTimelineBySymbolId(
                    scene, placement.shapeId);
            FlashAnimationTimeline.Layer field = null;
            for (FlashAnimationTimeline.Layer layer : clip.getFrame(0).layers) {
                if ("text1".equals(layer.name)) {
                    field = layer;
                }
            }
            assertNotNull(field);
            JsonValue edit = scene.get("text_fields").get(Integer.toString(field.shapeId));
            float left = edit.get("bounds").getFloat(0);
            float right = edit.get("bounds").getFloat(1);
            assertEquals(-4.95f + placement.tx + field.tx + right - 2f,
                    com.example.worlddomination.game.ui.TechnologyScreenLayout.cardCostRight(card), 0.001f);
            assertEquals(-4.95f + placement.tx + field.tx + (left + right) / 2f,
                    com.example.worlddomination.game.ui.TechnologyScreenLayout.cardCostCenter(card), 0.001f);
            assertEquals(card == 4 ? 2 : 1, edit.getInt("align"));
        }
    }

    @Test
    public void highResolutionTechnologyAtlasIncludesEverySourceResearchCardState()
            throws IOException {
        Path originFile = projectAsset("original/ui/technology-hd/origins.json");
        JsonValue manifest = new JsonReader().parse(Files.readString(originFile));
        assertEquals(4, manifest.getInt("scale"));
        Set<Integer> available = new java.util.HashSet<>();
        java.util.List<String> atlas = Files.readAllLines(
                projectAsset("original/ui/technology-hd/technology.atlas"));
        for (JsonValue entry : manifest.get("artwork")) {
            available.add(entry.getInt("id"));
            assertTrue(atlas.contains("art" + entry.getInt("id")));
        }
        JsonValue scene = loadScene();
        Set<Integer> visited = new java.util.HashSet<>();
        java.util.ArrayDeque<FlashAnimationTimeline> pending = new java.util.ArrayDeque<>();
        for (int card : new int[]{3396, 3419, 3463, 3516, 3561, 3606, 3654}) {
            pending.add(OriginalFlashAnimationAssets.loadTimelineBySymbolId(scene, card));
        }
        while (!pending.isEmpty()) {
            FlashAnimationTimeline clip = pending.removeFirst();
            if (!visited.add(clip.symbolId)) {
                continue;
            }
            Map<Integer, FlashAnimationTimeline> nested =
                    OriginalFlashAnimationAssets.loadNestedTimelines(scene, clip);
            for (int frameIndex = 0; frameIndex < clip.getFrameCount(); frameIndex++) {
                FlashAnimationTimeline.Frame frame = clip.getFrame(frameIndex);
                if (frame == null) {
                    continue;
                }
                for (FlashAnimationTimeline.Layer layer : frame.layers) {
                    if (layer.name.startsWith("text") || layer.name.startsWith("txt")) {
                        continue;
                    }
                    if (nested.containsKey(layer.shapeId)) {
                        pending.add(nested.get(layer.shapeId));
                    } else if (Files.isRegularFile(shapeAsset(layer.shapeId))
                            || Files.isRegularFile(textAsset(layer.shapeId))) {
                        assertTrue("Missing high-resolution source card state " + layer.shapeId,
                                available.contains(layer.shapeId));
                    }
                }
            }
        }
        assertTrue("Research atlas must include all seven source card trees", visited.size() >= 7);
    }

    @Test
    public void allFiveCityStylesRetainTheirAuthoredGunfireLayerThroughFrameNineteen()
            throws IOException {
        JsonValue scene = loadScene();
        Map<Integer, FlashAnimationTimeline> cities = OriginalFlashAnimationAssets.loadCityTimelines(scene);
        Map<Integer, FlashAnimationTimeline> overlays = OriginalFlashAnimationAssets.loadCityOverlayTimelines(scene, cities);
        FlashAnimationTimeline hits = overlays.get(1304);
        assertNotNull(hits);
        assertNull(hits.getFrame(0));
        assertEquals(16, hits.getFrameCount());
        for (int frame = 2; frame <= 16; frame++) {
            int shape = 1279 + 2 * (Math.min(frame, 14) - 2);
            assertEquals(shape, hits.getFrame(frame - 1).shapeId);
            assertTrue("Packaged original " + shape, Files.isRegularFile(shapeAsset(shape)));
        }
        for (Map.Entry<Integer, FlashAnimationTimeline> entry : cities.entrySet()) {
            FlashAnimationTimeline timeline = entry.getValue();
            for (int frame = 1; frame <= 20; frame++) {
                FlashAnimationTimeline.Frame parent = timeline.getFrame(frame - 1);
                boolean found = false;
                if (parent != null) {
                    for (FlashAnimationTimeline.Layer layer : parent.layers) {
                        if ("bulletHoles".equals(layer.name)) {
                            found = true;
                            assertEquals(entry.getKey() == 1337 ? 4 : 5, layer.depth);
                            assertEquals(1304, layer.shapeId);
                        }
                    }
                }
                assertEquals("City style " + entry.getKey() + " frame " + frame, frame < 20, found);
            }
        }
    }

    @Test
    public void cityTimelinesExposeOriginalTwoPropagandaBeamLayersAndFrames()
            throws IOException {
        JsonValue scene = loadScene();
        Map<Integer, FlashAnimationTimeline> cities =
                OriginalFlashAnimationAssets.loadCityTimelines(scene);
        Map<Integer, FlashAnimationTimeline> overlays =
                OriginalFlashAnimationAssets.loadCityOverlayTimelines(scene, cities);

        assertEquals(5, cities.size());
        FlashAnimationTimeline city = cities.get(1363);
        assertNotNull(city);
        boolean foundFirstBeam = false;
        boolean foundSecondBeam = false;
        for (FlashAnimationTimeline.Layer layer : city.getFrame(0).layers) {
            if ("propagandaBeams".equals(layer.name)) {
                foundFirstBeam = true;
                assertEquals(OriginalFlashAnimationAssets.CITY_PROPAGANDA_BEAMS_SYMBOL_ID,
                        layer.shapeId);
            } else if ("propagandaBeams2".equals(layer.name)) {
                foundSecondBeam = true;
                assertEquals(OriginalFlashAnimationAssets.CITY_PROPAGANDA_BEAMS_SYMBOL_ID,
                        layer.shapeId);
            }
        }
        assertTrue("City source timeline is missing its first propaganda beam", foundFirstBeam);
        assertTrue("City source timeline is missing its second propaganda beam", foundSecondBeam);
        assertEquals(18, overlays.get(
                OriginalFlashAnimationAssets.CITY_PROPAGANDA_BEAMS_SYMBOL_ID).getFrameCount());

        Set<Integer> beamShapeIds = OriginalFlashAnimationAssets.collectShapeIds(
                Collections.<String, FlashAnimationTimeline>emptyMap(), overlays,
                shapeId -> Files.isRegularFile(shapeAsset(shapeId)));
        assertTrue("Original propaganda beam artwork is missing from the Flash atlas",
                beamShapeIds.contains(1307));
    }

    @Test
    public void centerDialogUsesSourceResearchAndMassMediaFramesAndArtwork() throws IOException {
        JsonValue scene = loadScene();
        FlashAnimationTimeline centerScreen = OriginalFlashAnimationAssets.loadTimelineBySymbolId(
                scene, OriginalFlashAnimationAssets.CENTER_UI_SYMBOL_ID);

        assertEquals(10, centerScreen.getFrameNumberForLabel("research"));
        assertEquals(14, centerScreen.getFrameNumberForLabel("religion"));
        Map<Integer, FlashAnimationTimeline> nested =
                OriginalFlashAnimationAssets.loadNestedTimelines(scene, centerScreen,
                        new int[]{9, 13});
        Set<Integer> techClipIds = Set.of(3396, 3419, 3463, 3516, 3561, 3606, 3654);
        for (int techClipId : techClipIds) {
            assertTrue("Missing original technology panel " + techClipId,
                    nested.containsKey(techClipId));
        }
        assertTrue("Missing original mass-media speaker clip", nested.containsKey(3727));

        for (int frameIndex : new int[]{9, 13}) {
            FlashAnimationTimeline.Frame frame = centerScreen.getFrame(frameIndex);
            for (FlashAnimationTimeline.Layer layer : frame.layers) {
                assertTrue("Center-screen source layer is missing: " + layer.shapeId,
                        nested.containsKey(layer.shapeId)
                                || Files.isRegularFile(shapeAsset(layer.shapeId))
                                || Files.isRegularFile(textAsset(layer.shapeId)));
            }
        }
        for (FlashAnimationTimeline clip : nested.values()) {
            for (int frameIndex = 0; frameIndex < clip.getFrameCount(); frameIndex++) {
                FlashAnimationTimeline.Frame frame = clip.getFrame(frameIndex);
                if (frame == null) {
                    continue;
                }
                for (FlashAnimationTimeline.Layer layer : frame.layers) {
                    assertTrue("Center-screen artwork is missing: " + layer.shapeId,
                            nested.containsKey(layer.shapeId)
                                    || Files.isRegularFile(shapeAsset(layer.shapeId))
                                    || Files.isRegularFile(textAsset(layer.shapeId)));
                }
            }
        }
    }

    @Test
    public void earlyAtlasIncludesResearchAndMassMediaDialogArt() throws IOException {
        JsonValue scene = loadScene();
        FlashAnimationTimeline centerScreen = OriginalFlashAnimationAssets.loadTimelineBySymbolId(
                scene, OriginalFlashAnimationAssets.CENTER_UI_SYMBOL_ID);
        Map<Integer, FlashAnimationTimeline> nested =
                OriginalFlashAnimationAssets.loadNestedTimelines(scene, centerScreen,
                        new int[]{9, 13});

        Set<Integer> artwork = OriginalFlashAnimationAssets.collectCenterUiArtworkIds(
                centerScreen, nested, new int[]{9, 13},
                shapeId -> Files.isRegularFile(shapeAsset(shapeId))
                        || Files.isRegularFile(textAsset(shapeId)));

        for (int shapeId : new int[]{3258, 3278, 3281, 3306, 3331, 3728, 3737}) {
            assertTrue("Missing center-screen art from the early atlas: " + shapeId,
                    artwork.contains(shapeId));
            assertTrue("Missing center-screen source vector " + shapeId,
                    Files.isRegularFile(shapeAsset(shapeId))
                            || Files.isRegularFile(textAsset(shapeId)));
        }
    }

    @Test
    public void firstResearchFrameHasAllOriginalLeavesOutsideItsHdAtlas() throws IOException {
        JsonValue scene = loadScene();
        FlashAnimationTimeline center = OriginalFlashAnimationAssets.loadTimelineBySymbolId(
                scene, OriginalFlashAnimationAssets.CENTER_UI_SYMBOL_ID);
        int frame = center.getFrameNumberForLabel("research") - 1;
        Map<Integer, FlashAnimationTimeline> nested =
                OriginalFlashAnimationAssets.loadNestedTimelines(scene, center, new int[]{frame});
        Path manifest = shapeAsset(3278).getParent().getParent().getParent()
                .resolve("ui/technology-hd/origins.json");
        JsonValue artwork = new JsonReader().parse(Files.readString(manifest)).get("artwork");
        Set<Integer> hd = new HashSet<>();
        for (JsonValue entry : artwork) hd.add(entry.getInt("id"));
        Set<Integer> fallback = new HashSet<>();
        collectResearchFallbackLeaves(center, frame, nested, hd, fallback, new HashSet<>());
        Set<Integer> scheduled = new HashSet<>();
        for (int id : OriginalFlashAnimationAssets.RESEARCH_PRIORITY_SHAPES) scheduled.add(id);
        assertEquals(fallback, scheduled);
    }

    private static void collectResearchFallbackLeaves(FlashAnimationTimeline timeline, int frameIndex,
            Map<Integer, FlashAnimationTimeline> nested, Set<Integer> hd,
            Set<Integer> fallback, Set<Long> visited) {
        FlashAnimationTimeline.Frame frame = timeline.getFrame(frameIndex);
        if (frame == null || !visited.add(((long) timeline.symbolId << 32) | frameIndex)) return;
        for (FlashAnimationTimeline.Layer layer : frame.layers) {
            if (layer.alpha <= 0f || hd.contains(layer.shapeId)
                    || layer.name != null && (layer.name.startsWith("text") || layer.name.startsWith("txt"))) {
                continue;
            }
            if (Files.isRegularFile(shapeAsset(layer.shapeId)) || Files.isRegularFile(textAsset(layer.shapeId))) {
                fallback.add(layer.shapeId);
                continue;
            }
            FlashAnimationTimeline child = nested.get(layer.shapeId);
            if (child == null) continue;
            if (layer.name != null && layer.name.matches("tech[1-7]")) {
                for (int state = 0; state < 8; state++) {
                    collectResearchFallbackLeaves(child, state, nested, hd, fallback, visited);
                }
                collectResearchFallbackLeaves(child,
                        child.getFrameNumberForLabel("allInvented") - 1, nested, hd, fallback, visited);
            } else if ("MC1".equals(layer.name)) {
                for (int state = 0; state < child.getFrameCount(); state++) {
                    collectResearchFallbackLeaves(child, state, nested, hd, fallback, visited);
                }
            } else {
                collectResearchFallbackLeaves(child, 0, nested, hd, fallback, visited);
            }
        }
    }

    @Test
    public void firstCenterDialogAtlasPrioritizesVisiblePanelsAndControls()
            throws IOException {
        JsonValue scene = loadScene();
        FlashAnimationTimeline centerScreen = OriginalFlashAnimationAssets.loadTimelineBySymbolId(
                scene, OriginalFlashAnimationAssets.CENTER_UI_SYMBOL_ID);
        int[] sourceFrames = {9, 13};
        Map<Integer, FlashAnimationTimeline> nested =
                OriginalFlashAnimationAssets.loadNestedTimelines(scene, centerScreen,
                        sourceFrames);
        java.util.function.IntPredicate hasArtwork = shapeId ->
                Files.isRegularFile(shapeAsset(shapeId))
                        || Files.isRegularFile(textAsset(shapeId));

        Set<Integer> initial = OriginalFlashAnimationAssets.collectInitialCenterUiArtworkIds(
                centerScreen, nested, sourceFrames, hasArtwork);
        Set<Integer> complete = OriginalFlashAnimationAssets.collectCenterUiArtworkIds(
                centerScreen, nested, sourceFrames, hasArtwork);

        assertTrue("The prioritized dialog atlas should contain original artwork",
                initial.size() > 0);
        assertTrue("The battle atlas should retain deferred technology variants",
                initial.size() < complete.size());
        for (int shapeId : new int[]{3258, 3278, 3281, 3306, 3331, 3397, 3401, 3728, 3737}) {
            assertTrue("Missing first-frame dialog artwork " + shapeId,
                    initial.contains(shapeId));
        }
    }

    @Test
    public void lateAtlasDoesNotRequireDialogArtAlreadyPackedInTheEarlyAtlas() {
        Set<Integer> allFlashShapes = Set.of(3278, 3281, 4000, 5000);
        Set<Integer> setupPortraits = Set.of(5000);
        Set<Integer> earlyDialogArt = Set.of(3278, 3281);

        Set<Integer> remaining = OriginalFlashAnimationAssets.excludeAlreadyPackedShapes(
                allFlashShapes, setupPortraits, earlyDialogArt);

        assertEquals(Set.of(4000), remaining);
    }

    @Test
    public void textAssetRegistrationOffsetPreservesItsFlashOrigin() throws IOException {
        String svg;
        try (InputStream file = Files.newInputStream(textAsset(3281));
             InputStream gzip = new GZIPInputStream(file);
             InputStreamReader reader = new InputStreamReader(gzip, StandardCharsets.UTF_8)) {
            StringBuilder source = new StringBuilder();
            char[] buffer = new char[1024];
            int count;
            while ((count = reader.read(buffer)) != -1) {
                source.append(buffer, 0, count);
            }
            svg = source.toString();
        }

        float[] origin = new float[2];
        OriginalFlashAnimationAssets.parseRegistrationOrigin(svg, origin);

        assertEquals(52.25f, origin[0], 0.001f);
        assertEquals(-0.35f, origin[1], 0.001f);
    }

    @Test
    public void propagandaTransmitterPreservesTheSourceMirroredBeamPlacements() throws IOException {
        JsonValue scene = loadScene();
        Map<String, FlashAnimationTimeline> clips = OriginalFlashAnimationAssets.loadTimelines(scene);
        FlashAnimationTimeline buildings = clips.get(OriginalFlashAnimationAssets.ACTION_BUILDINGS_TIMELINE);
        Map<Integer, FlashAnimationTimeline> nested = OriginalFlashAnimationAssets.loadNestedTimelines(
                scene, buildings);
        FlashAnimationTimeline beam = nested.get(4425);
        assertNotNull(beam);
        assertEquals(109, beam.getFrameCount());
        assertNull(beam.getFrame(0));
        FlashAnimationTimeline.Layer[] firstBurst = beam.getFrame(2).layers;
        assertEquals(2, firstBurst.length);
        assertEquals(1308, firstBurst[0].shapeId);
        assertEquals(1308, firstBurst[1].shapeId);
        assertEquals(-1f, firstBurst[0].a, 0f);
        assertEquals(1f, firstBurst[1].a, 0f);
        assertEquals(230f / 256f, beam.getFrame(3).layers[0].alpha, 0f);
        assertEquals(1307, nested.get(1308).getFrame(0).layers[0].shapeId);
        assertTrue(OriginalFlashAnimationAssets.collectShapeIds(
                clips, nested, shapeId -> Files.isRegularFile(shapeAsset(shapeId))).contains(1307));
    }

    @Test
    public void loadsOriginalActionBuildingFramesAndReligionVariantsIntoTheBattleAtlas()
            throws IOException {
        JsonValue scene = loadScene();
        Map<String, FlashAnimationTimeline> timelines =
                OriginalFlashAnimationAssets.loadTimelines(scene);
        FlashAnimationTimeline buildings = timelines.get(
                OriginalFlashAnimationAssets.ACTION_BUILDINGS_TIMELINE);

        assertNotNull("Missing source action-building root timeline", buildings);
        assertEquals(OriginalFlashAnimationAssets.ACTION_BUILDINGS_SYMBOL_ID,
                buildings.symbolId);
        assertEquals(21, buildings.getFrameCount());

        String[] sourceFrames = {
                "diplomacy", "factory", "helipad", "base", "propaganda", "tech",
                "resources", "religion", "antiAir_fire", "antiRocket_fire", "silo",
                "airfield", "produce", "hatch", "sub", "ship", "space",
                "antiAir_still", "antiRocket_still", "spyCenter"
        };
        int[] sourceFrameNumbers = {
                2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16, 17, 18, 19, 20, 21
        };
        Map<Integer, FlashAnimationTimeline> nested =
                OriginalFlashAnimationAssets.loadNestedTimelines(scene, buildings);
        Set<Integer> battleShapeIds = OriginalFlashAnimationAssets.collectShapeIds(
                timelines, nested, shapeId -> Files.isRegularFile(shapeAsset(shapeId)));

        for (int index = 0; index < sourceFrames.length; index++) {
            String label = sourceFrames[index];
            FlashAnimationTimeline.Frame frame = buildings.getFrameByLabel(label);
            assertEquals("Unexpected source frame number for " + label,
                    sourceFrameNumbers[index], buildings.getFrameNumberForLabel(label));
            assertNotNull("Missing original Flash frame " + label, frame);
            // Battle.createToShowABArray selects "factory" for production; the
            // separate "produce" library frame is not shown during turn playback.
            if ("produce".equals(label)) {
                continue;
            }
            assertTrue("Empty source action-building frame " + label,
                    frame.layers.length > 0);
            for (FlashAnimationTimeline.Layer layer : frame.layers) {
                assertTrue("Missing source symbol or artwork for " + label + ": "
                                + layer.shapeId,
                        nested.containsKey(layer.shapeId)
                                || Files.isRegularFile(shapeAsset(layer.shapeId)));
            }
        }

        FlashAnimationTimeline.Frame religionFrame = buildings.getFrameByLabel("religion");
        FlashAnimationTimeline religion = null;
        for (FlashAnimationTimeline.Layer layer : religionFrame.layers) {
            FlashAnimationTimeline candidate = nested.get(layer.shapeId);
            if (candidate != null && candidate.getFrameByLabel("mus") != null) {
                religion = candidate;
                break;
            }
        }
        assertNotNull("Missing nested religion action-building clip", religion);
        for (String religionCode : new String[]{"mus", "jew", "com", "chr", "bhu", "disco"}) {
            assertNotNull("Missing original religion variant " + religionCode,
                    religion.getFrameByLabel(religionCode));
        }
        assertTrue("The action-building source art was not added to the cached battle atlas",
                !battleShapeIds.isEmpty());
    }

    @Test
    public void loadsEveryNestedSatelliteClipAndItsLaserAnchorSymbol() throws IOException {
        JsonValue scene = loadScene();
        FlashAnimationTimeline satellite = FlashAnimationTimeline.fromSymbol(
                findSymbol(scene, "satellite"), scene.getFloat("fps"));

        Map<Integer, FlashAnimationTimeline> nested =
                OriginalFlashAnimationAssets.loadNestedTimelines(scene, satellite);
        Set<Integer> atlasShapeIds = OriginalFlashAnimationAssets.collectShapeIds(
                Collections.singletonMap("satellite", satellite), nested,
                shapeId -> Files.isRegularFile(shapeAsset(shapeId)));

        int[] satelliteClipIds = {2494, 2557, 2620, 2683, 2746};
        int[] sourceFrameCounts = {32, 32, 33, 32, 33};
        for (int index = 0; index < satelliteClipIds.length; index++) {
            FlashAnimationTimeline clip = nested.get(satelliteClipIds[index]);
            assertNotNull("Nested satellite clip was not loaded", clip);
            assertEquals(sourceFrameCounts[index], clip.getFrameCount());
            for (int frameIndex = 0; frameIndex < clip.getFrameCount(); frameIndex++) {
                FlashAnimationTimeline.Frame frame = clip.getFrame(frameIndex);
                for (FlashAnimationTimeline.Layer layer : frame.layers) {
                    if (Files.isRegularFile(shapeAsset(layer.shapeId))) {
                        assertTrue("Nested satellite artwork missing from battle atlas: "
                                        + layer.shapeId,
                                atlasShapeIds.contains(layer.shapeId));
                    }
                }
            }
        }
        assertNotNull("The named laserStartMC nested symbol was not loaded",
                nested.get(2433));
    }

    @Test
    public void productionSliderUsesTheOriginalFlashHandleArtwork() throws IOException {
        JsonValue scene = loadScene();
        Map<String, FlashAnimationTimeline> timelines =
                OriginalFlashAnimationAssets.loadTimelines(scene);
        FlashAnimationTimeline slider = timelines.get("interface_center_slider_1");
        assertNotNull("Missing original production slider timeline", slider);

        Map<Integer, FlashAnimationTimeline> nested =
                OriginalFlashAnimationAssets.loadNestedTimelines(scene, slider);
        Set<Integer> shapeIds = OriginalFlashAnimationAssets.collectShapeIds(
                timelines, nested, shapeId -> Files.isRegularFile(shapeAsset(shapeId)));

        assertTrue("Original white slider triangle is not included in the Flash atlas",
                shapeIds.contains(OriginalFlashAnimationAssets.PRODUCTION_SLIDER_HANDLE_SHAPE_ID));
        assertTrue("Original slider triangle SVGZ was not packaged",
                Files.isRegularFile(shapeAsset(
                        OriginalFlashAnimationAssets.PRODUCTION_SLIDER_HANDLE_SHAPE_ID)));
    }

    @Test
    public void loadsOriginalSubmarineHullAndTintTimelinesIntoBattleAtlas() throws IOException {
        JsonValue scene = loadScene();
        FlashAnimationTimeline submarine = FlashAnimationTimeline.fromSymbol(
                findSymbol(scene, "submarine"), scene.getFloat("fps"));
        Map<Integer, FlashAnimationTimeline> nested =
                OriginalFlashAnimationAssets.loadNestedTimelines(scene, submarine);
        Set<Integer> atlasShapeIds = OriginalFlashAnimationAssets.collectShapeIds(
                Collections.singletonMap("submarine", submarine), nested,
                shapeId -> Files.isRegularFile(shapeAsset(shapeId)));

        assertEquals(1, submarine.getFrameCount());
        assertNotNull("The submarine hull movie clip was not loaded", nested.get(4833));
        assertNotNull("The submarine tint movie clip was not loaded", nested.get(4834));
        assertEquals(66, nested.get(4833).getFrameCount());
        assertEquals(65, nested.get(4834).getFrameCount());
        for (int symbolId : new int[]{4833, 4834}) {
            FlashAnimationTimeline clip = nested.get(symbolId);
            for (int frameIndex = 0; frameIndex < clip.getFrameCount(); frameIndex++) {
                FlashAnimationTimeline.Frame frame = clip.getFrame(frameIndex);
                if (frame == null) {
                    continue;
                }
                for (FlashAnimationTimeline.Layer layer : frame.layers) {
                    assertTrue("Missing original submarine shape asset: " + layer.shapeId,
                            Files.isRegularFile(shapeAsset(layer.shapeId)));
                    assertTrue("Submarine shape missing from battle atlas: "
                                    + layer.shapeId,
                            atlasShapeIds.contains(layer.shapeId));
                }
            }
        }
    }

    @Test
    public void loadsOriginalStandaloneAircraftFramesTintAndShadows() throws IOException {
        JsonValue scene = loadScene();
        Map<String, FlashAnimationTimeline> timelines =
                OriginalFlashAnimationAssets.loadTimelines(scene);
        Map<Integer, FlashAnimationTimeline> nested = new LinkedHashMap<>();
        for (String linkage : new String[]{"plane001_shadow", "plane002_shadow"}) {
            nested.putAll(OriginalFlashAnimationAssets.loadNestedTimelines(
                    scene, timelines.get(linkage)));
        }
        Set<Integer> atlasShapeIds = OriginalFlashAnimationAssets.collectShapeIds(
                timelines, nested,
                shapeId -> Files.isRegularFile(shapeAsset(shapeId)));

        for (String linkage : new String[]{"plane001", "plane001_tint", "plane002",
                "plane002_tint"}) {
            FlashAnimationTimeline plane = timelines.get(linkage);
            assertNotNull("Missing original airplane Flash linkage " + linkage, plane);
            assertEquals(linkage, 24, plane.getFrameCount());
            for (int frameIndex = 0; frameIndex < plane.getFrameCount(); frameIndex++) {
                FlashAnimationTimeline.Frame frame = plane.getFrame(frameIndex);
                assertNotNull("Missing airplane frame " + linkage + ":" + frameIndex, frame);
                assertTrue("Empty airplane frame " + linkage + ":" + frameIndex,
                        frame.layers.length > 0);
                for (FlashAnimationTimeline.Layer layer : frame.layers) {
                    assertTrue("Missing original plane art " + layer.shapeId,
                            Files.isRegularFile(shapeAsset(layer.shapeId)));
                    assertTrue("Plane art not included in the battle atlas " + layer.shapeId,
                            atlasShapeIds.contains(layer.shapeId));
                }
            }
        }
        assertNotNull("The fighter's shadow must resolve to the original plane clip",
                nested.get(399));
        assertNotNull("The bomber's shadow must resolve to the original plane clip",
                nested.get(847));
        assertTrue(atlasShapeIds.contains(349));
        assertTrue(atlasShapeIds.contains(800));

        JsonValue fighterTakeoff = scene.get("sound_metadata").get("66");
        JsonValue bomberTakeoff = scene.get("sound_metadata").get("76");
        assertEquals(60, Math.round(fighterTakeoff.getFloat("sample_count")
                / fighterTakeoff.getFloat("rate") * scene.getFloat("fps")));
        assertEquals(37, Math.round(bomberTakeoff.getFloat("sample_count")
                / bomberTakeoff.getFloat("rate") * scene.getFloat("fps")));
    }

    @Test
    public void loadsOriginalReligionSpecificAntiAirFramesIntoTheBattleAtlas()
            throws IOException {
        JsonValue scene = loadScene();
        Map<String, FlashAnimationTimeline> timelines =
                OriginalFlashAnimationAssets.loadTimelines(scene);
        FlashAnimationTimeline buildings = timelines.get("buildings_antiAir");
        assertNotNull("Missing original anti-air action-building timeline", buildings);
        assertEquals(5, buildings.getFrameCount());

        int[] religionSymbols = {5107, 5072, 4349, 5035, 4998};
        for (int frameIndex = 0; frameIndex < religionSymbols.length; frameIndex++) {
            FlashAnimationTimeline.Frame religion = buildings.getFrame(frameIndex);
            assertNotNull("Missing anti-air religion frame " + frameIndex, religion);
            assertEquals(religionSymbols[frameIndex], religion.layers[0].shapeId);
        }

        Map<Integer, FlashAnimationTimeline> nested =
                OriginalFlashAnimationAssets.loadNestedTimelines(scene, buildings);
        Set<Integer> battleShapeIds = OriginalFlashAnimationAssets.collectShapeIds(
                timelines, nested, shapeId -> Files.isRegularFile(shapeAsset(shapeId)));
        for (int symbolId : religionSymbols) {
            FlashAnimationTimeline religion = nested.get(symbolId);
            assertNotNull("Missing nested anti-air religion clip " + symbolId, religion);
            assertTrue("Religion clip does not contain the source 18-way turret animation",
                    religion.getFrameCount() >= 36);
            for (int direction = 0; direction < 18; direction++) {
                FlashAnimationTimeline.Frame frame = religion.getFrame(direction * 2);
                assertNotNull("Missing anti-air direction " + direction, frame);
                assertTrue("Empty anti-air direction " + direction, frame.layers.length > 0);
                for (FlashAnimationTimeline.Layer layer : frame.layers) {
                    assertTrue("Missing source anti-air art " + layer.shapeId,
                            Files.isRegularFile(shapeAsset(layer.shapeId)));
                    assertTrue("Anti-air art missing from the cached battle atlas "
                                    + layer.shapeId,
                            battleShapeIds.contains(layer.shapeId));
                }
            }
        }
        assertTrue("Communist anti-air art must use the original symbol 4349 chain",
                nested.containsKey(4349));
    }

    @Test
    public void standaloneAircraftTrailResolvesToOriginalPackagedSmokeShape()
            throws IOException {
        JsonValue scene = loadScene();
        FlashAnimationTimeline trail = FlashAnimationTimeline.fromSymbol(
                findSymbol(scene, "trail"), scene.getFloat("fps"));
        Map<Integer, FlashAnimationTimeline> nested =
                OriginalFlashAnimationAssets.loadNestedTimelines(scene, trail);
        Set<Integer> atlasShapeIds = OriginalFlashAnimationAssets.collectShapeIds(
                Collections.singletonMap("trail", trail), nested,
                shapeId -> Files.isRegularFile(shapeAsset(shapeId)));

        assertEquals(1, trail.getFrameCount());
        assertNotNull(nested.get(4937));
        assertTrue("Flash trail linkage should resolve to its original smoke shape",
                atlasShapeIds.contains(OriginalFlashAnimationAssets.ROCKET_TRAIL_SHAPE_ID));
        assertTrue("Original smoke SVGZ should remain packaged",
                Files.isRegularFile(shapeAsset(
                        OriginalFlashAnimationAssets.ROCKET_TRAIL_SHAPE_ID)));
    }

    @Test
    public void loadsOriginalBioloadCloudArtIntoTheBattleAtlas() throws IOException {
        JsonValue scene = loadScene();
        Map<String, FlashAnimationTimeline> timelines =
                OriginalFlashAnimationAssets.loadTimelines(scene);
        FlashAnimationTimeline bioCloud = timelines.get("bioCloud");
        Map<Integer, FlashAnimationTimeline> nested =
                OriginalFlashAnimationAssets.loadNestedTimelines(scene, bioCloud);

        assertNotNull("The source city-contamination clip was not loaded", bioCloud);
        assertEquals(1, bioCloud.getFrameCount());
        FlashAnimationTimeline.Frame bioCloudFrame = bioCloud.getFrame(0);
        assertEquals(1, bioCloudFrame.layers.length);
        assertEquals(2428, bioCloudFrame.layers[0].shapeId);
        FlashAnimationTimeline cloud = nested.get(2428);
        assertNotNull("The nested cloud movie clip was not loaded", cloud);
        assertEquals(2427, cloud.getFrame(0).layers[0].shapeId);
        FlashAnimationTimeline cloudArtwork = nested.get(2427);
        assertNotNull("The nested cloud artwork clip was not loaded", cloudArtwork);
        assertEquals(1, cloudArtwork.getFrame(0).layers.length);
        assertEquals(OriginalFlashAnimationAssets.BIO_CLOUD_SHAPE_ID,
                cloudArtwork.getFrame(0).layers[0].shapeId);
        assertTrue("Original bioCloud SVG artwork is missing",
                Files.isRegularFile(shapeAsset(OriginalFlashAnimationAssets.BIO_CLOUD_SHAPE_ID)));

        Set<Integer> battleShapeIds = OriginalFlashAnimationAssets.collectShapeIds(
                timelines, nested,
                shapeId -> Files.isRegularFile(shapeAsset(shapeId)));
        assertTrue("Original bioCloud artwork is not included in the battle atlas",
                battleShapeIds.contains(OriginalFlashAnimationAssets.BIO_CLOUD_SHAPE_ID));
    }

    @Test
    public void loadsOriginalSpyActionBuildingFramesReligionVariantsAndArt()
            throws IOException {
        JsonValue scene = loadScene();
        Map<String, FlashAnimationTimeline> timelines =
                OriginalFlashAnimationAssets.loadTimelines(scene);
        FlashAnimationTimeline buildings = timelines.get(
                OriginalFlashAnimationAssets.ACTION_BUILDINGS_TIMELINE);
        assertNotNull("The source action-building root timeline was not loaded", buildings);
        assertEquals(OriginalFlashAnimationAssets.ACTION_BUILDINGS_SYMBOL_ID,
                buildings.symbolId);
        assertEquals(24f, buildings.frameRate, 0f);
        assertEquals(21, buildings.getFrameCount());
        assertEquals(21, buildings.getFrameNumberForLabel("spyCenter"));

        String[] sourceFrames = {"factory", "tech", "resources", "religion", "spyCenter"};
        Map<Integer, FlashAnimationTimeline> nested =
                OriginalFlashAnimationAssets.loadNestedTimelines(scene, buildings);
        Set<Integer> atlasShapeIds = OriginalFlashAnimationAssets.collectShapeIds(
                Collections.singletonMap(
                        OriginalFlashAnimationAssets.ACTION_BUILDINGS_TIMELINE, buildings),
                nested, shapeId -> Files.isRegularFile(shapeAsset(shapeId)));

        for (String label : sourceFrames) {
            FlashAnimationTimeline.Frame frame = buildings.getFrameByLabel(label);
            assertNotNull("Missing original spy action-building frame " + label, frame);
            assertTrue("Empty original spy action-building frame " + label,
                    frame.layers.length > 0);

            FlashAnimationTimeline religionBuilding = null;
            for (FlashAnimationTimeline.Layer layer : frame.layers) {
                if ("citySelectMC".equals(layer.name)) {
                    continue;
                }
                FlashAnimationTimeline child = nested.get(layer.shapeId);
                if (child != null) {
                    religionBuilding = child;
                    break;
                }
            }
            assertNotNull("Missing nested original building symbol for " + label,
                    religionBuilding);
            if ("resources".equals(label)) {
                // The source calls gotoAndStop(religionCode) on this unlabeled clip;
                // Flash leaves its first frame selected when the label is absent.
                assertNotNull(religionBuilding.getFrame(0));
                assertTrue(religionBuilding.getFrameByLabel("chr") == null);
            } else {
                boolean hasReligionVariant = false;
                for (String code : new String[]{"bhu", "chr", "com", "jew", "mus"}) {
                    hasReligionVariant |= religionBuilding.getFrameByLabel(code) != null;
                }
                assertTrue("Missing source religion frame for spy building " + label,
                        hasReligionVariant);
            }
        }

        int sourceArtworkCount = 0;
        for (FlashAnimationTimeline clip : nested.values()) {
            for (int frameIndex = 0; frameIndex < clip.getFrameCount(); frameIndex++) {
                FlashAnimationTimeline.Frame frame = clip.getFrame(frameIndex);
                if (frame == null) {
                    continue;
                }
                for (FlashAnimationTimeline.Layer layer : frame.layers) {
                    if (nested.containsKey(layer.shapeId)) {
                        continue;
                    }
                    assertTrue("Missing original action-building artwork " + layer.shapeId,
                            Files.isRegularFile(shapeAsset(layer.shapeId)));
                    assertTrue("Action-building art missing from the cached battle atlas "
                                    + layer.shapeId,
                            atlasShapeIds.contains(layer.shapeId));
                    sourceArtworkCount++;
                }
            }
        }
        assertTrue("Expected source Flash art in the action-building subtree",
                sourceArtworkCount > 0);
    }

    private static JsonValue loadScene() throws IOException {
        Path asset = projectAsset("original/runtime/scene.json.gz");
        try (InputStream file = Files.newInputStream(asset);
             InputStream gzip = new GZIPInputStream(file);
             InputStreamReader reader = new InputStreamReader(gzip, StandardCharsets.UTF_8)) {
            return new JsonReader().parse(reader);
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

    private static Path projectAsset(String relative) {
        Path modulePath = Paths.get("app", "src", "main", "assets", relative);
        if (Files.isRegularFile(modulePath)) {
            return modulePath;
        }
        return Paths.get("src", "main", "assets", relative);
    }

    private static Path shapeAsset(int shapeId) {
        return projectAsset("original/runtime/shapes/" + shapeId + ".svgz");
    }

    private static Path textAsset(int textId) {
        return projectAsset("original/runtime/texts/" + textId + ".svgz");
    }
}
