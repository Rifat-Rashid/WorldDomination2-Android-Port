package com.example.worlddomination.game.assets;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.RectF;
import android.util.Base64;

import com.caverock.androidsvg.SVG;
import com.caverock.androidsvg.SVGParseException;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture.TextureFilter;
import com.badlogic.gdx.graphics.g2d.PixmapPacker;
import com.badlogic.gdx.graphics.g2d.TextureAtlas;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.utils.Disposable;
import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;
import com.example.worlddomination.game.rendering.FlashAnimationTimeline;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.Collections;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.IntPredicate;
import java.util.zip.GZIPInputStream;

/** Loads original Flash timelines and caches their shapes, prioritizing setup portraits. */
public final class OriginalFlashAnimationAssets implements Disposable {
    private static final int PARKED_SUBMARINE_BODY = 4708;
    private static final int PARKED_SUBMARINE_TINT = 2236;
    private static final String PARKED_SUBMARINE_PAIR = "submarine-parked-pair";
    private static final int PARKED_LEAF_PADDING = 2;
    private TextureRegion parkedSubmarineBody;
    private TextureRegion parkedSubmarineTint;
    private static final class ShapeOrigin {
        final float x;
        final float y;

        ShapeOrigin(float x, float y) {
            this.x = x;
            this.y = y;
        }
    }

    /** Body artwork nested in the source Flash rocket movie clip. */
    public static final int ROCKET_BODY_SHAPE_ID = 792;
    /** Smoke puff nested in the source Flash trail movie clip. */
    public static final int ROCKET_TRAIL_SHAPE_ID = 4936;
    /** Leaf artwork nested inside the source bioCloud and cloud movie clips. */
    public static final int BIO_CLOUD_SHAPE_ID = 2426;
    /** Root Flash timeline containing both action-building clips for each nation. */
    public static final int ACTION_BUILDINGS_SYMBOL_ID = 5658;
    public static final String ACTION_BUILDINGS_TIMELINE = "actionBuildings";
    /** Authored battle children have no linkage names in the SWF. */
    public static final String HIDDEN_ORCA_TIMELINE = "hiddenOrca";
    public static final String HIDDEN_NESSY_TIMELINE = "hiddenNessy";
    /** Original city movie clips with named propaganda overlay placements. */
    private static final int[] CITY_SYMBOL_IDS = {1337, 1363, 1388, 1414, 1441};
    /** Flash movie clip attached to each city's two propaganda beam layers. */
    public static final int CITY_PROPAGANDA_BEAMS_SYMBOL_ID = 1309;
    /** White backdrop of the original city's population popup. */
    public static final int CITY_POPULATION_BACKDROP_SHAPE_ID = 1310;
    /** Original Flash center-screen dialog containing research and mass-media states. */
    public static final int CENTER_UI_SYMBOL_ID = 4444;
    // Original Research art outside the already loaded 4x artwork atlas.
    static final int[] RESEARCH_PRIORITY_SHAPES = {3278, 3656, 3658, 3709, 3711, 3713, 3715};
    public static final String CENTER_UI_TIMELINE = "centerScreen";
    /** Alive portrait clip used by both the source setup and gameplay leader cards. */
    public static final int LEADER_PORTRAITS_SYMBOL_ID = 3191;
    public static final String LEADER_PORTRAITS_TIMELINE = "leaderPortraits";
    private static final int DEFEATED_LEADER_PORTRAITS_SYMBOL_ID = 3148;
    static final String DEFEATED_LEADER_PORTRAITS_TIMELINE = "defeatedLeaderPortraits";
    /** Visible frame of the source leader card ceasefire indicator (3109). */
    public static final int RIVAL_CEASEFIRE_BADGE_SHAPE_ID = 3108;
    /** Original upper HUD bitmap containing the portrait wells and instruction strip. */
    public static final int PORTRAIT_INSTRUCTION_PANEL_SHAPE_ID = 4456;
    /** Leaf of the original rival badge's active frame (3196 -> 3195 -> 3194). */
    public static final int RIVAL_CONTAMINATION_BADGE_SHAPE_ID = 3194;
    public static final int CONTROL_HAZARD_SHAPE_ID = 4484;
    public static final String CONTROL_HAZARD_TIMELINE = "control_hazard";
    private static final int[] DIPLOMACY_PORTRAIT_CORNERS = {3900, 3897, 3906, 3903};
    private static final int[] RIVAL_COLOR_STRIPS = {3060, 3062, 3066, 3068, 3058};
    /** Static text leaves on original infoLine frames regard1 through regard5. */
    private static final int[] RIVAL_MOOD_TEXT_SHAPES = {4637, 4638, 4639, 4640, 4641};
    static final int RIVAL_REGARD_MASK = 3104;
    private static final int SETUP_PORTRAIT_COUNT = 19;
    /** Visible second frame of the source setup btnCancel movie clip (5826). */
    public static final int SETUP_REMOVE_LEADER_SHAPE_ID = 5825;
    /** Small source city order icons are needed before the complete battle atlas finishes. */
    private static final String[] EARLY_CITY_MARKER_LINKAGES = {
            "map_icon_crosshair", "map_icon_soldier", "map_icon_rocket",
            "map_icon_plane", "map_icon_propaganda", "map_icon_special"
    };
    /** White source triangle used by each production investment slider. */
    public static final int PRODUCTION_SLIDER_HANDLE_SHAPE_ID = 3274;

    private static final String SCENE_PATH = "original/runtime/scene.json.gz";
    private static final FlashSceneMetadataCache SCENE_METADATA = new FlashSceneMetadataCache();
    private static final String SHAPE_PATH = "original/runtime/shapes/";
    private static final String TEXT_PATH = "original/runtime/texts/";
    private static final String WEBP_PREFIX = "data:image/webp;base64,";
    private static final String[] REQUIRED_LINKAGES = {
            "map_icon_crosshair", "map_icon_soldier", "map_icon_rocket",
            "map_icon_plane", "map_icon_propaganda", "map_icon_special",
            "flag_pole",
            "redDot",
            "interface_center_slider_1",
            "buildings_antiAir",
            "bioCloud",
            "explosion_warhead_1", "explosion_warhead_2", "explosion_warhead_3",
            "explosion_warhead_4", "explosion_bioload_1", "explosion_bioload_2",
            "explosion_bioload_3", "explosion_bioload_4", "explosion001", "explosion002",
            "explosion_dust",
            "explosion003", "satellite",
            "rocket", "trail",
            "submarine",
            "ship_plane",
            "plane001", "plane001_tint", "plane001_shadow",
            "plane002", "plane002_tint", "plane002_shadow",
            "boat001", "boat001_tint", "boat001_still", "boat001_still_tint",
            "soldier", "soldier001", "soldier001_shoot", "chinook", "chinook_shadow", "apache",
            "apache_shadow", "apache_tint", "marine", "soldier001_tint",
            "soldier001_shoot_tint", "suicide_bomber", "suicide_bomber_tint",
            "tank_noshade", "tankNoShade_shadow", "tankBase", "tankTop_blue", "tankTop_red",
            "tankTop_orange", "tankTop_yellow", "tankTop_green"
    };

