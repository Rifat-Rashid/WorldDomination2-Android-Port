package com.example.worlddomination.game.simulation;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/** Injected stock fixtures isolate reservation rules; these are not legal campaign traces. */
public final class PreparedCarrierReservationTest {
    private static final WeaponId[] CARRIERS = {WeaponId.ROCKET1, WeaponId.PLANE1, WeaponId.SUB, WeaponId.SHIP, WeaponId.SPACE};

    @Test
    public void preparationReservesOneCarrierAndTubeRemovalReleasesIt() {
        for (WeaponId carrier : CARRIERS) {
            GameState game = injectedStock(carrier, payloadFor(carrier), 1);
            queuePreparation(game, carrier);

            assertTrue(carrier.sourceId(), game.isQueuedCarrierPreparation(0));
            assertEquals(carrier.sourceId(), 2, game.getWeaponStock(0, carrier));
            assertEquals(carrier.sourceId(), 1, game.getAvailableWeaponStock(0, carrier));
            assertEquals(carrier.sourceId(), 1, game.getAvailableWeaponStock(0, payloadFor(carrier)));

            game.removeQueuedAction(0);
            assertNull(carrier.sourceId(), game.getQueuedAction(0));
            assertNull(carrier.sourceId(), game.getHuman().getPreparedCarrierName());
            assertEquals(carrier.sourceId(), 2, game.getAvailableWeaponStock(0, carrier));
            assertEquals(carrier.sourceId(), 1, game.getAvailableWeaponStock(0, payloadFor(carrier)));
        }
    }

    @Test
    public void readyLaunchReservesOnlyPayloadAndRemovalMakesItSelectableAgain() {
        for (WeaponId carrier : new WeaponId[]{WeaponId.ROCKET1, WeaponId.PLANE1, WeaponId.SUB, WeaponId.SPACE}) {
            WeaponId payload = payloadFor(carrier);
            GameState game = readyCarrier(carrier, payload, 1);
            game.selectAction(GameState.Action.PREPARED_ATTACK);
            assertTrue(carrier.sourceId(), game.configurePreparedLaunch(1, 0, payload));
            assertTrue(carrier.sourceId(), game.acceptSelectedAction());

            assertFalse(carrier.sourceId(), game.isQueuedCarrierPreparation(0));
            assertEquals(carrier.sourceId(), 1, game.getWeaponStock(0, carrier));
            assertEquals(carrier.sourceId(), 1, game.getAvailableWeaponStock(0, carrier));
            assertEquals(carrier.sourceId(), 1, game.getWeaponStock(0, payload));
            assertEquals(carrier.sourceId(), 0, game.getAvailableWeaponStock(0, payload));

            game.selectAction(GameState.Action.PREPARED_ATTACK);
            assertFalse(carrier.sourceId(), game.configurePreparedLaunch(1, 1, payload));
            game.cancelSelection();
            game.removeQueuedAction(0);
            assertEquals(carrier, game.getHuman().getPreparedCarrierName());
            assertEquals(carrier.sourceId(), 1, game.getAvailableWeaponStock(0, carrier));
            assertEquals(carrier.sourceId(), 1, game.getAvailableWeaponStock(0, payload));
            game.selectAction(GameState.Action.PREPARED_ATTACK);
            assertTrue(carrier.sourceId(), game.configurePreparedLaunch(1, 1, payload));
            assertTrue(carrier.sourceId(), game.acceptSelectedAction());
            assertEquals(carrier.sourceId(), 0, game.getAvailableWeaponStock(0, payload));
            assertEquals(carrier.sourceId(), 1, game.getAvailableWeaponStock(0, carrier));
        }
    }

