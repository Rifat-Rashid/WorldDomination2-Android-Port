package com.example.worlddomination.game.assets;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Reads the bitstream header of a packaged WebP, accepting only lossless (VP8L) images.
 * Pixel equality with the replaced PNG is proven by Pillow in CI and by Android on a device,
 * both against {@code lossless-webp-pixels.json}.
 */
public final class LosslessWebpHeader {
    public final int width;
    public final int height;

    private LosslessWebpHeader(int width, int height) {
        this.width = width;
        this.height = height;
    }

    public static LosslessWebpHeader read(Path file) throws IOException {
        return parse(Files.readAllBytes(file), file.toString());
    }

    static LosslessWebpHeader parse(byte[] bytes, String label) {
        ByteBuffer data = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);
        require(bytes.length >= 20 && "RIFF".equals(fourCc(data, 0)) && "WEBP".equals(fourCc(data, 8)),
                label + " is not a RIFF WebP");
        require(data.getInt(4) + 8 == bytes.length, label + " has an inconsistent RIFF size");
        for (int offset = 12; offset + 8 <= bytes.length; ) {
            String chunk = fourCc(data, offset);
            int size = data.getInt(offset + 4);
            require(!"VP8 ".equals(chunk), label + " is lossy WebP");
            if ("VP8L".equals(chunk)) {
                require(size >= 5 && (bytes[offset + 8] & 255) == 0x2f, label + " has no VP8L signature");
                int bits = data.getInt(offset + 9);
                require((bits >>> 29) == 0, label + " has an unknown VP8L version");
                return new LosslessWebpHeader((bits & 0x3fff) + 1, ((bits >>> 14) & 0x3fff) + 1);
            }
            offset += 8 + size + (size & 1);
        }
        throw new AssertionError(label + " has no lossless VP8L bitstream");
    }

    private static String fourCc(ByteBuffer data, int offset) {
        byte[] code = new byte[4];
        for (int i = 0; i < 4; i++) code[i] = data.get(offset + i);
        return new String(code, StandardCharsets.US_ASCII);
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
