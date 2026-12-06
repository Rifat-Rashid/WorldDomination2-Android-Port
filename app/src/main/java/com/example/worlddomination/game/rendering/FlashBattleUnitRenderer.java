package com.example.worlddomination.game.rendering;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.graphics.glutils.ShaderProgram;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Rectangle;
import com.example.worlddomination.game.assets.OriginalFlashAnimationAssets;
import com.example.worlddomination.game.ui.BattlefieldCityLayout;

import java.util.List;

/** Draws cached original Flash unit frames in the fitted battlefield coordinate space. */
public final class FlashBattleUnitRenderer {
    private static final String[] SATELLITE_BASE_COLOR_HEX = {
            "0xFFFFFF", "0x0000FF", "0xFF0000", "0xFF9900", "0xFF000", "0x00FF00"
    };
    private static final int[][] SATELLITE_LASER_COLORS = buildSatelliteLaserColors();
    private static final int MAX_SATELLITE_CLIP_DEPTH = 8;
    private static final int MAX_ACTION_BUILDING_CLIP_DEPTH = 8;
    private static final int MAX_DEPLOYMENT_CLIP_DEPTH = 8;
    private static final FlashColorTransform[] APACHE_TINTS = {
            FlashColorTransform.forPlayerColor(1), FlashColorTransform.forPlayerColor(2),
            FlashColorTransform.forPlayerColor(3), FlashColorTransform.forPlayerColor(4),
            FlashColorTransform.forPlayerColor(5)
    };
    private final FlashAffineTransform[] planeTransformScratch = createPlaneTransformScratch();
    private final FlashAffineTransform[] actionBuildingTransformScratch =
            createActionBuildingTransformScratch();
    private final FlashAffineTransform spaceTrailTransform = new FlashAffineTransform();
    private final FlashAffineTransform[] deploymentTransformScratch = createPlaneTransformScratch();
    private final FlashColorTransform.Composition[] deploymentColorScratch =
            createDeploymentColorScratch();
    private final Matrix4 previousLineProjection = new Matrix4();
    private final Matrix4 previousLineTransform = new Matrix4();
    private final Color previousLineColor = new Color();
    private final float[] deploymentVertices = new float[20];
    private static final String SUBMARINE_TINT_VERTEX_SHADER =
            "attribute vec4 a_position;\n"
                    + "attribute vec4 a_color;\n"
                    + "attribute vec2 a_texCoord0;\n"
                    + "uniform mat4 u_projTrans;\n"
                    + "varying vec4 v_color;\n"
                    + "varying vec2 v_texCoords;\n"
                    + "void main() {\n"
                    + "  v_color = a_color;\n"
                    + "  v_color.a *= (255.0 / 254.0);\n"
                    + "  v_texCoords = a_texCoord0;\n"
                    + "  gl_Position = u_projTrans * a_position;\n"
                    + "}\n";
    private static final String SUBMARINE_TINT_FRAGMENT_SHADER =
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
    private final OriginalFlashAnimationAssets assets;
    private final FlashApacheMarineAnimation.Actor targetDotActor = createTargetDotActor();
    private final FlashApacheMarineAnimation.Actor hiddenCreatureActor =
            new FlashApacheMarineAnimation.Actor();
    private final FlashApacheMarineAnimation.Actor sourceAircraftRoleActor =
            new FlashApacheMarineAnimation.Actor();
    private final FlashStencilMasks actionBuildingMasks = new FlashStencilMasks();
    private final float[] actionBuildingVertices = new float[20];
    private final float[] sourceRocketVertices = new float[20];
    private final FlashAffineTransform[] sourceRocketTransforms = {
            new FlashAffineTransform(), new FlashAffineTransform()
    };
    private final int[][] actionBuildingMaskEnds =
            new int[MAX_ACTION_BUILDING_CLIP_DEPTH][FlashStencilMasks.MAX_MASKS];
    private final float[] satelliteLaserOriginScratch = new float[4];
    private ShaderProgram submarineTintShader;
    private boolean submarineTintShaderChecked;

    public FlashBattleUnitRenderer(OriginalFlashAnimationAssets assets) {
        this.assets = assets;
    }

    private static FlashApacheMarineAnimation.Actor createTargetDotActor() {
        FlashApacheMarineAnimation.Actor actor = new FlashApacheMarineAnimation.Actor();
        actor.linkage = "redDot";
        actor.visible = true;
        return actor;
    }

    /** Draw at the authored root child's occupied depth, without advancing its clock. */
    public void drawHiddenCreature(SpriteBatch batch, Rectangle bounds,
                                   String childName, SourceHiddenBattleEffects effects) {
        if (!assets.isLoaded() || !effects.isActive()) return;
        boolean orca = "orca".equals(childName);
        if (!orca && !"nessy".equals(childName)) return;
        hiddenCreatureActor.sourceFrame = (orca ? effects.getOrcaFrame()
                : effects.getNessyFrame()) - 1;
        hiddenCreatureActor.sourceX = orca ? SourceHiddenBattleEffects.ORCA_X
                : SourceHiddenBattleEffects.NESSY_X;
        hiddenCreatureActor.sourceY = orca ? SourceHiddenBattleEffects.ORCA_Y
                : SourceHiddenBattleEffects.NESSY_Y;
        // Root coordinates use the unshifted center transform, not a corner island crop.
        hiddenCreatureActor.islandPlayerId = 0;
        ShaderProgram previousShader = batch.getShader();
        float previousColor = batch.getPackedColor();
        try {
            drawApacheClip(batch, bounds, hiddenCreatureActor, orca
                    ? OriginalFlashAnimationAssets.HIDDEN_ORCA_TIMELINE
                    : OriginalFlashAnimationAssets.HIDDEN_NESSY_TIMELINE, null);
        } finally {
            batch.setShader(previousShader);
            batch.setPackedColor(previousColor);
        }
    }

    /** The retained target dot is a direct battle child with stage origin (0, 0). */
    public void drawTargetDot(SpriteBatch batch, Rectangle bounds, String colorName, int depth) {
        drawTargetDot(batch, bounds, apacheTint(colorName), depth);
    }

    public void drawTargetDot(SpriteBatch batch, Rectangle bounds, FlashColorTransform tint, int depth) {
        if (!assets.isLoaded()) return;
        ShaderProgram previousShader = batch.getShader();
        float previousColor = batch.getPackedColor();
        try {
            float offsetX = rootOffsetX(bounds, 0f, 0, depth);
            drawApacheClip(batch, bounds, targetDotActor, "redDot", tint, offsetX);
        } finally {
            batch.setShader(previousShader);
            batch.setPackedColor(previousColor);
        }
    }

    public void draw(SpriteBatch batch, Rectangle mapBounds,
                     List<FlashSoldierOneAnimation> animations) {
        if (!assets.isLoaded()) return;
        boolean visible = false;
        for (int animationIndex = 0; animationIndex < animations.size(); animationIndex++) {
            FlashSoldierOneAnimation animation = animations.get(animationIndex);
            for (int actor = 0; actor < animation.getActorCount(); actor++) {
                visible |= animation.getActor(actor).visible;
            }
        }
        if (!visible) return;
        ShaderProgram previousShader = batch.getShader();
        float previousColor = batch.getPackedColor();
        try {
            for (int animationIndex = 0; animationIndex < animations.size(); animationIndex++) {
                FlashSoldierOneAnimation animation = animations.get(animationIndex);
                for (int index = 0; index < animation.getActorCount(); index++) {
                    FlashSoldierOneAnimation.Actor actor = animation.getActor(index);
                    if (!actor.visible) continue;
                    drawInfantryClip(batch, mapBounds, actor, actor.linkage, null, actor.sourceX, actor.sourceY, 0f);
                    String tintLinkage = index == 0
                            ? ("boat001_still".equals(actor.linkage)
                            ? "boat001_still_tint" : "boat001_tint")
                            : ("soldier001_shoot".equals(actor.linkage)
                            ? "soldier001_shoot_tint" : "soldier001_tint");
                    drawInfantryClip(batch, mapBounds, actor, tintLinkage, animation.getTint(),
                            animation.clipX(index, true), animation.clipY(index, true), 0f);
                }
            }
        } finally {
            batch.setShader(previousShader);
            batch.setPackedColor(previousColor);
        }
    }

    private void drawInfantryClip(SpriteBatch batch, Rectangle bounds,
                                   FlashSoldierOneAnimation.Actor actor, String linkage,
                                   FlashColorTransform tint, float clipX, float clipY, float offsetX) {
        FlashAnimationTimeline timeline = assets.getTimeline(linkage);
        if (timeline == null || timeline.getFrameCount() == 0) return;
        deploymentTransformScratch[0].setIdentity();
        deploymentColorScratch[0].identity();
        if (tint != null) {
            deploymentColorScratch[0].setProduct(deploymentColorScratch[0], tint);
        }
        drawTintedTree(batch, bounds, timeline.getFrame(
                Math.min(actor.sourceFrame, timeline.getFrameCount() - 1)),
                clipX, clipY, actor.islandPlayerId, offsetX, 0);
    }

    /** Draws one body or tint at its independently occupied source parent depth. */
    public void drawInfantryActor(SpriteBatch batch, Rectangle bounds,
                                  FlashSoldierOneAnimation animation, int actorIndex,
                                  boolean tint, int occupiedDepth) {
        FlashSoldierOneAnimation.Actor actor = animation.getActor(actorIndex);
        if (!assets.isLoaded() || !actor.visible) return;
        String linkage = actor.linkage;
        if (tint) {
            linkage = actorIndex == 0
                    ? ("boat001_still".equals(actor.linkage)
                    ? "boat001_still_tint" : "boat001_tint")
                    : ("soldier001_shoot".equals(actor.linkage)
                    ? "soldier001_shoot_tint" : "soldier001_tint");
        }
        ShaderProgram previousShader = batch.getShader();
        float previousColor = batch.getPackedColor();
        try {
            float clipX = animation.clipX(actorIndex, tint);
            drawInfantryClip(batch, bounds, actor, linkage, tint ? animation.getTint() : null,
                    clipX, animation.clipY(actorIndex, tint),
                    rootOffsetX(bounds, clipX, actor.islandPlayerId, occupiedDepth));
        } finally {
            batch.setShader(previousShader);
            batch.setPackedColor(previousColor);
        }
    }

    private void drawTintedTree(SpriteBatch batch, Rectangle bounds,
                                FlashAnimationTimeline.Frame frame,
                                float sourceX, float sourceY, int playerId, float offsetX, int depth) {
        if (frame == null || depth >= MAX_DEPLOYMENT_CLIP_DEPTH) return;
        FlashAffineTransform parent = deploymentTransformScratch[depth];
        FlashAffineTransform transform = deploymentTransformScratch[depth + 1];
        FlashColorTransform.Composition parentColor = deploymentColorScratch[depth];
        FlashColorTransform.Composition color = deploymentColorScratch[depth + 1];
        for (FlashAnimationTimeline.Layer layer : frame.layers) {
            transform.setProduct(parent, layer.a, layer.b, layer.c, layer.d, layer.tx, layer.ty);
            color.setProduct(parentColor, layer.colorTransform);
            TextureRegion region = assets.getShape(layer.shapeId);
            if (region != null) {
                drawTransformedLeaf(batch, bounds, region, layer.shapeId, transform, color,
                        sourceX, sourceY, playerId, offsetX);
            } else {
                FlashAnimationTimeline child = assets.getTimelineBySymbolId(layer.shapeId);
                if (child != null && child.getFrameCount() > 0) {
                    drawTintedTree(batch, bounds, child.getFrame(0),
                            sourceX, sourceY, playerId, offsetX, depth + 1);
                }
            }
        }
    }

