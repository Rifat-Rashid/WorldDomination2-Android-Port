package com.example.worlddomination.game.rendering;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.graphics.glutils.ShaderProgram;
import com.badlogic.gdx.math.Rectangle;
import com.example.worlddomination.game.assets.OriginalFlashAnimationAssets;
import com.example.worlddomination.game.assets.OriginalCityAssets;
import com.example.worlddomination.game.assets.OriginalCityAssets.Frame;
import com.example.worlddomination.game.simulation.CityState;
import com.example.worlddomination.game.simulation.GameState;
import com.example.worlddomination.game.simulation.WeaponId;
import com.example.worlddomination.game.simulation.ReferenceRandom;
import com.example.worlddomination.game.ui.BattlefieldCityLayout;
import com.example.worlddomination.game.ui.BattlefieldCitySelection;

import java.util.List;
import java.util.ArrayList;
import java.util.Arrays;

/** Draws source city artwork in the recovered back-to-front depth order. */
public final class BattlefieldCityRenderer {
    private static final String PROPAGANDA_TINT_VERTEX_SHADER =
            "attribute vec4 a_position;\n"
                    + "attribute vec4 a_color;\n"
                    + "attribute vec2 a_texCoord0;\n"
                    + "uniform mat4 u_projTrans;\n"
                    + "varying vec4 v_color;\n"
                    + "varying vec2 v_texCoords;\n"
                    + "void main() {\n"
                    + "  v_color = a_color;\n"
                    + "  v_color.a *= 255.0 / 254.0;\n"
                    + "  v_texCoords = a_texCoord0;\n"
                    + "  gl_Position = u_projTrans * a_position;\n"
                    + "}\n";
    private static final String PROPAGANDA_TINT_FRAGMENT_SHADER =
            "#ifdef GL_ES\n"
                    + "precision mediump float;\n"
                    + "#endif\n"
                    + "varying vec4 v_color;\n"
                    + "varying vec2 v_texCoords;\n"
                    + "uniform sampler2D u_texture;\n"
                    + "uniform vec4 u_flashMultipliers;\n"
                    + "uniform vec4 u_flashAdditions;\n"
                    + "void main() {\n"
                    + "  vec4 source = texture2D(u_texture, v_texCoords);\n"
                    + "  vec4 transformed = clamp(source * u_flashMultipliers"
                    + " + u_flashAdditions, 0.0, 1.0);\n"
                    + "  gl_FragColor = transformed * v_color;\n"
                    + "}\n";
    private static final int[] CITY_RENDER_ORDER = BattlefieldCityLayout.cityRenderOrder();
    private static final int CITY_COUNT = BattlefieldCityLayout.PLAYER_COUNT
            * BattlefieldCityLayout.CITIES_PER_PLAYER;
    private static final FlashColorTransform[] PLAYER_TINTS = createPlayerTints();
    private static final int BULLET_HOLES_LAST_FRAME = 16;
    private static final int CITY_REMOVES_BULLET_HOLES_FRAME = 20;
    private static final int LAST_DUST_FRAME = 49; // explosion_dust stops at frame 50.

    private final OriginalCityAssets cityAssets;
    private final OriginalFlashAnimationAssets flashAssets;
    private final CityBioloadCloudRenderer bioloadCloudRenderer;
    private final BattlefieldCityOrderMarkerRenderer orderMarkerRenderer;
    private final SourceCityPopulationPopup populationPopup = new SourceCityPopulationPopup();
    private final PresentationState canonicalState = new PresentationState();
    private final PresentationState battleState = new PresentationState();
    private PresentationState activeState = canonicalState;
    // Drawing and callbacks share the active presentation without recreating cached artwork.
    private CityShrinkSequence[] citySequences = canonicalState.citySequences;
    private CityPropagandaBeamSequence[] propagandaSequences = canonicalState.propagandaSequences;
    private int[] trackedTargets = canonicalState.trackedTargets;
    private SourceCityImpactState[] sourceImpacts = canonicalState.sourceImpacts;
    private List<List<CityDust>> sourceDust = canonicalState.sourceDust;
    private int[] sourceDustNames = canonicalState.sourceDustNames;
    private int[] nextChildDepth = canonicalState.nextChildDepth;
    private int[] hiddenExplosionFrames = canonicalState.hiddenExplosionFrames;
    private int[] hiddenExplosionDepths = canonicalState.hiddenExplosionDepths;
    private List<CityDust> dustCleanupQueue = canonicalState.dustCleanupQueue;
    private final Rectangle[] hitBounds = new Rectangle[CITY_COUNT];
    private final boolean[] hitVisible = new boolean[CITY_COUNT];
    private final Rectangle drawBounds = new Rectangle();
    @SuppressWarnings("unchecked")
    private final SourceDisplayList.Entry<BattlefieldDisplayState.Item>[] capturedCityEntries =
            new SourceDisplayList.Entry[CITY_COUNT];
    private final int[] capturedCityDepths = new int[CITY_COUNT];
    private int capturedCityCount;
    private boolean cityFrameCaptured;
    private final FlashAffineTransform[] beamTransforms = createBeamTransforms();
    private ShaderProgram propagandaTintShader;
    private boolean propagandaTintShaderChecked;

    public BattlefieldCityRenderer(OriginalCityAssets cityAssets,
                                   OriginalFlashAnimationAssets flashAssets) {
        this.cityAssets = cityAssets;
        this.flashAssets = flashAssets;
        bioloadCloudRenderer = new CityBioloadCloudRenderer(flashAssets);
        orderMarkerRenderer = new BattlefieldCityOrderMarkerRenderer(flashAssets);
        for (int address = 0; address < CITY_COUNT; address++) {
            hitBounds[address] = new Rectangle();
        }
    }

