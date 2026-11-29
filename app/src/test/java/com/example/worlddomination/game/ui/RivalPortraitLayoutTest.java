package com.example.worlddomination.game.ui;

import com.badlogic.gdx.math.Rectangle;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public final class RivalPortraitLayoutTest {
    @Test public void fourWellsRetainSourceSpacingAndFitNarrowHeader() {
        Rectangle[] cards = {new Rectangle(), new Rectangle(), new Rectangle(), new Rectangle()};
        Rectangle header = new Rectangle(246f, 488f, 480f, 62f);
        RivalPortraitLayout.setBounds(header, cards);
        for (int i = 0; i < cards.length; i++) {
            assertEquals(318f + i * 84f, cards[i].x, 0f);
            assertEquals(494f, cards[i].y, 0f);
            assertEquals(81f, cards[i].width, 0f);
            assertEquals(51f, cards[i].height, 0f);
        }
        header.width = 280f;
        RivalPortraitLayout.setBounds(header, cards);
        for (int i = 0; i < cards.length; i++) {
            assertEquals(254f + i * 66f, cards[i].x, 0f);
            assertEquals(63f, cards[i].width, 0f);
            assertTrue(header.contains(cards[i]));
        }
    }
}