    /** Draws source action-building clips at their two persistent island positions. */
    public void drawActionBuildings(SpriteBatch batch, Rectangle mapBounds,
                                    List<FlashActionBuildingAnimation> animations) {
        for (FlashActionBuildingAnimation animation : animations) {
            drawActionBuilding(batch, mapBounds, animation);
        }
        batch.setColor(com.badlogic.gdx.graphics.Color.WHITE);
    }

    /** Draws one persistent parent clip at its current source display depth. */
    public void drawActionBuilding(SpriteBatch batch, Rectangle mapBounds,
                                   FlashActionBuildingAnimation animation) {
        if (!assets.isLoaded() || animation == null) return;
        FlashAnimationTimeline timeline = assets.getTimeline(
                OriginalFlashAnimationAssets.ACTION_BUILDINGS_TIMELINE);
        if (timeline == null) return;
        FlashAnimationTimeline.Frame frame = timeline.getFrameByLabel(animation.getSourceFrameName());
        if (frame == null) frame = timeline.getFrame(0);
        float previousColor = batch.getPackedColor();
        try {
            FlashBattleRoutes.Point position = FlashBattleRoutes.actionBuildingPosition(
                    animation.playerId, animation.slot);
            actionBuildingTransformScratch[0].setIdentity();
            // The source parent starts at 100%; authored child layers retain their alpha.
            drawActionBuildingFrame(batch, mapBounds, frame, position.x, position.y,
                    animation, 1f, 0);
        } finally {
            batch.setPackedColor(previousColor);
        }
    }

    private void drawActionBuildingFrame(SpriteBatch batch, Rectangle mapBounds,
                                         FlashAnimationTimeline.Frame frame,
                                         float sourceX, float sourceY,
                                         FlashActionBuildingAnimation animation,
                                         float parentAlpha, int depth) {
        if (frame == null || parentAlpha <= 0f
                || depth >= MAX_ACTION_BUILDING_CLIP_DEPTH) {
            return;
        }
        int ownMaskCount = 0;
        int[] maskEnds = actionBuildingMaskEnds[depth];
        FlashAffineTransform parent = actionBuildingTransformScratch[depth];
        FlashAffineTransform transformed = actionBuildingTransformScratch[depth + 1];
        for (FlashAnimationTimeline.Layer layer : frame.layers) {
            while (ownMaskCount > 0 && layer.depth > maskEnds[ownMaskCount - 1]) {
                actionBuildingMasks.pop(batch);
                ownMaskCount--;
            }
            float alpha = parentAlpha * layer.alpha;
            if (alpha <= 0f) {
                continue;
            }
            transformed.setProduct(parent, layer.a, layer.b, layer.c, layer.d,
                    layer.tx, layer.ty);
            TextureRegion region = assets.getShape(layer.shapeId);
            if (region != null) {
                boolean mask = layer.clipDepth > layer.depth;
                if (mask) {
                    actionBuildingMasks.beginCoverage(batch);
                    maskEnds[ownMaskCount++] = layer.clipDepth;
                }
                FlashSpriteQuad.positions(actionBuildingVertices, transformed, mapBounds,
                        sourceX, sourceY, animation.playerId,
                        assets.getShapeOriginX(layer.shapeId),
                        assets.getShapeOriginY(layer.shapeId),
                        region.getRegionWidth(), region.getRegionHeight());
                batch.setColor(1f, 1f, 1f, mask ? 1f : alpha);
                float color = batch.getPackedColor();
                for (int vertex = 0; vertex < 20; vertex += 5) {
                    actionBuildingVertices[vertex + 2] = color;
                }
                actionBuildingVertices[3] = region.getU();
                actionBuildingVertices[4] = region.getV2();
                actionBuildingVertices[8] = region.getU();
                actionBuildingVertices[9] = region.getV();
                actionBuildingVertices[13] = region.getU2();
                actionBuildingVertices[14] = region.getV();
                actionBuildingVertices[18] = region.getU2();
                actionBuildingVertices[19] = region.getV2();
                batch.draw(region.getTexture(), actionBuildingVertices, 0, 20);
                if (mask) {
                    actionBuildingMasks.endCoverage(batch);
                }
                continue;
            }

            FlashAnimationTimeline nested = assets.getTimelineBySymbolId(layer.shapeId);
            if (nested == null || nested.getFrameCount() == 0) {
                continue;
            }
            if (layer.shapeId == FlashActionBuildingAnimation.PROPAGANDA_BEAM_SYMBOL_ID
                    && "beamMC".equals(layer.name)) {
                drawPropagandaTransmitter(batch, mapBounds, nested, transformed,
                        sourceX, sourceY, parentAlpha, animation);
                continue;
            }

            FlashAnimationTimeline.Frame nestedFrame = nested.getFrameByLabel(animation.religionCode);
            if (nestedFrame == null) {
                nestedFrame = nested.getFrame(animation.getNestedFrameIndex(
                        nested.symbolId, nested.getFrameCount()));
            }
            drawActionBuildingFrame(batch, mapBounds, nestedFrame, sourceX, sourceY,
                    animation, alpha, depth + 1);
            SourceSpaceRocketTrail trail = animation.getSourceSpaceRocketTrail(nested.symbolId);
            if (trail != null) {
                drawSpaceRocketTrail(batch, mapBounds, transformed, sourceX, sourceY,
                        animation.playerId, alpha, trail);
            }
        }
        while (ownMaskCount-- > 0) {
            actionBuildingMasks.pop(batch);
        }
    }

    /** Apply Flash's beamMC color transform before drawing its authored children. */
    private void drawSpaceRocketTrail(SpriteBatch batch, Rectangle bounds,
                                      FlashAffineTransform rocket, float sourceX, float sourceY,
                                      int playerId, float parentAlpha, SourceSpaceRocketTrail trail) {
        // Sprite 102 contains shape 101 at the origin. New puffs occupy increasing
        // depths above the rocket's authored children, as siblings of its emitter.
        final int shapeId = 101;
        TextureRegion puff = assets.getShape(shapeId);
        if (puff == null) return;
        for (int slot = 0; slot < trail.getCreatedCount(); slot++) {
            if (!trail.isAttached(slot)) continue;
            float scale = (float) (trail.getScalePercent(slot) / 100d);
            spaceTrailTransform.setProduct(rocket, scale, 0f, 0f, scale,
                    (float) trail.getX(slot), (float) trail.getY(slot));
            batch.setColor(1f, 1f, 1f, parentAlpha * (float) (trail.getAlpha(slot) / 100d));
            drawTransformedQuad(batch, bounds, puff, shapeId, spaceTrailTransform,
                    sourceX, sourceY, playerId, 0f);
        }
    }

    private void drawPropagandaTransmitter(SpriteBatch batch, Rectangle bounds,
                                            FlashAnimationTimeline timeline,
                                            FlashAffineTransform parent,
                                            float sourceX, float sourceY, float parentAlpha,
                                            FlashActionBuildingAnimation animation) {
        FlashColorTransform tint = animation.getPropagandaBeamTint();
        if (tint == null) return;
        FlashAnimationTimeline.Frame frame = timeline.getFrame(animation.getNestedFrameIndex(
                timeline.symbolId, timeline.getFrameCount()));
        if (frame == null || frame.layers.length == 0) return;

        ShaderProgram previousShader = batch.getShader();
        deploymentTransformScratch[0].setProduct(parent, 1f, 0f, 0f, 1f, 0f, 0f);
        FlashColorTransform.Composition color = deploymentColorScratch[0].identity();
        color.alphaMultiplier = parentAlpha;
        color.setProduct(color, tint);
        try {
            drawTintedTree(batch, bounds, frame, sourceX, sourceY, animation.playerId, 0f, 0);
        } finally {
            batch.setShader(previousShader);
        }
    }

    private static FlashAffineTransform[] createActionBuildingTransformScratch() {
        FlashAffineTransform[] transforms = new FlashAffineTransform[
                MAX_ACTION_BUILDING_CLIP_DEPTH + 1];
        for (int index = 0; index < transforms.length; index++) {
            transforms[index] = new FlashAffineTransform();
        }
        return transforms;
    }

    public void drawApacheMarine(SpriteBatch batch, Rectangle mapBounds,
                                 List<FlashApacheMarineAnimation> animations) {
        if (!assets.isLoaded() || !hasVisibleApacheActor(animations)) return;
        ShaderProgram previousShader = batch.getShader();
        float previousColor = batch.getPackedColor();
        try {
            for (FlashApacheMarineAnimation animation : animations) {
                FlashColorTransform tint = apacheTint(animation.getColorName());
                for (int index = 0; index < animation.getActorCount(); index++) {
                    FlashApacheMarineAnimation.Actor actor = animation.getActor(index);
                    if (actor.visible) {
                        drawApacheClip(batch, mapBounds, actor, actor.linkage, null);
                    }
                    // Unit attaches the separate shadow between Apache body and tint.
                    if (index == 0 && animation.getApacheShadow().visible) {
                        drawApacheClip(batch, mapBounds, animation.getApacheShadow(),
                                "apache_shadow", null);
                    }
                    if (!actor.visible) continue;
                    String tintLinkage = index == 0 ? "apache_tint"
                            : "soldier001_shoot".equals(actor.linkage)
                            ? "soldier001_shoot_tint" : "soldier001_tint";
                    drawApacheClip(batch, mapBounds, actor, tintLinkage, tint);
                }
            }
        } finally {
            batch.setShader(previousShader);
            batch.setPackedColor(previousColor);
        }
    }

    private static boolean hasVisibleApacheActor(List<FlashApacheMarineAnimation> animations) {
        for (int index = 0; index < animations.size(); index++) {
            FlashApacheMarineAnimation animation = animations.get(index);
            if (animation.getApacheShadow().visible) return true;
            for (int actor = 0; actor < animation.getActorCount(); actor++) {
                if (animation.getActor(actor).visible) return true;
            }
        }
        return false;
    }

    /** Draws a separate body or tint peer, without grouping it with other actors. */
    public void drawApacheActor(SpriteBatch batch, Rectangle bounds,
                                 FlashApacheMarineAnimation animation, int actorIndex,
                                 boolean tint, int occupiedDepth) {
        FlashApacheMarineAnimation.Actor actor = animation.getActor(actorIndex);
        if (!assets.isLoaded() || !actor.visible) return;
        String linkage = actor.linkage;
        if (tint) {
            linkage = actorIndex == 0 ? "apache_tint"
                    : "soldier001_shoot".equals(actor.linkage)
                    ? "soldier001_shoot_tint" : "soldier001_tint";
        }
        ShaderProgram previousShader = batch.getShader();
        float previousColor = batch.getPackedColor();
        try {
            drawApacheClip(batch, bounds, actor, linkage,
                    tint ? apacheTint(animation.getColorName()) : null,
                    rootOffsetX(bounds, actor.sourceX, actor.islandPlayerId, occupiedDepth));
        } finally {
            batch.setShader(previousShader);
            batch.setPackedColor(previousColor);
        }
    }

    public void drawApacheShadow(SpriteBatch batch, Rectangle bounds,
                                  FlashApacheMarineAnimation animation, int occupiedDepth) {
        if (!assets.isLoaded() || !animation.getApacheShadow().visible) return;
        ShaderProgram previousShader = batch.getShader();
        float previousColor = batch.getPackedColor();
        try {
            FlashApacheMarineAnimation.Actor shadow = animation.getApacheShadow();
            drawApacheClip(batch, bounds, shadow, "apache_shadow", null,
                    rootOffsetX(bounds, shadow.sourceX, shadow.islandPlayerId, occupiedDepth));
        } finally {
            batch.setShader(previousShader);
            batch.setPackedColor(previousColor);
        }
    }

