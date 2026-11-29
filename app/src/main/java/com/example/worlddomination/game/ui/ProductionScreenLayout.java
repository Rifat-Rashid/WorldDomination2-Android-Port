package com.example.worlddomination.game.ui;

import com.badlogic.gdx.math.Rectangle;

/** Source-sized layout and slider mapping for the original Flash production menu. */
public final class ProductionScreenLayout {
    public static final float ART_WIDTH = 365f;
    public static final float ART_HEIGHT = 275f;

    private static final String[] CATEGORY_KEYS = {
            "rockets", "planes", "special", "warhead", "bioload", "soldier", "spy", "defense"
    };
    private static final float[] TRACK_CENTER_X = {
            13.5f, 13.5f, 131f, 247.5f, 247.5f, 13.5f, 13.5f, 13.5f
    };
    private static final float[] TRACK_CENTER_Y_FROM_TOP = {
            61f, 104f, 61f, 61f, 104f, 147f, 190f, 234f
    };
    private static final float TRACK_LENGTH = 96.5f;
    private static final double[] SLIDER_ORIGIN_X = {
            8.05, 8.05, 125.05, 242.05, 242.05, 8.05, 8.05, 8.05
    };
    private static final double SOURCE_MAX_WIDTH = 98.11793518066406;
    private static final float HANDLE_REGISTRATION_FROM_CENTER = 5.7f;
    private static final float HIT_PADDING_X = 7f;
    private static final float HIT_HALF_HEIGHT = 9f;
    private static final float HANDLE_WIDTH = 10f;
    private static final float HANDLE_HEIGHT = 9f;
    private static final float[] SPECIAL_STAT_TOPS = {75f, 92.5f, 110f, 127f};
    private static final float SPECIAL_STAT_LEFT = 129f;
    private static final float SPECIAL_STAT_WIDTH = 97f;
    private static final float SPECIAL_STAT_HEIGHT = 6.5f;

    private ProductionScreenLayout() { }

    public static int sliderCount() {
        return CATEGORY_KEYS.length;
    }

    public static String categoryKey(int sliderIndex) {
        checkSliderIndex(sliderIndex);
        return CATEGORY_KEYS[sliderIndex];
    }

    /** Fits the original production artwork inside the battlefield without distortion. */
    public static Rectangle setModalBounds(Rectangle mapFrame, Rectangle output) {
        float aspect = ART_WIDTH / ART_HEIGHT;
        float width = Math.min(mapFrame.width * 0.78f,
                mapFrame.height * 0.96f * aspect);
        float height = width / aspect;
        return output.set(mapFrame.x + (mapFrame.width - width) / 2f,
                mapFrame.y + (mapFrame.height - height) / 2f, width, height);
    }

    /** Bounds of the authored off frame and its hit target in the phone crop. */
    public static Rectangle setFooterButtonBounds(Rectangle modal, boolean accept, Rectangle output) {
        float sx = modal.width / ART_WIDTH;
        float sy = modal.height / ART_HEIGHT;
        return output.set(modal.x + (accept ? 274.2f : 23.2f) * sx,
                modal.y + 3.5f * sy, 55f * sx, 24f * sy);
    }

    /** Authored txt1 and txt2 fields in the source phone crop. */
    public static Rectangle setSummaryCategoryBounds(Rectangle modal, Rectangle output) {
        float sx = modal.width / ART_WIDTH, sy = modal.height / ART_HEIGHT;
        return output.set(modal.x + 128.95f * sx, modal.y + modal.height - 228f * sy,
                96.4f * sx, 71.9f * sy);
    }

    public static Rectangle setSummaryAmountBounds(Rectangle modal, Rectangle output) {
        float sx = modal.width / ART_WIDTH, sy = modal.height / ART_HEIGHT;
        return output.set(modal.x + 220.85f * sx, modal.y + modal.height - 228f * sy,
                134.2f * sx, 71.9f * sy);
    }

    public static float summaryCategoryLeft(Rectangle modal) {
        return modal.x + 130.95f * modal.width / ART_WIDTH;
    }

    public static float summaryAmountRight(Rectangle modal) {
        return modal.x + 353.85f * modal.width / ART_WIDTH;
    }

    public static float summaryRowTop(Rectangle modal, int row, boolean amount) {
        return modal.y + modal.height - (160.1f + row * (amount ? 12f : 13f))
                * modal.height / ART_HEIGHT;
    }

    /** Authored txt3 field, converted from the source phone crop to world coordinates. */
    public static Rectangle setSummaryTotalBounds(Rectangle modal, Rectangle output) {
        float sx = modal.width / ART_WIDTH;
        float sy = modal.height / ART_HEIGHT;
        return output.set(modal.x + 129.6f * sx,
                modal.y + modal.height - 243.2f * sy, 226.95f * sx, 16.55f * sy);
    }

