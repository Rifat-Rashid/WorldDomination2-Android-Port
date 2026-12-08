package com.example.worlddomination.game.assets;

import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.Test;
import static org.junit.Assert.*;

/** Converted artwork stays lossless, fully listed in the pixel fixture, and never duplicated as PNG. */
public final class LosslessWebpAssetsTest {
    private static final Path MAIN = Paths.get("src/main");
    private static final String[] CONVERTED = {
            "assets/original/ui/terrain", "assets/original/ui/help", "assets/original/ui/action-menus"};

    @Test public void everyConvertedImageIsListedLosslessAndMatchesItsFixtureSize() throws Exception {
        JsonValue images = new JsonReader().parse(Files.readString(
                Paths.get("src/test/resources/lossless-webp-pixels.json"))).get("images");
        Set<String> listed = new HashSet<>();
        for (JsonValue image : images) {
            assertTrue(image.name, listed.add(image.name));
            LosslessWebpHeader header = LosslessWebpHeader.read(MAIN.resolve(image.name));
            assertEquals(image.name, image.getInt("width"), header.width);
            assertEquals(image.name, image.getInt("height"), header.height);
            assertTrue(image.name, image.getString("rgbaSha256").matches("[0-9a-f]{64}"));
        }
        Set<String> packaged = new HashSet<>();
        for (String directory : CONVERTED) {
            try (Stream<Path> files = Files.list(MAIN.resolve(directory))) {
                List<Path> webps = files.filter(p -> p.toString().endsWith(".webp")).collect(Collectors.toList());
                assertFalse(directory, webps.isEmpty());
                for (Path webp : webps) packaged.add(MAIN.relativize(webp).toString().replace('\\', '/'));
            }
            try (Stream<Path> files = Files.list(MAIN.resolve(directory))) {
                assertEquals(directory + " keeps no PNG beside its WebP", 0,
                        files.filter(p -> p.getFileName().toString().startsWith("island-")
                                || !directory.endsWith("terrain"))
                                .filter(p -> p.toString().endsWith(".png")).count());
            }
        }
        assertEquals(packaged, listed);
        assertEquals(25 + 28 + 105, listed.size());
    }

    @Test public void headerReaderRejectsLossyAndMalformedWebp() {
        byte[] lossless = riff("VP8L", new byte[]{0x2f, (byte) 0x0f, (byte) 0xc0, 0x07, 0x00});
        LosslessWebpHeader header = LosslessWebpHeader.parse(lossless, "lossless");
        assertEquals(16, header.width);
        assertEquals(32, header.height);
        assertThrows(AssertionError.class, () -> LosslessWebpHeader.parse(
                riff("VP8 ", new byte[]{0, 0, 0, 0, 0, 0}), "lossy"));
        byte[] unsigned = lossless.clone();
        unsigned[20] = 0;
        assertThrows(AssertionError.class, () -> LosslessWebpHeader.parse(unsigned, "unsigned"));
        assertThrows(AssertionError.class, () -> LosslessWebpHeader.parse(
                "not a webp image".getBytes(StandardCharsets.US_ASCII), "text"));
    }

    private static byte[] riff(String chunk, byte[] payload) {
        int padded = payload.length + (payload.length & 1);
        byte[] bytes = new byte[20 + padded];
        System.arraycopy("RIFF".getBytes(StandardCharsets.US_ASCII), 0, bytes, 0, 4);
        putInt(bytes, 4, bytes.length - 8);
        System.arraycopy("WEBP".getBytes(StandardCharsets.US_ASCII), 0, bytes, 8, 4);
        System.arraycopy(chunk.getBytes(StandardCharsets.US_ASCII), 0, bytes, 12, 4);
        putInt(bytes, 16, payload.length);
        System.arraycopy(payload, 0, bytes, 20, payload.length);
        return bytes;
    }

    private static void putInt(byte[] bytes, int offset, int value) {
        for (int i = 0; i < 4; i++) bytes[offset + i] = (byte) (value >>> (8 * i));
    }
}