    private static FlashColorTransform apacheTint(String colorName) {
        switch (colorName) {
            case "blue": return APACHE_TINTS[0];
            case "red": return APACHE_TINTS[1];
            case "orange": return APACHE_TINTS[2];
            case "yellow": return APACHE_TINTS[3];
            case "green": return APACHE_TINTS[4];
            default: throw new IllegalArgumentException("Unknown Apache player color");
        }
    }

    private void drawApacheClip(SpriteBatch batch, Rectangle bounds,
                                FlashApacheMarineAnimation.Actor actor, String linkage,
                                FlashColorTransform tint) {
        drawApacheClip(batch, bounds, actor, linkage, tint, 0f);
    }

    private void drawApacheClip(SpriteBatch batch, Rectangle bounds, FlashApacheMarineAnimation.Actor actor,
                                String linkage, FlashColorTransform tint, float offsetX) {
        FlashAnimationTimeline timeline = assets.getTimeline(linkage);
        if (timeline == null || timeline.getFrameCount() == 0) return;
        deploymentTransformScratch[0].setIdentity();
        deploymentTransformScratch[1].setProduct(deploymentTransformScratch[0],
                actor.scale, 0f, 0f, actor.scale, 0f, 0f);
        deploymentColorScratch[0].identity();
        deploymentColorScratch[1].identity();
        deploymentColorScratch[1].alphaMultiplier = actor.alpha;
        if (tint != null) {
            deploymentColorScratch[1].setProduct(deploymentColorScratch[1], tint);
        }
        drawApacheFrame(batch, bounds, timeline.getFrame(Math.min(actor.sourceFrame,
                timeline.getFrameCount() - 1)), actor, offsetX, 1);
    }

    private void drawApacheFrame(SpriteBatch batch, Rectangle bounds,
                                 FlashAnimationTimeline.Frame frame,
                                 FlashApacheMarineAnimation.Actor actor, float offsetX, int depth) {
        if (frame == null || depth >= MAX_DEPLOYMENT_CLIP_DEPTH) return;
        FlashAffineTransform parent = deploymentTransformScratch[depth];
        FlashAffineTransform transform = deploymentTransformScratch[depth + 1];
        FlashColorTransform.Composition parentColor = deploymentColorScratch[depth];
        FlashColorTransform.Composition color = deploymentColorScratch[depth + 1];
        for (FlashAnimationTimeline.Layer layer : frame.layers) {
            transform.setProduct(parent, layer.a, layer.b, layer.c, layer.d, layer.tx, layer.ty);
            color.setProduct(parentColor, layer.colorTransform);
            TextureRegion region = assets.getShape(layer.shapeId);
            if (region != null) {
                drawTransformedLeaf(batch, bounds, region, layer.shapeId, transform, color,
                        actor.sourceX, actor.sourceY, actor.islandPlayerId, offsetX);
                continue;
            }
            FlashAnimationTimeline nested = assets.getTimelineBySymbolId(layer.shapeId);
            if (nested != null && nested.getFrameCount() > 0) {
                int nestedFrame = Math.min(actor.sourceFrame, nested.getFrameCount() - 1);
                drawApacheFrame(batch, bounds, nested.getFrame(nestedFrame), actor, offsetX, depth + 1);
            }
        }
    }

    /** Draws a suicide body, tint, or retained explosion at its own parent depth. */
    public void drawSuicideActor(SpriteBatch batch, Rectangle bounds,
                                  FlashSuicideBomberAnimation.Actor actor,
                                  String colorName, int occupiedDepth) {
        if (!assets.isLoaded() || !actor.visible || actor.alpha <= 0f) return;
        FlashAnimationTimeline timeline = assets.getTimeline(actor.linkage);
        if (timeline == null || timeline.getFrameCount() == 0) return;
        ShaderProgram previousShader = batch.getShader();
        float previousColor = batch.getPackedColor();
        try {
            deploymentTransformScratch[0].setIdentity();
            setSuicideColor(deploymentColorScratch[0], actor.linkage, colorName, actor.alpha);
            drawSuicideFrame(batch, bounds, timeline.getFrame(Math.min(actor.sourceFrame,
                    timeline.getFrameCount() - 1)), actor,
                    rootOffsetX(bounds, actor.renderX, actor.islandPlayerId, occupiedDepth), 0);
        } finally {
            batch.setShader(previousShader);
            batch.setPackedColor(previousColor);
        }
    }

    static void setSuicideColor(FlashColorTransform.Composition color, String linkage,
                                 String colorName, float movieClipAlpha) {
        color.identity();
        if ("suicide_bomber_tint".equals(linkage)) {
            color.setProduct(color, apacheTint(colorName));
        }
        // Actor alpha is MovieClip._alpha, including its initial palette
        // alpha. View's fade writes replace that channel, not multiply it.
        color.alphaMultiplier = movieClipAlpha;
        color.alphaAdd = 0f;
    }

    private void drawSuicideFrame(SpriteBatch batch, Rectangle bounds,
                                   FlashAnimationTimeline.Frame frame,
                                   FlashSuicideBomberAnimation.Actor actor, float offsetX, int depth) {
        if (frame == null || depth >= MAX_DEPLOYMENT_CLIP_DEPTH) return;
        FlashAffineTransform parent = deploymentTransformScratch[depth];
        FlashAffineTransform transform = deploymentTransformScratch[depth + 1];
        FlashColorTransform.Composition parentColor = deploymentColorScratch[depth];
        FlashColorTransform.Composition color = deploymentColorScratch[depth + 1];
        for (FlashAnimationTimeline.Layer layer : frame.layers) {
            transform.setProduct(parent, layer.a, layer.b, layer.c, layer.d, layer.tx, layer.ty);
            color.setProduct(parentColor, layer.colorTransform);
            TextureRegion region = assets.getShape(layer.shapeId);
            if (region != null) {
                drawTransformedLeaf(batch, bounds, region, layer.shapeId, transform, color,
                        actor.renderX, actor.renderY, actor.islandPlayerId, offsetX);
            } else {
                FlashAnimationTimeline nested = assets.getTimelineBySymbolId(layer.shapeId);
                if (nested != null && nested.getFrameCount() > 0) {
                    drawSuicideFrame(batch, bounds, nested.getFrame(Math.min(actor.sourceFrame,
                            nested.getFrameCount() - 1)), actor, offsetX, depth + 1);
                }
            }
        }
    }

    public void drawChinookTank(SpriteBatch batch, Rectangle mapBounds,
                                List<FlashChinookTankAnimation> animations) {
        if (!assets.isLoaded() || !hasVisibleDeploymentActor(animations)) {
            return;
        }
        ShaderProgram previousShader = batch.getShader();
        float previousColor = batch.getPackedColor();
        try {
            for (int index = 0; index < animations.size(); index++) {
                FlashChinookTankAnimation animation = animations.get(index);
                // Unit.appMC_depth: attached base = carrier - 2, turret =
                // base + 1. The separate shadow is attached after the carrier.
                drawDeploymentActor(batch, mapBounds, animation, animation.getActor(1));
                drawDeploymentActor(batch, mapBounds, animation, animation.getActor(2));
                drawDeploymentActor(batch, mapBounds, animation, animation.getActor(0));
                drawDeploymentActor(batch, mapBounds, animation, animation.getChinookShadow());
            }
        } finally {
            batch.setShader(previousShader);
            batch.setPackedColor(previousColor);
        }
    }

    private static boolean hasVisibleDeploymentActor(List<FlashChinookTankAnimation> animations) {
        for (int index = 0; index < animations.size(); index++) {
            FlashChinookTankAnimation animation = animations.get(index);
            if (animation.getChinookShadow().visible) return true;
            for (int actor = 0; actor < animation.getActorCount(); actor++) {
                if (animation.getActor(actor).visible) return true;
            }
        }
        // getShader returns the owned default even when customShader is null.
        // Restoring that object through setShader would flush an untouched batch.
        return false;
    }

    /** Draws one direct Chinook/tank clip at its occupied battle-parent depth. */
    public void drawChinookActor(SpriteBatch batch, Rectangle mapBounds,
                                 SourceChinookDisplayDepths.Binding binding,
                                 boolean shadow) {
        if (!assets.isLoaded()) return;
        FlashChinookTankAnimation animation = binding.animation;
        FlashChinookTankAnimation.Actor actor = shadow
                ? animation.getChinookShadow() : animation.getActor(binding.actorIndex);
        if (!actor.visible) return;
        ShaderProgram previousShader = batch.getShader();
        float previousColor = batch.getPackedColor();
        try {
            int depth = (shadow ? binding.shadow() : binding.body()).getDepth();
            drawDeploymentActor(batch, mapBounds, animation, actor,
                    deploymentCropOffset(mapBounds, actor, depth));
        } finally {
            batch.setShader(previousShader);
            batch.setPackedColor(previousColor);
        }
    }

    private void drawDeploymentActor(SpriteBatch batch, Rectangle mapBounds,
                                      FlashChinookTankAnimation animation,
                                      FlashChinookTankAnimation.Actor actor) {
        drawDeploymentActor(batch, mapBounds, animation, actor,
                deploymentCropOffset(mapBounds, animation, actor));
    }

    private void drawDeploymentActor(SpriteBatch batch, Rectangle mapBounds,
                                      FlashChinookTankAnimation animation,
                                      FlashChinookTankAnimation.Actor actor, float cropOffsetX) {
        if (!actor.visible) return;
        FlashAnimationTimeline timeline = assets.getTimeline(actor.linkage);
        if (timeline == null || timeline.getFrameCount() == 0) return;
        deploymentTransformScratch[0].setIdentity();
        deploymentColorScratch[0].identity();
        drawDeploymentFrame(batch, mapBounds, timeline.getFrame(
                Math.min(actor.sourceFrame, timeline.getFrameCount() - 1)), animation, actor,
                cropOffsetX, 0);
    }

    // IslandCamera.tree leaves low-depth, ungrouped root clips in the centered stage.
    static float deploymentCropOffset(Rectangle mapBounds, FlashChinookTankAnimation.Actor actor,
                                      int occupiedDepth) {
        return rootOffsetX(mapBounds, actor.renderX, actor.islandPlayerId, occupiedDepth);
    }

    private static float rootOffsetX(Rectangle bounds, float x, int island, int occupiedDepth) {
        return BattlefieldCityLayout.rootClipX(bounds, x, occupiedDepth)
                - BattlefieldCityLayout.sourceX(bounds, x, island);
    }

    // Standalone artwork previews have no retained display tree or occupied depth.
    static float deploymentCropOffset(Rectangle mapBounds,
                                      FlashChinookTankAnimation animation,
                                      FlashChinookTankAnimation.Actor actor) {
        float progress = animation.isTankDeployed()
                && actor != animation.getActor(0)
                && actor != animation.getChinookShadow()
                ? 1f : animation.getCropProgress();
        return BattlefieldCityLayout.sourceXBetween(mapBounds, actor.renderX,
                animation.getAttackerPlayerId(), animation.getTargetPlayerId(), progress)
                - BattlefieldCityLayout.sourceX(mapBounds, actor.renderX,
                actor.islandPlayerId);
    }