    public static float summaryTotalRight(Rectangle modal) {
        return modal.x + 354.6f * modal.width / ART_WIDTH;
    }

    public static float summaryTotalTop(Rectangle modal) {
        return modal.y + modal.height - 230.65f * modal.height / ART_HEIGHT;
    }

    /** Sets a touch target around one source slider track, in game world coordinates. */
    public static Rectangle setSliderHitBounds(int sliderIndex, Rectangle modal,
                                               Rectangle output) {
        checkSliderIndex(sliderIndex);
        float scaleX = modal.width / ART_WIDTH;
        float scaleY = modal.height / ART_HEIGHT;
        float left = modal.x + (TRACK_CENTER_X[sliderIndex] - HIT_PADDING_X) * scaleX;
        float centerY = modal.y + modal.height
                - TRACK_CENTER_Y_FROM_TOP[sliderIndex] * scaleY;
        float width = (TRACK_LENGTH + HIT_PADDING_X * 2f) * scaleX;
        float height = HIT_HALF_HEIGHT * 2f * scaleY;
        return output.set(left, centerY - height / 2f, width, height);
    }

    /** Sets the original slider handle bounds at a percent position. */
    public static Rectangle setHandleBounds(int sliderIndex, int percent, Rectangle modal,
                                            Rectangle output) {
        checkSliderIndex(sliderIndex);
        if (percent < 0 || percent > 100) {
            throw new IllegalArgumentException("Production slider percent must be 0..100");
        }
        float scaleX = modal.width / ART_WIDTH;
        float scaleY = modal.height / ART_HEIGHT;
        float centerX = modal.x + (TRACK_CENTER_X[sliderIndex]
                + TRACK_LENGTH * percent / 100f) * scaleX;
        float centerY = modal.y + modal.height
                - TRACK_CENTER_Y_FROM_TOP[sliderIndex] * scaleY;
        float width = HANDLE_WIDTH * scaleX;
        float height = HANDLE_HEIGHT * scaleY;
        return output.set(centerX - width / 2f, centerY - height / 2f, width, height);
    }

    /** Converts a touch on one slider to the source's asymmetric 10-percent steps. */
    public static int percentAt(int sliderIndex, Rectangle modal, float worldX,
                                int remainingPercent) {
        checkSliderIndex(sliderIndex);
        double sourceX = (worldX - modal.x) / (modal.width / ART_WIDTH)
                - SLIDER_ORIGIN_X[sliderIndex];
        double steps = (SOURCE_MAX_WIDTH / 100d) * sourceX / 10d;
        int percent = (int) Math.floor(sourceX > SOURCE_MAX_WIDTH / 2d ? steps + .5d : steps) * 10;
        percent = Math.max(0, Math.min(100, percent));
        return Math.min(percent, Math.max(0, Math.min(100, remainingPercent)));
    }

    /**
     * Converts a handle drag to a source slider value while preserving the point
     * where the user grabbed the handle.
     */
    public static int percentAt(int sliderIndex, Rectangle modal, float worldX,
                                float handleGrabOffsetX, int remainingPercent) {
        return percentAt(sliderIndex, modal, worldX - handleGrabOffsetX, remainingPercent);
    }

    /** Converts the grab point from the drawn marker center to the authored clip origin. */
    public static float handleGrabOffset(Rectangle modal, Rectangle handle, float worldX) {
        return worldX - (handle.x + handle.width / 2f)
                + HANDLE_REGISTRATION_FROM_CENTER * modal.width / ART_WIDTH;
    }

    /** Sets the inner fill rectangle for one original special-carrier stat bar. */
    public static Rectangle setSpecialStatFillBounds(int statIndex, float fraction,
                                                     Rectangle modal, Rectangle output) {
        if (statIndex < 0 || statIndex >= SPECIAL_STAT_TOPS.length) {
            throw new IndexOutOfBoundsException("Special-carrier stat index: " + statIndex);
        }
        float scaleX = modal.width / ART_WIDTH;
        float scaleY = modal.height / ART_HEIGHT;
        float progress = Math.max(0f, Math.min(1f, fraction));
        float width = Math.max(0f, SPECIAL_STAT_WIDTH - 4f) * progress * scaleX;
        float height = (SPECIAL_STAT_HEIGHT - 3f) * scaleY;
        float x = modal.x + (SPECIAL_STAT_LEFT + 2f) * scaleX;
        float y = modal.y + modal.height
                - (SPECIAL_STAT_TOPS[statIndex] + SPECIAL_STAT_HEIGHT - 2f) * scaleY;
        return output.set(x, y, width, height);
    }

    private static void checkSliderIndex(int sliderIndex) {
        if (sliderIndex < 0 || sliderIndex >= CATEGORY_KEYS.length) {
            throw new IndexOutOfBoundsException("Production slider index: " + sliderIndex);
        }
    }
}
