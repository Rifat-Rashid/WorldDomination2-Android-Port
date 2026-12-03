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
    // Hit areas run down the left column first, then across the other columns.
    private static final int[] SOURCE_GROUP_ORDER = {1, 6, 4, 5, 7, 2, 3};
    // Flash instances tech1..tech7 are rockets, aircraft, carriers, warheads,
    // bioloads, infantry and intelligence, independently of their screen order.
    private static final int[] CARD_BY_FLASH_CLIP = {0, 1, 4, 5, 6, 2, 3};
    private static final float[] SOURCE_X = {14f, 15f, 14f, 14f, 145f, 245f, 245f};
    private static final float[] SOURCE_Y = {39f, 92f, 141f, 194f, 38f, 36f, 80f};
    private static final float[] SOURCE_WIDTH = {111f, 111f, 111f, 111f, 96f, 110f, 110f};
    private static final float[] SOURCE_HEIGHT = {50f, 46f, 50f, 50f, 89f, 42f, 47f};
    private static final float SELECTED_LEFT = 126f;
    private static final float SELECTED_BOTTOM = 130f;
    private static final float SELECTED_WIDTH = 230f;
    private static final float SELECTED_HEIGHT = 112f;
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

    public static Rectangle setCardBounds(int cardIndex, Rectangle modal, Rectangle output) {
        checkCard(cardIndex);
        float scaleX = modal.width / ART_WIDTH;
        float scaleY = modal.height / ART_HEIGHT;
        return output.set(modal.x + (SOURCE_ORIGIN_X + SOURCE_X[cardIndex]) * scaleX,
                modal.y + modal.height - (SOURCE_ORIGIN_Y + SOURCE_Y[cardIndex] + SOURCE_HEIGHT[cardIndex])
                        * scaleY,
                SOURCE_WIDTH[cardIndex] * scaleX,
                SOURCE_HEIGHT[cardIndex] * scaleY);
    }

    public static Rectangle setSelectedBounds(Rectangle modal, Rectangle output) {
        float scaleX = modal.width / ART_WIDTH;
        float scaleY = modal.height / ART_HEIGHT;
        return output.set(modal.x + (SOURCE_ORIGIN_X + SELECTED_LEFT) * scaleX,
                modal.y + (ART_HEIGHT - SOURCE_ORIGIN_Y - SELECTED_BOTTOM - SELECTED_HEIGHT) * scaleY,
                SELECTED_WIDTH * scaleX,
                SELECTED_HEIGHT * scaleY);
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
