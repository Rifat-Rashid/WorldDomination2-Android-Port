package com.example.worlddomination.game.rendering;

import com.example.worlddomination.game.simulation.GameState;
import com.example.worlddomination.game.simulation.ReferenceRandom;
import com.example.worlddomination.game.simulation.SourceCarrierBuildingFrames;

import java.util.function.IntSupplier;

/** Fixed-tick nested playback for a persistent source action-building clip. */
public final class FlashActionBuildingAnimation {
    public static final int SOURCE_FRAME_RATE = 24;
    public static final int RESOURCE_PUMP_SYMBOL_ID = 5334;
    public static final int TECHNOLOGY_LIGHT_SYMBOL_ID = 3707;
    public static final int FACTORY_SMOKE_SYMBOL_ID = 3996;
    public static final int DISCO_SYMBOL_ID = 4084;
    public static final int ACTION_SELECTION_SYMBOL_ID = 5277;
    public static final int ACTION_SELECTION_FRAME_COUNT = 30;
    private static final int SPACE_LAUNCH_STOP_FRAME = 95;
    private static final int SPACE_TRAIL_EMITTER_SYMBOL_ID = 4939;
    static final int PROPAGANDA_BEAM_SYMBOL_ID = 4425;
    private static final int PROPAGANDA_INTRO_TICKS = 19;
    private static final int PROPAGANDA_LOOP_START_FRAME = 2;
    private static final int PROPAGANDA_LOOP_TICKS = PROPAGANDA_INTRO_TICKS - PROPAGANDA_LOOP_START_FRAME;
    private static final int PROPAGANDA_STOP_TICK = PROPAGANDA_INTRO_TICKS + 3 * PROPAGANDA_LOOP_TICKS;

    public final int playerId;
    public final GameState.Action action;
    public final int slot;
    public final String frameName;
    /** Canonical player's authored religion, independent of a private disco pose. */
    public final String sourceReligionCode;
    public final String religionCode;
    public final int sequenceIndex;

    private final boolean spaceLaunchClip;
    private int spaceLaunchFrame;
    private FlashAnimationTimeline spaceRocketTimeline;
    private SourceSpaceRocketTrail spaceRocketTrail;
    private IntSupplier spaceTrailDepth;
    private String sourceFrameOverride;
    private long playbackTicks;
    private int factorySmokeFrame;
    private boolean factorySmokePlaying;
    private int selectionFrame;
    private boolean selectionPlaying;
    private int propagandaBeamTicks = -1;
    private FlashColorTransform propagandaBeamTint;
    private int flameCharacterId;
    private int flameFrameOneBased;
    private int sourceAntiCharacterId;
    private int sourceAntiFrameOneBased;

    public FlashActionBuildingAnimation(GameState.ActionBuildingEvent event) {
        this(event, null);
    }

    /** A gotoAndStop to the same building frame preserves its nested movie clips. */
    public FlashActionBuildingAnimation(GameState.ActionBuildingEvent event,
                                        FlashActionBuildingAnimation previous) {
        this(event, previous, false);
    }

    /** View.showSingleBuilding overrides only the private religion clip's pose. */
    public FlashActionBuildingAnimation(GameState.ActionBuildingEvent event,
                                        FlashActionBuildingAnimation previous,
                                        boolean disco) {
        if (event == null || event.playerId < 0 || event.playerId > 4
                || event.action == null || event.slot < 1 || event.slot > 2
                || event.frameName == null || event.frameName.isEmpty()
                || event.religionCode == null || event.religionCode.isEmpty()
                || event.sequenceIndex < 0) {
            throw new IllegalArgumentException("Invalid action-building event");
        }
        playerId = event.playerId;
        action = event.action;
        slot = event.slot;
        frameName = event.frameName;
        sourceReligionCode = event.religionCode;
        religionCode = disco && "religion".equals(frameName) ? "disco" : event.religionCode;
        sequenceIndex = event.sequenceIndex;
        spaceLaunchClip = SourceCarrierBuildingFrames.SPACE_ROCKET.equals(frameName);
        if (previous != null && previous.playerId == playerId && previous.slot == slot
                && previous.frameName.equals(frameName)
                && previous.sourceReligionCode.equals(sourceReligionCode)
                && previous.religionCode.equals(religionCode)
                && !(disco && "religion".equals(frameName))) {
            playbackTicks = previous.playbackTicks;
            factorySmokeFrame = previous.factorySmokeFrame;
            factorySmokePlaying = previous.factorySmokePlaying;
            if (spaceLaunchClip && previous.spaceLaunchClip) {
                spaceLaunchFrame = previous.spaceLaunchFrame;
            }
            selectionFrame = previous.selectionFrame;
            selectionPlaying = previous.selectionPlaying;
            propagandaBeamTicks = previous.propagandaBeamTicks;
            propagandaBeamTint = previous.propagandaBeamTint;
        }
    }

