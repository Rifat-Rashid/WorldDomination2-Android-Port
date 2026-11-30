package com.example.worlddomination.game.assets;

import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;
import com.example.worlddomination.game.rendering.FlashAnimationTimeline;
import com.example.worlddomination.game.rendering.FlashColorTransform;
import com.example.worlddomination.game.rendering.SourceControlHazard;
import org.junit.Test;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.GZIPInputStream;

import static org.junit.Assert.*;

public final class SourceControlHazardTimelineTest {
    @Test public void packagedClipMatchesEverySourceColorAndLoopsWithoutAnEmptyFrame() throws Exception {
        JsonValue scene;
        try (InputStream stream = new GZIPInputStream(Files.newInputStream(
                Path.of("src/main/assets/original/runtime/scene.json.gz")))) {
            scene = new JsonReader().parse(stream);
        }
        JsonValue fixture;
        try (InputStream stream = getClass().getResourceAsStream("/parity/source-control-hazard-clock.json")) {
            assertNotNull(stream);
            fixture = new JsonReader().parse(stream);
        }
        FlashAnimationTimeline timeline = OriginalFlashAnimationAssets.loadTimelines(scene)
                .get(OriginalFlashAnimationAssets.CONTROL_HAZARD_TIMELINE);
        assertNotNull(timeline);
        assertEquals(4486, timeline.symbolId);
        assertEquals(24f, timeline.frameRate, 0f);
        assertNull("The stopped first frame has no glyph", timeline.getFrame(0));
        SourceControlHazard clock = new SourceControlHazard();
        for (int loop = 0; loop < 2; loop++) {
            for (JsonValue expected : fixture.get("clock")) {
                assertEquals(expected.getInt(0), clock.frame());
                FlashAnimationTimeline.Layer[] layers = timeline.getFrame(clock.frame() - 1).layers;
                assertEquals(1, layers.length);
                assertEquals(4485, layers[0].shapeId);
                FlashColorTransform color = layers[0].colorTransform;
                assertArrayEquals(new int[]{expected.getInt(1), expected.getInt(2),
                        expected.getInt(3), expected.getInt(4), expected.getInt(5),
                        expected.getInt(6), expected.getInt(7), expected.getInt(8)},
                        new int[]{Math.round(color.redMultiplier * 256), Math.round(color.greenMultiplier * 256),
                                Math.round(color.blueMultiplier * 256), Math.round(color.alphaMultiplier * 256),
                                Math.round(color.redAdd * 255), Math.round(color.greenAdd * 255),
                                Math.round(color.blueAdd * 255), Math.round(color.alphaAdd * 255)});
                clock.tick();
            }
        }
        clock.tick();
        clock.restart();
        assertEquals(2, clock.frame());
    }
}