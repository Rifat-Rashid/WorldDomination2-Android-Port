package com.example.worlddomination.game.assets;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;

import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.TextureData;
import com.badlogic.gdx.utils.GdxRuntimeException;

/**
 * Loads packaged raster artwork in either PNG or lossless WebP form.
 *
 * <p>libGDX decodes PNG natively but not WebP, so large original artwork is packaged as
 * lossless WebP and decoded by Android with straight (unpremultiplied) alpha. The resulting
 * RGBA8888 pixels are identical to those of the source PNG. WebP textures remain libGDX-managed
 * and decode again after GL context loss, exactly like file-backed PNG textures.
 */
public final class PackagedImages {
    private PackagedImages() { }

    public static boolean isWebp(FileHandle file) {
        return "webp".equalsIgnoreCase(file.extension());
    }

    /** Returns an owned pixmap; the caller disposes it. */
    public static Pixmap decode(FileHandle file) {
        if (!isWebp(file)) return new Pixmap(file);
        return decodeWebp(file.readBytes(), file.path());
    }

    /** Decodes WebP bytes to an owned RGBA8888 pixmap with straight alpha. */
    public static Pixmap decodeWebp(byte[] encoded, String label) {
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inPreferredConfig = Bitmap.Config.ARGB_8888;
        // Premultiplied decoding would round the colour of translucent pixels.
        options.inPremultiplied = false;
        options.inScaled = false;
        Bitmap bitmap = BitmapFactory.decodeByteArray(encoded, 0, encoded.length, options);
        if (bitmap == null) throw new GdxRuntimeException("Could not decode packaged WebP: " + label);
        try {
            return OriginalFlashAnimationAssets.copyBitmapToPixmap(bitmap);
        } finally {
            bitmap.recycle();
        }
    }

    /** A managed texture equivalent to {@code new Texture(file, useMipMaps)} for both formats. */
    public static Texture texture(FileHandle file, boolean useMipMaps) {
        if (!isWebp(file)) return new Texture(file, useMipMaps);
        return new Texture(new DecodedTextureData(file, useMipMaps));
    }

    public static Texture texture(FileHandle file) {
        return texture(file, false);
    }

    /** File-backed, managed texture data that decodes through {@link #decode(FileHandle)}. */
    private static final class DecodedTextureData implements TextureData {
        private final FileHandle file;
        private final boolean useMipMaps;
        private Pixmap pixmap;
        private int width;
        private int height;
        private boolean prepared;

        DecodedTextureData(FileHandle file, boolean useMipMaps) {
            this.file = file;
            this.useMipMaps = useMipMaps;
        }

        @Override public TextureDataType getType() { return TextureDataType.Pixmap; }

        @Override public boolean isPrepared() { return prepared; }

        @Override public void prepare() {
            if (prepared) throw new GdxRuntimeException("Already prepared");
            pixmap = decode(file);
            width = pixmap.getWidth();
            height = pixmap.getHeight();
            prepared = true;
        }

        @Override public Pixmap consumePixmap() {
            if (!prepared) throw new GdxRuntimeException("Call prepare() before calling consumePixmap()");
            prepared = false;
            Pixmap result = pixmap;
            pixmap = null;
            return result;
        }

        @Override public boolean disposePixmap() { return true; }

        @Override public void consumeCustomData(int target) {
            throw new GdxRuntimeException("This TextureData implementation does not upload data itself");
        }

        @Override public int getWidth() { return width; }

        @Override public int getHeight() { return height; }

        @Override public Pixmap.Format getFormat() { return Pixmap.Format.RGBA8888; }

        @Override public boolean useMipMaps() { return useMipMaps; }

        @Override public boolean isManaged() { return true; }
    }
}