    private static final class PresentationState {
        final CityShrinkSequence[] citySequences = new CityShrinkSequence[CITY_COUNT];
        final CityPropagandaBeamSequence[] propagandaSequences =
                new CityPropagandaBeamSequence[CITY_COUNT];
        // Zero is stopped. One is the empty first frame after play() and before host advance.
        final int[] bulletHolesFrames = new int[CITY_COUNT];
        final int[] trackedTargets = new int[CITY_COUNT];
        final SourceCityImpactState[] sourceImpacts = new SourceCityImpactState[CITY_COUNT];
        final List<List<CityDust>> sourceDust = new ArrayList<>(CITY_COUNT);
        final int[] sourceDustNames = new int[CITY_COUNT];
        final int[] nextChildDepth = new int[CITY_COUNT];
        final int[] hiddenExplosionFrames = new int[CITY_COUNT];
        final int[] hiddenExplosionDepths = new int[CITY_COUNT];
        final List<CityDust> dustCleanupQueue = new ArrayList<>();

        PresentationState() {
            Arrays.fill(sourceDustNames, -1);
            Arrays.fill(nextChildDepth, Integer.MIN_VALUE);
            Arrays.fill(hiddenExplosionFrames, -1);
            Arrays.fill(hiddenExplosionDepths, -1);
            for (int address = 0; address < CITY_COUNT; address++) {
                citySequences[address] = new CityShrinkSequence();
                propagandaSequences[address] = new CityPropagandaBeamSequence();
                sourceDust.add(new ArrayList<>());
                trackedTargets[address] = Integer.MIN_VALUE;
            }
        }
    }

    private void activate(PresentationState state) {
        activeState = state;
        citySequences = state.citySequences;
        propagandaSequences = state.propagandaSequences;
        trackedTargets = state.trackedTargets;
        sourceImpacts = state.sourceImpacts;
        sourceDust = state.sourceDust;
        sourceDustNames = state.sourceDustNames;
        nextChildDepth = state.nextChildDepth;
        hiddenExplosionFrames = state.hiddenExplosionFrames;
        hiddenExplosionDepths = state.hiddenExplosionDepths;
        dustCleanupQueue = state.dustCleanupQueue;
    }

    private void resetActive(GameState game, boolean snapshotFrames) {
        clearSourceImpacts();
        for (int address = 0; address < CITY_COUNT; address++) {
            CityState city = cityAt(game, address);
            int frameNumber = city == null ? -1 : city.getArtworkFrame();
            if (snapshotFrames && city != null) {
                frameNumber = game.getBattlePresentationCity(
                        address / BattlefieldCityLayout.CITIES_PER_PLAYER,
                        address % BattlefieldCityLayout.CITIES_PER_PLAYER).artworkFrame;
            }
            citySequences[address].reset(frameNumber);
            propagandaSequences[address].reset();
            trackedTargets[address] = frameNumber;
        }
    }

    /** Freezes the post-resolution canonical presentation and opens a fresh source battle. */
    public void beginBattle(GameState game) {
        activate(canonicalState);
        resetActive(game, false);
        bioloadCloudRenderer.beginBattle(game);
        activate(battleState);
        resetActive(game, true);
        for (GameState.PropagandaEvent event : game.getLastTurnPropagandaEvents()) {
            int target = cityAddress(event.targetPlayerId, event.targetCityIndex);
            beginSourceTankCity(game, target);
            for (int index = 0; index < BattlefieldCityLayout.CITIES_PER_PLAYER; index++) {
                GameState.BattleCitySnapshot recipient =
                        game.getBattlePresentationCity(event.attackerPlayerId, index);
                if (recipient.populationMillions > 0 && !recipient.propagandaExcluded)
                    beginSourceTankCity(game, cityAddress(event.attackerPlayerId, index));
            }
        }
    }

    /** Discards battle-only transitions without advancing the canonical presentation. */
    public void endBattle() {
        clearCapturedCityFrame();
        activate(battleState);
        clearSourceImpacts();
        for (CityPropagandaBeamSequence sequence : propagandaSequences) sequence.reset();
        bioloadCloudRenderer.endBattle();
        activate(canonicalState);
    }

    public boolean isBattleActive() { return activeState == battleState; }

    /** View.updateCities creates only snapshot clouds before constructing battle units. */
    public void beginSourceBiologicalPlayback(GameState game, ReferenceRandom random) {
        if (!isBattleActive()) throw new IllegalStateException("No isolated battle city state");
        for (int address = 0; address < CITY_COUNT; address++) {
            bioloadCloudRenderer.useSourceCity(address);
            GameState.BattleCitySnapshot city = game.getBattlePresentationCity(
                    address / BattlefieldCityLayout.CITIES_PER_PLAYER,
                    address % BattlefieldCityLayout.CITIES_PER_PLAYER);
            if (city.bioloaded) createSourceBiologicalCloud(game, address, random, false);
        }
    }

    /** Unit rocket/bomb callbacks update the city before creating biological children. */
    public void applySourceProjectileImpact(GameState game, int address, double casualties,
                                            boolean biologicalPayload,
                                            ReferenceRandom random) {
        applySourceTankImpact(address, casualties, random);
        GameState.BattleCitySnapshot city = game.getBattlePresentationCity(
                address / BattlefieldCityLayout.CITIES_PER_PLAYER,
                address % BattlefieldCityLayout.CITIES_PER_PLAYER);
        if (biologicalPayload && city.bioloadInBattle)
            createSourceBiologicalCloud(game, address, random, true);
    }

    private void createSourceBiologicalCloud(GameState game, int address, ReferenceRandom random,
                                             boolean duringUnitVisit) {
        int depth = bioloadCloudRenderer.isSourceAttached(address)
                ? bioloadCloudRenderer.getSourceDepth(address) : allocateChildDepth(game, address);
        bioloadCloudRenderer.createSourceCloud(address, depth, random, duringUnitVisit);
    }

