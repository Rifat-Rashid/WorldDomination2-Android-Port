package com.example.worlddomination.game.ui;

import com.badlogic.gdx.math.Rectangle;

/** Original category ordering and responsive bounds for the technology screen. */
public final class TechnologyScreenLayout {
    public static final int CARD_COUNT = 7;
    // Live source centerScreen stage (200.05,136.05) relative to HUD viewport (205,135).
    public static final float SOURCE_ORIGIN_X = -4.95f;
    public static final float SOURCE_ORIGIN_Y = 1.05f;
    public static final float ART_WIDTH = 365f;
    public static final float ART_HEIGHT = 275f;
    // Cards run down the left column first, then across the other columns.
    private static final int[] SOURCE_GROUP_ORDER = {1, 6, 4, 5, 7, 2, 3};
    // Flash instances tech1..tech7 follow timeline depth rather than screen order.
    private static final int[] CARD_BY_FLASH_CLIP = {0, 1, 4, 5, 6, 2, 3};
    private static final float[] SOURCE_X = {14f, 15f, 14f, 14f, 145f, 245f, 245f};
    private static final float[] SOURCE_Y = {39f, 92f, 141f, 194f, 38f, 36f, 80f};
    // Live clip bounds (left, top, right, bottom) in the (205, 135, 365, 275) phone crop.
    // Every authored frame, including locked, selected and completed cards, has these bounds.
    private static final double[][] CARD_HIT_BOUNDS = {
            {9.55, 41, 123.76875, 89.65},
            {10.05, 94.05, 124.26875, 129.4},
            {9.05, 143.05, 123.7875, 187.6},
            {9.05, 196.65, 124.034375, 237.2},
            {140.05, 41.5, 223.08123474121095, 123.05},
            {240.55, 39.55, 354.76875, 81.3485290527344},
            {240.55, 83.05, 354.76875, 124.8485290527344}
    };
    private static final float STANDARD_COST_FIELD_X = 43.2f;
    private static final float STANDARD_COST_FIELD_Y = 2.2f;
    private static final float INFANTRY_COST_FIELD_Y = 1.7f;
    private static final float CARRIER_COST_FIELD_X = 6.6f;
    private static final float CARRIER_COST_FIELD_Y = 71.7f;
    private static final float FLASH_TEXT_BASELINE_OFFSET = 5f;

    public static final float SELECTED_NAMES_X = 136.4f + SOURCE_ORIGIN_X;
    // Source TextFormat uses Arial size 10. The 48-pixel atlas has a 55-pixel
    // line box; the legacy text helpers accept line height, not font face size.
    public static final float SELECTED_TEXT_LINE_HEIGHT = 10f * 55f / 48f;
    public static final float SELECTED_COSTS_X = 232.8f + SOURCE_ORIGIN_X;
    public static final float SELECTED_NAMES_FIELD_Y = 141.5f;
    public static final float SELECTED_COSTS_FIELD_Y = 142f;
    // Source EditText 3330 and 3328 right edges, including the two-point text inset.
    public static final float SELECTED_COSTS_RIGHT = SELECTED_COSTS_X + 125.2f - 2f;
    public static final float ESTIMATED_TOTAL_X = 83.15f + 51.9f + SOURCE_ORIGIN_X;
    public static final float ESTIMATED_TOTAL_RIGHT = 83.15f + 275.35f - 2f + SOURCE_ORIGIN_X;
    public static final float ESTIMATED_TOTAL_FIELD_Y = 224.1f;

    private TechnologyScreenLayout() { }

    public static int sourceGroupAtCard(int cardIndex) {
        checkCard(cardIndex);
        return SOURCE_GROUP_ORDER[cardIndex];
    }

    public static int cardForFlashClip(int clipIndex) {
        return CARD_BY_FLASH_CLIP[clipIndex];
    }

    public static int cardIndexForGroup(int group) {
        for (int index = 0; index < SOURCE_GROUP_ORDER.length; index++) {
            if (SOURCE_GROUP_ORDER[index] == group) {
                return index;
            }
        }
        return -1;
    }

    /** Source position for the dynamic cost field inside a technology clip. */
    public static float cardCostX(int cardIndex) {
        checkCard(cardIndex);
        return SOURCE_ORIGIN_X + SOURCE_X[cardIndex] + (SOURCE_GROUP_ORDER[cardIndex] == 7
                ? CARRIER_COST_FIELD_X : STANDARD_COST_FIELD_X);
    }

    /** Right-aligned source field ends two points inside its 71.5-point edit box. */
    public static float cardCostRight(int cardIndex) {
        return cardCostX(cardIndex) + 67.5f;
    }

    /** The carrier cost is centered in the same authored edit box below its list. */
    public static float cardCostCenter(int cardIndex) {
        return cardCostX(cardIndex) + 33.75f;
    }

    /** Source baseline for the first line in a technology clip's cost field. */
    public static float cardCostBaselineTop(int cardIndex) {
        checkCard(cardIndex);
        float localY = STANDARD_COST_FIELD_Y;
        if (SOURCE_GROUP_ORDER[cardIndex] == 7) {
            localY = CARRIER_COST_FIELD_Y;
        } else if (SOURCE_GROUP_ORDER[cardIndex] == 4) {
            localY = INFANTRY_COST_FIELD_Y;
        }
        return SOURCE_ORIGIN_Y + SOURCE_Y[cardIndex] + localY + FLASH_TEXT_BASELINE_OFFSET;
    }

    public static float selectedNamesTextTop() {
        return SOURCE_ORIGIN_Y + SELECTED_NAMES_FIELD_Y + 2f;
    }

    public static float selectedCostsTextTop() {
        return SOURCE_ORIGIN_Y + SELECTED_COSTS_FIELD_Y + 2f;
    }

    public static float estimatedTotalTextTop() {
        return SOURCE_ORIGIN_Y + ESTIMATED_TOTAL_FIELD_Y + 2f;
    }

    /** Source control bounds in world coordinates. Rectangle.contains includes all four edges. */
    public static Rectangle setCardBounds(int cardIndex, Rectangle modal, Rectangle output) {
        checkCard(cardIndex);
        float scaleX = modal.width / ART_WIDTH;
        float scaleY = modal.height / ART_HEIGHT;
        double[] bounds = CARD_HIT_BOUNDS[cardIndex];
        float left = (float) (modal.x + bounds[0] * scaleX);
        float top = (float) (modal.y + modal.height - bounds[1] * scaleY);
        float right = (float) (modal.x + bounds[2] * scaleX);
        float bottom = (float) (modal.y + modal.height - bounds[3] * scaleY);
        return output.set(left, bottom, right - left, top - bottom);
    }

    /** Authored button bounds in the (205, 135, 365, 275) phone crop. */
    public static Rectangle setFooterButtonBounds(Rectangle modal, boolean accept, Rectangle output) {
        float scaleX = modal.width / ART_WIDTH;
        float scaleY = modal.height / ART_HEIGHT;
        float left = accept ? 274.2f : 23.2f;
        return output.set(modal.x + left * scaleX, modal.y + 3.5f * scaleY,
                55f * scaleX, 24f * scaleY);
    }

    private static void checkCard(int cardIndex) {
        if (cardIndex < 0 || cardIndex >= CARD_COUNT) {
            throw new IndexOutOfBoundsException("Technology card: " + cardIndex);
        }
    }
}