    /** Walk only the recovered deployment clips; do not change other unit render paths. */
    private void drawDeploymentFrame(SpriteBatch batch, Rectangle mapBounds,
                                      FlashAnimationTimeline.Frame frame,
                                      FlashChinookTankAnimation animation,
                                      FlashChinookTankAnimation.Actor actor,
                                      float cropOffsetX, int depth) {
        if (frame == null || depth >= MAX_DEPLOYMENT_CLIP_DEPTH) return;
        FlashAffineTransform parent = deploymentTransformScratch[depth];
        FlashAffineTransform transform = deploymentTransformScratch[depth + 1];
        FlashColorTransform.Composition parentColor = deploymentColorScratch[depth];
        FlashColorTransform.Composition color = deploymentColorScratch[depth + 1];
        for (FlashAnimationTimeline.Layer layer : frame.layers) {
            boolean tankShadow = layer.shapeId == 677;
            if (tankShadow && !animation.isTankShadowVisible()) continue;
            float localY = layer.ty + (tankShadow ? animation.getTankShadowOffsetY() : 0f);
            transform.setProduct(parent, layer.a, layer.b, layer.c, layer.d, layer.tx, localY);
            color.setProduct(parentColor, layer.colorTransform);
            TextureRegion region = assets.getShape(layer.shapeId);
            if (region != null) {
                drawTransformedLeaf(batch, mapBounds, region, layer.shapeId, transform, color,
                        actor.renderX, actor.renderY, actor.islandPlayerId, cropOffsetX);
                continue;
            }
            FlashAnimationTimeline nested = assets.getTimelineBySymbolId(layer.shapeId);
            if (nested == null || nested.getFrameCount() == 0) continue;
            // View explicitly seeks chinook_shadow.mc to the carrier's frame;
            // the tank's nested shadow is a one-frame clip.
            int childFrame = layer.shapeId == 2373 ? actor.sourceFrame : 0;
            drawDeploymentFrame(batch, mapBounds, nested.getFrame(
                    Math.min(childFrame, nested.getFrameCount() - 1)), animation, actor,
                    cropOffsetX, depth + 1);
        }
    }

    private void drawTransformedLeaf(SpriteBatch batch, Rectangle mapBounds,
                                      TextureRegion region, int shapeId,
                                      FlashAffineTransform transform,
                                      FlashColorTransform.Composition color,
                                      float sourceX, float sourceY, int islandPlayerId,
                                      float cropOffsetX) {
        if (!setDeploymentColor(batch, color)) return;
        drawTransformedQuad(batch, mapBounds, region, shapeId, transform,
                sourceX, sourceY, islandPlayerId, cropOffsetX);
    }

    private void drawTransformedQuad(SpriteBatch batch, Rectangle mapBounds,
                                     TextureRegion region, int shapeId, FlashAffineTransform transform,
                                     float sourceX, float sourceY, int islandPlayerId, float cropOffsetX) {
        FlashSpriteQuad.positions(deploymentVertices, transform, mapBounds,
                sourceX, sourceY, islandPlayerId,
                assets.getShapeOriginX(shapeId), assets.getShapeOriginY(shapeId),
                region.getRegionWidth(), region.getRegionHeight());
        for (int vertex = 0; vertex < 20; vertex += 5) {
            deploymentVertices[vertex] += cropOffsetX;
        }
        float packed = batch.getPackedColor();
        for (int vertex = 0; vertex < 20; vertex += 5) {
            deploymentVertices[vertex + 2] = packed;
        }
        deploymentVertices[3] = region.getU();
        deploymentVertices[4] = region.getV2();
        deploymentVertices[8] = region.getU();
        deploymentVertices[9] = region.getV();
        deploymentVertices[13] = region.getU2();
        deploymentVertices[14] = region.getV();
        deploymentVertices[18] = region.getU2();
        deploymentVertices[19] = region.getV2();
        batch.draw(region.getTexture(), deploymentVertices, 0, 20);
    }

    private boolean setDeploymentColor(SpriteBatch batch, FlashColorTransform.Composition color) {
        if (color.isIdentity()) {
            batch.setShader(null);
        } else {
            ensureSubmarineTintShader();
            if (submarineTintShader == null) return false;
            // Uniforms may change even when the shader object is unchanged.
            batch.flush();
            batch.setShader(submarineTintShader);
            submarineTintShader.setUniformf("u_flashMultipliers", color.redMultiplier,
                    color.greenMultiplier, color.blueMultiplier, color.alphaMultiplier);
            submarineTintShader.setUniformf("u_flashAdditions", color.redAdd,
                    color.greenAdd, color.blueAdd, color.alphaAdd);
        }
        batch.setColor(com.badlogic.gdx.graphics.Color.WHITE);
        return true;
    }

    private static FlashColorTransform.Composition[] createDeploymentColorScratch() {
        FlashColorTransform.Composition[] colors =
                new FlashColorTransform.Composition[MAX_DEPLOYMENT_CLIP_DEPTH + 1];
        for (int i = 0; i < colors.length; i++) colors[i] = new FlashColorTransform.Composition();
        return colors;
    }

    /** Draws the recovered Flash rocket sprite and its original fading smoke artwork. */
    public void drawRocket(SpriteBatch batch, Rectangle mapBounds,
                           List<FlashRocketAnimation> animations) {
        if (!assets.isLoaded()) {
            return;
        }
        TextureRegion rocketShape = assets.getShape(
                OriginalFlashAnimationAssets.ROCKET_BODY_SHAPE_ID);
        TextureRegion smokeShape = assets.getShape(
                OriginalFlashAnimationAssets.ROCKET_TRAIL_SHAPE_ID);
        if (rocketShape == null || smokeShape == null) {
            return;
        }
        float mapScale = BattlefieldCityLayout.sourceScale(mapBounds);
        for (FlashRocketAnimation animation : animations) {
            if (animation.getSourcePlayback() != null) {
                // Source roles are visited by the root display-depth dispatcher.
                continue;
            }
            FlashBattleRoutes.RocketStrike route = animation.getRoute();
            for (int trail = 0; trail < animation.getTrailCount(); trail++) {
                float trailX = animation.getTrailX(trail);
                drawRocketSprite(batch, mapBounds, smokeShape,
                        trailX, animation.getTrailY(trail), route.attackerPlayerId,
                        route.targetPlayerId, rocketProgress(route, trailX), 0f,
                        animation.getTrailAlpha(trail), mapScale, 1f);
            }
            FlashRocketAnimation.Actor rocket = animation.getRocket();
            if (rocket.visible) {
                drawRocketSprite(batch, mapBounds, rocketShape, rocket.sourceX, rocket.sourceY,
                        route.attackerPlayerId, route.targetPlayerId,
                        rocketProgress(route, rocket.sourceX), rocket.rotationDegrees, 1f,
                        mapScale, rocket.scaleY);
            }
        }
        batch.setColor(com.badlogic.gdx.graphics.Color.WHITE);
    }

    /** Paint one physical root role; the dispatcher supplies ascending depth order. */
    public void drawSourceRocketRole(SpriteBatch batch, Rectangle mapBounds,
                                     SourceRocketDisplayDepths.Binding binding,
                                     BattlefieldDisplayState.Kind kind, int index) {
        if (!assets.isLoaded()) return;
        if (kind == BattlefieldDisplayState.Kind.UNIT_BODY) {
            if (binding.body() != null && binding.body().isAttached()) {
                drawSourceRocketBody(batch, mapBounds, binding.animation);
            }
        } else if (kind == BattlefieldDisplayState.Kind.UNIT_DOT) {
            if (binding.dot() != null && binding.dot().isAttached()) {
                drawTargetDot(batch, mapBounds, binding.animation.getSourceTint(), binding.dot().getDepth());
            }
        } else if (kind == BattlefieldDisplayState.Kind.EFFECT) {
              if (index <= SourceRocketDisplayDepths.EXPLOSION_ROLE_INDEX) {
                  int effectIndex = SourceRocketDisplayDepths.EXPLOSION_ROLE_INDEX - index;
                  if (effectIndex >= binding.getExplosionCount()
                          || binding.explosion(effectIndex) == null
                          || !binding.explosion(effectIndex).isAttached()) return;
                FlashBattleRoutes.RocketStrike route = binding.animation.getRoute();
                FlashAnimationTimeline timeline = assets.getTimeline(
                        binding.animation.getImpactLinkage());
                if (timeline != null) {
                    FlashAnimationTimeline.Frame frame = timeline.getFrame(
                            binding.getExplosionFrameIndex(effectIndex));
                    float effectX = (float) binding.getExplosionX(effectIndex);
                    float effectY = (float) binding.getExplosionY(effectIndex);
                    float previousColor = batch.getPackedColor();
                    try {
                        if (frame != null) {
                            for (FlashAnimationTimeline.Layer layer : frame.layers) {
                                TextureRegion shape = assets.getShape(layer.shapeId);
                                if (shape == null) continue;
                                FlashAffineTransform transform = sourceRocketTransforms[0]
                                        .setProduct(sourceRocketTransforms[1].setIdentity(),
                                                layer.a, layer.b, layer.c, layer.d,
                                                layer.tx, layer.ty);
                                drawSourceRocketShape(batch, mapBounds, route, layer.shapeId,
                                        shape, transform, effectX, effectY, layer.alpha);
                            }
                        }
                    } finally {
                        batch.setPackedColor(previousColor);
                    }
                }
            } else if (index >= 0 && index < binding.getSmokeSlotCount()) {
                if (binding.smoke(index) != null && binding.smoke(index).isAttached()) {
                    drawSourceRocketSmokeSlot(batch, mapBounds, binding.animation, index);
                }
            }
        }
    }

    /** Paints the authored rocket movie frame, source mask and player tint. */
    private void drawSourceRocketBody(SpriteBatch batch, Rectangle mapBounds,
                                      FlashRocketAnimation animation) {
        SourceRocketPlayback rocket = animation.getSourcePlayback();
        FlashBattleRoutes.RocketStrike route = animation.getRoute();
        ShaderProgram previousShader = batch.getShader();
        float previousColor = batch.getPackedColor();
        try {
            if (rocket.isBodyAttached()) {
                double radians = Math.toRadians(rocket.getRotation());
                float cosine = (float) Math.cos(radians);
                float sine = (float) Math.sin(radians);
                FlashAffineTransform parent = sourceRocketTransforms[0].setIdentity();
                parent.setProduct(sourceRocketTransforms[1].setIdentity(),
                        cosine, sine, -sine * (float) rocket.getParentScaleY(),
                        cosine * (float) rocket.getParentScaleY(), 0f, 0f);
                float sourceX = (float) rocket.getRenderX();
                float sourceY = (float) rocket.getRenderY();
                int maskShape = rocket.getSourceFrame() == 1 ? 789 : 797;
                TextureRegion mask = assets.getShape(maskShape);
                TextureRegion body = assets.getShape(792);
                if (mask != null && body != null) {
                    actionBuildingMasks.beginCoverage(batch);
                    FlashAffineTransform child = sourceRocketTransforms[1];
                    if (rocket.getSourceFrame() == 1) {
                        child.setProduct(parent, 0.6921234130859375f, 0f, 0f,
                                0.6921234130859375f,
                                -133.2f + (float) rocket.getMaskOffsetX(), -27.45f);
                    } else {
                        child.setProduct(parent, 1f, 0f, 0f, 1f, 0f, 0f);
                    }
                    drawSourceRocketShape(batch, mapBounds, route, maskShape, mask,
                            child, sourceX, sourceY, 1f);
                    actionBuildingMasks.endCoverage(batch);
                    drawSourceRocketBitmap(batch, mapBounds, route, 792, body,
                            parent, sourceX, sourceY);
                    if (rocket.getSourceFrame() == 1) {
                        TextureRegion tint = assets.getShape(794);
                        if (tint != null) {
                            beginSubmarineTint(batch, animation.getSourceTint());
                            drawSourceRocketBitmap(batch, mapBounds, route, 794, tint,
                                    parent, sourceX, sourceY);
                            batch.setShader(previousShader);
                        }
                    }
                    actionBuildingMasks.pop(batch);
                    // Frame 3 replaces the mask at depth 1 and body at depth 2;
                    // the newly placed depth-4 tint clip is outside clip_depth 3.
                    // The old tinted AS2 reference is detached, so this child is plain.
                    // Submarine rockets use this same timeline at half parent height.
                    if (rocket.getSourceFrame() == 3) {
                        TextureRegion tint = assets.getShape(794);
                        if (tint != null) {
                            drawSourceRocketBitmap(batch, mapBounds, route, 794, tint,
                                    parent, sourceX, sourceY);
                        }
                    }
                }
            }
        } finally {
            batch.setShader(previousShader);
            batch.setPackedColor(previousColor);
        }
    }