    private final CachedAssetPredicate cachedShape =
            new CachedAssetPredicate(OriginalFlashAnimationAssets::hasPackagedShape);
    private final CachedAssetPredicate cachedCenterUiArt = new CachedAssetPredicate(
            id -> cachedShape.test(id)
                    || Gdx.files.internal(TEXT_PATH + id + ".svgz").exists());
    private final Object loadLock = new Object();
    private volatile Map<String, FlashAnimationTimeline> timelines = Collections.emptyMap();
    private volatile Map<Integer, FlashAnimationTimeline> nestedTimelines =
            Collections.emptyMap();
    private volatile Map<Integer, FlashAnimationTimeline> cityTimelines =
            Collections.emptyMap();
    private volatile FlashAnimationTimeline centerUiTimeline;
    private volatile Set<Integer> centerUiArtworkIds = Collections.emptySet();
    private volatile Set<Integer> portraitShapeIds = Collections.emptySet();
    private volatile Set<Integer> earlyPackedShapeIds = Collections.emptySet();
    private volatile Map<Integer, TextureRegion> shapeRegions = Collections.emptyMap();
    private volatile Map<Integer, TextureRegion> setupPortraitRegions = Collections.emptyMap();
    private volatile Map<Integer, TextureRegion> earlyUiRegions = Collections.emptyMap();
    private volatile Map<Integer, ShapeOrigin> shapeOrigins = Collections.emptyMap();
    private volatile RuntimeException loadFailure;
    private volatile boolean disposed;
    private volatile boolean loaded;
    private volatile boolean setupPortraitsLoaded;
    private volatile boolean earlyUiLoaded;
    private boolean sourceReady;
    private boolean setupPortraitSourceReady;
    private boolean earlyUiSourceReady;
    private PixmapPacker pendingPacker;
    private PixmapPacker pendingSetupPortraitPacker;
    private PixmapPacker pendingEarlyUiPacker;
    private TextureAtlas atlas;
    private TextureAtlas setupPortraitAtlas;
    private TextureAtlas earlyUiAtlas;
    private final Thread loaderThread;
    private final Runnable beforePortraitPublication;
    private final Runnable afterPortraitPublication;

    public OriginalFlashAnimationAssets() {
        this(() -> { });
    }

    /** Test hook runs on the loader thread after stage-one publication, outside its lock. */
    OriginalFlashAnimationAssets(Runnable afterPortraitPublication) {
        this(() -> { }, afterPortraitPublication);
    }

    /** Test hooks run on the loader thread outside the publication lock. */
    OriginalFlashAnimationAssets(Runnable beforePortraitPublication, Runnable afterPortraitPublication) {
        this.beforePortraitPublication = java.util.Objects.requireNonNull(
                beforePortraitPublication, "beforePortraitPublication");
        this.afterPortraitPublication = java.util.Objects.requireNonNull(
                afterPortraitPublication, "afterPortraitPublication");
        loaderThread = new Thread(this::loadInBackground, "wd2-flash-assets");
        loaderThread.setDaemon(true);
        loaderThread.setPriority(Thread.MIN_PRIORITY);
        loaderThread.start();
    }

    /** Performs the final atlas texture upload on the GL thread. */
    public boolean update() {
        if (disposed) {
            return false;
        }
        RuntimeException failure = loadFailure;
        if (failure != null) {
            throw failure;
        }
        uploadSetupPortraitAtlas();
        uploadEarlyUiAtlas();
        if (loaded) {
            return true;
        }

        PixmapPacker packer;
        synchronized (loadLock) {
            if (!sourceReady || pendingPacker == null || disposed) {
                return false;
            }
            packer = pendingPacker;
            pendingPacker = null;
            sourceReady = false;
        }

        TextureAtlas generatedAtlas;
        try {
            generatedAtlas = packer.generateTextureAtlas(TextureFilter.Linear,
                    TextureFilter.Linear, false);
        } finally {
            packer.dispose();
        }

        Map<Integer, TextureRegion> generatedRegions = new LinkedHashMap<>();
        Set<Integer> battleShapeIds = collectShapeIds(timelines, nestedTimelines, cachedShape);
        battleShapeIds.addAll(centerUiArtworkIds);
        battleShapeIds = excludeAlreadyPackedShapes(battleShapeIds,
                portraitShapeIds, earlyPackedShapeIds);
        for (int shapeId : battleShapeIds) {
            TextureRegion region = generatedAtlas.findRegion(regionName(shapeId));
            if (region == null) {
                generatedAtlas.dispose();
                throw new IllegalStateException("Missing atlas region for Flash shape "
                        + shapeId);
            }
            generatedRegions.put(shapeId, region);
        }
        TextureRegion pair = generatedAtlas.findRegion(PARKED_SUBMARINE_PAIR);
        TextureRegion rawBody = generatedRegions.get(PARKED_SUBMARINE_BODY);
        TextureRegion rawTint = generatedRegions.get(PARKED_SUBMARINE_TINT);

        synchronized (loadLock) {
            if (disposed) {
                generatedAtlas.dispose();
                return false;
            }
            atlas = generatedAtlas;
            shapeRegions = Collections.unmodifiableMap(generatedRegions);
            if (pair != null && rawBody != null && rawTint != null) {
                int bodyWidth = rawBody.getRegionWidth();
                parkedSubmarineBody = new TextureRegion(pair, PARKED_LEAF_PADDING,
                        PARKED_LEAF_PADDING, bodyWidth, rawBody.getRegionHeight());
                parkedSubmarineTint = new TextureRegion(pair, bodyWidth + PARKED_LEAF_PADDING * 3,
                        PARKED_LEAF_PADDING, rawTint.getRegionWidth(), rawTint.getRegionHeight());
            }
            loaded = true;
        }
        return true;
    }

    public boolean isLoaded() {
        return loaded;
    }

    /** Both frame-one leaves share an atlas page and keep their source origins. */
    public TextureRegion getParkedSubmarineShape(int shapeId) {
        if (shapeId == PARKED_SUBMARINE_BODY) return parkedSubmarineBody;
        if (shapeId == PARKED_SUBMARINE_TINT) return parkedSubmarineTint;
        return null;
    }

    public boolean hasParkedSubmarineShapes() {
        return parkedSubmarineBody != null && parkedSubmarineTint != null;
    }

    /** True when all source setup portraits and the remove-leader shape are ready. */
    public boolean areSetupPortraitsLoaded() {
        return setupPortraitsLoaded;
    }

    public TextureRegion getLeaderPortraitFrame(int frameNumber) {
        if (!areSetupPortraitsLoaded()) return null;
        return getPortraitFrame(LEADER_PORTRAITS_TIMELINE, frameNumber);
    }

    public TextureRegion getDefeatedLeaderPortraitFrame(int frameNumber) {
        return getPortraitFrame(DEFEATED_LEADER_PORTRAITS_TIMELINE, frameNumber);
    }

    private TextureRegion getPortraitFrame(String timelineName, int frameNumber) {
        FlashAnimationTimeline timeline = getTimeline(timelineName);
        FlashAnimationTimeline.Frame frame = timeline == null ? null : timeline.getFrame(frameNumber - 1);
        return frame == null ? null : getShape(frame.shapeId);
    }

    public TextureRegion getRivalCountryStrip(int countryColor) {
        int shape = rivalStripShapeId(countryColor);
        return shape == 0 ? null : getShape(shape);
    }

    static int rivalStripShapeId(int countryColor) {
        return countryColor >= 1 && countryColor <= RIVAL_COLOR_STRIPS.length
                ? RIVAL_COLOR_STRIPS[countryColor - 1] : 0;
    }

    public TextureRegion getRivalRegardMask() {
        return getShape(RIVAL_REGARD_MASK);
    }

    public int getRivalMoodTextShape(int moodTier) {
        return RIVAL_MOOD_TEXT_SHAPES[moodTier];
    }

    public TextureRegion getDiplomacyPortraitCorner(int slot) {
        return getShape(DIPLOMACY_PORTRAIT_CORNERS[slot]);
    }

    /** The source flag family and all its nested leaf shapes share the early UI atlas. */
    public boolean areBattlefieldFlagsLoaded() {
        return earlyUiLoaded;
    }

    /** Research's nested timelines and non-HD leaves are ready with the portraits. */
    public boolean areResearchAssetsLoaded() {
        return setupPortraitsLoaded;
    }

    /** True once all prioritized original center-screen dialog art is available. */
    public boolean areCenterUiAssetsLoaded() {
        return earlyUiLoaded;
    }

