package com.example.worlddomination.game.simulation;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Technology data recovered from the reference TechTree constructor. */
public final class TechnologyCatalog {
    public static final class Definition {
        public final int id;
        public final WeaponId weaponId;
        public final String name;
        public final int costMillions;
        public final int group;
        public final int level;
        public final int strengthWeight;
        public final WeaponId prerequisite;
        public final String prettyName;

        Definition(int id, WeaponId weaponId, int costMillions, int group, int level,
                   int strengthWeight, WeaponId prerequisite, String prettyName) {
            this.id = id;
            this.weaponId = weaponId;
            this.name = weaponId.sourceId();
            this.costMillions = costMillions;
            this.group = group;
            this.level = level;
            this.strengthWeight = strengthWeight;
            this.prerequisite = prerequisite;
            this.prettyName = prettyName;
        }
    }

    private static final Map<String, Definition> BY_NAME = new LinkedHashMap<>();
    private static final List<Definition> ALL;

    static {
        addLine(1, 1, new int[]{5, 10, 15, 20},
                WeaponId.ROCKET1, WeaponId.ROCKET2, WeaponId.ROCKET3, WeaponId.ROCKET4);
        addLine(5, 2, new int[]{5, 10, 15, 20},
                WeaponId.WARHEAD1, WeaponId.WARHEAD2, WeaponId.WARHEAD3, WeaponId.WARHEAD4);
        addLine(9, 3, new int[]{5, 10, 15, 20},
                WeaponId.BIOLOAD1, WeaponId.BIOLOAD2, WeaponId.BIOLOAD3, WeaponId.BIOLOAD4);
        addLine(13, 4, new int[]{5, 10, 15, 20},
                WeaponId.SOLDIER1, WeaponId.SOLDIER2, WeaponId.SOLDIER3, WeaponId.SOLDIER4);
        addLine(17, 5, new int[]{5, 10, 15, 20},
                WeaponId.SPY1, WeaponId.SPY2, WeaponId.SPY3, WeaponId.SPY4);
        addLine(21, 6, new int[]{5, 10}, WeaponId.PLANE1, WeaponId.PLANE2);
        add(23, WeaponId.SUB, 20, 7, 1, 3, null, "SUBMARINE");
        add(24, WeaponId.SHIP, 40, 7, 2, 5, WeaponId.SUB, "AIRCRAFT CARRIER");
        add(25, WeaponId.SPACE, 50, 7, 3, 8, WeaponId.SHIP, "SPACE ROCKET");
        add(26, WeaponId.ANTI_AIR, 20, 8, 1, 8, null, "ANTI AIR");
        add(27, WeaponId.ANTI_ROCKET, 20, 8, 1, 8, null, "ANTI ROCKET");
        add(28, WeaponId.SPECIAL_LOAD, 50, 7, 4, 8, WeaponId.SPACE, "SATELLITE");
        ALL = Collections.unmodifiableList(new ArrayList<>(BY_NAME.values()));
    }

    private TechnologyCatalog() { }

    private static void addLine(int firstId, int group, int[] costs, WeaponId... weapons) {
        WeaponId previous = null;
        for (int index = 0; index < weapons.length; index++) {
            WeaponId weapon = weapons[index];
            int weight = index == 0 ? 0 : index == 1 ? (weapon.isPlane() ? 4 : 3)
                    : index == 2 ? 5 : 8;
            add(firstId + index, weapon, costs[index], group, index + 1, weight, previous,
                    prettyName(weapon.family(), index + 1));
            previous = weapon;
        }
    }

    private static void add(int id, WeaponId weapon, int cost, int group, int level,
                            int strengthWeight, WeaponId prerequisite, String prettyName) {
        Definition definition = new Definition(id, weapon, cost, group, level, strengthWeight,
                prerequisite, prettyName);
        BY_NAME.put(definition.name, definition);
    }

    private static String prettyName(WeaponId.Family family, int level) {
        switch (family) {
            case ROCKET:
            case WARHEAD:
            case BIOLOAD:
                String[] sizes = {"10 MEG", "25 MEG", "50 MEG", "95 MEG"};
                return family.name() + " (" + sizes[level - 1] + ")";
            case SOLDIER:
                return new String[]{"SOLDIER", "SEALS", "TANK", "SPECIAL"}[level - 1];
            case SPY:
                return "SPY (LEVEL " + level + ")";
            case PLANE:
                return level == 1 ? "FIGHTER" : "BOMBER";
            default:
                throw new IllegalArgumentException("Technology family has no levels: " + family);
        }
    }

    public static List<Definition> all() {
        return ALL;
    }

    public static Definition byName(String name) {
        return BY_NAME.get(name);
    }
}