    private void drawSourceRocketBitmap(SpriteBatch batch, Rectangle mapBounds,
            FlashBattleRoutes.RocketStrike route, int shapeId, TextureRegion region,
            FlashAffineTransform parent, float sourceX, float sourceY) {
        // Shapes 792 and 794 each fill a horizontal path with a vertical
        // 24x142 image. Keep the full bitmap and apply its SVG pattern matrix
        // beneath the moving symbol. The tint's local placement gives it the
        // same registration as the body after applying its own pattern.
        float b = -0.4583f * 24f / region.getRegionWidth();
        float c = 0.4583f * 142f / region.getRegionHeight();
        float tx = -22.05f - c * assets.getShapeOriginY(shapeId);
        float ty = 5.45f - b * assets.getShapeOriginX(shapeId);
        FlashAffineTransform fill = sourceRocketTransforms[1]
                .setProduct(parent, 0f, b, c, 0f, tx, ty);
        drawSourceRocketShape(batch, mapBounds, route, shapeId, region,
                fill, sourceX, sourceY, 1f);
    }

    private void drawSourceRocketSmokeSlot(SpriteBatch batch, Rectangle mapBounds,
                                           FlashRocketAnimation animation, int slot) {
        TextureRegion smoke = assets.getShape(
                OriginalFlashAnimationAssets.ROCKET_TRAIL_SHAPE_ID);
        if (smoke == null) return;
        SourceRocketPlayback rocket = animation.getSourcePlayback();
        float previousColor = batch.getPackedColor();
        FlashAffineTransform transform = sourceRocketTransforms[0]
                .setProduct(sourceRocketTransforms[1].setIdentity(),
                        1f, 0f, 0f, 1f, -5f, -5f);
        drawSourceRocketShape(batch, mapBounds, animation.getRoute(),
                OriginalFlashAnimationAssets.ROCKET_TRAIL_SHAPE_ID,
                smoke, transform, (float) rocket.getTrailX(slot),
                (float) rocket.getTrailY(slot),
                (float) (rocket.getTrailAlpha(slot) / 100d));
        if (rocket.getParentScaleY() == 1d) {
            batch.setPackedColor(previousColor);
        } else {
            batch.setColor(com.badlogic.gdx.graphics.Color.WHITE);
        }
    }

    /** The phone camera projects each root puff from its own stored stage position. */
    public void drawSourceAircraftSmoke(SpriteBatch batch, Rectangle mapBounds,
                                         SourceAircraftTrailDisplay display, int slot) {
        drawSourceAircraftSmoke(batch, mapBounds, display.trail, slot, display.attackerPlayerId);
    }

    public void drawSourceAircraftSmoke(SpriteBatch batch, Rectangle mapBounds,
                                         SourceAircraftTrail trail, int slot, int attackerPlayerId) {
        if (!assets.isLoaded() || !trail.isAttached(slot)) return;
        int shape = OriginalFlashAnimationAssets.ROCKET_TRAIL_SHAPE_ID;
        TextureRegion smoke = assets.getShape(shape);
        if (smoke == null) return;
        float previousColor = batch.getPackedColor();
        FlashAffineTransform transform = sourceRocketTransforms[0]
                .setProduct(sourceRocketTransforms[1].setIdentity(),
                        1f, 0f, 0f, 1f, -5f, -5f);
        FlashSpriteQuad.positions(sourceRocketVertices, transform, mapBounds,
                (float) trail.getX(slot), (float) trail.getY(slot), attackerPlayerId,
                assets.getShapeOriginX(shape), assets.getShapeOriginY(shape),
                smoke.getRegionWidth(), smoke.getRegionHeight());
        float sourceX = (float) trail.getX(slot);
        float cropOffset = BattlefieldCityLayout.movingClipX(mapBounds, sourceX)
                - BattlefieldCityLayout.sourceX(mapBounds, sourceX, attackerPlayerId);
        for (int vertex = 0; vertex < 20; vertex += 5)
            sourceRocketVertices[vertex] += cropOffset;
        batch.setColor(1f, 1f, 1f, (float) Math.max(0d, Math.min(1d,
                trail.getAlpha(slot) / 100d)));
        float packed = batch.getPackedColor();
        for (int vertex = 0; vertex < 20; vertex += 5)
            sourceRocketVertices[vertex + 2] = packed;
        sourceRocketVertices[3] = smoke.getU();
        sourceRocketVertices[4] = smoke.getV2();
        sourceRocketVertices[8] = smoke.getU();
        sourceRocketVertices[9] = smoke.getV();
        sourceRocketVertices[13] = smoke.getU2();
        sourceRocketVertices[14] = smoke.getV();
        sourceRocketVertices[18] = smoke.getU2();
        sourceRocketVertices[19] = smoke.getV2();
        batch.draw(smoke.getTexture(), sourceRocketVertices, 0, 20);
        batch.setPackedColor(previousColor);
    }

    private void drawSourceRocketShape(SpriteBatch batch, Rectangle mapBounds,
                                       FlashBattleRoutes.RocketStrike route,
                                       int shapeId, TextureRegion region,
                                       FlashAffineTransform transform,
                                       float sourceX, float sourceY, float alpha) {
        FlashSpriteQuad.positions(sourceRocketVertices, transform, mapBounds,
                sourceX, sourceY, route.attackerPlayerId,
                assets.getShapeOriginX(shapeId), assets.getShapeOriginY(shapeId),
                region.getRegionWidth(), region.getRegionHeight());
        float cropOffset = BattlefieldCityLayout.movingClipX(mapBounds, sourceX)
                - BattlefieldCityLayout.sourceX(mapBounds, sourceX,
                route.attackerPlayerId);
        batch.setColor(1f, 1f, 1f, alpha);
        float packed = batch.getPackedColor();
        for (int vertex = 0; vertex < 20; vertex += 5) {
            sourceRocketVertices[vertex] += cropOffset;
            sourceRocketVertices[vertex + 2] = packed;
        }
        sourceRocketVertices[3] = region.getU();
        sourceRocketVertices[4] = region.getV2();
        sourceRocketVertices[8] = region.getU();
        sourceRocketVertices[9] = region.getV();
        sourceRocketVertices[13] = region.getU2();
        sourceRocketVertices[14] = region.getV();
        sourceRocketVertices[18] = region.getU2();
        sourceRocketVertices[19] = region.getV2();
        batch.draw(region.getTexture(), sourceRocketVertices, 0, 20);
    }

    /** Draws the original hull and source-colored tint clips during submarine launches. */
    public boolean drawSubmarinesAt(SpriteBatch batch, Rectangle mapBounds,
                                    List<FlashSubmarineAnimation> animations, int island) {
        if (animations.isEmpty() || !assets.isLoaded()) {
            return false;
        }
        FlashAnimationTimeline timeline = assets.getTimeline("submarine");
        FlashAnimationTimeline.Frame rootFrame = timeline == null
                ? null : timeline.getFrame(0);
        if (rootFrame == null) {
            return false;
        }
        boolean drawn = false;
        for (int i = 0; i < animations.size(); i++) {
            FlashSubmarineAnimation animation = animations.get(i);
            if (animation.getRoute().targetPlayerId != island
                    || !animation.isStarted() || animation.isFinished()) {
                continue;
            }
            FlashBattleRoutes.RocketStrike route = animation.getRoute();
            ShaderProgram previousShader = batch.getShader();
            float previousColor = batch.getPackedColor();
            try {
                batch.setShader(null);
                drawSubmarineTimelineFrame(batch, mapBounds, rootFrame,
                        route.silo.x, route.silo.y, island, animation.getSourceFrameIndex(),
                        animation.getTint(), false, 1f, 0);
                drawn = true;
            } finally {
                batch.setShader(previousShader);
                batch.setPackedColor(previousColor);
            }
        }
        return drawn;
    }

    /** Paint the authored site and its current parked or preparing child frames. */
    public void drawSubmarineSite(SpriteBatch batch, Rectangle bounds, SourceSubmarineSite hull) {
        FlashAnimationTimeline.Layer site = hull.getSite();
        FlashAnimationTimeline timeline = assets.getTimeline("submarine");
        if (timeline == null) return;
        boolean parked = hull.getTint() == null && hull.getBodyFrameIndex() == 0
                && assets.hasParkedSubmarineShapes();
        ShaderProgram oldShader = parked ? null : batch.getShader();
        float oldColor = batch.getPackedColor();
        try {
            deploymentTransformScratch[0].setIdentity();
            deploymentTransformScratch[1].setProduct(deploymentTransformScratch[0],
                    site.a, site.b, site.c, site.d, 0, 0);
            deploymentColorScratch[0].identity();
            deploymentColorScratch[1].setProduct(deploymentColorScratch[0], site.colorTransform);
            if (parked) batch.setColor(com.badlogic.gdx.graphics.Color.WHITE);
            drawSubmarineSiteFrame(batch, bounds, hull, timeline.getFrame(0), 1, parked);
        } finally {
            if (!parked) batch.setShader(oldShader);
            batch.setPackedColor(oldColor);
        }
    }

    private void drawSubmarineSiteFrame(SpriteBatch batch, Rectangle bounds,
                                       SourceSubmarineSite hull,
                                       FlashAnimationTimeline.Frame frame, int depth, boolean parked) {
        if (frame == null || depth >= MAX_DEPLOYMENT_CLIP_DEPTH) return;
        FlashAnimationTimeline.Layer site = hull.getSite();
        FlashAffineTransform parent = deploymentTransformScratch[depth];
        FlashAffineTransform transform = deploymentTransformScratch[depth + 1];
        FlashColorTransform.Composition parentColor = deploymentColorScratch[depth];
        FlashColorTransform.Composition color = deploymentColorScratch[depth + 1];
        for (FlashAnimationTimeline.Layer layer : frame.layers) {
            boolean tint = depth == 1 && "tintMC".equals(layer.name);
            FlashColorTransform override = tint ? hull.getTint() : null;
            transform.setProduct(parent, layer.a, layer.b, layer.c, layer.d, layer.tx, layer.ty);
            color.setProduct(parentColor, override == null ? layer.colorTransform : override);
            TextureRegion region = parked ? assets.getParkedSubmarineShape(layer.shapeId)
                    : assets.getShape(layer.shapeId);
            if (region != null) {
                if (parked) {
                    drawTransformedQuad(batch, bounds, region, layer.shapeId, transform,
                            site.tx, site.ty, hull.getPlayerId(), 0f);
                } else {
                    drawTransformedLeaf(batch, bounds, region, layer.shapeId, transform, color,
                            site.tx, site.ty, hull.getPlayerId(), 0f);
                }
                continue;
            }

            FlashAnimationTimeline nested = assets.getTimelineBySymbolId(layer.shapeId);
            if (nested == null) continue;
            int childFrame = tint ? hull.getTintFrameIndex()
                    : depth == 1 && "subMC".equals(layer.name) ? hull.getBodyFrameIndex() : 0;
            drawSubmarineSiteFrame(batch, bounds, hull, nested.getFrame(childFrame),
                    depth + 1, parked);
        }
    }

    /** Releases the cached player-tint shader with the other renderer-owned resources. */
    public void dispose() {
        actionBuildingMasks.dispose();
        if (submarineTintShader != null) {
            submarineTintShader.dispose();
            submarineTintShader = null;
        }
    }