    public FlashAnimationTimeline getTimeline(String linkage) {
        if (CENTER_UI_TIMELINE.equals(linkage)) {
            return centerUiTimeline;
        }
        return timelines.get(linkage);
    }

    public FlashAnimationTimeline getCenterUiTimeline() {
        return centerUiTimeline;
    }

    /** Returns a nested source movie clip by its Flash character ID. */
    public FlashAnimationTimeline getTimelineBySymbolId(int symbolId) {
        return nestedTimelines.get(symbolId);
    }

    /** Returns the original city root clip for the selected nation's building style. */
    public FlashAnimationTimeline getCityTimeline(String religionCode) {
        return cityTimelines.get(OriginalCityAssets.characterIdForReligion(religionCode));
    }

    public TextureRegion getShape(int shapeId) {
        TextureRegion portrait = setupPortraitRegions.get(shapeId);
        if (portrait != null) return portrait;
        TextureRegion early = earlyUiRegions.get(shapeId);
        return early != null ? early : shapeRegions.get(shapeId);
    }

    /** Horizontal source-space origin adjustment recovered from the SVG registration group. */
    public float getShapeOriginX(int shapeId) {
        ShapeOrigin origin = shapeOrigins.get(shapeId);
        return origin == null ? 0f : origin.x;
    }

    /** Vertical source-space origin adjustment recovered from the SVG registration group. */
    public float getShapeOriginY(int shapeId) {
        ShapeOrigin origin = shapeOrigins.get(shapeId);
        return origin == null ? 0f : origin.y;
    }

    private void loadInBackground() {
        // Setup portraits and color controls share the first ready atlas.
        PixmapPacker portraitPacker = new PixmapPacker(512, 512,
                Pixmap.Format.RGBA8888, 2, true);
        PixmapPacker earlyUiPacker = null;
        PixmapPacker packer = null;
        boolean portraitTransferred = false;
        boolean earlyUiTransferred = false;
        boolean battleTransferred = false;
        try {
            JsonValue scene = loadSceneMetadata();
            if (disposed) {
                return;
            }
            FlashAnimationTimeline portraits = loadTimelineBySymbolId(
                    scene, LEADER_PORTRAITS_SYMBOL_ID);
            Set<Integer> loadedPortraitIds = collectPortraitShapeIds(
                    portraits, cachedShape);
            for (int color = 0; color < 5; color++) {
                for (int state = 0; state < 2; state++) {
                    int id = com.example.worlddomination.game.rendering.SourceSetupColorIndicators
                            .shapeId(color, state != 0);
                    if (!cachedShape.test(id)) throw new IllegalStateException("Missing setup color shape " + id);
                    loadedPortraitIds.add(id);
                }
            }
            for (int building = 0; building < 5; building++) {
                for (int state = 0; state < 2; state++) {
                    int id = com.example.worlddomination.game.rendering.SourceSetupBuildingIndicators
                            .shapeId(building, state != 0);
                    if (!cachedShape.test(id)) throw new IllegalStateException("Missing setup building shape " + id);
                    loadedPortraitIds.add(id);
                }
            }
            for (int id : new int[] {4580, 4582, 5819, 5822}) {
                if (!cachedShape.test(id)) throw new IllegalStateException("Missing setup control shape " + id);
                loadedPortraitIds.add(id);
            }
            for (int id : DIPLOMACY_PORTRAIT_CORNERS) {
                if (!cachedShape.test(id)) throw new IllegalStateException("Missing diplomacy corner shape " + id);
                loadedPortraitIds.add(id);
            }
            FlashAnimationTimeline loadedCenterUi = loadTimelineBySymbolId(scene, CENTER_UI_SYMBOL_ID);
            int researchFrame = loadedCenterUi.getFrameNumberForLabel("research") - 1;
            Map<Integer, FlashAnimationTimeline> researchChildren =
                    loadNestedTimelines(scene, loadedCenterUi, new int[]{researchFrame});
            for (int id : RESEARCH_PRIORITY_SHAPES) loadedPortraitIds.add(id);
            Map<Integer, ShapeOrigin> loadedShapeOrigins = new LinkedHashMap<>();
            packShapes(portraitPacker, loadedPortraitIds, loadedShapeOrigins);
            beforePortraitPublication.run();
            synchronized (loadLock) {
                if (disposed) return;
                timelines = Collections.singletonMap(LEADER_PORTRAITS_TIMELINE, portraits);
                centerUiTimeline = loadedCenterUi;
                nestedTimelines = Collections.unmodifiableMap(researchChildren);
                shapeOrigins = Collections.unmodifiableMap(
                        new LinkedHashMap<>(loadedShapeOrigins));
                portraitShapeIds = Collections.unmodifiableSet(
                        new LinkedHashSet<>(loadedPortraitIds));
                pendingSetupPortraitPacker = portraitPacker;
                setupPortraitSourceReady = true;
                portraitTransferred = true;
            }
            Gdx.graphics.requestRendering();
            afterPortraitPublication.run();
            if (disposed) return;

            Map<String, FlashAnimationTimeline> loadedTimelines = loadTimelines(scene);
            int massMediaFrame = loadedCenterUi.getFrameNumberForLabel("religion") - 1;
            int propagandaFrame = loadedCenterUi.getFrameNumberForLabel("propaganda2") - 1;
            int[] centerUiFrames = {researchFrame, massMediaFrame, propagandaFrame};
            Map<Integer, FlashAnimationTimeline> centerUiChildren =
                    new LinkedHashMap<>(researchChildren);
            centerUiChildren.putAll(loadNestedTimelines(scene, loadedCenterUi,
                    new int[]{massMediaFrame, propagandaFrame}));
            Map<Integer, FlashAnimationTimeline> flagChildren = loadNestedTimelines(scene,
                    loadedTimelines.get("flag_pole"));
            Map<Integer, FlashAnimationTimeline> earlyChildren =
                    new LinkedHashMap<>(centerUiChildren);
            earlyChildren.putAll(flagChildren);
            Set<Integer> loadedCenterUiArt = collectCenterUiArtworkIds(loadedCenterUi,
                    centerUiChildren, centerUiFrames,
                    cachedCenterUiArt);
            Set<Integer> loadedEarlyCenterUiArt = collectInitialCenterUiArtworkIds(
                    loadedCenterUi, centerUiChildren,
                    centerUiFrames,
                    cachedCenterUiArt);

            synchronized (loadLock) {
                if (disposed) {
                    return;
                }
                timelines = Collections.unmodifiableMap(loadedTimelines);
                nestedTimelines = Collections.unmodifiableMap(earlyChildren);
                centerUiTimeline = loadedCenterUi;
                centerUiArtworkIds = Collections.unmodifiableSet(loadedCenterUiArt);
            }

            Set<Integer> earlyShapeIds = collectSetupPortraitShapeIds(loadedTimelines, cachedShape);
            // Defeated portraits are needed by the gameplay HUD and restored matches.
            earlyShapeIds.addAll(collectPortraitShapeIds(
                    loadedTimelines.get(DEFEATED_LEADER_PORTRAITS_TIMELINE), cachedShape));
            for (int strip : RIVAL_COLOR_STRIPS) earlyShapeIds.add(strip);
            earlyShapeIds.add(RIVAL_REGARD_MASK);
            for (int text : RIVAL_MOOD_TEXT_SHAPES) earlyShapeIds.add(text);
            earlyShapeIds.addAll(loadedEarlyCenterUiArt);
            earlyShapeIds.addAll(collectFlagFamilyShapeIds(loadedTimelines, flagChildren,
                    cachedShape));
            earlyShapeIds.add(RIVAL_CEASEFIRE_BADGE_SHAPE_ID);
            earlyShapeIds.add(PORTRAIT_INSTRUCTION_PANEL_SHAPE_ID);
            earlyShapeIds.add(RIVAL_CONTAMINATION_BADGE_SHAPE_ID);
            earlyShapeIds.add(CONTROL_HAZARD_SHAPE_ID);
            earlyShapeIds.add(CITY_POPULATION_BACKDROP_SHAPE_ID);
            earlyShapeIds.removeAll(loadedPortraitIds);
            earlyUiPacker = new PixmapPacker(1024, 1024,
                    Pixmap.Format.RGBA8888, 2, true);
            packShapes(earlyUiPacker, earlyShapeIds, loadedShapeOrigins);
            synchronized (loadLock) {
                if (disposed) {
                    return;
                }
                shapeOrigins = Collections.unmodifiableMap(
                        new LinkedHashMap<>(loadedShapeOrigins));
                earlyPackedShapeIds = Collections.unmodifiableSet(
                        new LinkedHashSet<>(earlyShapeIds));
                pendingEarlyUiPacker = earlyUiPacker;
                earlyUiSourceReady = true;
                earlyUiTransferred = true;
            }
            Gdx.graphics.requestRendering();

            Map<Integer, FlashAnimationTimeline> loadedCityTimelines = loadCityTimelines(scene);
            Map<Integer, FlashAnimationTimeline> cityOverlays =
                    loadCityOverlayTimelines(scene, loadedCityTimelines);
            Map<Integer, FlashAnimationTimeline> loadedNestedTimelines =
                    new LinkedHashMap<>(earlyChildren);
            loadedNestedTimelines.putAll(loadNestedTimelines(scene,
                    loadedTimelines.get("buildings_antiAir")));
            loadedNestedTimelines.putAll(loadNestedTimelines(scene,
                    loadedTimelines.get("bioCloud")));
            loadedNestedTimelines.putAll(loadNestedTimelines(scene,
                    loadedTimelines.get("satellite")));
            loadedNestedTimelines.putAll(loadNestedTimelines(scene,
                    loadedTimelines.get("submarine")));
            // Rocket mask and tint are nested movie clips (790 and 795),
            // whose leaf shapes must be included in the battle atlas.
            loadedNestedTimelines.putAll(loadNestedTimelines(scene,
                    loadedTimelines.get("rocket")));
            loadedNestedTimelines.putAll(loadNestedTimelines(scene,
                    loadedTimelines.get("plane001_shadow")));
            loadedNestedTimelines.putAll(loadNestedTimelines(scene,
                    loadedTimelines.get("plane002_shadow")));
            loadedNestedTimelines.putAll(loadNestedTimelines(scene,
                    loadedTimelines.get("tank_noshade")));
            loadedNestedTimelines.putAll(loadNestedTimelines(scene,
                    loadedTimelines.get("chinook_shadow")));
            loadedNestedTimelines.putAll(loadNestedTimelines(scene,
                    loadedTimelines.get("apache_shadow")));
            loadedNestedTimelines.putAll(loadNestedTimelines(scene,
                    loadedTimelines.get(ACTION_BUILDINGS_TIMELINE)));
            loadedNestedTimelines.putAll(loadNestedTimelines(scene,
                    loadedTimelines.get("interface_center_slider_1")));
            loadedNestedTimelines.putAll(cityOverlays);
            synchronized (loadLock) {
                if (disposed) {
                    return;
                }
                timelines = Collections.unmodifiableMap(loadedTimelines);
                nestedTimelines = Collections.unmodifiableMap(loadedNestedTimelines);
                cityTimelines = Collections.unmodifiableMap(loadedCityTimelines);
            }

            packer = new PixmapPacker(1024, 1024,
                    Pixmap.Format.RGBA8888, 2, true);
            Set<Integer> battleShapeIds = collectShapeIds(loadedTimelines,
                    loadedNestedTimelines, cachedShape);
            battleShapeIds.addAll(loadedCenterUiArt);
            battleShapeIds.addAll(collectFrameShapeIds(loadedCenterUi,
                    new int[]{researchFrame, massMediaFrame},
                    cachedShape));
            battleShapeIds.removeAll(earlyShapeIds);
            battleShapeIds.removeAll(loadedPortraitIds);
            packShapes(packer, battleShapeIds, loadedShapeOrigins);
            if (battleShapeIds.contains(PARKED_SUBMARINE_BODY)
                    && battleShapeIds.contains(PARKED_SUBMARINE_TINT)) {
                packParkedSubmarineShapes(packer);
            }

            synchronized (loadLock) {
                if (disposed) {
                    return;
                }
                shapeOrigins = Collections.unmodifiableMap(
                        new LinkedHashMap<>(loadedShapeOrigins));
                pendingPacker = packer;
                sourceReady = true;
                battleTransferred = true;
            }
            Gdx.graphics.requestRendering();
        } catch (RuntimeException error) {
            synchronized (loadLock) {
                if (!disposed) {
                    loadFailure = error;
                }
            }
            Gdx.graphics.requestRendering();
        } finally {
            if (!portraitTransferred) {
                portraitPacker.dispose();
            }
            if (earlyUiPacker != null && !earlyUiTransferred) {
                earlyUiPacker.dispose();
            }
            if (packer != null && !battleTransferred) {
                packer.dispose();
            }
        }
    }

