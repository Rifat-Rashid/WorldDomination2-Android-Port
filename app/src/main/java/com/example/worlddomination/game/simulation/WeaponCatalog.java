package com.example.worlddomination.game.simulation;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Weapon stock and production metadata recovered from WeaponStock/WeaponSlot. */
public final class WeaponCatalog {
    public static final class Definition {
        public final WeaponId id;
        public final String technology;
        /** Counter from WeaponStock.as, or null for weapons without a counter. */
        public final WeaponId counteredBy;
        public final int level;
        public final int costMillions;
        public final int productionGroup;
        public final int initialStock;
        public final int maxKillsMillions;

        Definition(WeaponId id, WeaponId counteredBy, int level,
                   int costMillions, int productionGroup, int initialStock,
                   int maxKillsMillions) {
            this.id = id;
            this.technology = id.sourceId();
            this.counteredBy = counteredBy;
            this.level = level;
            this.costMillions = costMillions;
            this.productionGroup = productionGroup;
            this.initialStock = initialStock;
            this.maxKillsMillions = maxKillsMillions;
        }

        /** The original WeaponSlot caption, including names that differ from the technology. */
        String sourceDisplayName() {
            switch (id) {
                case PLANE1: return "FIGHTER JET";
                case SOLDIER2: return "SEAL";
                case SOLDIER4: return "SPECIAL UNIT";
                default: return TechnologyCatalog.byName(technology).prettyName;
            }
        }

        /** Defense entries use a separate caption in the original purchase report. */
        String productionLabel() {
            switch (id) {
                case ANTI_AIR: return "Anti Aircraft";
                case ANTI_ROCKET: return "Anti Rocket";
                default: return sourceDisplayName();
            }
        }
    }

    private static final Map<WeaponId, Definition> BY_ID = new EnumMap<>(WeaponId.class);
    private static final Map<String, Definition> BY_TECHNOLOGY = new HashMap<>();
    private static final List<Definition> ALL;

    static {
        List<Definition> stock = new ArrayList<>();
        stock.add(new Definition(WeaponId.ROCKET1, WeaponId.ANTI_ROCKET, 1, 5, 1, 0, 0));
        stock.add(new Definition(WeaponId.ROCKET2, WeaponId.ANTI_ROCKET, 2, 10, 1, 0, 0));
        stock.add(new Definition(WeaponId.ROCKET3, WeaponId.ANTI_ROCKET, 3, 15, 1, 0, 0));
        stock.add(new Definition(WeaponId.ROCKET4, WeaponId.ANTI_ROCKET, 4, 20, 1, 0, 0));
        stock.add(new Definition(WeaponId.WARHEAD1, null, 1, 5, 2, 0, 15));
        stock.add(new Definition(WeaponId.WARHEAD2, null, 2, 10, 2, 0, 40));
        stock.add(new Definition(WeaponId.WARHEAD3, null, 3, 15, 2, 0, 90));
        stock.add(new Definition(WeaponId.WARHEAD4, null, 4, 20, 2, 0, 150));
        stock.add(new Definition(WeaponId.BIOLOAD1, null, 1, 5, 3, 0, 10));
        stock.add(new Definition(WeaponId.BIOLOAD2, null, 2, 10, 3, 0, 35));
        stock.add(new Definition(WeaponId.BIOLOAD3, null, 3, 15, 3, 0, 60));
        stock.add(new Definition(WeaponId.BIOLOAD4, null, 4, 20, 3, 0, 80));
        stock.add(new Definition(WeaponId.SOLDIER1, null, 1, 5, 4, 0, 4));
        stock.add(new Definition(WeaponId.SOLDIER2, null, 2, 10, 4, 0, 10));
        stock.add(new Definition(WeaponId.SOLDIER3, null, 3, 15, 4, 0, 21));
        stock.add(new Definition(WeaponId.SOLDIER4, null, 4, 20, 4, 0, 35));
        stock.add(new Definition(WeaponId.SPY1, null, 1, 5, 5, 1, 0));
        stock.add(new Definition(WeaponId.SPY2, null, 2, 10, 5, 0, 0));
        stock.add(new Definition(WeaponId.SPY3, null, 3, 15, 5, 0, 0));
        stock.add(new Definition(WeaponId.SPY4, null, 4, 20, 5, 0, 0));
        stock.add(new Definition(WeaponId.PLANE1, WeaponId.ANTI_AIR, 2, 5, 6, 0, 0));
        stock.add(new Definition(WeaponId.PLANE2, WeaponId.ANTI_AIR, 4, 10, 6, 0, 0));
        stock.add(new Definition(WeaponId.SUB, null, 3, 50, 7, 0, 0));
        stock.add(new Definition(WeaponId.SHIP, WeaponId.ANTI_AIR, 3, 65, 7, 0, 0));
        stock.add(new Definition(WeaponId.SPACE, null, 3, 70, 7, 0, 0));
        stock.add(new Definition(WeaponId.SPECIAL_LOAD, null, 4, 80, 7, 0, 200000));
        stock.add(new Definition(WeaponId.ANTI_AIR, null, 1, 15, 8, 2, 0));
        stock.add(new Definition(WeaponId.ANTI_ROCKET, null, 1, 15, 8, 2, 0));
        for (Definition weapon : stock) {
            BY_ID.put(weapon.id, weapon);
            BY_TECHNOLOGY.put(weapon.technology, weapon);
        }
        ALL = Collections.unmodifiableList(stock);
    }

    private WeaponCatalog() { }

    public static List<Definition> all() { return ALL; }
    public static Definition byId(WeaponId id) { return BY_ID.get(id); }
    public static Definition byTechnology(String technology) { return BY_TECHNOLOGY.get(technology); }
}