    /** Draws ship-launched aircraft from the original 24-frame Flash linkage. */
    public void drawCarrierPlanes(SpriteBatch batch, Rectangle mapBounds,
                                  List<FlashCarrierPlaneAnimation> animations) {
        if (!assets.isLoaded()) {
            return;
        }
        FlashAnimationTimeline timeline = assets.getTimeline("ship_plane");
        if (timeline == null) {
            return;
        }
        float mapScale = BattlefieldCityLayout.sourceScale(mapBounds);
        for (FlashCarrierPlaneAnimation animation : animations) {
            // Source aircraft paint their individual peers in the root display walk.
            if (animation.getSourcePlayback() != null) continue;
            FlashCarrierPlaneAnimation.Actor actor = animation.getActor();
            if (!actor.visible) {
                continue;
            }
            FlashAnimationTimeline.Frame frame = timeline.getFrame(actor.sourceFrame);
            if (frame == null) {
                continue;
            }
            FlashBattleRoutes.CarrierPlaneStrike route = animation.getRoute();
            batch.setColor(com.badlogic.gdx.graphics.Color.WHITE);
            for (FlashAnimationTimeline.Layer layer : frame.layers) {
                TextureRegion region = assets.getShape(layer.shapeId);
                if (region == null) {
                    continue;
                }
                float width = region.getRegionWidth() * mapScale;
                float height = region.getRegionHeight() * mapScale;
                float x = BattlefieldCityLayout.sourceXBetween(mapBounds,
                        actor.sourceX + layer.tx, route.attackerPlayerId,
                        route.targetPlayerId, actor.routeProgress);
                float top = BattlefieldCityLayout.sourceY(mapBounds, actor.sourceY + layer.ty);
                FlashSpriteTransform transform = FlashSpriteTransform.fromMatrix(
                        layer.a, layer.b, layer.c, layer.d);
                float direction = actor.flippedHorizontally ? -1f : 1f;
                batch.draw(region, x, top - height, 0f, height, width, height,
                        transform.scaleX * direction, transform.scaleY,
                        transform.rotationDegrees);
            }
        }
        batch.setColor(com.badlogic.gdx.graphics.Color.WHITE);
    }

    /** Draws the source fighter/bomber, color overlay, and raised shadow. */
    public void drawStandalonePlanes(SpriteBatch batch, Rectangle mapBounds,
                                     List<FlashStandalonePlaneAnimation> animations) {
        if (!assets.isLoaded()) {
            return;
        }
        float mapScale = BattlefieldCityLayout.sourceScale(mapBounds);
        TextureRegion smokeRegion = assets.getShape(
                OriginalFlashAnimationAssets.ROCKET_TRAIL_SHAPE_ID);
        for (FlashStandalonePlaneAnimation animation : animations) {
            FlashStandalonePlaneAnimation.Actor actor = animation.getActor();
            FlashBattleRoutes.StandalonePlaneStrike route = animation.getRoute();
            // The intercepted source path paints these peers at occupied root depths.
            if (animation.getSourcePlayback() != null) continue;
            if (smokeRegion != null) {
                for (int index = 0; index < animation.getTrailSlotCount(); index++) {
                    float alpha = animation.getTrailAlpha(index);
                    if (alpha <= 0f) {
                        continue;
                    }
                    drawStandalonePlaneTrail(batch, mapBounds, smokeRegion,
                            animation.getTrailX(index), animation.getTrailY(index),
                            route.attackerPlayerId, route.targetPlayerId,
                            animation.getTrailProgress(index),
                            animation.getTrailSize(index), alpha, mapScale);
                }
            }
            if (!actor.visible) {
                continue;
            }
            String linkage = route.linkage;
            drawPlaneLinkage(batch, mapBounds, assets.getTimeline(linkage),
                    actor.sourceFrame, actor.sourceX, actor.sourceY,
                    route.attackerPlayerId, route.targetPlayerId, actor.routeProgress,
                    actor.alpha, actor.scale * mapScale, null, false, false,
                    actor.sourceFrame, 1f, 0, planeTransformScratch[0].setIdentity());

            SourceAircraftPlayback source = animation.getSourcePlayback();
            float shadowX = source == null ? actor.sourceX : (float) source.getShadowRenderX();
            float shadowY = source == null ? actor.sourceY + actor.shadowYOffset
                    : (float) source.getShadowRenderY();
            drawPlaneLinkage(batch, mapBounds, assets.getTimeline(linkage + "_shadow"),
                    0, shadowX, shadowY,
                    route.attackerPlayerId, route.targetPlayerId, actor.routeProgress,
                    1f, actor.scale * mapScale, null, false, true,
                    actor.sourceFrame, 1f, 0, planeTransformScratch[0].setIdentity());

            beginSubmarineTint(batch, animation.getTint());
            drawPlaneLinkage(batch, mapBounds, assets.getTimeline(linkage + "_tint"),
                    actor.sourceFrame, actor.sourceX, actor.sourceY,
                    route.attackerPlayerId, route.targetPlayerId, actor.routeProgress,
                    actor.alpha, actor.scale * mapScale, animation.getTint(), true, false,
                    actor.sourceFrame, 1f, 0, planeTransformScratch[0].setIdentity());
            batch.setColor(com.badlogic.gdx.graphics.Color.WHITE);
            batch.setShader(null);
        }
    }

    /** Draws a carrier's original body, shadow, tint or dot at its physical root depth. */
    public void drawCarrierRole(SpriteBatch batch, Rectangle mapBounds,
            SourceCarrierPlaneDisplayDepths binding, BattlefieldDisplayState.Kind kind) {
        if (!assets.isLoaded()) return;
        FlashCarrierPlaneAnimation animation = binding.animation;
        SourceCarrierPlanePlayback core = animation.getSourcePlayback();
        if (kind == BattlefieldDisplayState.Kind.UNIT_DOT) {
            if (core.getDotRole().isAttached() && core.getDotRole().isVisible())
                drawTargetDot(batch, mapBounds, animation.getTint(), binding.dot().getDepth());
            return;
        }
        boolean shadow = kind == BattlefieldDisplayState.Kind.UNIT_SHADOW;
        boolean tint = kind == BattlefieldDisplayState.Kind.UNIT_TINT;
        SourceCarrierPlanePlayback.RolePose pose = shadow ? core.getShadowRole()
                : tint ? core.getTintRole() : core.getBodyRole();
        if (!pose.isAttached() || !pose.isVisible()) return;
        ShaderProgram shader = batch.getShader();
        float color = batch.getPackedColor();
        try {
            FlashBattleRoutes.CarrierPlaneStrike route = animation.getRoute();
            float x = (float) pose.getX();
            float crop = BattlefieldCityLayout.movingClipX(mapBounds, x)
                    - BattlefieldCityLayout.sourceX(mapBounds, x, route.targetPlayerId);
            sourceAircraftRoleActor.sourceX = x + crop / BattlefieldCityLayout.sourceScale(mapBounds);
            sourceAircraftRoleActor.sourceY = (float) pose.getY();
            sourceAircraftRoleActor.sourceFrame = (shadow ? pose.getNestedFrame() : pose.getFrame()) - 1;
            sourceAircraftRoleActor.islandPlayerId = route.targetPlayerId;
            sourceAircraftRoleActor.scale = (float) (pose.getScale() / 100d);
            // Color.setTransform already owns the tint's palette alpha channel.
            sourceAircraftRoleActor.alpha = tint ? 1f : (float) (pose.getAlpha() / 100d);
            drawApacheClip(batch, mapBounds, sourceAircraftRoleActor,
                    shadow ? "plane001_shadow" : tint ? "plane001_tint" : "ship_plane",
                    tint ? animation.getTint() : null);
        } finally {
            batch.setShader(shader);
            batch.setPackedColor(color);
        }
    }

    /** A carrier impact is a retained direct child, interleaved with aircraft smoke. */
    public void drawCarrierExplosion(SpriteBatch batch, Rectangle mapBounds,
            SourceCarrierPlaneDisplayDepths binding) {
        if (!assets.isLoaded() || binding.explosion() == null
                || !binding.explosion().isAttached()) return;
        drawAircraftExplosion(batch, mapBounds, binding.getExplosionX(), binding.getExplosionY(),
                binding.getExplosionFrameIndex(), binding.getExplosionLinkage(),
                binding.animation.getRoute().targetPlayerId, binding.explosion().getDepth());
    }

    private void drawAircraftExplosion(SpriteBatch batch, Rectangle bounds, double x, double y,
            int frame, String linkage, int island, int depth) {
        ShaderProgram shader = batch.getShader();
        float color = batch.getPackedColor();
        try {
            sourceAircraftRoleActor.sourceX = (float) x;
            sourceAircraftRoleActor.sourceY = (float) y;
            sourceAircraftRoleActor.sourceFrame = frame;
            sourceAircraftRoleActor.islandPlayerId = island;
            sourceAircraftRoleActor.scale = 1f;
            sourceAircraftRoleActor.alpha = 1f;
            float offset = rootOffsetX(bounds, (float) x, island, depth);
            drawApacheClip(batch, bounds, sourceAircraftRoleActor, linkage, null, offset);
        } finally {
            batch.setShader(shader);
            batch.setPackedColor(color);
        }
    }

    /** One intercepted plane's direct root peer, including its retained self explosion. */
    public void drawInterceptedAircraftRole(SpriteBatch batch, Rectangle mapBounds,
            SourceInterceptedAircraftDisplayDepths binding, BattlefieldDisplayState.Kind kind) {
        if (!assets.isLoaded()) return;
        FlashStandalonePlaneAnimation animation = binding.animation;
        FlashStandalonePlaneAnimation.Actor actor = animation.getActor();
        FlashBattleRoutes.StandalonePlaneStrike route = animation.getRoute();
        if (kind == BattlefieldDisplayState.Kind.EFFECT) {
            if (binding.explosion() != null && binding.explosion().isAttached()) {
                drawAircraftExplosion(batch, mapBounds, binding.getExplosionX(), binding.getExplosionY(),
                        binding.getExplosionFrameIndex(), binding.getExplosionLinkage(),
                        route.targetPlayerId, binding.explosion().getDepth());
            }
            return;
        }
        if (kind == BattlefieldDisplayState.Kind.UNIT_DOT) {
            drawTargetDot(batch, mapBounds, animation.getTint(), binding.dot().getDepth());
            return;
        }
        if (!actor.visible) return;
        boolean shadow = kind == BattlefieldDisplayState.Kind.UNIT_SHADOW;
        boolean tint = kind == BattlefieldDisplayState.Kind.UNIT_TINT;
        String linkage = route.linkage + (shadow ? "_shadow" : tint ? "_tint" : "");
        float previousColor = batch.getPackedColor();
        ShaderProgram previousShader = batch.getShader();
        try {
            SourceAircraftPlayback core = animation.getSourcePlayback();
            float roleX = shadow ? (float) core.getShadowRenderX() : actor.sourceX;
            float roleY = shadow ? (float) core.getShadowRenderY() : actor.sourceY;
            float crop = BattlefieldCityLayout.movingClipX(mapBounds, roleX)
                    - BattlefieldCityLayout.sourceX(mapBounds, roleX, route.targetPlayerId);
            sourceAircraftRoleActor.sourceX = roleX
                    + crop / BattlefieldCityLayout.sourceScale(mapBounds);
            sourceAircraftRoleActor.sourceY = roleY;
            // The shadow wrapper has one frame, but its nested mc follows the
            // same captured direction as tintMC (View.f_37).
            sourceAircraftRoleActor.sourceFrame = shadow || tint
                    ? actor.sourceTintFrame : actor.sourceFrame;
            sourceAircraftRoleActor.islandPlayerId = route.targetPlayerId;
            sourceAircraftRoleActor.scale = actor.scale;
            // Color.setTransform owns the tint alpha (75% for green/red/yellow).
            // MC._alpha reports that same channel; do not multiply it a second time.
            sourceAircraftRoleActor.alpha = shadow || tint ? 1f : actor.alpha;
            drawApacheClip(batch, mapBounds, sourceAircraftRoleActor,
                    linkage, tint ? animation.getTint() : null);
        } finally {
            batch.setPackedColor(previousColor);
            batch.setShader(previousShader);
        }
    }

