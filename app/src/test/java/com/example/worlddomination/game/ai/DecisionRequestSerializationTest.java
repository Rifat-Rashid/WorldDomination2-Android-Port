package com.example.worlddomination.game.ai;

import com.example.worlddomination.game.simulation.GameState;
import com.example.worlddomination.game.simulation.WeaponId;

import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class DecisionRequestSerializationTest {
    @Test public void actorIndexedAuditHasStringKeys() {
        Map<Integer, String> selections = new LinkedHashMap<>();
        selections.put(2, "P07");
        selections.put(4, "P01");
        assertEquals("{\"stochastic_selected\":{\"2\":\"P07\",\"4\":\"P01\"}}",
                DecisionRequest.json(DecisionRequest.fields("stochastic_selected", selections)));
    }

    @Test public void typedEquipmentPreservesBothWireVersions() throws Exception {
        GameState game = new GameState(1, 19L);
        GameState.PlayerState human = game.getHuman();
        Field prepared = GameState.PlayerState.class.getDeclaredField("preparedCarrierName");
        prepared.setAccessible(true);
        prepared.set(game.getPlayerState(1), WeaponId.SHIP);

        human.getWeapons().get(WeaponId.WARHEAD1).inStock = 2;
        human.getWeapons().get(WeaponId.SOLDIER1).inStock = 2;
        GameState.WeaponState unavailable = human.getWeapons().get(WeaponId.BIOLOAD1);
        unavailable.inStock = 1;
        unavailable.bioloaded = true;

        // Captured from the string-based planner. This includes stock, rival preparation,
        // contamination, defense, and both single-payload and multi-strike plan records.
        prepared.set(human, WeaponId.ROCKET1);
        assertRequestHash(game, 1, "401a63260cb912c7ba48be506cb725e60e3e87f063e2b193315c4147c133222b");
        assertRequestHash(game, 2, "d7371f2efd97e793fd0b056a0c437ac9f6963606ba36bdbbd44c7cf7ec856eb2");
        prepared.set(human, WeaponId.SHIP);
        assertRequestHash(game, 1, "35c0b1ae927d77607ecdf16d8ca32582a4d765eaee956dbd4c1d2d1c20252eae");
        assertRequestHash(game, 2, "a554bad2ceb97897c1476767abad1c6711f0d5d82ab0755059b10b1dcefb1c1f");
    }

    private static void assertRequestHash(GameState game, int version, String expected) throws Exception {
        String request = DecisionRequest.capture(game, 0, "Wire regression", version).user;
        byte[] digest = MessageDigest.getInstance("SHA-256")
                .digest(request.getBytes(StandardCharsets.UTF_8));
        StringBuilder hex = new StringBuilder(digest.length * 2);
        for (byte item : digest) hex.append(String.format(Locale.ROOT, "%02x", item & 0xff));
        assertEquals(request, expected, hex.toString());
    }
}
