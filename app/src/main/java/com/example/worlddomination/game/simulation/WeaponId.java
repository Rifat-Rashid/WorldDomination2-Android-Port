package com.example.worlddomination.game.simulation;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/** Stable identities for the equipment in the original weapon stock. */
public enum WeaponId {
    ROCKET1("rocket1", Family.ROCKET),
    ROCKET2("rocket2", Family.ROCKET),
    ROCKET3("rocket3", Family.ROCKET),
    ROCKET4("rocket4", Family.ROCKET),
    WARHEAD1("warhead1", Family.WARHEAD),
    WARHEAD2("warhead2", Family.WARHEAD),
    WARHEAD3("warhead3", Family.WARHEAD),
    WARHEAD4("warhead4", Family.WARHEAD),
    BIOLOAD1("bioload1", Family.BIOLOAD),
    BIOLOAD2("bioload2", Family.BIOLOAD),
    BIOLOAD3("bioload3", Family.BIOLOAD),
    BIOLOAD4("bioload4", Family.BIOLOAD),
    SOLDIER1("soldier1", Family.SOLDIER),
    SOLDIER2("soldier2", Family.SOLDIER),
    SOLDIER3("soldier3", Family.SOLDIER),
    SOLDIER4("soldier4", Family.SOLDIER),
    SPY1("spy1", Family.SPY),
    SPY2("spy2", Family.SPY),
    SPY3("spy3", Family.SPY),
    SPY4("spy4", Family.SPY),
    PLANE1("plane1", Family.PLANE),
    PLANE2("plane2", Family.PLANE),
    SUB("sub", Family.SUB),
    SHIP("ship", Family.SHIP),
    SPACE("space", Family.SPACE),
    SPECIAL_LOAD("specialLoad", Family.SPECIAL_LOAD),
    ANTI_AIR("antiAir", Family.DEFENSE),
    ANTI_ROCKET("antiRocket", Family.DEFENSE);

    public enum Family { ROCKET, WARHEAD, BIOLOAD, SOLDIER, SPY, PLANE, SUB, SHIP, SPACE, SPECIAL_LOAD, DEFENSE }

    private static final Map<String, WeaponId> BY_SOURCE_ID = new HashMap<>();
    static {
        for (WeaponId id : values()) BY_SOURCE_ID.put(id.sourceId, id);
    }

    private final String sourceId;
    private final String stockLabel;
    private final Family family;

    WeaponId(String sourceId, Family family) {
        this.sourceId = sourceId;
        this.stockLabel = sourceId.toUpperCase(Locale.ROOT);
        this.family = family;
    }

    /** The stable identifier used by the original data and saved matches. */
    public String sourceId() { return sourceId; }

    /** Compact label used by the equipment selectors. */
    public String stockLabel() { return stockLabel; }

    /** Parse a nullable external ID. A misspelling must never silently become an empty slot. */
    public static WeaponId fromSourceId(String sourceId) {
        if (sourceId == null) return null;
        WeaponId id = BY_SOURCE_ID.get(sourceId);
        if (id == null) throw new IllegalArgumentException("Unknown weapon ID: " + sourceId);
        return id;
    }

    /** The save reader supplies a checked error for invalid input. */
    static WeaponId findSavedId(String sourceId) { return BY_SOURCE_ID.get(sourceId); }

    public Family family() { return family; }

    public boolean isCarrier() {
        return isRocket() || isPlane() || this == SUB || this == SHIP || this == SPACE;
    }

    public boolean isRocketLoad() { return isWarhead() || isBioload(); }
    public boolean isCounter() { return family == Family.DEFENSE; }

    public boolean isRocket() { return family == Family.ROCKET; }
    public boolean isWarhead() { return family == Family.WARHEAD; }
    public boolean isBioload() { return family == Family.BIOLOAD; }
    public boolean isSoldier() { return family == Family.SOLDIER; }
    public boolean isSpy() { return family == Family.SPY; }
    public boolean isPlane() { return family == Family.PLANE; }
}
