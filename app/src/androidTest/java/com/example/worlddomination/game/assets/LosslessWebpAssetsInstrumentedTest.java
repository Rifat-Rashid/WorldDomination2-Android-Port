package com.example.worlddomination.game.assets;

import android.content.res.AssetManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.utils.GdxNativesLoader;
import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.security.MessageDigest;
import java.util.Locale;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

/** Android's real WebP decoder must reproduce every replaced PNG's straight-alpha pixels exactly. */
@RunWith(AndroidJUnit4.class)
public final class LosslessWebpAssetsInstrumentedTest {
    @Test public void everyPackagedLosslessWebpDecodesToTheReplacedPngPixels() throws Exception {
        GdxNativesLoader.load();
        AssetManager testAssets = InstrumentationRegistry.getInstrumentation().getContext().getAssets();
        AssetManager appAssets = InstrumentationRegistry.getInstrumentation().getTargetContext().getAssets();
        JsonValue images;
        try (InputStream fixture = testAssets.open("lossless-webp-pixels.json")) {
            images = new JsonReader().parse(fixture).get("images");
        }
        assertTrue("Fixture lists the converted terrain, Help and action-menu art", images.size >= 131);
        int premultipliedLosses = 0;
        for (JsonValue image : images) {
            String path = image.name.substring("assets/".length());
            byte[] encoded;
            try (InputStream input = appAssets.open(path)) {
                encoded = readAll(input);
            }
            Pixmap pixmap = PackagedImages.decodeWebp(encoded, path);
            try {
                assertEquals(path + " format", Pixmap.Format.RGBA8888, pixmap.getFormat());
                assertEquals(path + " width", image.getInt("width"), pixmap.getWidth());
                assertEquals(path + " height", image.getInt("height"), pixmap.getHeight());
                ByteBuffer pixels = pixmap.getPixels();
                assertEquals(path + " position", 0, pixels.position());
                assertEquals(path + " RGBA", image.getString("rgbaSha256"), sha256(pixels));
                if (premultipliedLosses == 0 && hasTranslucentPixel(pixels)
                        && !sha256(pixels).equals(premultipliedSha256(encoded))) premultipliedLosses++;
            } finally {
                pixmap.dispose();
            }
        }
        // Negative control: Android's default premultiplied decode is detectably lossy for this art.
        assertEquals("Default premultiplied decoding would alter translucent edges", 1, premultipliedLosses);
    }

    private static boolean hasTranslucentPixel(ByteBuffer pixels) {
        for (int i = 3; i < pixels.capacity(); i += 4) {
            int alpha = pixels.get(i) & 255;
            if (alpha > 0 && alpha < 255) return true;
        }
        return false;
    }

    private static String premultipliedSha256(byte[] encoded) throws Exception {
        Bitmap bitmap = BitmapFactory.decodeByteArray(encoded, 0, encoded.length);
        assertTrue(bitmap.isPremultiplied());
        try {
            Pixmap pixmap = OriginalFlashAnimationAssets.copyBitmapToPixmap(bitmap);
            try {
                return sha256(pixmap.getPixels());
            } finally {
                pixmap.dispose();
            }
        } finally {
            bitmap.recycle();
        }
    }

    private static byte[] readAll(InputStream input) throws Exception {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        byte[] buffer = new byte[64 * 1024];
        for (int read; (read = input.read(buffer)) >= 0; ) output.write(buffer, 0, read);
        return output.toByteArray();
    }

    private static String sha256(ByteBuffer pixels) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        digest.update(pixels.duplicate());
        StringBuilder result = new StringBuilder();
        for (byte value : digest.digest()) result.append(String.format(Locale.ROOT, "%02x", value & 255));
        return result.toString();
    }
}