    @Test
    public void readyShipReservesEveryPayloadWithoutReservingSpareShip() {
        GameState game = readyCarrier(WeaponId.SHIP, WeaponId.WARHEAD1, 2);
        setStock(game, WeaponId.WARHEAD2, 1);
        game.selectAction(GameState.Action.PREPARED_ATTACK);
        assertTrue(game.configurePreparedShipStrike(1, 0, WeaponId.WARHEAD1));
        assertTrue(game.configurePreparedShipStrike(1, 1, WeaponId.WARHEAD1));
        assertFalse(game.configurePreparedShipStrike(1, 2, WeaponId.WARHEAD1));
        assertTrue(game.configurePreparedShipStrike(1, 2, WeaponId.WARHEAD2));
        assertTrue(game.acceptSelectedAction());

        assertFalse(game.isQueuedCarrierPreparation(0));
        assertEquals(3, game.getQueuedShipStrikeCount(0));
        assertEquals(1, game.getWeaponStock(0, WeaponId.SHIP));
        assertEquals(1, game.getAvailableWeaponStock(0, WeaponId.SHIP));
        assertEquals(2, game.getWeaponStock(0, WeaponId.WARHEAD1));
        assertEquals(1, game.getWeaponStock(0, WeaponId.WARHEAD2));
        assertEquals(0, game.getAvailableWeaponStock(0, WeaponId.WARHEAD1));
        assertEquals(0, game.getAvailableWeaponStock(0, WeaponId.WARHEAD2));
        game.selectAction(GameState.Action.PREPARED_ATTACK);
        assertFalse(game.configurePreparedShipStrike(1, 3, WeaponId.WARHEAD1));
        assertFalse(game.configurePreparedShipStrike(1, 3, WeaponId.WARHEAD2));
        game.cancelSelection();

        game.removeQueuedAction(0);
        assertEquals(WeaponId.SHIP, game.getHuman().getPreparedCarrierName());
        assertEquals(1, game.getAvailableWeaponStock(0, WeaponId.SHIP));
        assertEquals(2, game.getAvailableWeaponStock(0, WeaponId.WARHEAD1));
        assertEquals(1, game.getAvailableWeaponStock(0, WeaponId.WARHEAD2));
        game.selectAction(GameState.Action.PREPARED_ATTACK);
        assertTrue(game.configurePreparedShipStrike(1, 3, WeaponId.WARHEAD1));
        assertTrue(game.configurePreparedShipStrike(1, 4, WeaponId.WARHEAD2));
        assertTrue(game.acceptSelectedAction());
        assertEquals(1, game.getAvailableWeaponStock(0, WeaponId.SHIP));
        assertEquals(1, game.getAvailableWeaponStock(0, WeaponId.WARHEAD1));
        assertEquals(0, game.getAvailableWeaponStock(0, WeaponId.WARHEAD2));
    }

    private static GameState injectedStock(WeaponId carrier, WeaponId payload, int payloadCount) {
        GameState game = new GameState(1, 52L, false);
        setStock(game, carrier, 2);
        setStock(game, payload, payloadCount);
        return game;
    }

    private static GameState readyCarrier(WeaponId carrier, WeaponId payload, int payloadCount) {
        GameState game = injectedStock(carrier, payload, payloadCount);
        queuePreparation(game, carrier);
        game.selectAction(GameState.Action.RESOURCES);
        assertTrue(game.acceptSelectedAction());
        game.confirmTurn();
        assertEquals(carrier, game.getHuman().getPreparedCarrierName());
        assertEquals(carrier.sourceId(), 1, game.getWeaponStock(0, carrier));
        assertEquals(carrier.sourceId(), payloadCount, game.getAvailableWeaponStock(0, payload));
        return game;
    }

    private static void queuePreparation(GameState game, WeaponId carrier) {
        game.selectAction(GameState.Action.PREPARED_ATTACK);
        assertTrue(carrier.sourceId(), game.configurePreparedCarrier(carrier));
        assertTrue(carrier.sourceId(), game.acceptSelectedAction());
    }

    private static void setStock(GameState game, WeaponId name, int count) {
        GameState.WeaponState weapon = game.getHuman().getWeapons().get(name);
        weapon.active = true;
        weapon.inStock = count;
    }

    private static WeaponId payloadFor(WeaponId carrier) {
        return carrier == WeaponId.SPACE ? WeaponId.SPECIAL_LOAD : WeaponId.WARHEAD1;
    }
}
