package com.example.worlddomination.game.ai;

import com.example.worlddomination.game.persistence.GameSaveCodec;
import com.example.worlddomination.game.simulation.GameState;
import com.example.worlddomination.game.simulation.WeaponId;
import org.junit.Test;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.util.List;
import java.util.Random;
import java.util.stream.Collectors;

import static org.junit.Assert.*;

public final class SourceExpiredShipRouteTest {
    @Test public void expiredShipStillDrawsBothAttackRoutesAfterReload() throws Exception {
        GameState game = afterUnusedPreparation(WeaponId.SHIP);
        assertTrue(game.getPlayerState(1).hasExpiredShipPreparation());
        GameState restored = GameSaveCodec.decode(GameSaveCodec.encode(game));
        assertNull(restored.getPreparedCarrierName(1));
        assertTrue(restored.getPlayerState(1).hasExpiredShipPreparation());

        // Source Medium seed 181 turn 50. Each draw selecting route two is
        // followed by a populated city and an unavailable soldier index.
        for (GameState match : List.of(game, restored)) {
            TraceRandom random = new TraceRandom(.655352803316205, .9072831123468128,
                    .9994817286455546, .6756603865365061, .21533106414142622,
                    .16336866398730454);
            List<OpponentAI.Decision> orders = plan(match, random);
            assertEquals(List.of(GameState.Action.RESOURCES, GameState.Action.MASS_MEDIA),
                    actions(orders));
            assertEquals(6, random.draws);
        }
    }

    @Test public void unusedRocketDoesNotForceAnExtraRouteDraw() throws Exception {
        GameState game = afterUnusedPreparation(WeaponId.ROCKET1);
        assertNull(game.getPreparedCarrierName(1));
        assertFalse(game.getPlayerState(1).hasExpiredShipPreparation());
        TraceRandom random = new TraceRandom(.655352803316205, .9072831123468128);
        List<OpponentAI.Decision> orders = plan(game, random);
        assertEquals(List.of(GameState.Action.RESOURCES, GameState.Action.PREPARED_ATTACK),
                actions(orders));
        assertEquals(WeaponId.ROCKET1, orders.get(1).weaponName);
        assertEquals(2, random.draws);
    }

    private static GameState afterUnusedPreparation(WeaponId carrier) throws Exception {
        Constructor<GameState> constructor = GameState.class.getDeclaredConstructor(
                int.class, long.class, boolean.class);
        constructor.setAccessible(true);
        GameState game = constructor.newInstance(1, 181L, false);
        for (int id = 2; id < game.getPlayers().length; id++) {
            game.getPlayerState(id).alive = false;
        }
        GameState.PlayerState nation = game.getPlayerState(1);
        Field preparation = GameState.PlayerState.class.getDeclaredField("preparedCarrierName");
        preparation.setAccessible(true);
        preparation.set(nation, carrier);
        game.selectAction(GameState.Action.SKIP);
        assertTrue(game.acceptSelectedAction());
        game.selectAction(GameState.Action.SKIP);
        assertTrue(game.acceptSelectedAction());
        game.confirmTurn();
        assertNull(game.getPreparedCarrierName(1));
        for (GameState.WeaponState weapon : nation.getWeapons().values()) {
            weapon.inStock = 0;
        }
        nation.getWeapons().get(WeaponId.ROCKET1).active = true;
        nation.getWeapons().get(WeaponId.ROCKET1).inStock = 1;
        nation.getWeapons().get(WeaponId.WARHEAD1).active = true;
        nation.getWeapons().get(WeaponId.WARHEAD1).inStock = 1;
        return game;
    }

    private static List<OpponentAI.Decision> plan(GameState game, TraceRandom random) {
        return OpponentAI.planScoredActions(game, game.getPlayerState(1), random, List.of(
                new OpponentAI.ScoredAction(GameState.Action.RESOURCES, 316),
                new OpponentAI.ScoredAction(GameState.Action.ATTACK, 73),
                new OpponentAI.ScoredAction(GameState.Action.MASS_MEDIA, 52)));
    }

    private static List<GameState.Action> actions(List<OpponentAI.Decision> orders) {
        return orders.stream().map(order -> order.action).collect(Collectors.toList());
    }

    private static final class TraceRandom extends Random {
        private final double[] sequence;
        int draws;

        TraceRandom(double... sequence) {
            this.sequence = sequence;
        }

        @Override public int nextInt(int bound) {
            return (int) (nextDouble() * bound);
        }

        @Override public double nextDouble() {
            assertTrue("Unexpected RNG call " + draws, draws < sequence.length);
            return sequence[draws++];
        }
    }
}