    private void uploadSetupPortraitAtlas() {
        PixmapPacker packer;
        synchronized (loadLock) {
            if (!setupPortraitSourceReady || pendingSetupPortraitPacker == null || disposed) {
                return;
            }
            packer = pendingSetupPortraitPacker;
            pendingSetupPortraitPacker = null;
            setupPortraitSourceReady = false;
        }

        TextureAtlas generatedAtlas;
        try {
            generatedAtlas = packer.generateTextureAtlas(TextureFilter.Linear,
                    TextureFilter.Linear, false);
        } finally {
            packer.dispose();
        }

        Map<Integer, TextureRegion> generatedRegions = new LinkedHashMap<>();
        for (int shapeId : portraitShapeIds) {
            TextureRegion region = generatedAtlas.findRegion(regionName(shapeId));
            if (region == null) {
                generatedAtlas.dispose();
                throw new IllegalStateException("Missing setup portrait atlas region for Flash shape "
                        + shapeId);
            }
            generatedRegions.put(shapeId, region);
        }

        synchronized (loadLock) {
            if (disposed) {
                generatedAtlas.dispose();
                return;
            }
            setupPortraitAtlas = generatedAtlas;
            setupPortraitRegions = Collections.unmodifiableMap(generatedRegions);
            setupPortraitsLoaded = true;
        }
    }

    private void uploadEarlyUiAtlas() {
        PixmapPacker packer;
        synchronized (loadLock) {
            if (!earlyUiSourceReady || pendingEarlyUiPacker == null || disposed) return;
            packer = pendingEarlyUiPacker;
            pendingEarlyUiPacker = null;
            earlyUiSourceReady = false;
        }
        TextureAtlas generatedAtlas;
        try {
            generatedAtlas = packer.generateTextureAtlas(TextureFilter.Linear,
                    TextureFilter.Linear, false);
        } finally {
            packer.dispose();
        }
        Map<Integer, TextureRegion> generatedRegions = new LinkedHashMap<>();
        for (int shapeId : earlyPackedShapeIds) {
            TextureRegion region = generatedAtlas.findRegion(regionName(shapeId));
            if (region == null) {
                generatedAtlas.dispose();
                throw new IllegalStateException("Missing early UI atlas region for Flash shape "
                        + shapeId);
            }
            generatedRegions.put(shapeId, region);
        }
        synchronized (loadLock) {
            if (disposed) {
                generatedAtlas.dispose();
                return;
            }
            earlyUiAtlas = generatedAtlas;
            earlyUiRegions = Collections.unmodifiableMap(generatedRegions);
            earlyUiLoaded = true;
        }
    }