    /** Advances nested clips by one source tick. */
    public void tick() {
        playbackTicks++;
        if (propagandaBeamTicks >= 0 && ++propagandaBeamTicks == PROPAGANDA_STOP_TICK) {
            propagandaBeamTicks = -1;
        }
        if (selectionPlaying) {
            selectionFrame = (selectionFrame + 1) % ACTION_SELECTION_FRAME_COUNT;
            selectionPlaying = selectionFrame != 0;
        }
        if (factorySmokePlaying) {
            factorySmokeFrame = (factorySmokeFrame + 1) % 50;
            // Original factory_smoke stops at frames 1 and 41.
            factorySmokePlaying = factorySmokeFrame != 0 && factorySmokeFrame != 40;
        }
    }

    /** Plays the selection clip of the physical building chosen by the reveal lookup. */
    public void playSelection(GameState.Action revealedAction) {
        selectionFrame = 0;
        selectionPlaying = true;
        if (revealedAction == GameState.Action.PREPARED_ATTACK
                && spaceLaunchClip && spaceLaunchFrame == 0) {
            spaceLaunchFrame = 1;
        }
        if (revealedAction == GameState.Action.PRODUCTION && "factory".equals(frameName)) {
            factorySmokePlaying = true;
        }
    }

    boolean isSpaceLaunchPlaying() {
        return spaceLaunchFrame > 0 && spaceLaunchFrame < SPACE_LAUNCH_STOP_FRAME;
    }

    /** The five authored space clips play the launch cue once on frame 2. */
    boolean advanceSpaceLaunchFrame() {
        return isSpaceLaunchPlaying() && ++spaceLaunchFrame == 2;
    }

    int sourceSpaceRocketSymbol() {
        switch (religionCode) {
            case "mus": return 5632;
            case "jew": return 5638;
            case "com": return 5644;
            case "chr": return 5649;
            case "bhu": return 5655;
            default: return 0;
        }
    }

    void attachSourceSpaceRocketTrail(FlashAnimationTimeline timeline, ReferenceRandom random,
                                      int hostTick) {
        if (timeline == null) return;
        spaceRocketTimeline = timeline;
        FlashAnimationTimeline.Layer emitter = spaceTrailEmitter();
        if (emitter == null) return;
        spaceRocketTrail = new SourceSpaceRocketTrail(random, authoredPixels(emitter.ty), hostTick);
        spaceTrailDepth = this::nextSpaceTrailDepth;
    }

    boolean hasSourceSpaceRocketTrail() {
        return spaceRocketTrail != null && !spaceRocketTrail.isFinished();
    }

    /** Dynamic smoke siblings in the selected rocket's local display list. */
    public SourceSpaceRocketTrail getSourceSpaceRocketTrail(int nestedSymbolId) {
        return hasSourceSpaceRocketTrail() && spaceRocketTimeline.symbolId == nestedSymbolId
                ? spaceRocketTrail : null;
    }

    void visitSourceSpaceRocketTrail() {
        FlashAnimationTimeline.Layer emitter = spaceTrailEmitter();
        if (emitter == null) {
            spaceRocketTrail.detachEmitter();
        } else {
            spaceRocketTrail.visit(authoredPixels(emitter.tx), authoredPixels(emitter.ty),
                    spaceTrailDepth);
        }
    }

    boolean advanceSourceSpaceRocketTrail(int hostTick, boolean ownerAttached) {
        if (!ownerAttached) spaceRocketTrail.detachEmitter();
        return spaceRocketTrail.advanceWorldTick(hostTick);
    }

    void clearSourceSpaceRocketTrail() {
        spaceRocketTrail = null;
        spaceRocketTimeline = null;
        spaceTrailDepth = null;
    }

    private FlashAnimationTimeline.Layer spaceTrailEmitter() {
        for (FlashAnimationTimeline.Layer layer : spaceRocketTimeline.getFrame(spaceLaunchFrame - 1).layers) {
            if (layer.shapeId == SPACE_TRAIL_EMITTER_SYMBOL_ID) return layer;
        }
        return null;
    }

    private int nextSpaceTrailDepth() {
        FlashAnimationTimeline.Layer[] layers = spaceRocketTimeline.getFrame(spaceLaunchFrame - 1).layers;
        int depth = layers[layers.length - 1].depth;
        int count = spaceRocketTrail.getCreatedCount();
        if (count > 0) depth = Math.max(depth, spaceRocketTrail.getDepth(count - 1));
        return depth + 1;
    }