    private int allocateChildDepth(GameState game, int address) {
        initializeChildDepth(game, address);
        if (nextChildDepth[address] == Integer.MIN_VALUE)
            throw new IllegalStateException("Source city artwork is not loaded");
        return nextChildDepth[address]++;
    }

    private void initializeChildDepth(GameState game, int address) {
        if (nextChildDepth[address] == Integer.MIN_VALUE) {
            int next = 0;
            if (flashAssets != null && game != null) {
                FlashAnimationTimeline timeline = flashAssets.getCityTimeline(
                        game.getPlayerState(address / BattlefieldCityLayout.CITIES_PER_PLAYER)
                                .getReligionCode());
                if (timeline == null) return;
                FlashAnimationTimeline.Frame frame = timeline == null ? null
                        : timeline.getFrame(citySequences[address].getFrameNumber() - 1);
                if (frame != null)
                    for (FlashAnimationTimeline.Layer layer : frame.layers)
                        next = Math.max(next, layer.depth + 1);
            }
            nextChildDepth[address] = next;
        }
    }

    /** Hits current presentation frames using the phone reference's island and depth dispatch. */
    public int hitTest(float x, float y, Rectangle mapBounds, GameState game) {
        if (game == null || !mapBounds.contains(x, y)) {
            return -1;
        }
        for (int address = 0; address < CITY_COUNT; address++) {
            int playerId = address / BattlefieldCityLayout.CITIES_PER_PLAYER;
            int cityIndex = address % BattlefieldCityLayout.CITIES_PER_PLAYER;
            GameState.PlayerState owner = game.getPlayerState(playerId);
            CityState city = owner == null ? null : owner.getCity(cityIndex);
            CityShrinkSequence sequence = citySequences[address];
            int frameNumber = sequence.getFrameNumber();
            Frame frame = city == null || frameNumber < 1
                    ? null : cityAssets.getFrame(owner.getReligionCode(), frameNumber);
            hitVisible[address] = frame != null;
            if (frame != null) {
                CitySpriteHitGeometry.setBounds(hitBounds[address], mapBounds, playerId,
                        cityIndex, frame.offsetX, frame.offsetY,
                        frame.region.getRegionWidth(), frame.region.getRegionHeight(),
                        cityAssets.getArtworkScale());
            }
        }
        return CitySpriteHitGeometry.hitTest(x, y, mapBounds,
                hitBounds, hitVisible, CITY_RENDER_ORDER);
    }

    /** Seeds presentation frames when a match starts, without animating initial cities. */
    public void reset(GameState game) {
        activate(battleState);
        resetActive(game, false);
        activate(canonicalState);
        resetActive(game, false);
        bioloadCloudRenderer.resetBoth(game);
    }

    /** Presenter.doPropaganda visits each target, then the sender's cities in reverse keys. */
    public void playPropagandaEvents(GameState game, ReferenceRandom random) {
        for (GameState.PropagandaEvent event : game.getLastTurnPropagandaEvents()) {
            int target = cityAddress(event.targetPlayerId, event.targetCityIndex);
            applySourceTankImpact(target, 0, random);
            applySourceTankImpact(target, event.transferredMillions, random);
            propagandaSequences[target].play(event.targetLossSequenceIndex,
                    game.getPlayerState(event.attackerPlayerId).getPlayerColor());
            refreshSourceCityArtwork(target);

            for (int index = BattlefieldCityLayout.CITIES_PER_PLAYER - 1; index >= 0; index--) {
                int address = cityAddress(event.attackerPlayerId, index);
                GameState.BattleCitySnapshot recipient =
                        game.getBattlePresentationCity(event.attackerPlayerId, index);
                if (recipient.populationMillions > 0 && !recipient.propagandaExcluded
                        && sourceImpacts[address].getPrivatePopulation() > 0) {
                    // Source reapplies the whole-turn propagandaPlus value on each visit.
                    applySourceTankImpact(address, -recipient.propagandaGainMillions, random);
                }
            }
        }
    }

    private static int cityAddress(int player, int index) {
        return player * BattlefieldCityLayout.CITIES_PER_PLAYER + index;
    }

    private void refreshSourceCityArtwork(int address) {
        CityShrinkSequence sequence = citySequences[address];
        int previousFrame = sequence.getFrameNumber();
        sequence.seekArtwork(sourceImpacts[address].refreshImageFrame());
        if (sequence.getFrameNumber() < previousFrame) detachSourceCityChildren(address);
    }

    /** Mirrors Presenter.endBattle, which resets the two city clips after turn playback. */
    public void resetPropagandaPlayback() {
        for (CityPropagandaBeamSequence sequence : propagandaSequences) {
            sequence.reset();
        }
    }

    /** Starts transitions for any changed city frames without consuming a source tick. */
    public void updateTargets(GameState game) {
        if (game == null) {
            return;
        }
        bioloadCloudRenderer.updateTargets(game);
        for (int address = 0; address < CITY_COUNT; address++) {
            CityState city = cityAt(game, address);
            int targetFrame = sourceImpacts[address] != null
                    ? sourceImpacts[address].getTargetFrame()
                    : city == null ? -1 : city.getArtworkFrame();
            if (targetFrame != trackedTargets[address]) {
                citySequences[address].target(targetFrame);
                trackedTargets[address] = targetFrame;
            }
        }
    }

    /** Tracks model changes and advances each transition by one 24 Hz tick. */
    public void tick(GameState game) {
        if (game == null) {
            return;
        }
        updateTargets(game);
        bioloadCloudRenderer.tick();
        for (int address = 0; address < CITY_COUNT; address++) {
            if (sourceImpacts[address] == null) citySequences[address].tick();
        }
        for (CityPropagandaBeamSequence sequence : propagandaSequences) {
            sequence.tick();
        }
    }