    private void packShapes(PixmapPacker packer, Set<Integer> shapeIds,
                            Map<Integer, ShapeOrigin> origins) {
        float[] origin = new float[2];
        for (int shapeId : shapeIds) {
            if (disposed) {
                return;
            }
            Pixmap pixmap = decodeShape(shapeId, origin);
            origins.put(shapeId, new ShapeOrigin(origin[0], origin[1]));
            try {
                packer.pack(regionName(shapeId), pixmap);
            } finally {
                pixmap.dispose();
            }
        }
    }

    private void packParkedSubmarineShapes(PixmapPacker packer) {
        float[] unusedOrigin = new float[2];
        Pixmap body = decodeShape(PARKED_SUBMARINE_BODY, unusedOrigin);
        try {
            Pixmap tint = decodeShape(PARKED_SUBMARINE_TINT, unusedOrigin);
            try {
                int width = body.getWidth() + tint.getWidth() + 4 * PARKED_LEAF_PADDING;
                int height = Math.max(body.getHeight(), tint.getHeight()) + 2 * PARKED_LEAF_PADDING;
                Pixmap pair = new Pixmap(width, height, Pixmap.Format.RGBA8888);
                try {
                    pair.setBlending(Pixmap.Blending.None);
                    copyParkedLeaf(pair, body, PARKED_LEAF_PADDING, false);
                    copyParkedLeaf(pair, tint, body.getWidth() + 3 * PARKED_LEAF_PADDING, true);
                    packer.pack(PARKED_SUBMARINE_PAIR, pair);
                } finally {
                    pair.dispose();
                }
            } finally {
                tint.dispose();
            }
        } finally {
            body.dispose();
        }
    }

    private static void copyParkedLeaf(Pixmap pair, Pixmap leaf, int left, boolean tintRed) {
        int width = leaf.getWidth();
        int height = leaf.getHeight();
        for (int y = -1; y <= height; y++) {
            for (int x = -1; x <= width; x++) {
                int pixel = leaf.getPixel(Math.max(0, Math.min(x, width - 1)),
                        Math.max(0, Math.min(y, height - 1)));
                // The authored frame-one transform replaces RGB with red and preserves alpha.
                pair.drawPixel(left + x, PARKED_LEAF_PADDING + y,
                        tintRed ? (pixel & 255) | 0xff000000 : pixel);
            }
        }
    }

    private static Set<Integer> collectSetupPortraitShapeIds(
            Map<String, FlashAnimationTimeline> timelines) {
        return collectSetupPortraitShapeIds(timelines, OriginalFlashAnimationAssets::hasPackagedShape);
    }

    /** Portrait frames 1..19 plus the source remove-leader button, no map art. */
    static Set<Integer> collectPortraitShapeIds(FlashAnimationTimeline portraits,
                                                IntPredicate hasShapeAsset) {
        if (portraits == null) throw new IllegalArgumentException("Missing portrait timeline");
        if (portraits.getFrameCount() < SETUP_PORTRAIT_COUNT)
            throw new IllegalStateException("Incomplete source setup portraits");
        Set<Integer> shapes = new LinkedHashSet<>();
        for (int frameIndex = 0; frameIndex < SETUP_PORTRAIT_COUNT; frameIndex++) {
            FlashAnimationTimeline.Frame frame = portraits.getFrame(frameIndex);
            if (frame == null) throw new IllegalStateException("Missing source portrait " + frameIndex);
            for (FlashAnimationTimeline.Layer layer : frame.layers) {
                if (hasShapeAsset.test(layer.shapeId)) shapes.add(layer.shapeId);
            }
        }
        if (shapes.size() != SETUP_PORTRAIT_COUNT)
            throw new IllegalStateException("Expected nineteen distinct packaged portraits");
        if (hasShapeAsset.test(SETUP_REMOVE_LEADER_SHAPE_ID)) {
            shapes.add(SETUP_REMOVE_LEADER_SHAPE_ID);
        }
        return shapes;
    }

    static Set<Integer> collectSetupPortraitShapeIds(
            Map<String, FlashAnimationTimeline> timelines, IntPredicate hasShapeAsset) {
        FlashAnimationTimeline faces = timelines.get(LEADER_PORTRAITS_TIMELINE);
        Map<String, FlashAnimationTimeline> setupTimelines = new LinkedHashMap<>();
        if (faces != null) {
            setupTimelines.put(LEADER_PORTRAITS_TIMELINE, faces);
        }
        for (String linkage : EARLY_CITY_MARKER_LINKAGES) {
            FlashAnimationTimeline marker = timelines.get(linkage);
            if (marker != null) {
                setupTimelines.put(linkage, marker);
            }
        }
        Set<Integer> shapes = collectShapeIds(setupTimelines, Collections.emptyMap(), false,
                hasShapeAsset);
        if (hasShapeAsset.test(SETUP_REMOVE_LEADER_SHAPE_ID)) {
            shapes.add(SETUP_REMOVE_LEADER_SHAPE_ID);
        }
        return shapes;
    }

    static Set<Integer> collectFlagFamilyShapeIds(
            Map<String, FlashAnimationTimeline> timelines,
            Map<Integer, FlashAnimationTimeline> flagChildren,
            IntPredicate hasShapeAsset) {
        FlashAnimationTimeline flagPole = timelines.get("flag_pole");
        if (flagPole == null) {
            throw new IllegalStateException("Missing original flag_pole timeline");
        }
        return collectShapeIds(Collections.singletonMap("flag_pole", flagPole),
                flagChildren, false, hasShapeAsset);
    }

    private static Set<Integer> collectShapeIds(
            Map<String, FlashAnimationTimeline> timelines) {
        return collectShapeIds(timelines, true);
    }

    private static Set<Integer> collectShapeIds(
            Map<String, FlashAnimationTimeline> timelines, boolean includeRocketTrail) {
        return collectShapeIds(timelines, Collections.emptyMap(), includeRocketTrail);
    }

    private static Set<Integer> collectShapeIds(
            Map<String, FlashAnimationTimeline> timelines,
            Map<Integer, FlashAnimationTimeline> nestedTimelines) {
        return collectShapeIds(timelines, nestedTimelines, true);
    }

    private static Set<Integer> collectShapeIds(
            Map<String, FlashAnimationTimeline> timelines,
            Map<Integer, FlashAnimationTimeline> nestedTimelines,
            boolean includeRocketTrail) {
        return collectShapeIds(timelines, nestedTimelines, includeRocketTrail,
                OriginalFlashAnimationAssets::hasPackagedShape);
    }

    static Set<Integer> collectShapeIds(
            Map<String, FlashAnimationTimeline> timelines,
            Map<Integer, FlashAnimationTimeline> nestedTimelines,
            IntPredicate hasShapeAsset) {
        return collectShapeIds(timelines, nestedTimelines, true, hasShapeAsset);
    }

    private static Set<Integer> collectShapeIds(
            Map<String, FlashAnimationTimeline> timelines,
            Map<Integer, FlashAnimationTimeline> nestedTimelines,
            boolean includeRocketTrail, IntPredicate hasShapeAsset) {
        Set<Integer> shapeIds = new LinkedHashSet<>();
        if (includeRocketTrail) {
            shapeIds.add(ROCKET_TRAIL_SHAPE_ID);
        }
        for (FlashAnimationTimeline timeline : timelines.values()) {
            addShapeIds(shapeIds, timeline, hasShapeAsset);
        }
        for (FlashAnimationTimeline timeline : nestedTimelines.values()) {
            addShapeIds(shapeIds, timeline, hasShapeAsset);
        }
        return shapeIds;
    }

    private static void addShapeIds(Set<Integer> shapeIds,
                                    FlashAnimationTimeline timeline,
                                    IntPredicate hasShapeAsset) {
        for (int i = 0; i < timeline.getFrameCount(); i++) {
            FlashAnimationTimeline.Frame frame = timeline.getFrame(i);
            if (frame != null) {
                for (FlashAnimationTimeline.Layer layer : frame.layers) {
                    if (hasShapeAsset.test(layer.shapeId)) {
                        shapeIds.add(layer.shapeId);
                    }
                }
            }
        }
    }

