package com.example.worlddomination.game.rendering;

import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.math.Rectangle;
import com.example.worlddomination.game.assets.OriginalFlashAnimationAssets;
import com.example.worlddomination.game.ui.BattlefieldCityLayout;

import java.util.List;

/** Draws the source Flash explosion frames above the affected battlefield city. */
public final class BattleExplosionRenderer {
    private final OriginalFlashAnimationAssets assets;

    public BattleExplosionRenderer(OriginalFlashAnimationAssets assets) {
        this.assets = assets;
    }

    public void draw(SpriteBatch batch, Rectangle mapBounds,
                     List<BattleAnimationSequence> animations) {
        if (!assets.isLoaded()) {
            return;
        }
        float mapScale = BattlefieldCityLayout.sourceScale(mapBounds);
        for (BattleAnimationSequence animation : animations) {
            FlashAnimationTimeline.Frame frame = animation.getCurrentFrame();
            if (frame == null) {
                continue;
            }
            float sourceX = animation.hasSourcePosition ? animation.sourceX
                    : BattlefieldCityLayout.sourceCityX(animation.targetPlayerId, animation.cityIndex);
            float sourceY = animation.hasSourcePosition ? animation.sourceY
                    : BattlefieldCityLayout.sourceCityY(animation.targetPlayerId, animation.cityIndex);
            float anchorX = animation.isBattleRootImpact() ? BattlefieldCityLayout.movingClipX(mapBounds, sourceX)
                    : BattlefieldCityLayout.sourceX(mapBounds, sourceX, animation.targetPlayerId);
            float anchorY = BattlefieldCityLayout.sourceY(mapBounds, sourceY);
            for (FlashAnimationTimeline.Layer layer : frame.layers) {
                if (layer.b != 0f || layer.c != 0f) {
                    throw new IllegalStateException("Unsupported rotated Flash effect frame in "
                            + animation.timeline.linkage);
                }
                TextureRegion region = assets.getShape(layer.shapeId);
                if (region == null) {
                    throw new IllegalStateException("No texture for Flash shape "
                            + layer.shapeId);
                }
                float width = region.getRegionWidth() * mapScale;
                float height = region.getRegionHeight() * mapScale;
                float localX = layer.tx;
                float localY = layer.ty;
                if (animation.isBattleRootImpact()) {
                    localX += layer.a * assets.getShapeOriginX(layer.shapeId);
                    localY += layer.d * assets.getShapeOriginY(layer.shapeId);
                }
                float x = anchorX + localX * mapScale;
                float top = anchorY - localY * mapScale;
                batch.draw(region, x, top - height, 0f, 0f, width, height,
                        layer.a, layer.d, 0f);
            }
        }
    }
}
