package com.example.worlddomination.game.assets;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.graphics.glutils.FileTextureData;

/** Cached original-family Arial glyphs with mipmaps for phone-sized UI labels. */
public final class HighResolutionBitmapFont extends BitmapFont {
    public HighResolutionBitmapFont() {
        super(new InterfaceFontData(Gdx.files.internal("original/ui/fonts/resource-arial-48.fnt")),
                mipmappedWhiteGlyphs("original/ui/fonts/resource-arial-48.png", 1f), false);
        setOwnsTexture(true);
    }

    static TextureRegion mipmappedWhiteGlyphs(String atlasPath, float compactCoverageGain) {
        Texture texture = new Texture(new WhiteGlyphTextureData(atlasPath, compactCoverageGain));
        texture.setFilter(Texture.TextureFilter.MipMapLinearLinear, Texture.TextureFilter.Linear);
        return new TextureRegion(texture);
    }

    @Override
    public float getScaleX() { return ((InterfaceFontData) getData()).getLogicalScaleX(); }

    @Override
    public float getScaleY() { return ((InterfaceFontData) getData()).getLogicalScaleY(); }

    /** Keep straight-alpha white ink white when minifying; coverage lives only in alpha. */
    private static final class WhiteGlyphTextureData extends FileTextureData {
        private final float compactCoverageGain;

        WhiteGlyphTextureData(String atlasPath, float compactCoverageGain) {
            super(Gdx.files.internal(atlasPath), null, Pixmap.Format.RGBA8888, true);
            this.compactCoverageGain = compactCoverageGain;
        }

        @Override public TextureDataType getType() {
            return compactCoverageGain == 1f ? TextureDataType.Pixmap : TextureDataType.Custom;
        }

        @Override public void consumeCustomData(int target) {
            Pixmap level = consumePixmap();
            Pixmap smaller = null;
            try {
                for (int mip = 0; level != null; mip++) {
                    int width = level.getWidth(), height = level.getHeight();
                    if (width > 1 || height > 1) {
                        smaller = new Pixmap(Math.max(1, width / 2), Math.max(1, height / 2), level.getFormat());
                        smaller.setBlending(Pixmap.Blending.None);
                        for (int y = 0; y < smaller.getHeight(); y++) {
                            int y0 = y * 2, y1 = Math.min(y0 + 1, height - 1);
                            for (int x = 0; x < smaller.getWidth(); x++) {
                                int x0 = x * 2, x1 = Math.min(x0 + 1, width - 1);
                                int coverage = (level.getPixel(x0, y0) & 0xff) + (level.getPixel(x1, y0) & 0xff)
                                        + (level.getPixel(x0, y1) & 0xff) + (level.getPixel(x1, y1) & 0xff);
                                smaller.drawPixel(x, y, 0xffffff00 | (coverage + 2) / 4);
                            }
                        }
                    }
                    // Boost each compact level independently. Generate the next level
                    // from the unadjusted coverage so the adjustment cannot compound.
                    if (mip >= 2) {
                        level.setBlending(Pixmap.Blending.None);
                        for (int y = 0; y < height; y++) {
                            for (int x = 0; x < width; x++) {
                                int alpha = level.getPixel(x, y) & 0xff;
                                level.drawPixel(x, y,
                                        0xffffff00 | Math.min(255, Math.round(alpha * compactCoverageGain)));
                            }
                        }
                    }
                    Gdx.gl.glTexImage2D(target, mip, level.getGLInternalFormat(), width, height,
                            0, level.getGLFormat(), level.getGLType(), level.getPixels());
                    level.dispose();
                    level = smaller;
                    smaller = null;
                }
            } finally {
                if (level != null) level.dispose();
                if (smaller != null) smaller.dispose();
            }
        }

        @Override public Pixmap consumePixmap() {
            Pixmap image = super.consumePixmap();
            // The PNG has black RGB in transparent texels. Averaging those into
            // mip levels otherwise multiplies coverage into RGB before blending.
            // FileTextureData remains managed and repeats this on context reload;
            // libGDX disposes the returned pixmap after uploading the mip chain.
            image.setBlending(Pixmap.Blending.None);
            for (int y = 0; y < image.getHeight(); y++) {
                for (int x = 0; x < image.getWidth(); x++) {
                    image.drawPixel(x, y, 0xffffff00 | (image.getPixel(x, y) & 0xff));
                }
            }
            return image;
        }
    }
}