    private static boolean hasPackagedShape(int shapeId) {
        return Gdx.files.internal(SHAPE_PATH + shapeId + ".svgz").exists();
    }

    private static boolean hasPackagedCenterUiArt(int assetId) {
        return hasPackagedShape(assetId)
                || Gdx.files.internal(TEXT_PATH + assetId + ".svgz").exists();
    }

    /** One shared parse for concurrent loaders; derived timelines never mutate the JSON tree. */
    static JsonValue loadSceneMetadata() {
        return SCENE_METADATA.get(() -> new JsonReader().parse(readCompressedUtf8(SCENE_PATH)));
    }

    static Map<String, FlashAnimationTimeline> loadTimelines(JsonValue scene) {
        float frameRate = scene.getFloat("fps");
        JsonValue symbols = scene.get("symbols");
        if (symbols == null || !symbols.isArray()) {
            throw new IllegalStateException("Original Flash scene has no symbols array");
        }

        Map<String, FlashAnimationTimeline> result = new LinkedHashMap<>();
        for (JsonValue symbol = symbols.child; symbol != null; symbol = symbol.next) {
            String linkage = symbol.getString("linkage", "");
            if (isRequiredLinkage(linkage)) {
                result.put(linkage, FlashAnimationTimeline.fromSymbol(symbol, frameRate));
            }
            if (symbol.getInt("id", -1) == ACTION_BUILDINGS_SYMBOL_ID) {
                result.put(ACTION_BUILDINGS_TIMELINE,
                        FlashAnimationTimeline.fromSymbol(symbol, frameRate));
            }
        }
        for (String linkage : REQUIRED_LINKAGES) {
            if (!result.containsKey(linkage)) {
                throw new IllegalStateException("Missing original Flash animation " + linkage);
            }
        }
        if (!result.containsKey(ACTION_BUILDINGS_TIMELINE)) {
            throw new IllegalStateException("Missing original Flash action-building timeline");
        }
        result.put(LEADER_PORTRAITS_TIMELINE,
                loadTimelineBySymbolId(scene, LEADER_PORTRAITS_SYMBOL_ID));
        result.put(DEFEATED_LEADER_PORTRAITS_TIMELINE,
                loadTimelineBySymbolId(scene, DEFEATED_LEADER_PORTRAITS_SYMBOL_ID));
        result.put(CONTROL_HAZARD_TIMELINE, loadTimelineBySymbolId(scene, 4486));
        result.put(HIDDEN_ORCA_TIMELINE, loadTimelineBySymbolId(scene, 5765));
        result.put(HIDDEN_NESSY_TIMELINE, loadTimelineBySymbolId(scene, 5720));
        return result;
    }

    static Map<Integer, FlashAnimationTimeline> loadNestedTimelines(
            JsonValue scene, FlashAnimationTimeline rootTimeline) {
        return loadNestedTimelines(scene, rootTimeline, null);
    }

    static Map<Integer, FlashAnimationTimeline> loadNestedTimelines(
            JsonValue scene, FlashAnimationTimeline rootTimeline, int[] rootFrameIndexes) {
        if (rootTimeline == null) {
            throw new IllegalStateException("Original Flash root timeline is missing");
        }
        JsonValue symbols = scene.get("symbols");
        Map<Integer, JsonValue> symbolDefinitions = new LinkedHashMap<>();
        for (JsonValue symbol = symbols.child; symbol != null; symbol = symbol.next) {
            symbolDefinitions.put(symbol.getInt("id"), symbol);
        }

        Map<Integer, FlashAnimationTimeline> result = new LinkedHashMap<>();
        Set<Integer> visited = new HashSet<>();
        Deque<Integer> pending = new ArrayDeque<>();
        enqueueChildSymbols(rootTimeline, pending, rootFrameIndexes);
        float frameRate = scene.getFloat("fps");
        while (!pending.isEmpty()) {
            int symbolId = pending.removeFirst();
            if (!visited.add(symbolId)) {
                continue;
            }
            JsonValue definition = symbolDefinitions.get(symbolId);
            JsonValue sourceTimeline = definition == null ? null : definition.get("timeline");
            JsonValue frames = sourceTimeline == null ? null : sourceTimeline.get("frames");
            if (frames == null || !frames.isArray()) {
                continue;
            }
            FlashAnimationTimeline nested = FlashAnimationTimeline.fromSymbol(
                    definition, frameRate);
            result.put(symbolId, nested);
            enqueueChildSymbols(nested, pending);
        }
        return result;
    }

    private static void enqueueChildSymbols(FlashAnimationTimeline timeline,
                                            Deque<Integer> pending) {
        enqueueChildSymbols(timeline, pending, null);
    }

    private static void enqueueChildSymbols(FlashAnimationTimeline timeline,
                                            Deque<Integer> pending, int[] frameIndexes) {
        int frameCount = frameIndexes == null ? timeline.getFrameCount() : frameIndexes.length;
        for (int index = 0; index < frameCount; index++) {
            int frameIndex = frameIndexes == null ? index : frameIndexes[index];
            FlashAnimationTimeline.Frame frame = timeline.getFrame(frameIndex);
            if (frame == null) {
                continue;
            }
            for (FlashAnimationTimeline.Layer layer : frame.layers) {
                pending.addLast(layer.shapeId);
            }
        }
    }

    static FlashAnimationTimeline loadTimelineBySymbolId(JsonValue scene, int symbolId) {
        JsonValue symbols = scene.get("symbols");
        for (JsonValue symbol = symbols == null ? null : symbols.child;
             symbol != null; symbol = symbol.next) {
            if (symbol.getInt("id", -1) == symbolId) {
                return FlashAnimationTimeline.fromSymbol(symbol, scene.getFloat("fps"));
            }
        }
        throw new IllegalStateException("Missing original Flash symbol " + symbolId);
    }

    static Map<Integer, FlashAnimationTimeline> loadCityTimelines(JsonValue scene) {
        Map<Integer, FlashAnimationTimeline> result = new LinkedHashMap<>();
        for (int symbolId : CITY_SYMBOL_IDS) {
            result.put(symbolId, loadTimelineBySymbolId(scene, symbolId));
        }
        return result;
    }

    static Map<Integer, FlashAnimationTimeline> loadCityOverlayTimelines(
            JsonValue scene, Map<Integer, FlashAnimationTimeline> cityTimelines) {
        Map<Integer, FlashAnimationTimeline> result = new LinkedHashMap<>();
        for (FlashAnimationTimeline city : cityTimelines.values()) {
            FlashAnimationTimeline.Frame firstFrame = city.getFrame(0);
            if (firstFrame == null) {
                continue;
            }
            for (FlashAnimationTimeline.Layer layer : firstFrame.layers) {
                if (!"bulletHoles".equals(layer.name)
                        && !"propagandaBeams".equals(layer.name)
                        && !"propagandaBeams2".equals(layer.name)) {
                    continue;
                }
                if (!result.containsKey(layer.shapeId)) {
                    FlashAnimationTimeline overlay = loadTimelineBySymbolId(
                            scene, layer.shapeId);
                    result.put(layer.shapeId, overlay);
                    result.putAll(loadNestedTimelines(scene, overlay));
                }
            }
        }
        return result;
    }

    private static Set<Integer> collectFrameShapeIds(FlashAnimationTimeline timeline,
                                                      int[] frameIndexes,
                                                      IntPredicate hasShapeAsset) {
        Set<Integer> shapeIds = new LinkedHashSet<>();
        for (int frameIndex : frameIndexes) {
            FlashAnimationTimeline.Frame frame = timeline.getFrame(frameIndex);
            if (frame == null) {
                continue;
            }
            for (FlashAnimationTimeline.Layer layer : frame.layers) {
                if (hasShapeAsset.test(layer.shapeId)) {
                    shapeIds.add(layer.shapeId);
                }
            }
        }
        return shapeIds;
    }

