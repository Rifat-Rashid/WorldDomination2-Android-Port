package com.example.worlddomination.game.rendering;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.graphics.glutils.ShaderProgram;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.utils.Disposable;
import com.example.worlddomination.game.assets.OriginalFlashAnimationAssets;

/** Displays the source control hazard clip, including its color and opacity pulse. */
public final class SourceControlHazard implements Disposable {
    private static final int FIRST_ACTIVE_FRAME = 2;
    private static final int LAST_ACTIVE_FRAME = 44;
    private static final float ACTION_FACE_WIDTH = 135f;
    private static final float ACTION_FACE_HEIGHT = 28f;
    private static final float GLYPH_CENTER_X = 11.5f;
    private static final float STOCK_FACE_HEIGHT = 26f;

    private int frame = FIRST_ACTIVE_FRAME;
    private ShaderProgram shader;
    private ShaderProgram previousShader;
    private float previousColor;
    private TextureRegion glyph;
    private float glyphOriginX;
    private float glyphOriginY;

    public void restart() {
        frame = FIRST_ACTIVE_FRAME;
    }

    public void tick() {
        // The last authored frame jumps to frame 2 before that frame is painted.
        if (++frame > LAST_ACTIVE_FRAME) restart();
    }

    public int frame() {
        return frame;
    }

    /** Begins a group of glyphs inside the caller's panel clip and active batch. */
    public boolean begin(SpriteBatch batch, OriginalFlashAnimationAssets assets) {
        if (assets == null) return false;
        FlashAnimationTimeline timeline = assets.getTimeline(
                OriginalFlashAnimationAssets.CONTROL_HAZARD_TIMELINE);
        glyph = assets.getShape(OriginalFlashAnimationAssets.CONTROL_HAZARD_SHAPE_ID);
        if (timeline == null || glyph == null) return false;
        FlashAnimationTimeline.Frame pulse = timeline.getFrame(frame() - 1);
        FlashColorTransform tint = pulse.layers[0].colorTransform; // Child 4485 contains shape 4484.
        glyphOriginX = assets.getShapeOriginX(OriginalFlashAnimationAssets.CONTROL_HAZARD_SHAPE_ID);
        glyphOriginY = assets.getShapeOriginY(OriginalFlashAnimationAssets.CONTROL_HAZARD_SHAPE_ID);
        if (shader == null) shader = createShader();
        previousShader = batch.getShader();
        previousColor = batch.getPackedColor();
        batch.setShader(shader);
        shader.setUniformf("u_multipliers", tint.redMultiplier, tint.greenMultiplier,
                tint.blueMultiplier, tint.alphaMultiplier);
        shader.setUniformf("u_additions", tint.redAdd, tint.greenAdd, tint.blueAdd, tint.alphaAdd);
        batch.setColor(Color.WHITE);
        return true;
    }

    public void drawAction(SpriteBatch batch, Rectangle row) {
        float scale = Math.min(row.width / ACTION_FACE_WIDTH, row.height / ACTION_FACE_HEIGHT);
        float horizontal = row.width / ACTION_FACE_WIDTH;
        float top = row.y + row.height - 6.45f * row.height / ACTION_FACE_HEIGHT;
        // Keep each source center at its authored fraction of the widened phone row.
        drawGlyph(batch, row.x + (10.45f + GLYPH_CENTER_X) * horizontal
                - GLYPH_CENTER_X * scale, top, scale);
        drawGlyph(batch, row.x + (102.95f + GLYPH_CENTER_X) * horizontal
                - GLYPH_CENTER_X * scale, top, scale);
    }

    public void drawStock(SpriteBatch batch, float countLeft, float countTop, float countHeight) {
        float scale = countHeight / STOCK_FACE_HEIGHT;
        drawGlyph(batch, countLeft + 4f * scale, countTop - 4f * scale, scale);
    }

    private void drawGlyph(SpriteBatch batch, float x, float top, float scale) {
        float height = glyph.getRegionHeight() * scale;
        batch.draw(glyph, x + glyphOriginX * scale, top - glyphOriginY * scale - height,
                glyph.getRegionWidth() * scale, height);
    }

    public void end(SpriteBatch batch) {
        batch.setShader(previousShader);
        batch.setPackedColor(previousColor);
    }

    private static ShaderProgram createShader() {
        ShaderProgram program = new ShaderProgram(
                "attribute vec4 a_position; attribute vec4 a_color; attribute vec2 a_texCoord0;"
                        + "uniform mat4 u_projTrans; varying vec4 v_color; varying vec2 v_texCoords;"
                        + "void main(){v_color=a_color;v_color.a*=255.0/254.0;"
                        + "v_texCoords=a_texCoord0;gl_Position=u_projTrans*a_position;}",
                "#ifdef GL_ES\nprecision mediump float;\n#endif\n"
                        + "varying vec4 v_color; varying vec2 v_texCoords; uniform sampler2D u_texture;"
                        + "uniform vec4 u_multipliers; uniform vec4 u_additions;"
                        + "void main(){gl_FragColor=clamp(texture2D(u_texture,v_texCoords)"
                        + "*u_multipliers+u_additions,0.0,1.0)*v_color;}");
        if (!program.isCompiled()) {
            String log = program.getLog();
            program.dispose();
            throw new IllegalStateException("Source control hazard shader: " + log);
        }
        return program;
    }

    @Override public void dispose() {
        if (shader != null) shader.dispose();
    }
}