    /** BattlePlayback snapshots cities before canonical casualties are applied. */
    public void beginSourceTankCity(GameState game, int address) {
        if (sourceImpacts[address] != null) return;
        GameState.BattleCitySnapshot city = game.getBattlePresentationCity(
                address / BattlefieldCityLayout.CITIES_PER_PLAYER,
                address % BattlefieldCityLayout.CITIES_PER_PLAYER);
        int frame = city.artworkFrame;
        sourceImpacts[address] = new SourceCityImpactState(city.populationMillions, frame);
        citySequences[address].reset(frame);
        trackedTargets[address] = frame;
        initializeChildDepth(game, address);
    }

    /** Applies one private City.size_and_frame_in_battle callback. */
    public void applySourceTankImpact(int address, double casualties,
                                     ReferenceRandom presentationRandom) {
        SourceCityImpactState.Transition transition =
                sourceImpacts[address].apply(casualties, presentationRandom);
        applySourceTransition(address, transition);
    }

    /** Original hidden timer: attach boom BEFORE scheduling the city's death fade.
     * This updates only isolated presentation state and its private random stream. */
    public void destroySourceHiddenCity(GameState game, int address, ReferenceRandom random) {
        if (!isBattleActive()) throw new IllegalStateException("No isolated battle city state");
        beginSourceTankCity(game, address);
        hiddenExplosionDepths[address] = allocateChildDepth(game, address);
        hiddenExplosionFrames[address] = 0;
        applySourceTransition(address, sourceImpacts[address].destroyHidden(random));
    }

    private void applySourceTransition(int address, SourceCityImpactState.Transition transition) {
        if (transition == null) return;
        citySequences[address].startSourceTransition(transition.targetFrame);
        trackedTargets[address] = transition.targetFrame;
        sourceDustNames[address] = transition.randomName;
        List<CityDust> dust = sourceDust.get(address);
        // View rebinds onEnterFrame on each transition. Only the latest pending dust attaches.
        if (!dust.isEmpty() && dust.get(dust.size() - 1).depth < 0) dust.remove(dust.size() - 1);
        dust.add(new CityDust(address));
    }

    /** The host snapshots physical city traversal before any Unit swaps depths. */
    public void captureSourceCityFrame(BattlefieldDisplayState display) {
        clearCapturedCityFrame();
        SourceDisplayList<BattlefieldDisplayState.Item> clips = display.clips();
        for (int index = 0; index < clips.size(); index++) {
            SourceDisplayList.Entry<BattlefieldDisplayState.Item> entry = clips.entryAt(index);
            if (entry.getValue().kind == BattlefieldDisplayState.Kind.CITY) {
                capturedCityDepths[capturedCityCount] = entry.getDepth();
                capturedCityEntries[capturedCityCount++] = entry;
            }
        }
        cityFrameCaptured = true;
    }

    private void clearCapturedCityFrame() {
        Arrays.fill(capturedCityEntries, null);
        capturedCityCount = 0;
        cityFrameCaptured = false;
    }

    /** City callbacks follow the source unit visit in this source frame. */
    public void tickSourceCities() {
        tickSourceCities(null);
    }

    public void tickSourceCities(GameState game) {
        tickSourceCities(game, null);
    }

    /** City cloud and rocket exhaust callbacks share the captured battlefield traversal. */
    public void tickSourceCities(GameState game, SourceBattleActionFrames actionFrames) {
        if (cityFrameCaptured) {
            for (int index = 0; index < capturedCityCount; index++) {
                SourceDisplayList.Entry<BattlefieldDisplayState.Item> entry =
                        capturedCityEntries[index];
                if (actionFrames != null)
                    actionFrames.visitCapturedSpaceRocketTrailsBefore(capturedCityDepths[index]);
                if (entry.isAttached()) tickSourceCity(game, entry.getValue().index);
            }
            clearCapturedCityFrame();
        } else {
            for (int address : CITY_RENDER_ORDER) tickSourceCity(game, address);
        }
    }

    private void tickSourceCity(GameState game, int address) {
        if (sourceImpacts[address] != null) {
            CityShrinkSequence sequence = citySequences[address];
            int previousFrame = sequence.getFrameNumber();
            List<CityDust> dust = sourceDust.get(address);
            for (int index = 0; index < dust.size(); index++) {
                CityDust child = dust.get(index);
                if (child.depth < 0) {
                    child.depth = allocateChildDepth(game, address);
                    dustCleanupQueue.add(child);
                }
            }
            sequence.tick();
            if (sequence.getFrameNumber() < previousFrame) {
                detachSourceCityChildren(address);
            } else {
                for (int index = 0; index < dust.size(); index++) {
                    CityDust child = dust.get(index);
                    if (child.frame < LAST_DUST_FRAME) child.frame++;
                }
            }
            if (hiddenExplosionFrames[address] >= 0 && hiddenExplosionFrames[address] < 90)
                hiddenExplosionFrames[address]++;
        }
        int holes = activeState.bulletHolesFrames[address];
        if (holes > 0) {
            activeState.bulletHolesFrames[address] = holes == BULLET_HOLES_LAST_FRAME
                    || citySequences[address].getFrameNumber() >= CITY_REMOVES_BULLET_HOLES_FRAME
                    ? 0 : holes + 1;
        }
        bioloadCloudRenderer.tickSourceCity(address);
    }

    private void detachSourceCityChildren(int address) {
        activeState.bulletHolesFrames[address] = 0;
        // Backward seeks rebuild the display list. An unattached callback belongs to the city.
        sourceDust.get(address).removeIf(child -> child.depth >= 0);
        bioloadCloudRenderer.detachSourceCloud(address);
        hiddenExplosionFrames[address] = -1;
        hiddenExplosionDepths[address] = -1;
        nextChildDepth[address] = Integer.MIN_VALUE;
    }