    /** Draws the shared original defense turret with its tracked direction and firing frame. */
    public void drawAntiDefenseTracking(SpriteBatch batch, Rectangle mapBounds,
                                    List<FlashAntiDefenseTrackingAnimation> animations) {
        if (!assets.isLoaded()) {
            return;
        }
        FlashAnimationTimeline timeline = assets.getTimeline("buildings_antiAir");
        if (timeline == null) {
            return;
        }
        float mapScale = BattlefieldCityLayout.sourceScale(mapBounds);
        for (FlashAntiDefenseTrackingAnimation animation : animations) {
            // Source-driven carrier turrets are painted inside the physical
            // action building; drawing this legacy overlay would duplicate it.
            if (animation.isSourceDriven() || !animation.isVisible()) {
                continue;
            }
            FlashBattleRoutes.Point position = animation.getBuildingPosition();
            drawPlaneLinkage(batch, mapBounds, timeline,
                    animation.getReligionFrameIndex(), position.x, position.y,
                    animation.getDefenderPlayerId(), animation.getDefenderPlayerId(),
                    0f, animation.getAlpha(), mapScale, null, false, false,
                    animation.getFrameIndex(), 1f, 0,
                    planeTransformScratch[0].setIdentity());
        }
        batch.setColor(com.badlogic.gdx.graphics.Color.WHITE);
    }

    private static void drawStandalonePlaneTrail(SpriteBatch batch, Rectangle mapBounds,
                                                 TextureRegion smokeRegion,
                                                 float sourceX, float sourceY,
                                                 int fromPlayerId, int toPlayerId,
                                                 float routeProgress, float sourceSize,
                                                 float alpha, float mapScale) {
        float size = sourceSize * mapScale;
        float x = BattlefieldCityLayout.sourceXBetween(mapBounds, sourceX,
                fromPlayerId, toPlayerId, routeProgress);
        float y = BattlefieldCityLayout.sourceY(mapBounds, sourceY);
        batch.setColor(1f, 1f, 1f, alpha);
        batch.draw(smokeRegion, x - size / 2f, y - size / 2f, size, size);
    }

    private void drawPlaneLinkage(SpriteBatch batch, Rectangle mapBounds,
                                  FlashAnimationTimeline timeline, int frameIndex,
                                  float sourceX, float sourceY, int fromPlayerId,
                                  int toPlayerId, float routeProgress, float alpha,
                                  float actorScale, FlashColorTransform tint,
                                  boolean tinted, boolean shadow, int childFrameIndex,
                                  float parentAlpha, int depth,
                                  FlashAffineTransform parentTransform) {
        if (timeline == null || depth > MAX_SATELLITE_CLIP_DEPTH || alpha <= 0f
                || parentAlpha <= 0f) {
            return;
        }
        FlashAnimationTimeline.Frame frame = timeline.getFrame(frameIndex);
        if (frame == null) {
            return;
        }
        for (FlashAnimationTimeline.Layer layer : frame.layers) {
            float layerAlpha = parentAlpha * layer.alpha;
            if (layerAlpha <= 0f) {
                continue;
            }
            FlashAffineTransform transform = planeTransformScratch[depth + 1]
                    .setProduct(parentTransform, layer.a, layer.b, layer.c, layer.d,
                            layer.tx, layer.ty);
            if (transform.scaleX == 0f || transform.scaleY == 0f) {
                continue;
            }
            TextureRegion region = assets.getShape(layer.shapeId);
            if (region != null) {
                float width = region.getRegionWidth() * actorScale;
                float height = region.getRegionHeight() * actorScale;
                float x = BattlefieldCityLayout.sourceXBetween(mapBounds,
                        sourceX + transform.tx, fromPlayerId, toPlayerId, routeProgress);
                float top = BattlefieldCityLayout.sourceY(mapBounds, sourceY + transform.ty);
                if (shadow) {
                    batch.setColor(0f, 0f, 0f, alpha * layerAlpha);
                } else {
                    setSubmarineLayerColor(batch, tint, tinted, alpha * layerAlpha);
                }
                batch.draw(region, x, top - height, 0f, height, width, height,
                        transform.scaleX, transform.scaleY, transform.rotationDegrees);
                continue;
            }

            FlashAnimationTimeline nested = assets.getTimelineBySymbolId(layer.shapeId);
            if (nested == null || nested.getFrameCount() == 0) {
                continue;
            }
            int nestedFrame = Math.min(childFrameIndex, nested.getFrameCount() - 1);
            drawPlaneLinkage(batch, mapBounds, nested, nestedFrame,
                    sourceX, sourceY, fromPlayerId, toPlayerId,
                    routeProgress, alpha, actorScale, tint, tinted, shadow,
                    childFrameIndex, layerAlpha, depth + 1, transform);
        }
        batch.setColor(com.badlogic.gdx.graphics.Color.WHITE);
    }

    private static FlashAffineTransform[] createPlaneTransformScratch() {
        FlashAffineTransform[] transforms = new FlashAffineTransform[
                MAX_SATELLITE_CLIP_DEPTH + 2];
        for (int i = 0; i < transforms.length; i++) {
            transforms[i] = new FlashAffineTransform();
        }
        return transforms;
    }

    /** Draws original satellite clips through their retained cleanup poses. */
    public void drawSatellites(SpriteBatch batch, Rectangle mapBounds,
                               List<FlashSatelliteAnimation> animations) {
        for (int i = 0; i < animations.size(); i++) {
            drawSatellite(batch, null, mapBounds, animations.get(i), Integer.MAX_VALUE);
        }
    }

    /** Paint one root peer. Flash draws the dynamic graphics inside mc before its children. */
    public void drawSatellite(SpriteBatch batch, ShapeRenderer lines, Rectangle bounds,
                              FlashSatelliteAnimation animation, int occupiedDepth) {
        if (!assets.isLoaded() || !animation.isClipVisible()) return;
        FlashAnimationTimeline timeline = assets.getTimeline("satellite");
        if (timeline == null) return;
        ShaderProgram previousShader = batch.getShader();
        float previousColor = batch.getPackedColor();
        try {
            FlashBattleRoutes.SatelliteStrike route = animation.getRoute();
            float x = animation.getDisplaySourceX();
            float crop = rootOffsetX(bounds, x, route.attackerPlayerId, occupiedDepth);
            deploymentTransformScratch[0].setIdentity();
            deploymentColorScratch[0].identity();
            drawSatelliteTimelineFrame(batch, bounds, timeline.getFrameByLabel(route.religionCode),
                    x, animation.getDisplaySourceY(), route.attackerPlayerId, crop,
                    animation.getSourceClipFrameNumber() - 1, 0, lines, animation, occupiedDepth);
        } finally {
            batch.setShader(previousShader);
            batch.setPackedColor(previousColor);
        }
    }

    /** Draw only the source strokes for an isolated rendering pass. */
    public void drawSatelliteBeams(ShapeRenderer renderer, Rectangle mapBounds,
                                   List<FlashSatelliteAnimation> animations) {
        if (!assets.isLoaded()) return;
        for (int i = 0; i < animations.size(); i++) {
            FlashSatelliteAnimation animation = animations.get(i);
            if (animation.isFiring() && animation.getLaserAlpha() > 0f) {
                paintSatelliteBeam(renderer, mapBounds, animation, Integer.MAX_VALUE);
            }
        }
    }

    private void paintSatelliteBeam(ShapeRenderer renderer, Rectangle mapBounds,
                                    FlashSatelliteAnimation animation, int occupiedDepth) {
        float alpha = Math.min(1f, animation.getLaserAlpha());
        FlashBattleRoutes.SatelliteStrike route = animation.getRoute();
        if (!findSatelliteLaserOrigin(animation, satelliteLaserOriginScratch)) {
            return;
        }
        // The source paints both ends into the satellite's nested mc.
        float x = animation.getDisplaySourceX();
        float rootX = BattlefieldCityLayout.rootClipX(mapBounds, x, occupiedDepth);
        float scale = BattlefieldCityLayout.sourceScale(mapBounds);
        float startX = rootX + (satelliteLaserOriginScratch[0]
                + satelliteLaserOriginScratch[2]) * scale;
        float endX = rootX + (route.targetCity.x - x) * scale;
        float sourceY = animation.getDisplaySourceY() + satelliteLaserOriginScratch[1]
                + satelliteLaserOriginScratch[3];
        int[] colors = SATELLITE_LASER_COLORS[route.attackerColor];
        for (int offset = 0; offset < 4; offset++) {
            int color = colors[6 - offset];
            renderer.setColor(((color >>> 16) & 0xFF) / 255f,
                    ((color >>> 8) & 0xFF) / 255f, (color & 0xFF) / 255f, alpha);
            float firstStartY = BattlefieldCityLayout.sourceY(mapBounds,
                    sourceY - offset);
            float firstEndX = endX + offset * scale;
            float firstEndY = BattlefieldCityLayout.sourceY(mapBounds,
                    route.targetCity.y - offset);
            renderer.line(startX, firstStartY, firstEndX, firstEndY);

            float secondStartY = BattlefieldCityLayout.sourceY(mapBounds,
                    sourceY + offset);
            float secondEndY = BattlefieldCityLayout.sourceY(mapBounds,
                    route.targetCity.y + offset);
            renderer.line(startX, secondStartY, endX, secondEndY);
        }
        renderer.setColor(com.badlogic.gdx.graphics.Color.WHITE);
    }

    private void drawNestedSatelliteBeam(SpriteBatch batch, ShapeRenderer lines, Rectangle bounds,
                                         FlashSatelliteAnimation animation, int occupiedDepth) {
        previousLineProjection.set(lines.getProjectionMatrix());
        previousLineTransform.set(lines.getTransformMatrix());
        previousLineColor.set(lines.getColor());
        batch.end();
        lines.setProjectionMatrix(batch.getProjectionMatrix());
        lines.setTransformMatrix(batch.getTransformMatrix());
        Gdx.gl.glEnable(GL20.GL_BLEND);
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
        lines.begin(ShapeRenderer.ShapeType.Line);
        try {
            paintSatelliteBeam(lines, bounds, animation, occupiedDepth);
        } finally {
            lines.end();
            lines.setProjectionMatrix(previousLineProjection);
            lines.setTransformMatrix(previousLineTransform);
            lines.setColor(previousLineColor);
            Gdx.gl.glDisable(GL20.GL_BLEND);
            batch.begin();
        }
    }

    private void drawSatelliteTimelineFrame(SpriteBatch batch, Rectangle mapBounds,
                                            FlashAnimationTimeline.Frame frame,
                                            float sourceX, float sourceY,
                                            int islandPlayerId, float crop, int clipFrameIndex,
                                            int depth, ShapeRenderer lines,
                                            FlashSatelliteAnimation animation, int occupiedDepth) {
        if (frame == null || depth >= MAX_DEPLOYMENT_CLIP_DEPTH) return;
        FlashAffineTransform parent = deploymentTransformScratch[depth];
        FlashAffineTransform transform = deploymentTransformScratch[depth + 1];
        FlashColorTransform.Composition parentColor = deploymentColorScratch[depth];
        FlashColorTransform.Composition color = deploymentColorScratch[depth + 1];
        for (FlashAnimationTimeline.Layer layer : frame.layers) {
            transform.setProduct(parent, layer.a, layer.b, layer.c, layer.d, layer.tx, layer.ty);
            color.setProduct(parentColor, layer.colorTransform);
            TextureRegion region = assets.getShape(layer.shapeId);
            if (region != null) {
                drawTransformedLeaf(batch, mapBounds, region, layer.shapeId, transform, color,
                        sourceX, sourceY, islandPlayerId, crop);
                continue;
            }

            FlashAnimationTimeline nested = assets.getTimelineBySymbolId(layer.shapeId);
            if (nested == null || nested.getFrameCount() == 0) {
                continue;
            }
            int nestedFrameIndex = Math.min(clipFrameIndex, nested.getFrameCount() - 1);
            if (depth == 0 && "mc".equals(layer.name) && lines != null
                    && animation.isFiring() && animation.getLaserAlpha() > 0f) {
                drawNestedSatelliteBeam(batch, lines, mapBounds, animation, occupiedDepth);
            }
            drawSatelliteTimelineFrame(batch, mapBounds, nested.getFrame(nestedFrameIndex),
                    sourceX, sourceY, islandPlayerId, crop, clipFrameIndex, depth + 1, lines, animation, occupiedDepth);
        }
    }

