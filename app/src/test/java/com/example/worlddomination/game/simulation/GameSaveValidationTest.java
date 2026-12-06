package com.example.worlddomination.game.simulation;

import com.example.worlddomination.game.persistence.GameSaveCodec;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.zip.CRC32;
import org.junit.Test;
import static org.junit.Assert.*;

public final class GameSaveValidationTest {
    @Test public void checksummedCombatHistoryValidatesCountsParticipantsAndCity() throws IOException {
        GameState game = GameSaveCodec.decode(directAttackSave());
        game.selectAction(GameState.Action.RESOURCES);
        assertTrue(game.acceptSelectedAction());
        game.confirmTurn();
        byte[] save = GameSaveCodec.encode(game);
        assertEquals(3, ByteBuffer.wrap(save).getInt(4));
        assertEquals(1, GameSaveCodec.decode(save).getPriorKnownCombat(1).size());

        int participants = save.length - 4 * Integer.BYTES;
        int typeStart = participants - "DIRECT_ATTACK".length();
        int count = typeStart - Short.BYTES - Integer.BYTES;
        assertEquals("DIRECT_ATTACK", new String(save, typeStart, participants - typeStart,
                StandardCharsets.US_ASCII));
        assertEquals(1, ByteBuffer.wrap(save).getInt(count));
        assertInvalidObservationField(save, count, 31);
        assertInvalidObservationField(save, participants, -1);
        assertInvalidObservationField(save, participants + Integer.BYTES, 5);
        assertInvalidObservationField(save, participants + 2 * Integer.BYTES, 5);
        assertInvalidObservationField(save, participants + 3 * Integer.BYTES, -1);
        byte[] truncated = Arrays.copyOf(save, save.length - 1);
        refreshChecksum(truncated);
        assertThrows(IOException.class, () -> GameSaveCodec.decode(truncated));

        // The preceding version ended immediately after the settled selection.
        byte[] legacy = Arrays.copyOf(save, count);
        ByteBuffer.wrap(legacy).putInt(4, 2);
        refreshChecksum(legacy);
        GameState prior = GameSaveCodec.decode(legacy);
        assertEquals(game.getTurn(), prior.getTurn());
        assertTrue(prior.getPriorKnownCombat(1).isEmpty());
        assertArrayEquals(legacy, GameSaveCodec.encode(prior));
    }

    private static void assertInvalidObservationField(byte[] original, int offset, int value) {
        byte[] changed = original.clone();
        ByteBuffer.wrap(changed).putInt(offset, value);
        refreshChecksum(changed);
        assertThrows(IOException.class, () -> GameSaveCodec.decode(changed));
    }

    @Test public void rejectsChecksummedDirectAttackWithoutAnOpponent() throws IOException {
        byte[] save = directAttackSave();
        int address = directAttackAddress(save);
        assertEquals(1, ByteBuffer.wrap(save).getInt(address));
        ByteBuffer.wrap(save).putInt(address, -1);
        refreshChecksum(save);
        assertThrows(IOException.class, () -> GameSaveCodec.decode(save));
    }

    @Test public void rejectsChecksummedDirectAttackWithWrongWeaponType() throws IOException {
        byte[] save = directAttackSave();
        int nameStart = directAttackAddress(save) + 2 * Integer.BYTES + 1 + Short.BYTES;
        assertEquals("soldier1", new String(save, nameStart, 8, StandardCharsets.US_ASCII));
        // A valid catalog key of the same length, so the rest of the record is unaffected.
        byte[] otherWeapon = "warhead1".getBytes(StandardCharsets.US_ASCII);
        System.arraycopy(otherWeapon, 0, save, nameStart, otherWeapon.length);
        refreshChecksum(save);
        assertThrows(IOException.class, () -> GameSaveCodec.decode(save));
    }

    private static byte[] directAttackSave() throws IOException {
        GameState game = new GameState(1, 8L, false);
        game.getHuman().getWeapons().get(WeaponId.SOLDIER1).inStock = 1;
        game.selectAction(GameState.Action.ATTACK);
        assertTrue(game.configureAttack(1, 0, WeaponId.SOLDIER1));
        assertTrue(game.acceptSelectedAction());
        byte[] save = GameSaveCodec.encode(game);
        assertEquals(GameState.Action.ATTACK, GameSaveCodec.decode(save).getQueuedAction(0));
        return save;
    }

    private static int directAttackAddress(byte[] save) {
        byte[] prefix = {0, 6, 'A', 'T', 'T', 'A', 'C', 'K'};
        for (int i = 12; i <= save.length - prefix.length; i++) {
            int count = 0;
            while (count < prefix.length && save[i + count] == prefix[count]) count++;
            if (count == prefix.length) {
                // Empty production, no sliders, empty research, then reserved funds.
                return i + prefix.length + 3 * Integer.BYTES + 1;
            }
        }
        throw new AssertionError("Queued attack record is missing");
    }

    private static void refreshChecksum(byte[] save) {
        CRC32 checksum = new CRC32();
        int headerSize = 3 * Integer.BYTES;
        checksum.update(save, headerSize, save.length - headerSize);
        ByteBuffer.wrap(save).putInt(2 * Integer.BYTES, (int) checksum.getValue());
    }
}