    static Set<Integer> collectCenterUiArtworkIds(
            FlashAnimationTimeline centerUi,
            Map<Integer, FlashAnimationTimeline> nestedTimelines,
            int[] frameIndexes, IntPredicate hasArtwork) {
        Set<Integer> shapeIds = collectShapeIds(Collections.emptyMap(), nestedTimelines,
                false, hasArtwork);
        shapeIds.addAll(collectFrameShapeIds(centerUi, frameIndexes, hasArtwork));
        return shapeIds;
    }

    static Set<Integer> excludeAlreadyPackedShapes(Set<Integer> atlasShapeIds,
                                                    Set<Integer> setupPortraitShapeIds,
                                                    Set<Integer> earlyCenterUiShapeIds) {
        Set<Integer> remaining = new LinkedHashSet<>(atlasShapeIds);
        remaining.removeAll(setupPortraitShapeIds);
        remaining.removeAll(earlyCenterUiShapeIds);
        return remaining;
    }

    static Set<Integer> collectInitialCenterUiArtworkIds(
            FlashAnimationTimeline centerUi,
            Map<Integer, FlashAnimationTimeline> nestedTimelines,
            int[] frameIndexes, IntPredicate hasArtwork) {
        Set<Integer> shapeIds = new LinkedHashSet<>();
        Set<Long> visitedFrames = new HashSet<>();
        for (int frameIndex : frameIndexes) {
            collectInitialCenterUiFrame(centerUi, frameIndex, nestedTimelines,
                    hasArtwork, shapeIds, visitedFrames, 0);
        }
        return shapeIds;
    }

    private static void collectInitialCenterUiFrame(
            FlashAnimationTimeline timeline, int frameIndex,
            Map<Integer, FlashAnimationTimeline> nestedTimelines,
            IntPredicate hasArtwork, Set<Integer> shapeIds, Set<Long> visitedFrames,
            int depth) {
        if (timeline == null || depth > 20) {
            return;
        }
        FlashAnimationTimeline.Frame frame = timeline.getFrame(frameIndex);
        if (frame == null) {
            return;
        }
        long visitKey = ((long) timeline.symbolId << 32) | (frameIndex & 0xffffffffL);
        if (!visitedFrames.add(visitKey)) {
            return;
        }
        for (FlashAnimationTimeline.Layer layer : frame.layers) {
            if (isDynamicCenterUiText(layer.name)) {
                continue;
            }
            if (hasArtwork.test(layer.shapeId)) {
                shapeIds.add(layer.shapeId);
            }
            FlashAnimationTimeline nested = nestedTimelines.get(layer.shapeId);
            if (nested == null || nested.getFrameCount() == 0) {
                continue;
            }
            if (isResearchLayer(layer.name)) {
                for (int level = 0; level < 3; level++) {
                    collectInitialCenterUiFrame(nested, level, nestedTimelines,
                            hasArtwork, shapeIds, visitedFrames, depth + 1);
                    int selectedFrame = level + 4;
                    if (selectedFrame < nested.getFrameCount()) {
                        collectInitialCenterUiFrame(nested, selectedFrame, nestedTimelines,
                                hasArtwork, shapeIds, visitedFrames, depth + 1);
                    }
                }
                int completedFrame = nested.getFrameNumberForLabel("allInvented") - 1;
                if (completedFrame >= 0 && completedFrame > 6) {
                    collectInitialCenterUiFrame(nested, completedFrame, nestedTimelines,
                            hasArtwork, shapeIds, visitedFrames, depth + 1);
                }
            } else if ("MC1".equals(layer.name)) {
                for (int nestedIndex = 0; nestedIndex < nested.getFrameCount(); nestedIndex++) {
                    collectInitialCenterUiFrame(nested, nestedIndex, nestedTimelines,
                            hasArtwork, shapeIds, visitedFrames, depth + 1);
                }
            } else {
                collectInitialCenterUiFrame(nested, 0, nestedTimelines, hasArtwork,
                        shapeIds, visitedFrames, depth + 1);
            }
        }
    }

    private static boolean isDynamicCenterUiText(String name) {
        return name != null && (name.startsWith("text") || name.startsWith("txt"));
    }

    private static boolean isResearchLayer(String name) {
        return name != null && name.length() == 5
                && name.startsWith("tech") && name.charAt(4) >= '1' && name.charAt(4) <= '7';
    }

    static Pixmap decodeShape(int shapeId, float[] origin) {
        String path = Gdx.files.internal(SHAPE_PATH + shapeId + ".svgz").exists()
                ? SHAPE_PATH : TEXT_PATH;
        String svg = readCompressedUtf8(path + shapeId + ".svgz");
        parseRegistrationOrigin(svg, origin);
        if (isSetupBuildingShape(shapeId)) return decodeSetupBuildingShape(svg, shapeId);
        int dataStart = svg.indexOf(WEBP_PREFIX);
        if (dataStart < 0) {
            // The source uses this gray vector as a mask over a white fill.
            // Rasterize its authored alpha with the visible fill's RGB.
            if (shapeId == RIVAL_REGARD_MASK) svg = svg.replace("#555555", "#ffffff");
            return decodeVectorShape(svg, shapeId);
        }
        dataStart += WEBP_PREFIX.length();
        int dataEnd = svg.indexOf('"', dataStart);
        if (dataEnd < 0) {
            throw new IllegalStateException("Flash shape has a malformed WebP URI: " + shapeId);
        }

        byte[] webp = Base64.decode(svg.substring(dataStart, dataEnd), Base64.NO_WRAP);
        Bitmap bitmap = BitmapFactory.decodeByteArray(webp, 0, webp.length);
        if (bitmap == null) {
            throw new IllegalStateException("Android could not decode Flash shape " + shapeId);
        }
        try {
            return copyBitmapToPixmap(bitmap);
        } finally {
            bitmap.recycle();
        }
    }

    // These ten source SVGs each contain a background and an independent icon
    // pattern. The generic embedded-WebP path handles only one image.
    private static boolean isSetupBuildingShape(int id) {
        switch (id) {
            case 5844: case 5845: case 5836: case 5837: case 5840:
            case 5841: case 5831: case 5833: case 5848: case 5849: return true;
            default: return false;
        }
    }