    public void finishSourceCityImpacts(GameState game) {
        for (int address = 0; address < CITY_COUNT; address++) {
            if (sourceImpacts[address] == null) continue;
            CityState city = cityAt(game, address);
            int frame = city == null ? -1 : city.getArtworkFrame();
            citySequences[address].reset(frame);
            trackedTargets[address] = frame;
        }
        clearSourceImpacts();
    }

    private void clearSourceImpacts() {
        clearCapturedCityFrame();
        dustCleanupQueue.clear();
        Arrays.fill(activeState.bulletHolesFrames, 0);
        for (int address = 0; address < CITY_COUNT; address++) {
            sourceImpacts[address] = null;
            sourceDust.get(address).clear();
            sourceDustNames[address] = -1;
            nextChildDepth[address] = Integer.MIN_VALUE;
            hiddenExplosionFrames[address] = -1;
            hiddenExplosionDepths[address] = -1;
        }
    }

    /** Unit.moveUnit calls play on each shooting visit. An already playing clip keeps its frame. */
    public void playSourceCityGunfire(int address) {
        int parent = citySequences[address].getFrameNumber();
        if (isBattleActive() && parent > 0 && parent < CITY_REMOVES_BULLET_HOLES_FRAME
                && activeState.bulletHolesFrames[address] == 0) {
            activeState.bulletHolesFrames[address] = 1;
        }
    }

    public int getSourceCityBulletHolesFrame(int address) {
        return Math.max(1, activeState.bulletHolesFrames[address]);
    }

    public int getSourceCityFrame(int address) { return citySequences[address].getFrameNumber(); }
    public int getSourceCityAlpha(int address) { return citySequences[address].getSourceAlpha(); }
    /** Zero-based frame; -1 means no attached hidden boom. Source stops at frame91. */
    public int getHiddenExplosionFrame(int address) { return hiddenExplosionFrames[address]; }
    public int getHiddenExplosionDepth(int address) { return hiddenExplosionDepths[address]; }
    public int getCityDustName(int address) { return sourceDustNames[address]; }
    public int getCityDustFrame(int address) {
        List<CityDust> dust = sourceDust.get(address);
        return dust.isEmpty() ? -1 : dust.get(dust.size() - 1).frame;
    }

    public boolean isSourceCityBioloaded(int address) {
        return bioloadCloudRenderer.isSourceBioloaded(address);
    }
    public boolean isSourceCloudAttached(int address) {
        return bioloadCloudRenderer.isSourceAttached(address);
    }
    public int getSourceCloudDepth(int address) { return bioloadCloudRenderer.getSourceDepth(address); }
    public int getSourceCloudCount(int address) { return bioloadCloudRenderer.getSourceCloudCount(address); }
    public BioloadCloudAnimation getSourceCloudCohort(int address, int cohort) {
        return bioloadCloudRenderer.getSourceCohort(address, cohort);
    }
    public int getCityDustDepth(int address) {
        List<CityDust> dust = sourceDust.get(address);
        return dust.isEmpty() ? -1 : dust.get(dust.size() - 1).depth;
    }

    /** Presenter.allUnitsDone splices while incrementing its forward index: it
     * removes alternating queued references, including detached ones, and checks
     * the index>20 cap AFTER removal. Boom is not registered in this queue. */
    public void removeSourceDustAtAllUnitsDone() {
        if (!isBattleActive()) throw new IllegalStateException("No isolated battle city state");
        for (int index = 0; index < dustCleanupQueue.size(); index++) {
            CityDust child = dustCleanupQueue.remove(index);
            sourceDust.get(child.address).remove(child);
            if (index > 20) break;
        }
    }

    private static final class CityDust {
        final int address;
        int frame = -1;
        int depth = -1;
        CityDust(int address) { this.address = address; }
    }

    public boolean isAnimating() {
        if (bioloadCloudRenderer.isAnimating()) {
            return true;
        }
        for (CityShrinkSequence sequence : citySequences) {
            if (sequence.isAnimating()) {
                return true;
            }
        }
        for (CityPropagandaBeamSequence sequence : propagandaSequences) {
            if (sequence.isPlaying()) {
                return true;
            }
        }
        return false;
    }

    public void draw(SpriteBatch batch, Rectangle mapBounds, GameState game) {
        draw(batch, mapBounds, game, null);
    }

    public void draw(SpriteBatch batch, Rectangle mapBounds, GameState game,
                     WeaponId selectedEquipment) {
        if (game == null) {
            return;
        }
        int markerIndex = 0;
        for (int address : CITY_RENDER_ORDER) {
            int cityDepth = BattlefieldCityLayout.sourceDepth(address);
            while (markerIndex < CITY_COUNT
                    && BattlefieldCityLayout.sourceDepth(CITY_RENDER_ORDER[markerIndex])
                    + 1500 < cityDepth) {
                drawCityMarker(batch, mapBounds, game, CITY_RENDER_ORDER[markerIndex++]);
            }
            drawCityBody(batch, mapBounds, game, selectedEquipment, address);
        }
        while (markerIndex < CITY_COUNT) {
            drawCityMarker(batch, mapBounds, game, CITY_RENDER_ORDER[markerIndex++]);
        }
    }

    /** Draws one city root, including its retained child overlays and clouds. */
    public void drawCityBody(SpriteBatch batch, Rectangle mapBounds, GameState game,
                             WeaponId selectedEquipment, int address) {
        drawCityBody(batch, mapBounds, game, selectedEquipment, address, false);
    }