    private static double authoredPixels(float value) {
        // Flash stores translations as integer twips; recover the authored
        // double before the emitter's inclusive range arithmetic.
        return Math.round((double) value * 20d) / 20d;
    }

    /** Presenter.doPropaganda plays the physical transmitter without seeking it. */
    public void playPropagandaBeam(int playerColor) {
        if (!"propaganda".equals(getSourceFrameName())) return;
        propagandaBeamTint = FlashColorTransform.forPlayerColor(playerColor);
        if (propagandaBeamTicks < 0) propagandaBeamTicks = 0;
    }

    FlashColorTransform getPropagandaBeamTint() {
        return propagandaBeamTint;
    }

    /** Zero-based frames in the authored child clips. */
    public int getNestedFrameIndex(int symbolId, int frameCount) {
        if (frameCount <= 0) {
            throw new IllegalArgumentException("A nested clip must have frames");
        }
        if (symbolId == RESOURCE_PUMP_SYMBOL_ID || symbolId == TECHNOLOGY_LIGHT_SYMBOL_ID
                || (symbolId == DISCO_SYMBOL_ID && "religion".equals(frameName)
                && "disco".equals(religionCode))) {
            return (int) (playbackTicks % frameCount);
        }
        if (symbolId == ACTION_SELECTION_SYMBOL_ID) {
            return Math.min(selectionFrame, frameCount - 1);
        }
        if (symbolId == 5632 || symbolId == 5638 || symbolId == 5644
                || symbolId == 5649 || symbolId == 5655) {
            return Math.min(Math.max(0, spaceLaunchFrame - 1), frameCount - 1);
        }
        if (symbolId == FACTORY_SMOKE_SYMBOL_ID) {
            return Math.min(factorySmokeFrame, frameCount - 1);
        }
        if (symbolId == PROPAGANDA_BEAM_SYMBOL_ID && propagandaBeamTicks >= 0) {
            // Frame 20 seeks frame 3 three times, then returns to stopped frame 1.
            int frame = propagandaBeamTicks < PROPAGANDA_INTRO_TICKS ? propagandaBeamTicks
                    : PROPAGANDA_LOOP_START_FRAME
                    + (propagandaBeamTicks - PROPAGANDA_INTRO_TICKS) % PROPAGANDA_LOOP_TICKS;
            return Math.min(frame, frameCount - 1);
        }
        if (symbolId == sourceAntiCharacterId && sourceAntiFrameOneBased > 0) {
            return Math.min(sourceAntiFrameOneBased - 1, frameCount - 1);
        }
        if (symbolId == flameCharacterId && flameFrameOneBased > 0) {
            return Math.min(flameFrameOneBased - 1, frameCount - 1);
        }
        return 0;
    }

    /** Updated by the shared source action-building timeline, never by rendering. */
    void setFlameFrame(int characterId, int oneBasedFrame) {
        flameCharacterId = characterId;
        flameFrameOneBased = oneBasedFrame;
    }

    void clearFlameFrame() {
        flameCharacterId = 0;
        flameFrameOneBased = 0;
    }

    /** Presenter.fireDefense changes the physical clip, not the turn's action record. */
    public boolean seekSourceRocketFire() {
        boolean changed = !"antiRocket_fire".equals(getSourceFrameName());
        sourceFrameOverride = "antiRocket_fire";
        return changed;
    }

    public String getSourceFrameName() {
        return sourceFrameOverride == null ? frameName : sourceFrameOverride;
    }

    /** The carrier source turret is a child of this persistent building. */
    void setSourceAntiFrame(int characterId, int oneBasedFrame) {
        if (characterId <= 0 || oneBasedFrame <= 0)
            throw new IllegalArgumentException("Invalid source anti frame");
        sourceAntiCharacterId = characterId;
        sourceAntiFrameOneBased = oneBasedFrame;
    }

    void clearSourceAntiFrame() {
        sourceAntiCharacterId = 0;
        sourceAntiFrameOneBased = 0;
    }

    /** The pump, research lights and disco autoplay. */
    public boolean isAnimating() {
        return "resources".equals(frameName) || "tech".equals(frameName)
                || ("religion".equals(frameName) && "disco".equals(religionCode))
                || factorySmokePlaying || selectionPlaying || propagandaBeamTicks >= 0
                || isSpaceLaunchPlaying() || hasSourceSpaceRocketTrail()
                || flameCharacterId != 0
                || sourceAntiCharacterId != 0;
    }
}
