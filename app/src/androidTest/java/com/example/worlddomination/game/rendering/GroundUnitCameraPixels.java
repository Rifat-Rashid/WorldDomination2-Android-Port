package com.example.worlddomination.game.rendering;

import androidx.test.platform.app.InstrumentationRegistry;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.PixmapIO;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.glutils.FrameBuffer;
import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.utils.ScreenUtils;

import java.io.File;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/** Compare the full wide frame with a source-stage render at the captured phone translation. */
final class GroundUnitCameraPixels {
    interface Clip { void draw(SpriteBatch batch, Rectangle map); }

    static void compare(String role, float sourceTranslation, Clip clip) {
        FrameBuffer frame = new FrameBuffer(Pixmap.Format.RGBA8888, 1200, 600, false, true);
        SpriteBatch batch = new SpriteBatch();
        try {
            batch.setProjectionMatrix(new Matrix4().setToOrtho2D(0, 0, 1200, 600));
            byte[] expected = draw(frame, batch, new Rectangle(sourceTranslation, 0, 800, 600), clip);
            byte[] actual = draw(frame, batch, new Rectangle(0, 0, 1200, 600), clip);
            boolean painted = false;
            for (int channel = 3; channel < expected.length; channel += 4) {
                if (expected[channel] != 0) { painted = true; break; }
            }
            assertTrue(role + " must paint source pixels", painted);
            File directory = InstrumentationRegistry.getInstrumentation().getTargetContext()
                    .getExternalFilesDir("beta-ui-evidence");
            assertNotNull(directory);
            String name = "source-ground-camera-" + role.replaceAll("[^A-Za-z0-9]+", "-") + ".png";
            Pixmap image = new Pixmap(frame.getWidth(), frame.getHeight(), Pixmap.Format.RGBA8888);
            try {
                image.getPixels().put(actual).position(0);
                PixmapIO.writePNG(Gdx.files.absolute(new File(directory, name).getAbsolutePath()), image, -1, false);
            } finally {
                image.dispose();
            }
            assertArrayEquals(role, expected, actual);
        } finally {
            frame.dispose();
            batch.dispose();
        }
    }

    private static byte[] draw(FrameBuffer frame, SpriteBatch batch, Rectangle map, Clip clip) {
        frame.begin();
        try {
            Gdx.gl.glClearColor(0, 0, 0, 0);
            Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT | GL20.GL_STENCIL_BUFFER_BIT);
            batch.begin();
            try { clip.draw(batch, map); } finally { batch.end(); }
            return ScreenUtils.getFrameBufferPixels(0, 0, 1200, 600, true);
        } finally {
            frame.end();
        }
    }
}