    public void drawCityBody(SpriteBatch batch, Rectangle mapBounds, GameState game,
                             WeaponId selectedEquipment, int address, boolean showPopulation) {
        if (game == null || address < 0 || address >= CITY_COUNT) return;
        int playerId = address / BattlefieldCityLayout.CITIES_PER_PLAYER;
        int cityIndex = address % BattlefieldCityLayout.CITIES_PER_PLAYER;
        GameState.PlayerState owner = game.getPlayerState(playerId);
        CityState city = owner.getCity(cityIndex);
        if (city == null) return;
        int cityAddress = playerId * BattlefieldCityLayout.CITIES_PER_PLAYER + cityIndex;
        CityShrinkSequence sequence = citySequences[cityAddress];
        int frameNumber = sequence.getFrameNumber();
        if (frameNumber >= 1) {
            Frame frame = cityAssets.getFrame(owner.getReligionCode(), frameNumber);
            if (frame != null) {
                CitySpriteHitGeometry.setBounds(drawBounds, mapBounds, playerId,
                        cityIndex, frame.offsetX, frame.offsetY,
                        frame.region.getRegionWidth(), frame.region.getRegionHeight(),
                        cityAssets.getArtworkScale());
                float red = batch.getColor().r;
                float green = batch.getColor().g;
                float blue = batch.getColor().b;
                float previousAlpha = batch.getColor().a;
                float alpha = sequence.getAlpha() / 100f;
                if (alpha < 1f) batch.setColor(red, green, blue, previousAlpha * alpha);
                BattlefieldCitySelection.Tint selection = BattlefieldCitySelection.tint(
                        game, playerId, cityIndex, selectedEquipment);
                ShaderProgram previousShader = batch.getShader();
                if (selection != BattlefieldCitySelection.Tint.DEFAULT) {
                    ensurePropagandaTintShader();
                    if (propagandaTintShader == null)
                        throw new IllegalStateException("Source city color shader is unavailable");
                    FlashColorTransform tint = selection == BattlefieldCitySelection.Tint.RED
                            ? FlashColorTransform.CITY_RED : FlashColorTransform.CITY_GREEN;
                    batch.setShader(propagandaTintShader);
                    propagandaTintShader.setUniformf("u_flashMultipliers", tint.redMultiplier,
                            tint.greenMultiplier, tint.blueMultiplier, tint.alphaMultiplier);
                    propagandaTintShader.setUniformf("u_flashAdditions", tint.redAdd,
                            tint.greenAdd, tint.blueAdd, tint.alphaAdd);
                }
                batch.draw(frame.region, drawBounds.x, drawBounds.y,
                        drawBounds.width, drawBounds.height);
                // citizensMovie is an authored child of the city, inside its
                // tint and alpha. It only opens outside battle playback, when
                // the earlier gunfire and propaganda children are stopped.
                if (showPopulation && playerId == 0 && activeState == canonicalState) {
                    populationPopup.draw(batch, mapBounds, cityIndex, owner.getReligionCode(),
                            cityAssets.getArtworkScale(), city.populationMillions,
                            flashAssets.getShape(OriginalFlashAnimationAssets.CITY_POPULATION_BACKDROP_SHAPE_ID),
                            cityAssets.getPopulationDigits());
                }
                if (selection != BattlefieldCitySelection.Tint.DEFAULT)
                    batch.setShader(previousShader);
                if (alpha < 1f) batch.setColor(red, green, blue, previousAlpha);
            }
        }
        drawCityGunfire(batch, mapBounds, owner.getReligionCode(), playerId, cityIndex,
                cityAddress, sequence);
        drawPropagandaBeams(batch, mapBounds, owner, playerId, cityIndex,
                cityAddress, sequence.getAlpha());
        int cloudDepth = bioloadCloudRenderer.isSourceAttached(cityAddress)
                ? bioloadCloudRenderer.getSourceDepth(cityAddress) : Integer.MAX_VALUE;
        int boomDepth = hiddenExplosionFrames[cityAddress] >= 0
                ? hiddenExplosionDepths[cityAddress] : Integer.MAX_VALUE;
        float alpha = sequence.getAlpha() / 100f;
        drawSourceCityDust(batch, mapBounds, playerId, cityIndex, cityAddress,
                alpha, Integer.MIN_VALUE, Math.min(cloudDepth, boomDepth));
        if (boomDepth < cloudDepth) {
            drawHiddenExplosion(batch, mapBounds, playerId, cityIndex, cityAddress, alpha);
            drawSourceCityDust(batch, mapBounds, playerId, cityIndex, cityAddress,
                    alpha, boomDepth, cloudDepth);
        }
        bioloadCloudRenderer.drawCity(batch, mapBounds, playerId, cityIndex,
                sequence.getSourceAlpha() / 100f, cityAssets.getArtworkScale());
        if (cloudDepth < boomDepth) {
            drawSourceCityDust(batch, mapBounds, playerId, cityIndex, cityAddress,
                    alpha, cloudDepth, boomDepth);
            drawHiddenExplosion(batch, mapBounds, playerId, cityIndex, cityAddress, alpha);
        }
        drawSourceCityDust(batch, mapBounds, playerId, cityIndex, cityAddress,
                alpha, Math.max(cloudDepth, boomDepth), Integer.MAX_VALUE);
    }

    private void drawHiddenExplosion(SpriteBatch batch, Rectangle bounds, int playerId,
                                     int cityIndex, int address, float alpha) {
        int frame = hiddenExplosionFrames[address];
        if (frame < 0 || alpha <= 0 || flashAssets == null || !flashAssets.isLoaded()) return;
        FlashAnimationTimeline timeline = flashAssets.getTimeline("explosion_warhead_4");
        if (timeline == null) throw new IllegalStateException("Missing source hidden explosion");
        ShaderProgram shader = batch.getShader();
        float color = batch.getPackedColor();
        try {
            batch.setShader(null);
            beamTransforms[0].setIdentity();
            beamTransforms[1].setIdentity();
            drawBeamFrame(batch, bounds, timeline.getFrame(frame), playerId, cityIndex,
                    frame, 1f, alpha, null, 1);
        } finally {
            batch.setShader(shader);
            batch.setPackedColor(color);
        }
    }

