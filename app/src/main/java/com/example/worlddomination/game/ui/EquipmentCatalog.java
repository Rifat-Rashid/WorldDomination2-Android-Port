package com.example.worlddomination.game.ui;

import com.example.worlddomination.game.simulation.WeaponId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static com.example.worlddomination.game.simulation.WeaponId.*;

/** Authored equipment card and row order, shared by drawing and touch input. */
public final class EquipmentCatalog {
    public static final class Group {
        public final int headingIndex;
        public final int columns;
        public final List<Row> items;
        public final String cardAsset;
        public final int sourceHeight;
        public final int visibleSourceHeight;

        private Group(int headingIndex, int columns, List<Row> items, String cardAsset,
                      int sourceHeight, int visibleSourceHeight) {
            this.headingIndex = headingIndex;
            this.columns = columns;
            this.items = items;
            this.cardAsset = cardAsset;
            this.sourceHeight = sourceHeight;
            this.visibleSourceHeight = visibleSourceHeight;
        }
    }

    public static final class Row {
        public final String label;
        public final WeaponId weapon;

        private Row(String label, WeaponId weapon) {
            this.label = label;
            this.weapon = weapon;
        }

        public boolean isHeading() {
            return weapon == null;
        }
    }

    public static final Group SPECIAL_CARRIERS;
    private static final List<Group> GROUPS;
    private static final List<Row> ROWS;

    static {
        List<Group> groups = new ArrayList<>();
        List<Row> rows = new ArrayList<>();
        addGroup(groups, rows, "Rockets", 2, "rockets", 73, 73,
                new Row("10 meg", ROCKET1), new Row("25 meg", ROCKET2),
                new Row("50 meg", ROCKET3), new Row("95 meg", ROCKET4));
        addGroup(groups, rows, "Aircraft", 2, "aircraft", 42, 42,
                new Row("Fighter", PLANE1), new Row("Bomber", PLANE2));
        SPECIAL_CARRIERS = addGroup(groups, rows, "Special Carriers", 1, "special", 117, 117,
                new Row("Submarine", SUB), new Row("Aircraft Carrier", SHIP),
                new Row("Space Rocket", SPACE), new Row("Satellite", SPECIAL_LOAD));
        addGroup(groups, rows, "Warheads", 2, "warheads", 69, 69,
                new Row("10 meg", WARHEAD1), new Row("25 meg", WARHEAD2),
                new Row("50 meg", WARHEAD3), new Row("95 meg", WARHEAD4));
        // Flash shape 4536 extends ten transparent rows below its visible rail.
        addGroup(groups, rows, "Bioloads", 2, "bioloads", 79, 69,
                new Row("10 meg", BIOLOAD1), new Row("25 meg", BIOLOAD2),
                new Row("50 meg", BIOLOAD3), new Row("95 meg", BIOLOAD4));
        addGroup(groups, rows, "Infantry", 2, "infantry", 69, 69,
                new Row("Soldiers", SOLDIER1), new Row("Seals", SOLDIER2),
                new Row("Tanks", SOLDIER3), new Row("Specials", SOLDIER4));
        addGroup(groups, rows, "Intelligence", 2, "intelligence", 69, 69,
                new Row("Spy 1", SPY1), new Row("Spy 2", SPY2),
                new Row("Spy 3", SPY3), new Row("Spy 4", SPY4));
        addGroup(groups, rows, "Defense", 2, "defense", 48, 48,
                new Row("Anti-aircraft", ANTI_AIR), new Row("Anti-rocket", ANTI_ROCKET));
        GROUPS = Collections.unmodifiableList(groups);
        ROWS = Collections.unmodifiableList(rows);
    }

    private EquipmentCatalog() {}

    private static Group addGroup(List<Group> groups, List<Row> rows,
                                 String title, int columns, String cardAsset, int sourceHeight,
                                 int visibleSourceHeight, Row... items) {
        List<Row> groupItems = Collections.unmodifiableList(Arrays.asList(items));
        Group group = new Group(rows.size(), columns, groupItems, cardAsset, sourceHeight,
                visibleSourceHeight);
        groups.add(group);
        rows.add(new Row(title, null));
        rows.addAll(groupItems);
        return group;
    }

    public static List<Group> groups() { return GROUPS; }

    public static List<Row> rows() { return ROWS; }

    public static int rowIndex(WeaponId weapon) {
        if (weapon == null) return -1;
        for (int index = 0; index < ROWS.size(); index++) {
            if (ROWS.get(index).weapon == weapon) return index;
        }
        return -1;
    }
}
