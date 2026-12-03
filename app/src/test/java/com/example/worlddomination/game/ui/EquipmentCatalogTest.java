package com.example.worlddomination.game.ui;

import com.example.worlddomination.game.simulation.WeaponCatalog;
import com.example.worlddomination.game.simulation.WeaponId;

import org.junit.Test;

import java.util.List;

import static com.example.worlddomination.game.simulation.WeaponId.*;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertThrows;

public final class EquipmentCatalogTest {
    @Test
    public void stockUsesOriginalIdsOrderAndCounters() {
        assertEquals(28, WeaponId.values().length);
        assertEquals(28, WeaponCatalog.all().size());
        assertStock(0, ROCKET1, "rocket1", ANTI_ROCKET);
        assertStock(1, ROCKET2, "rocket2", ANTI_ROCKET);
        assertStock(2, ROCKET3, "rocket3", ANTI_ROCKET);
        assertStock(3, ROCKET4, "rocket4", ANTI_ROCKET);
        assertStock(4, WARHEAD1, "warhead1", null);
        assertStock(5, WARHEAD2, "warhead2", null);
        assertStock(6, WARHEAD3, "warhead3", null);
        assertStock(7, WARHEAD4, "warhead4", null);
        assertStock(8, BIOLOAD1, "bioload1", null);
        assertStock(9, BIOLOAD2, "bioload2", null);
        assertStock(10, BIOLOAD3, "bioload3", null);
        assertStock(11, BIOLOAD4, "bioload4", null);
        assertStock(12, SOLDIER1, "soldier1", null);
        assertStock(13, SOLDIER2, "soldier2", null);
        assertStock(14, SOLDIER3, "soldier3", null);
        assertStock(15, SOLDIER4, "soldier4", null);
        assertStock(16, SPY1, "spy1", null);
        assertStock(17, SPY2, "spy2", null);
        assertStock(18, SPY3, "spy3", null);
        assertStock(19, SPY4, "spy4", null);
        assertStock(20, PLANE1, "plane1", ANTI_AIR);
        assertStock(21, PLANE2, "plane2", ANTI_AIR);
        assertStock(22, SUB, "sub", null);
        assertStock(23, SHIP, "ship", ANTI_AIR);
        assertStock(24, SPACE, "space", null);
        assertStock(25, SPECIAL_LOAD, "specialLoad", null);
        assertStock(26, ANTI_AIR, "antiAir", null);
        assertStock(27, ANTI_ROCKET, "antiRocket", null);
    }

    @Test
    public void equipmentCardsKeepAuthoredOrderAndRows() {
        assertEquals(8, EquipmentCatalog.groups().size());
        assertEquals(36, EquipmentCatalog.rows().size());

        // The card order places aircraft and special carriers ahead of payloads.
        assertGroup(0, 0, "Rockets", 2, "rockets", 73, 73,
                row("10 meg", ROCKET1), row("25 meg", ROCKET2),
                row("50 meg", ROCKET3), row("95 meg", ROCKET4));
        assertGroup(1, 5, "Aircraft", 2, "aircraft", 42, 42,
                row("Fighter", PLANE1), row("Bomber", PLANE2));
        assertGroup(2, 8, "Special Carriers", 1, "special", 117, 117,
                row("Submarine", SUB), row("Aircraft Carrier", SHIP),
                row("Space Rocket", SPACE), row("Satellite", SPECIAL_LOAD));
        assertGroup(3, 13, "Warheads", 2, "warheads", 69, 69,
                row("10 meg", WARHEAD1), row("25 meg", WARHEAD2),
                row("50 meg", WARHEAD3), row("95 meg", WARHEAD4));
        assertGroup(4, 18, "Bioloads", 2, "bioloads", 79, 69,
                row("10 meg", BIOLOAD1), row("25 meg", BIOLOAD2),
                row("50 meg", BIOLOAD3), row("95 meg", BIOLOAD4));
        assertGroup(5, 23, "Infantry", 2, "infantry", 69, 69,
                row("Soldiers", SOLDIER1), row("Seals", SOLDIER2),
                row("Tanks", SOLDIER3), row("Specials", SOLDIER4));
        assertGroup(6, 28, "Intelligence", 2, "intelligence", 69, 69,
                row("Spy 1", SPY1), row("Spy 2", SPY2),
                row("Spy 3", SPY3), row("Spy 4", SPY4));
        assertGroup(7, 33, "Defense", 2, "defense", 48, 48,
                row("Anti-aircraft", ANTI_AIR), row("Anti-rocket", ANTI_ROCKET));
    }

    @Test
    public void missingLookupAndInvalidSourceIdsAreDistinct() {
        assertNull(WeaponId.fromSourceId(null));
        assertThrows(IllegalArgumentException.class, () -> WeaponId.fromSourceId(""));
        assertThrows(IllegalArgumentException.class, () -> WeaponId.fromSourceId("AntiAir"));
        assertThrows(IllegalArgumentException.class, () -> WeaponId.fromSourceId("not-a-weapon"));
        assertNull(WeaponCatalog.byId(null));
        assertNull(WeaponCatalog.byTechnology("not-a-weapon"));
        assertEquals(-1, EquipmentCatalog.rowIndex(null));
    }

    private static void assertStock(int index, WeaponId id, String sourceId, WeaponId counter) {
        assertEquals(sourceId, id.sourceId());
        assertSame(sourceId, id, WeaponId.fromSourceId(sourceId));
        WeaponCatalog.Definition definition = WeaponCatalog.all().get(index);
        assertSame(sourceId, id, definition.id);
        assertEquals(sourceId, counter, definition.counteredBy);
        assertSame(sourceId, definition, WeaponCatalog.byId(id));
        assertSame(sourceId, definition, WeaponCatalog.byTechnology(sourceId));
    }

    private static void assertGroup(int index, int headingIndex, String title, int columns,
                                    String asset, int sourceHeight, int visibleSourceHeight,
                                    ExpectedRow... items) {
        EquipmentCatalog.Group group = EquipmentCatalog.groups().get(index);
        assertEquals(title, headingIndex, group.headingIndex);
        assertEquals(title, columns, group.columns);
        assertEquals(title, asset, group.cardAsset);
        assertEquals(title, sourceHeight, group.sourceHeight);
        assertEquals(title, visibleSourceHeight, group.visibleSourceHeight);
        assertEquals(title, items.length, group.items.size());

        List<EquipmentCatalog.Row> rows = EquipmentCatalog.rows();
        assertRow(title, null, rows.get(headingIndex));
        for (int item = 0; item < items.length; item++) {
            ExpectedRow expected = items[item];
            int rowIndex = headingIndex + item + 1;
            assertRow(expected.label, expected.weapon, group.items.get(item));
            assertRow(expected.label, expected.weapon, rows.get(rowIndex));
            assertEquals(expected.label, rowIndex, EquipmentCatalog.rowIndex(expected.weapon));
        }
    }

    private static void assertRow(String label, WeaponId weapon, EquipmentCatalog.Row row) {
        assertEquals(label, row.label);
        assertSame(label, weapon, row.weapon);
        assertEquals(label, weapon == null, row.isHeading());
    }

    private static ExpectedRow row(String label, WeaponId weapon) {
        return new ExpectedRow(label, weapon);
    }

    private static final class ExpectedRow {
        final String label;
        final WeaponId weapon;

        ExpectedRow(String label, WeaponId weapon) {
            this.label = label;
            this.weapon = weapon;
        }
    }
}