    private static Pixmap decodeSetupBuildingShape(String svg, int id) {
        // Icon pattern positions are relative to the SVG's raster origin;
        // the image dimensions and path bounds come from the authored SVG.
        final float[] spec;
        switch (id) {
            case 5844: spec = new float[]{.5f,2.2f,.75f,.75f,31.5f,28.5f}; break;
            case 5845: spec = new float[]{6.6f,6.45f,1f,1f,42f,38f}; break;
            case 5836: spec = new float[]{5.5f,2f,.7514f,.7513f,26.3f,29.3f}; break;
            case 5837: spec = new float[]{10.1f,6.1f,1f,1f,35f,39f}; break;
            case 5840: spec = new float[]{5.5f,2f,.75f,.75f,27f,30f}; break;
            case 5841: spec = new float[]{12.5f,6.5f,1f,1f,36f,40f}; break;
            case 5831: spec = new float[]{4.25f,2.7f,.75f,.75f,27.75f,31.5f}; break;
            case 5833: spec = new float[]{9.1f,6.45f,1f,1f,37f,42f}; break;
            case 5848: spec = new float[]{5.25f,2.8f,.75f,.75f,28.5f,29.25f}; break;
            case 5849: spec = new float[]{10.5f,5.95f,1f,1f,38f,39f}; break;
            default: throw new IllegalArgumentException("Not a setup building shape " + id);
        }
        Bitmap background = null, icon = null, composed = null;
        try {
            int start = svg.indexOf(WEBP_PREFIX);
            if (start < 0) throw new IllegalStateException("Missing setup background " + id);
            int end = svg.indexOf('"', start + WEBP_PREFIX.length());
            if (end < 0) throw new IllegalStateException("Malformed setup background " + id);
            byte[] bytes = Base64.decode(svg.substring(start + WEBP_PREFIX.length(), end), Base64.NO_WRAP);
            background = BitmapFactory.decodeByteArray(bytes, 0, bytes.length);
            start = svg.indexOf(WEBP_PREFIX, end);
            if (start < 0) throw new IllegalStateException("Missing setup icon " + id);
            end = svg.indexOf('"', start + WEBP_PREFIX.length());
            if (end < 0 || svg.indexOf(WEBP_PREFIX, end) >= 0)
                throw new IllegalStateException("Unexpected setup image count " + id);
            bytes = Base64.decode(svg.substring(start + WEBP_PREFIX.length(), end), Base64.NO_WRAP);
            icon = BitmapFactory.decodeByteArray(bytes, 0, bytes.length);
            if (background == null || icon == null) throw new IllegalStateException("Invalid setup image " + id);
            composed = Bitmap.createBitmap(background.getWidth(), background.getHeight(), Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(composed);
            canvas.drawBitmap(background, 0f, 0f, null);
            canvas.save();
            canvas.clipRect(spec[0], spec[1], spec[0] + spec[4], spec[1] + spec[5]);
            canvas.drawBitmap(icon, null, new RectF(spec[0], spec[1],
                    spec[0] + icon.getWidth() * spec[2], spec[1] + icon.getHeight() * spec[3]), null);
            canvas.restore();
            return copyBitmapToPixmap(composed);
        } finally {
            if (background != null) background.recycle();
            if (icon != null) icon.recycle();
            if (composed != null) composed.recycle();
        }
    }

    private static Pixmap decodeVectorShape(String source, int shapeId) {
        final SVG svg;
        try {
            svg = SVG.getFromString(source);
        } catch (SVGParseException error) {
            throw new IllegalStateException("Could not parse original Flash vector shape "
                    + shapeId, error);
        }

        float documentWidth = svg.getDocumentWidth();
        float documentHeight = svg.getDocumentHeight();
        if (documentWidth <= 0f || documentHeight <= 0f
                || Float.isNaN(documentWidth) || Float.isNaN(documentHeight)
                || Float.isInfinite(documentWidth) || Float.isInfinite(documentHeight)) {
            throw new IllegalStateException("Original Flash vector shape has invalid dimensions: "
                    + shapeId);
        }

        int width = Math.max(1, (int) Math.ceil(documentWidth));
        int height = Math.max(1, (int) Math.ceil(documentHeight));
        Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        try {
            svg.renderToCanvas(new Canvas(bitmap));
            return copyBitmapToPixmap(bitmap);
        } catch (RuntimeException error) {
            throw new IllegalStateException("Could not rasterize original Flash vector shape "
                    + shapeId, error);
        } finally {
            bitmap.recycle();
        }
    }

    static Pixmap copyBitmapToPixmap(Bitmap bitmap) {
        int width = bitmap.getWidth();
        int height = bitmap.getHeight();
        Pixmap pixmap = new Pixmap(width, height, Pixmap.Format.RGBA8888);
        try {
            int[] argbPixels = new int[width * height];
            bitmap.getPixels(argbPixels, 0, width, 0, 0, width, height);
            ByteBuffer rgbaPixels = pixmap.getPixels();
            ArgbPixelTransfer.intoRgba8888(argbPixels, rgbaPixels);
            rgbaPixels.position(0);
            return pixmap;
        } catch (RuntimeException | Error error) {
            pixmap.dispose();
            throw error;
        }
    }

    static String readCompressedUtf8(String path) {
        // The three-character sidecar suffix applies to .gz metadata only.
        // A .svgz path would otherwise probe a nonexistent .s file for every shape.
        if (path.endsWith(".gz")) {
            String unpackedPath = path.substring(0, path.length() - 3);
            FileHandle unpackedAsset = Gdx.files.internal(unpackedPath);
            if (unpackedAsset.exists()) {
                return unpackedAsset.readString("UTF-8");
            }
        }
        try (InputStream asset = Gdx.files.internal(path).read();
             InputStream gzip = new GZIPInputStream(asset);
             Reader reader = new InputStreamReader(gzip, StandardCharsets.UTF_8)) {
            char[] chars = new char[8192];
            StringBuilder text = new StringBuilder();
            int count;
            while ((count = reader.read(chars)) != -1) {
                text.append(chars, 0, count);
            }
            return text.toString();
        } catch (IOException error) {
            throw new IllegalStateException("Could not read original Flash asset " + path, error);
        }
    }

    private static boolean isRequiredLinkage(String linkage) {
        for (String required : REQUIRED_LINKAGES) {
            if (required.equals(linkage)) {
                return true;
            }
        }
        return false;
    }

    private static String regionName(int shapeId) {
        // PixmapPacker interprets a trailing _<number> as an atlas index by default.
        return "flashshape" + shapeId;
    }

    static void parseRegistrationOrigin(String svg, float[] output) {
        if (output == null || output.length < 2) {
            throw new IllegalArgumentException("Two registration-origin values are required");
        }
        output[0] = 0f;
        output[1] = 0f;
        if (svg == null) {
            return;
        }
        int groupStart = svg.indexOf("<g");
        int groupEnd = groupStart < 0 ? -1 : svg.indexOf('>', groupStart);
        int transformStart = groupStart < 0 ? -1 : svg.indexOf("transform", groupStart);
        if (transformStart < 0 || groupEnd < transformStart) {
            return;
        }
        int matrixStart = svg.indexOf("matrix(", transformStart);
        int matrixEnd = matrixStart < 0 ? -1 : svg.indexOf(')', matrixStart);
        if (matrixEnd < 0 || matrixEnd > groupEnd) {
            return;
        }
        String[] components = svg.substring(matrixStart + 7, matrixEnd)
                .trim().split("[,\\s]+");
        if (components.length != 6) {
            return;
        }
        try {
            output[0] = -Float.parseFloat(components[4]);
            output[1] = -Float.parseFloat(components[5]);
        } catch (NumberFormatException ignored) {
            output[0] = 0f;
            output[1] = 0f;
        }
    }

    @Override
    public void dispose() {
        synchronized (loadLock) {
            disposed = true;
            if (pendingPacker != null) {
                pendingPacker.dispose();
                pendingPacker = null;
            }
            if (pendingSetupPortraitPacker != null) {
                pendingSetupPortraitPacker.dispose();
                pendingSetupPortraitPacker = null;
            }
            if (pendingEarlyUiPacker != null) {
                pendingEarlyUiPacker.dispose();
                pendingEarlyUiPacker = null;
            }
            if (atlas != null) {
                atlas.dispose();
                atlas = null;
            }
            if (setupPortraitAtlas != null) {
                setupPortraitAtlas.dispose();
                setupPortraitAtlas = null;
            }
            if (earlyUiAtlas != null) {
                earlyUiAtlas.dispose();
                earlyUiAtlas = null;
            }
            shapeRegions = Collections.emptyMap();
            parkedSubmarineBody = null;
            parkedSubmarineTint = null;
            setupPortraitRegions = Collections.emptyMap();
            earlyUiRegions = Collections.emptyMap();
            portraitShapeIds = Collections.emptySet();
            earlyPackedShapeIds = Collections.emptySet();
            shapeOrigins = Collections.emptyMap();
            nestedTimelines = Collections.emptyMap();
            cityTimelines = Collections.emptyMap();
            loaded = false;
            setupPortraitsLoaded = false;
            earlyUiLoaded = false;
            timelines = Collections.emptyMap();
        }
        loaderThread.interrupt();
    }
}