    private void drawSourceCityDust(SpriteBatch batch, Rectangle bounds,
                                    int playerId, int cityIndex, int address, float alpha,
                                    int minimumDepth, int maximumDepth) {
        List<CityDust> dust = sourceDust.get(address);
        if (dust.isEmpty() || alpha <= 0 || flashAssets == null || !flashAssets.isLoaded()) return;
        FlashAnimationTimeline timeline = flashAssets.getTimeline("explosion_dust");
        if (timeline == null) return;
        ShaderProgram shader = batch.getShader();
        float color = batch.getPackedColor();
        try {
            batch.setShader(null);
            for (int index = 0; index < dust.size(); index++) {
                CityDust child = dust.get(index);
                if (child.depth < minimumDepth || child.depth >= maximumDepth) continue;
                int frame = child.frame;
                if (frame < 0 || frame >= timeline.getFrameCount()) continue;
                beamTransforms[0].setIdentity();
                beamTransforms[1].setProduct(beamTransforms[0], 1.3f, 0, 0, 1.3f, -10, -3);
                drawBeamFrame(batch, bounds, timeline.getFrame(frame), playerId, cityIndex,
                        frame, 1f, alpha, null, 1);
            }
        } finally {
            batch.setShader(shader);
            batch.setPackedColor(color);
        }
    }

    /** Draws the separately attached marker for one city at its own depth. */
    public void drawCityMarker(SpriteBatch batch, Rectangle mapBounds, GameState game,
                               int address) {
        if (address < 0 || address >= CITY_COUNT) return;
        orderMarkerRenderer.drawCity(batch, mapBounds, game, address);
    }

    private void drawCityGunfire(SpriteBatch batch, Rectangle bounds, String religionCode,
                                 int playerId, int cityIndex, int address, CityShrinkSequence city) {
        int frameIndex = activeState.bulletHolesFrames[address] - 1;
        if (frameIndex < 1 || city.getAlpha() <= 0) return;
        FlashAnimationTimeline style = flashAssetsCityTimeline(religionCode);
        FlashAnimationTimeline.Frame parent = style == null ? null : style.getFrame(city.getFrameNumber() - 1);
        if (parent == null) return;
        for (FlashAnimationTimeline.Layer layer : parent.layers) {
            if (!"bulletHoles".equals(layer.name)) continue;
            FlashAnimationTimeline hits = flashAssetsTimeline(layer.shapeId);
            if (hits == null) return;
            float color = batch.getPackedColor();
            ShaderProgram shader = batch.getShader();
            try {
                batch.setShader(null);
                beamTransforms[0].setIdentity();
                beamTransforms[1].setProduct(beamTransforms[0], layer.a, layer.b, layer.c,
                        layer.d, layer.tx, layer.ty);
                drawBeamFrame(batch, bounds, hits.getFrame(frameIndex), playerId, cityIndex,
                        frameIndex, layer.alpha, city.getAlpha() / 100f, null, 1);
            } finally {
                batch.setShader(shader);
                batch.setPackedColor(color);
            }
            return;
        }
    }

    private void drawPropagandaBeams(SpriteBatch batch, Rectangle mapBounds,
                                     GameState.PlayerState owner, int playerId,
                                     int cityIndex, int cityAddress, int cityAlpha) {
        CityPropagandaBeamSequence sequence = propagandaSequences[cityAddress];
        if (!sequence.isPlaying()) {
            return;
        }
        // The style-specific root supplies each overlay's exact source placement.
        // Its data lives beside the nested beam clips in the Flash asset cache.
        FlashAnimationTimeline cityTimeline = flashAssetsCityTimeline(
                owner.getReligionCode());
        FlashAnimationTimeline.Frame cityFrame = cityTimeline == null
                ? null : cityTimeline.getFrame(0);
        if (cityFrame == null) {
            return;
        }
        for (FlashAnimationTimeline.Layer layer : cityFrame.layers) {
            int beamIndex = "propagandaBeams".equals(layer.name) ? 0
                    : ("propagandaBeams2".equals(layer.name) ? 1 : -1);
            if (beamIndex < 0) {
                continue;
            }
            int frameIndex = sequence.getFrameIndex(beamIndex);
            if (frameIndex < 0) {
                continue;
            }
            FlashAnimationTimeline beamTimeline = flashAssetsTimeline(layer.shapeId);
            FlashAnimationTimeline.Frame beamFrame = beamTimeline == null
                    ? null : beamTimeline.getFrame(frameIndex);
            if (beamFrame == null) {
                continue;
            }
            drawTintedBeam(batch, mapBounds, playerId, cityIndex, layer,
                    beamFrame, frameIndex, cityAlpha / 100f,
                    sequence.getAttackerColor(beamIndex));
        }
    }

    private FlashAnimationTimeline flashAssetsCityTimeline(String religionCode) {
        return flashAssets == null ? null : flashAssets.getCityTimeline(religionCode);
    }

    private FlashAnimationTimeline flashAssetsTimeline(int symbolId) {
        return flashAssets == null ? null : flashAssets.getTimelineBySymbolId(symbolId);
    }

    private void drawTintedBeam(SpriteBatch batch, Rectangle mapBounds,
                                int cityOwnerId, int cityIndex,
                                FlashAnimationTimeline.Layer placement,
                                FlashAnimationTimeline.Frame beamFrame,
                                int clipFrameIndex, float alpha, int playerColor) {
        FlashColorTransform tint = PLAYER_TINTS[playerColor - 1];
        ShaderProgram previousShader = batch.getShader();
        ensurePropagandaTintShader();
        boolean shaderApplied = propagandaTintShader != null;
        if (shaderApplied) {
            batch.setShader(propagandaTintShader);
            propagandaTintShader.setUniformf("u_flashMultipliers",
                    tint.redMultiplier, tint.greenMultiplier,
                    tint.blueMultiplier, tint.alphaMultiplier);
            propagandaTintShader.setUniformf("u_flashAdditions", tint.redAdd,
                    tint.greenAdd, tint.blueAdd, tint.alphaAdd);
        }
        batch.setColor(1f, 1f, 1f, alpha);
        FlashAffineTransform parent = beamTransforms[0].setIdentity();
        beamTransforms[1].setProduct(parent, placement.a, placement.b,
                placement.c, placement.d, placement.tx, placement.ty);
        drawBeamFrame(batch, mapBounds, beamFrame, cityOwnerId, cityIndex,
                clipFrameIndex, 1f, alpha, shaderApplied ? null : tint, 1);
        batch.setColor(Color.WHITE);
        batch.setShader(previousShader);
    }