    private void drawSubmarineTimelineFrame(SpriteBatch batch, Rectangle mapBounds,
                                            FlashAnimationTimeline.Frame frame,
                                            float sourceX, float sourceY,
                                            int islandPlayerId, int clipFrameIndex,
                                            FlashColorTransform tint, boolean tinted,
                                            float parentAlpha, int depth) {
        if (frame == null || parentAlpha <= 0f || depth > MAX_SATELLITE_CLIP_DEPTH) {
            return;
        }
        float mapScale = BattlefieldCityLayout.sourceScale(mapBounds);
        for (FlashAnimationTimeline.Layer layer : frame.layers) {
            float layerAlpha = parentAlpha * layer.alpha;
            if (layerAlpha <= 0f) {
                continue;
            }
            TextureRegion region = assets.getShape(layer.shapeId);
            if (region != null) {
                float width = region.getRegionWidth() * mapScale;
                float height = region.getRegionHeight() * mapScale;
                float x = BattlefieldCityLayout.sourceX(mapBounds,
                        sourceX + layer.tx, islandPlayerId);
                float top = BattlefieldCityLayout.sourceY(mapBounds, sourceY + layer.ty);
                FlashSpriteTransform transform = FlashSpriteTransform.fromMatrix(
                        layer.a, layer.b, layer.c, layer.d);
                setSubmarineLayerColor(batch, tint, tinted, layerAlpha);
                batch.draw(region, x, top - height, 0f, height, width, height,
                        transform.scaleX, transform.scaleY, transform.rotationDegrees);
                continue;
            }

            FlashAnimationTimeline nested = assets.getTimelineBySymbolId(layer.shapeId);
            if (nested == null || nested.getFrameCount() == 0) {
                continue;
            }
            boolean tintChild = tinted || "tintMC".equals(layer.name);
            if (tintChild && !tinted) {
                beginSubmarineTint(batch, tint);
            }
            int nestedFrameIndex = Math.min(clipFrameIndex, nested.getFrameCount() - 1);
            drawSubmarineTimelineFrame(batch, mapBounds, nested.getFrame(nestedFrameIndex),
                    sourceX + layer.tx, sourceY + layer.ty, islandPlayerId,
                    clipFrameIndex, tint, tintChild, layerAlpha, depth + 1);
            if (tintChild && !tinted) {
                batch.setColor(com.badlogic.gdx.graphics.Color.WHITE);
                batch.setShader(null);
            }
        }
        batch.setColor(com.badlogic.gdx.graphics.Color.WHITE);
    }

    private void beginSubmarineTint(SpriteBatch batch, FlashColorTransform tint) {
        ensureSubmarineTintShader();
        if (submarineTintShader == null) {
            return;
        }
        batch.setShader(submarineTintShader);
        submarineTintShader.setUniformf("u_flashMultipliers", tint.redMultiplier,
                tint.greenMultiplier, tint.blueMultiplier, tint.alphaMultiplier);
        submarineTintShader.setUniformf("u_flashAdditions", tint.redAdd,
                tint.greenAdd, tint.blueAdd, tint.alphaAdd);
    }

    private void setSubmarineLayerColor(SpriteBatch batch, FlashColorTransform tint,
                                        boolean tinted, float alpha) {
        if (!tinted) {
            batch.setColor(1f, 1f, 1f, alpha);
            return;
        }
        if (submarineTintShader != null) {
            batch.setColor(1f, 1f, 1f, alpha);
            return;
        }
        batch.setColor(approximateTint(tint.redMultiplier, tint.redAdd),
                approximateTint(tint.greenMultiplier, tint.greenAdd),
                approximateTint(tint.blueMultiplier, tint.blueAdd), alpha);
    }

    private void ensureSubmarineTintShader() {
        if (submarineTintShaderChecked) {
            return;
        }
        submarineTintShaderChecked = true;
        ShaderProgram candidate = new ShaderProgram(SUBMARINE_TINT_VERTEX_SHADER,
                SUBMARINE_TINT_FRAGMENT_SHADER);
        if (candidate.isCompiled()) {
            submarineTintShader = candidate;
        } else {
            if (Gdx.app != null) {
                Gdx.app.error("FlashBattleUnitRenderer",
                        "Submarine tint shader failed to compile: " + candidate.getLog());
            }
            candidate.dispose();
        }
    }

    private static float approximateTint(float multiplier, float addition) {
        return Math.max(0f, Math.min(1f, multiplier * 0.5f + addition));
    }

    private boolean findSatelliteLaserOrigin(FlashSatelliteAnimation animation,
                                             float[] origin) {
        FlashBattleRoutes.SatelliteStrike route = animation.getRoute();
        FlashAnimationTimeline satellite = assets.getTimeline("satellite");
        if (satellite == null) {
            return false;
        }
        FlashAnimationTimeline.Frame religionFrame =
                satellite.getFrameByLabel(route.religionCode);
        if (religionFrame == null) {
            return false;
        }
        for (FlashAnimationTimeline.Layer clipLayer : religionFrame.layers) {
            FlashAnimationTimeline clip = assets.getTimelineBySymbolId(clipLayer.shapeId);
            if (clip == null || clip.getFrameCount() == 0) {
                continue;
            }
            int clipFrameIndex = Math.min(animation.getSourceClipFrameNumber() - 1,
                    clip.getFrameCount() - 1);
            FlashAnimationTimeline.Frame frame = clip.getFrame(clipFrameIndex);
            if (frame == null) {
                continue;
            }
            for (FlashAnimationTimeline.Layer marker : frame.layers) {
                if ("laserStartMC".equals(marker.name)) {
                    origin[0] = clipLayer.tx;
                    origin[1] = clipLayer.ty;
                    origin[2] = marker.tx;
                    origin[3] = marker.ty;
                    return true;
                }
            }
        }
        return false;
    }

    private static int[][] buildSatelliteLaserColors() {
        int[][] colorsByPlayer = new int[SATELLITE_BASE_COLOR_HEX.length][8];
        for (int playerColor = 0; playerColor < colorsByPlayer.length; playerColor++) {
            String firstHex = brightenHexBySteps(SATELLITE_BASE_COLOR_HEX[playerColor], 2);
            String secondHex = brightenHexBySteps(firstHex, 2);
            String thirdHex = brightenHexBySteps(secondHex, 3);
            int first = rgbFromFlashHex(firstHex);
            int second = rgbFromFlashHex(secondHex);
            int third = rgbFromFlashHex(thirdHex);
            colorsByPlayer[playerColor] = new int[]{first, first, second, third,
                    third, 0xFFFFFF, 0xFFFFFF, 0xFFFFFF};
        }
        return colorsByPlayer;
    }

    private static String brightenHexBySteps(String color, int steps) {
        String result = color;
        for (int step = 0; step < steps; step++) {
            StringBuilder brighter = new StringBuilder("0x");
            for (int position = 2; position < 9; position++) {
                char digit = position < result.length() ? result.charAt(position) : '\0';
                if (digit == '\0') {
                    // ActionScript Number("") is zero; the source appends "1" here.
                    brighter.append('1');
                } else if (digit >= '0' && digit < '9') {
                    // Presenter adds 1 to charAt's string, so "0" becomes "01".
                    brighter.append(digit).append('1');
                } else if (digit == '9') {
                    brighter.append('A');
                } else if (digit >= 'A' && digit < 'F') {
                    brighter.append((char) (digit + 1));
                } else {
                    brighter.append(digit);
                }
            }
            result = brighter.toString();
        }
        return result;
    }

    static int sourceSatelliteLaserColor(int playerColor, int paletteIndex) {
        if (playerColor < 1 || playerColor >= SATELLITE_LASER_COLORS.length
                || paletteIndex < 0 || paletteIndex >= 8) {
            throw new IllegalArgumentException("Invalid source satellite laser color index");
        }
        return SATELLITE_LASER_COLORS[playerColor][paletteIndex];
    }

    private static int rgbFromFlashHex(String color) {
        return (int) (Long.parseLong(color.substring(2), 16) & 0xFFFFFFL);
    }

    private static void drawRocketSprite(SpriteBatch batch, Rectangle mapBounds,
                                         TextureRegion region, float sourceX,
                                         float sourceY, int fromPlayerId, int toPlayerId,
                                         float progress, float rotationDegrees, float alpha,
                                         float mapScale, float scaleY) {
        float width = region.getRegionWidth() * mapScale;
        float height = region.getRegionHeight() * mapScale;
        float centerX = BattlefieldCityLayout.sourceXBetween(mapBounds, sourceX,
                fromPlayerId, toPlayerId, progress);
        float centerY = BattlefieldCityLayout.sourceY(mapBounds, sourceY);
        batch.setColor(1f, 1f, 1f, alpha);
        batch.draw(region, centerX - width / 2f, centerY - height / 2f,
                width / 2f, height / 2f, width, height, 1f, scaleY, rotationDegrees);
    }

    private static float rocketProgress(FlashBattleRoutes.RocketStrike route,
                                        float sourceX) {
        float horizontalDistance = route.target.x - route.launch.x;
        if (horizontalDistance == 0f) {
            return 0f;
        }
        return (sourceX - route.launch.x) / horizontalDistance;
    }

    private void drawActor(SpriteBatch batch, Rectangle mapBounds, String linkage,
                           int sourceFrame, float sourceX, float sourceY,
                           int islandPlayerId, float actorScale, float actorAlpha,
                           boolean visible) {
        if (!visible) {
            return;
        }
        FlashAnimationTimeline timeline = assets.getTimeline(linkage);
        if (timeline == null) {
            return;
        }
        drawTimelineFrame(batch, mapBounds, timeline.getFrame(sourceFrame), sourceX,
                sourceY, islandPlayerId, actorScale, actorAlpha);
    }

    private void drawTimelineFrame(SpriteBatch batch, Rectangle mapBounds,
                                   FlashAnimationTimeline.Frame frame,
                                   float sourceX, float sourceY, int islandPlayerId,
                                   float actorScale, float actorAlpha) {
        if (frame == null) {
            return;
        }
        float mapScale = BattlefieldCityLayout.sourceScale(mapBounds);
        batch.setColor(1f, 1f, 1f, actorAlpha);
        for (FlashAnimationTimeline.Layer layer : frame.layers) {
            TextureRegion region = assets.getShape(layer.shapeId);
            if (region == null) {
                continue;
            }
            float width = region.getRegionWidth() * mapScale;
            float height = region.getRegionHeight() * mapScale;
            float x = BattlefieldCityLayout.sourceX(mapBounds,
                    sourceX + layer.tx, islandPlayerId);
            float top = BattlefieldCityLayout.sourceY(mapBounds, sourceY + layer.ty);
            FlashSpriteTransform transform = FlashSpriteTransform.fromMatrix(
                    layer.a, layer.b, layer.c, layer.d);
            batch.draw(region, x, top - height, 0f, height, width, height,
                    transform.scaleX * actorScale, transform.scaleY * actorScale,
                    transform.rotationDegrees);
        }
        batch.setColor(com.badlogic.gdx.graphics.Color.WHITE);
    }

}
