package com.example.worlddomination.game.ui;

import com.badlogic.gdx.math.Rectangle;

/** Source-sized layout and slider mapping for the original Flash production menu. */
public final class ProductionScreenLayout {
    public static final float ART_WIDTH = 365f;
    public static final float ART_HEIGHT = 275f;
    public static final int INITIAL_HANDLE = -1;

    private static final String[] CATEGORY_KEYS = {
            "rockets", "planes", "special", "warhead", "bioload", "soldier", "spy", "defense"
    };
    private static final double STAGE_CROP_X = 205d;
    private static final double[] SLIDER_ORIGIN_X = {
            8.05, 8.05, 125.05, 242.05, 242.05, 8.05, 8.05, 8.05
    };
    private static final float[] SLIDER_ORIGIN_TOP = {
            31.05f, 74.05f, 31.05f, 31.05f, 74.05f, 117.05f, 160.05f, 204.05f
    };
    private static final double SOURCE_MAX_WIDTH = 98.11793518066406;
    private static final int SPECIAL_CARRIER_SLIDER = 2;
    private static final float TRACK_TOP = 11.5f;
    private static final float TRACK_HEIGHT = 20.9999237f;
    // Shape 3274 as placed by sliderBtn, relative to the slider's registration.
    private static final float HANDLE_LEFT = -.05f;
    private static final float HANDLE_TOP = 22.3f;
    private static final float HANDLE_WIDTH = 11.5f;
    private static final float HANDLE_HEIGHT = 10.45f;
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

    /** Sets the authored sliderBG bounds in game world coordinates. */
    public static Rectangle setSliderHitBounds(int sliderIndex, Rectangle modal,
                                               Rectangle output) {
        checkSliderIndex(sliderIndex);
        float scaleX = modal.width / ART_WIDTH;
        float scaleY = modal.height / ART_HEIGHT;
        boolean special = sliderIndex == SPECIAL_CARRIER_SLIDER;
        float left = (float) SLIDER_ORIGIN_X[sliderIndex] + (special ? 0f : -.7f);
        float width = special ? 114.1747004f : 114.9256063f;
        float bottom = SLIDER_ORIGIN_TOP[sliderIndex] + TRACK_TOP + TRACK_HEIGHT;
        return output.set(modal.x + left * scaleX, modal.y + modal.height - bottom * scaleY,
                width * scaleX, TRACK_HEIGHT * scaleY);
    }

    /** Sets sliderBtn's visual and hit bounds at its initial or last sampled position. */
    public static Rectangle setHandleBounds(int sliderIndex, int percent, Rectangle modal,
                                            Rectangle output) {
        float scaleX = modal.width / ART_WIDTH;
        float scaleY = modal.height / ART_HEIGHT;
        float left = (float) (handleStageX(sliderIndex, percent) - STAGE_CROP_X) + HANDLE_LEFT;
        float bottom = SLIDER_ORIGIN_TOP[sliderIndex] + HANDLE_TOP + HANDLE_HEIGHT;
        return output.set(modal.x + left * scaleX, modal.y + modal.height - bottom * scaleY,
                HANDLE_WIDTH * scaleX, HANDLE_HEIGHT * scaleY);
    }

    /** SliderBtn's Flash registration is just inside its left edge. */
    public static double handleStageX(int sliderIndex, int percent) {
        checkSliderIndex(sliderIndex);
        if (percent < INITIAL_HANDLE || percent > 100) {
            throw new IllegalArgumentException("Production handle position must be initial or 0..100");
        }
        double x = percent == INITIAL_HANDLE ? (sliderIndex == SPECIAL_CARRIER_SLIDER ? 2.1d : 1.85d)
                : SOURCE_MAX_WIDTH / 100d * percent;
        return STAGE_CROP_X + SLIDER_ORIGIN_X[sliderIndex] + x;
    }

    /** Converts a touch on one slider to the source's asymmetric 10-percent steps. */
    public static int percentAt(int sliderIndex, Rectangle modal, float worldX,
                                int remainingPercent) {
        return percentAt(sliderIndex, modal, worldX, 0f, remainingPercent);
    }

    public static int percentAtStageX(int sliderIndex, double stageX, double grabOffsetInStage,
                                      int remainingPercent) {
        checkSliderIndex(sliderIndex);
        double sourceX = stageX - (STAGE_CROP_X + SLIDER_ORIGIN_X[sliderIndex]) - grabOffsetInStage;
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
        double worldScale = modal.width / (double) ART_WIDTH;
        double stageX = STAGE_CROP_X + (worldX - (double) modal.x) / worldScale;
        return percentAtStageX(sliderIndex, stageX, handleGrabOffsetX / worldScale, remainingPercent);
    }

    /** Converts the grab point from the drawn marker to the authored clip origin. */
    public static float handleGrabOffset(Rectangle modal, Rectangle handle, float worldX) {
        return worldX - handle.x + HANDLE_LEFT * modal.width / ART_WIDTH;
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