    private void drawBeamFrame(SpriteBatch batch, Rectangle mapBounds,
                               FlashAnimationTimeline.Frame frame,
                               int cityOwnerId, int cityIndex,
                               int clipFrameIndex,
                               float parentAlpha, float cityAlpha,
                               FlashColorTransform fallbackTint, int depth) {
        if (frame == null || parentAlpha <= 0f || depth >= beamTransforms.length - 1) {
            return;
        }
        float mapScale = CitySpriteLayout.scale(mapBounds, cityAssets.getArtworkScale());
        float sourceX = BattlefieldCityLayout.sourceCityX(cityOwnerId, cityIndex);
        float sourceY = BattlefieldCityLayout.sourceCityY(cityOwnerId, cityIndex);
        for (FlashAnimationTimeline.Layer layer : frame.layers) {
            float layerAlpha = parentAlpha * layer.alpha;
            if (layerAlpha <= 0f) {
                continue;
            }
            FlashAffineTransform transform = beamTransforms[depth + 1].setProduct(
                    beamTransforms[depth], layer.a, layer.b, layer.c, layer.d,
                    layer.tx, layer.ty);
            if (transform.scaleX == 0f || transform.scaleY == 0f) {
                continue;
            }
            TextureRegion region = flashAssets.getShape(layer.shapeId);
            if (region != null) {
                float originX = flashAssets.getShapeOriginX(layer.shapeId);
                float originY = flashAssets.getShapeOriginY(layer.shapeId);
                float registrationX = transform.tx + transform.a * originX
                        + transform.c * originY;
                float registrationY = transform.ty + transform.b * originX
                        + transform.d * originY;
                float width = region.getRegionWidth() * mapScale;
                float height = region.getRegionHeight() * mapScale;
                float x = BattlefieldCityLayout.sourceX(mapBounds,
                        sourceX + registrationX * cityAssets.getArtworkScale(), cityOwnerId);
                float top = BattlefieldCityLayout.sourceY(mapBounds,
                        sourceY + registrationY * cityAssets.getArtworkScale());
                if (fallbackTint == null) {
                    batch.setColor(1f, 1f, 1f, cityAlpha * layerAlpha);
                } else {
                    batch.setColor(approximateTint(fallbackTint.redMultiplier,
                                    fallbackTint.redAdd),
                            approximateTint(fallbackTint.greenMultiplier,
                                    fallbackTint.greenAdd),
                            approximateTint(fallbackTint.blueMultiplier,
                                    fallbackTint.blueAdd), cityAlpha * layerAlpha);
                }
                batch.draw(region, x, top - height, 0f, height, width, height,
                        transform.scaleX, transform.scaleY, transform.rotationDegrees);
                continue;
            }
            FlashAnimationTimeline nested = flashAssets.getTimelineBySymbolId(layer.shapeId);
            if (nested == null || nested.getFrameCount() == 0) {
                continue;
            }
            int nestedFrameIndex = Math.min(clipFrameIndex, nested.getFrameCount() - 1);
            drawBeamFrame(batch, mapBounds, nested.getFrame(nestedFrameIndex),
                    cityOwnerId, cityIndex, clipFrameIndex, layerAlpha, cityAlpha,
                    fallbackTint, depth + 1);
        }
    }

    private void ensurePropagandaTintShader() {
        if (propagandaTintShaderChecked) {
            return;
        }
        propagandaTintShaderChecked = true;
        ShaderProgram candidate = new ShaderProgram(PROPAGANDA_TINT_VERTEX_SHADER,
                PROPAGANDA_TINT_FRAGMENT_SHADER);
        if (candidate.isCompiled()) {
            propagandaTintShader = candidate;
        } else {
            if (Gdx.app != null) {
                Gdx.app.error("BattlefieldCityRenderer",
                        "Propaganda tint shader failed to compile: " + candidate.getLog());
            }
            candidate.dispose();
        }
    }

    private static float approximateTint(float multiplier, float addition) {
        return Math.max(0f, Math.min(1f, multiplier * 0.5f + addition));
    }

    private static FlashColorTransform[] createPlayerTints() {
        FlashColorTransform[] tints = new FlashColorTransform[5];
        for (int index = 0; index < tints.length; index++) {
            tints[index] = FlashColorTransform.forPlayerColor(index + 1);
        }
        return tints;
    }

    private static FlashAffineTransform[] createBeamTransforms() {
        FlashAffineTransform[] transforms = new FlashAffineTransform[10];
        for (int index = 0; index < transforms.length; index++) {
            transforms[index] = new FlashAffineTransform();
        }
        return transforms;
    }

    public void dispose() {
        if (propagandaTintShader != null) {
            propagandaTintShader.dispose();
            propagandaTintShader = null;
        }
    }

    private static CityState cityAt(GameState game, int address) {
        if (game == null) {
            return null;
        }
        int playerId = address / BattlefieldCityLayout.CITIES_PER_PLAYER;
        int cityIndex = address % BattlefieldCityLayout.CITIES_PER_PLAYER;
        GameState.PlayerState owner = game.getPlayerState(playerId);
        return owner == null ? null : owner.getCity(cityIndex);
    }
}
