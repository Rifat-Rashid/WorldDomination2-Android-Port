package com.example.worlddomination.game.rendering;

import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;
import com.example.worlddomination.game.simulation.GameState;
import com.example.worlddomination.game.simulation.WeaponId;
import com.example.worlddomination.game.simulation.ReferenceRandom;
import com.example.worlddomination.game.ui.BattlefieldCityLayout;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Source-authored routes used by the Flash battle unit presenter. */
public final class FlashBattleRoutes {
    public static final class Point {
        public final float x;
        public final float y;

        public Point(float x, float y) {
            this.x = x;
            this.y = y;
        }
    }

    public static final class SoldierPath {
        public final Point[] waypoints;
        public final int fireOffsetX;
        public final int fireOffsetY;

        private SoldierPath(Point[] waypoints, int fireOffsetX, int fireOffsetY) {
            this.waypoints = waypoints;
            this.fireOffsetX = fireOffsetX;
            this.fireOffsetY = fireOffsetY;
        }
    }

    public static final class SoldierOneAttack {
        public final int attackerPlayerId;
        public final int targetPlayerId;
        public final Point boatStart;
        public final Point[] boatWaypoints;
        public final int[] boatIslandIds;
        public final SoldierPath[] soldiers;

        private SoldierOneAttack(int attackerPlayerId, int targetPlayerId,
                                 Point boatStart, Point[] boatWaypoints,
                                 int[] boatIslandIds, SoldierPath[] soldiers) {
            this.attackerPlayerId = attackerPlayerId;
            this.targetPlayerId = targetPlayerId;
            this.boatStart = boatStart;
            this.boatWaypoints = boatWaypoints;
            this.boatIslandIds = boatIslandIds;
            this.soldiers = soldiers;
        }
    }

    /** Source route data for the Apache insertion and its three marines. */
    public static final class ApacheMarineAttack {
        public final int attackerPlayerId;
        public final int targetPlayerId;
        public final int actionBuildingSlot;
        public final Point actionBuilding;
        public final Point apacheStart;
        public final Point unloadPoint;
        public final SoldierPath[] marines;

        private ApacheMarineAttack(int attackerPlayerId, int targetPlayerId,
                                   int actionBuildingSlot, Point actionBuilding,
                                   Point apacheStart, Point unloadPoint,
                                   SoldierPath[] marines) {
            this.attackerPlayerId = attackerPlayerId;
            this.targetPlayerId = targetPlayerId;
            this.actionBuildingSlot = actionBuildingSlot;
            this.actionBuilding = actionBuilding;
            this.apacheStart = apacheStart;
            this.unloadPoint = unloadPoint;
            this.marines = marines;
        }
    }

    /** Source route for the special-unit suicide bomber. */
    public static final class SuicideBomberAttack {
        public final int attackerPlayerId;
        public final int targetPlayerId;
        public final int targetCityIndex;
        public final int actionBuildingSlot;
        public final Point actionBuilding;
        public final Point initialPosition;
        public final Point disappearPosition;
        public final Point spawn;
        public final Point[] waypoints;

        private SuicideBomberAttack(int attackerPlayerId, int targetPlayerId,
                                    int targetCityIndex, int actionBuildingSlot,
                                    Point actionBuilding, Point initialPosition,
                                    Point disappearPosition, Point spawn, Point[] waypoints) {
            this.attackerPlayerId = attackerPlayerId;
            this.targetPlayerId = targetPlayerId;
            this.targetCityIndex = targetCityIndex;
            this.actionBuildingSlot = actionBuildingSlot;
            this.actionBuilding = actionBuilding;
            this.initialPosition = initialPosition;
            this.disappearPosition = disappearPosition;
            this.spawn = spawn;
            this.waypoints = waypoints;
        }
    }

    /** Source route for a Chinook insertion followed by tank base and turret playback. */
    public static final class ChinookTankAttack {
        public final int attackerPlayerId;
        public final int targetPlayerId;
        public final int targetCityIndex;
        public final int actionBuildingSlot;
        public final Point actionBuilding;
        public final Point chinookStart;
        public final Point chinookDrop;
        public final Point tankStart;
        public final Point turretStart;
        public final Point tankFirePoint;
        public final Point turretAimPoint;
        public final Point[] tankWaypoints;
        public final String turretLinkage;

        private ChinookTankAttack(int attackerPlayerId, int targetPlayerId,
                                  int targetCityIndex, int actionBuildingSlot,
                                  Point actionBuilding, Point chinookStart,
                                  Point chinookDrop, Point tankStart, Point turretStart,
                                  Point tankFirePoint, Point turretAimPoint,
                                  Point[] tankWaypoints,
                                  String turretLinkage) {
            this.attackerPlayerId = attackerPlayerId;
            this.targetPlayerId = targetPlayerId;
            this.targetCityIndex = targetCityIndex;
            this.actionBuildingSlot = actionBuildingSlot;
            this.actionBuilding = actionBuilding;
            this.chinookStart = chinookStart;
            this.chinookDrop = chinookDrop;
            this.tankStart = tankStart;
            this.turretStart = turretStart;
            this.tankFirePoint = tankFirePoint;
            this.turretAimPoint = turretAimPoint;
            this.tankWaypoints = tankWaypoints;
            this.turretLinkage = turretLinkage;
        }
    }

    /** Source route for a silo launched rocket strike. */
    public static final class RocketStrike {
        /** Nation that launches the rocket. */
        public final int attackerPlayerId;
        /** Nation whose city is targeted. */
        public final int targetPlayerId;
        /** Zero based target city index. */
        public final int targetCityIndex;
        /** One of the attacker's two source silo placements. */
        public final int actionBuildingSlot;
        /** Whether the source counter system intercepted this rocket. */
        public final boolean intercepted;
        /** Flash stage coordinate of the silo or submarine that launches this rocket. */
        public final Point silo;
        /** True when the source attached a half-height rocket movie clip to a submarine. */
        public final boolean submarineLaunch;
        /** Flash stage coordinate where the rocket begins. */
        public final Point launch;
        /** Flash stage coordinate of the selected city. */
        public final Point target;
        /** Source final waypoint used by the city or self explosion action. */
        public final Point explosion;
        /** Horizontal center of the Flash ellipse. */
        public final float ellipseCenterX;
        /** Vertical center of the Flash ellipse. */
        public final float ellipseCenterY;
        /** Horizontal radius of the Flash ellipse. */
        public final float ellipseRadiusX;
        /** Vertical radius of the Flash ellipse. */
        public final float ellipseRadiusY;
        /** Initial Flash ellipse angle in degrees. */
        public final float startAngle;
        /** Flash source multiplier used to choose the half ellipse direction. */
        public final float directionMultiplier;
        /** Flash target angle at which the rocket switches to its drop action. */
        public final float targetAngle;

        private RocketStrike(int attackerPlayerId, int targetPlayerId, int targetCityIndex,
                             int actionBuildingSlot, boolean intercepted, Point silo,
                             boolean submarineLaunch,
                             Point launch, Point target, Point explosion,
                             float ellipseCenterX, float ellipseCenterY,
                             float ellipseRadiusX, float ellipseRadiusY,
                             float startAngle, float directionMultiplier, float targetAngle) {
            this.attackerPlayerId = attackerPlayerId;
            this.targetPlayerId = targetPlayerId;
            this.targetCityIndex = targetCityIndex;
            this.actionBuildingSlot = actionBuildingSlot;
            this.intercepted = intercepted;
            this.silo = silo;
            this.submarineLaunch = submarineLaunch;
            this.launch = launch;
            this.target = target;
            this.explosion = explosion;
            this.ellipseCenterX = ellipseCenterX;
            this.ellipseCenterY = ellipseCenterY;
            this.ellipseRadiusX = ellipseRadiusX;
            this.ellipseRadiusY = ellipseRadiusY;
            this.startAngle = startAngle;
            this.directionMultiplier = directionMultiplier;
            this.targetAngle = targetAngle;
        }
    }

    /** Source launch, orbital parking point, and laser target for a space strike. */
    public static final class SatelliteStrike {
        public final int attackerPlayerId;
        public final int targetPlayerId;
        public final int targetCityIndex;
        public final int attackerColor;
        public final String religionCode;
        public final Point launch;
        public final Point orbit;
        public final Point targetCity;

        private SatelliteStrike(int attackerPlayerId, int targetPlayerId,
                                int targetCityIndex, int attackerColor,
                                String religionCode, Point launch, Point orbit,
                                Point targetCity) {
            this.attackerPlayerId = attackerPlayerId;
            this.targetPlayerId = targetPlayerId;
            this.targetCityIndex = targetCityIndex;
            this.attackerColor = attackerColor;
            this.religionCode = religionCode;
            this.launch = launch;
            this.orbit = orbit;
            this.targetCity = targetCity;
        }
    }

    /** Source carrier-launched plane path for one of a ship's three payloads. */
    public static final class CarrierPlaneStrike {
        public final int attackerPlayerId;
        public final int targetPlayerId;
        public final int targetCityIndex;
        public final int planeIndex;
        public final boolean intercepted;
        public final Point start;
        /** Ordered flight waypoints, ending at the source bomb or interception point. */
        public final Point[] waypoints;
        /** Exact city anchor used for the resolved payload explosion. */
        public final Point targetCity;

        private CarrierPlaneStrike(int attackerPlayerId, int targetPlayerId,
                                   int targetCityIndex, int planeIndex,
                                   boolean intercepted, Point start,
                                   Point[] waypoints, Point targetCity) {
            this.attackerPlayerId = attackerPlayerId;
            this.targetPlayerId = targetPlayerId;
            this.targetCityIndex = targetCityIndex;
            this.planeIndex = planeIndex;
            this.intercepted = intercepted;
            this.start = start;
            this.waypoints = waypoints;
            this.targetCity = targetCity;
        }
    }

    /** Source flight geometry for a fighter or bomber launched from an airfield. */
    public static final class StandalonePlaneStrike {
        public final int attackerPlayerId;
        public final int targetPlayerId;
        public final int targetCityIndex;
        public final int actionBuildingSlot;
        public final boolean intercepted;
        public final String linkage;
        public final Point start;
        public final Point liftOff;
        public final Point orbitEntry;
        public final Point orbitCenterOffset;
        public final Point target;
        public final Point bombWaypoint;
        public final int orbitStartAngle;
        public final int orbitDirection;
        public final float orbitRadius;
        public final float orbitRadiusStep;
        public final float orbitAngleStep;
        public final float xAcceleration;
        public final float yAcceleration;

        private StandalonePlaneStrike(int attackerPlayerId, int targetPlayerId,
                                      int targetCityIndex, int actionBuildingSlot,
                                      boolean intercepted, String linkage,
                                      Point start, Point liftOff, Point orbitEntry,
                                      Point orbitCenterOffset, Point target,
                                      Point bombWaypoint, int orbitStartAngle,
                                      int orbitDirection, float orbitRadius,
                                      float orbitRadiusStep, float orbitAngleStep,
                                      float xAcceleration, float yAcceleration) {
            this.attackerPlayerId = attackerPlayerId;
            this.targetPlayerId = targetPlayerId;
            this.targetCityIndex = targetCityIndex;
            this.actionBuildingSlot = actionBuildingSlot;
            this.intercepted = intercepted;
            this.linkage = linkage;
            this.start = start;
            this.liftOff = liftOff;
            this.orbitEntry = orbitEntry;
            this.orbitCenterOffset = orbitCenterOffset;
            this.target = target;
            this.bombWaypoint = bombWaypoint;
            this.orbitStartAngle = orbitStartAngle;
            this.orbitDirection = orbitDirection;
            this.orbitRadius = orbitRadius;
            this.orbitRadiusStep = orbitRadiusStep;
            this.orbitAngleStep = orbitAngleStep;
            this.xAcceleration = xAcceleration;
            this.yAcceleration = yAcceleration;
        }
    }

    private static final int SOLDIER_COUNT = 3;
    private static final int[][][] SOLDIER_WAYPOINTS = {
            {{0}, {1, 2}, {1, 2, 3}, {1, 6}, {0}},
            {{1}, {1}, {2}, {2, 3, 5}, {4}},
            {{0}, {1}, {1, 2}, {1, 2, 3}, {4}},
            {{0}, {2}, {1, 2}, {1, 2, 3, 5}, {4}},
            {{0}, {1}, {2, 3}, {2, 3, 4}, {5}}
    };
    private static final int[][][] TANK_WAYPOINTS = {
            {{0}, {1, 2}, {1, 2, 3}, {1, 6}, {1}},
            {{1}, {1}, {2}, {2, 3, 5}, {4}},
            {{0}, {1}, {1, 2}, {1, 2, 3}, {4}},
            {{0}, {0}, {1, 2}, {1, 2, 3}, {4}},
            {{0}, {1}, {2, 3}, {2, 3, 4}, {5}}
    };
    private static final String[][] TANK_END_POSITIONS = {
            {"RT", "B", "L", "B", "LT"},
            {"T", "LT", "LT", "LB", "LB"},
            {"B", "RT", "RT", "LT", "T"},
            {"L", "LB", "LB", "R", "R"},
            {"T", "L", "B", "B", "L"}
    };
    private static final String[][] SOLDIER_END_POSITIONS = {
            {"RT", "B", "L", "B", "L"},
            {"T", "LT", "LT", "LB", "LB"},
            {"B", "RT", "RT", "LT", "T"},
            {"L", "L", "LB", "R", "R"},
            {"T", "R", "B", "B", "L"}
    };
    private static final float[][][] FIRE_OFFSETS = {
            {{-55, -5}, {-40, 40}, {-10, 20}}, // LB
            {{-55, -5}, {-40, -20}, {-20, -40}}, // LT
            {{35, -5}, {30, -20}, {-20, -40}}, // RT
            {{55, -5}, {40, 15}, {40, -15}}, // R
            {{-55, -5}, {0, 25}, {35, -5}}, // B
            {{-60, -5}, {-55, 15}, {-55, -15}}, // L
            {{-55, -20}, {-40, -30}, {25, -20}} // T
    };
    private static final String[] FIRE_POSITION_NAMES = {"LB", "LT", "RT", "R", "B", "L", "T"};
    private static final float[][] LAND_UNIT_POSITIONS = {
            {420, 420}, {160, 201}, {563, 108}, {260, 500}, {562, 511}
    };
    private static final float[][] CHINOOK_STARTS = {
            {420, 310}, {88, 109}, {708, 91}, {105, 510}, {730, 505}
    };
    private static final String[] TANK_FIRE_POSITION_NAMES = {"LB", "LT", "RT", "R", "B", "L", "T"};
    private static final float[][] TANK_FIRE_OFFSETS = {
            {-55, 20}, {-55, -25}, {55, -25}, {55, -5}, {0, 25}, {-55, -5}, {0, -20}
    };
    private static final float[][] SUICIDE_SPAWNS = {
            {420, 420}, {160, 201}, {563, 108}, {260, 500}, {562, 511}
    };
    private static final float[][] BOAT_STARTS = {
            {410, 474, 7}, {179, 252, 11}, {528, 145, 1},
            {311, 525, 7}, {575, 510, 5}
    };
    // battleSrcMC ab{player}_{slot} root-stage coordinates recovered from scene.json.gz.
    private static final float[][] ACTION_BUILDINGS = {
            {386.25f, 352.25f, 432.25f, 296.75f},
            {85.75f, 146.75f, 130.75f, 91.75f},
            {668.75f, 86.75f, 723.75f, 146.25f},
            {156.75f, 566.25f, 102.25f, 506.75f},
            {667.75f, 556.75f, 722.75f, 496.75f}
    };
    // battleMC carrier{player} placements recovered from the source scene timeline.
    private static final float[][] CARRIER_POSITIONS = {
            {430.5f, 94.75f}, {325.95f, 94f}, {709.3f, 314.85f},
            {65.5f, 328.55f}, {112f, 360.25f}
    };
    // battleSrcMC sub_{player}_2 placements recovered from scene.json.gz.
    private static final float[][] SUBMARINE_POSITIONS = {
            {402f, 128f}, {79.4f, 289.3f}, {351.4f, 103.55f},
            {343.45f, 478f}, {546f, 382f}
    };
    // Sub_model.satellite_height_arr and satellite_pos_arr from the Flash source.
    private static final float[] SATELLITE_LAUNCH_HEIGHTS = {158f, 18f, 18f, 269f, 169f};
    private static final float[][] SATELLITE_ORBIT_POSITIONS = {
            {368f, 75f}, {268f, 104f}, {466f, 111f}, {121f, 321f}, {667f, 291f}
    };
    // Battle.createToSpawnUnitsArr's aircraft orbit center, entry offset, and turn direction.
    private static final float[][] PLANE_ORBIT_CENTERS = {
            {273f, 298f}, {175f, 75f}, {619f, 100f}, {230f, 500f}, {570f, 500f}
    };
    private static final int[] PLANE_ORBIT_START_ANGLES = {180, 0, 180, 0, 180};
    private static final int[] PLANE_ORBIT_DIRECTIONS = {-1, -1, 1, 1, -1};
    private static final float[] PLANE_ORBIT_FLY_TO_X = {-100f, 100f, -100f, 100f, -100f};
    private static final float[] PLANE_ORBIT_CENTER_OFFSET_X = {100f, -100f, 100f, -100f, 100f};
    private static final float[] PLANE_X_ACCELERATIONS = {2f, 2f, 0.5f, 1f, 2f};
    private static final float[] PLANE_Y_ACCELERATIONS = {1f, 1f, 2f, 1f, 1f};
    private static final float[] PLANE_LIFTOFF_X = {327f, 230f, 570f, 200f, 620f};
    private static final float[] PLANE_LIFTOFF_Y = {246f, 230f, 220f, 430f, 450f};
    // Sub_model.ship_plane_start_arr offsets, in the source payload attack order.
    private static final float[][] SHIP_PLANE_START_OFFSETS = {
            {28f, -26f}, {-9f, -3f}, {-38f, 11f}
    };
    private static final float[][] BOAT_WAYPOINTS = {
            {380, 156}, {474, 192}, {578, 240}, {655, 307}, {582, 455},
            {493, 498}, {400, 530}, {337, 504}, {254, 411}, {200, 360},
            {217, 266}, {240, 250}, {295, 194}
    };

    private FlashBattleRoutes() { }

    public static Map<String, Point> parseAnchors(String json) {
        JsonValue root = new JsonReader().parse(json);
        Map<String, Point> points = new LinkedHashMap<>();
        for (JsonValue entry = root.child; entry != null; entry = entry.next) {
            if (entry.isArray() && entry.size == 2) {
                points.put(entry.name, new Point(entry.getFloat(0), entry.getFloat(1)));
            }
        }
        return Collections.unmodifiableMap(points);
    }

    public static boolean supports(GameState.CombatEvent event) {
        return event != null && event.type == GameState.CombatEventType.DIRECT_ATTACK
                && event.weaponName == WeaponId.SOLDIER1;
    }

    public static boolean supportsApacheMarine(GameState.CombatEvent event) {
        return event != null && event.type == GameState.CombatEventType.DIRECT_ATTACK
                && event.weaponName == WeaponId.SOLDIER2
                && event.actionBuildingSlot >= 1 && event.actionBuildingSlot <= 2;
    }

    public static boolean supportsSuicideBomber(GameState.CombatEvent event) {
        return event != null && event.type == GameState.CombatEventType.DIRECT_ATTACK
                && event.weaponName == WeaponId.SOLDIER4;
    }

    public static boolean supportsChinookTank(GameState.CombatEvent event) {
        return event != null && event.type == GameState.CombatEventType.DIRECT_ATTACK
                && event.weaponName == WeaponId.SOLDIER3
                && event.actionBuildingSlot >= 1 && event.actionBuildingSlot <= 2;
    }

    /** Returns whether the event has the source carrier and silo data for rocket playback. */
    public static boolean supportsRocketStrike(GameState.CombatEvent event) {
        return event != null
                && (event.type == GameState.CombatEventType.STRIKE_IMPACT
                || event.type == GameState.CombatEventType.STRIKE_INTERCEPTED)
                && event.weaponName != null && event.weaponName.isRocket()
                && event.actionBuildingSlot >= 1 && event.actionBuildingSlot <= 2;
    }

    /** Returns whether the source resolved a payload launched by a submarine. */
    public static boolean supportsSubmarineRocketStrike(GameState.CombatEvent event) {
        return event != null && supportsSubmarineRocketStrike(event.type, event.weaponName);
    }

    /** Returns whether a resolved event should use the submarine launch animation. */
    public static boolean supportsSubmarineRocketStrike(GameState.CombatEventType type,
                                                         WeaponId weaponName) {
        return (type == GameState.CombatEventType.STRIKE_IMPACT
                || type == GameState.CombatEventType.STRIKE_INTERCEPTED)
                && weaponName == WeaponId.SUB;
    }

    /** Returns whether the event came from one payload launched by the source ship carrier. */
    public static boolean supportsCarrierPlaneStrike(GameState.CombatEvent event) {
        return event != null
                && (event.type == GameState.CombatEventType.STRIKE_IMPACT
                || event.type == GameState.CombatEventType.STRIKE_INTERCEPTED)
                && event.weaponName == WeaponId.SHIP;
    }

    /** Returns whether a resolved event uses a standalone airfield-launched aircraft. */
    public static boolean supportsStandalonePlaneStrike(GameState.CombatEvent event) {
        return event != null
                && (event.type == GameState.CombatEventType.STRIKE_IMPACT
                || event.type == GameState.CombatEventType.STRIKE_INTERCEPTED)
                && isStandalonePlane(event.weaponName);
    }

    private static boolean isStandalonePlane(WeaponId weaponName) {
        return weaponName != null && weaponName.isPlane();
    }

    /** Recreates Battle.py's airfield launch and player-specific circular flight. */
    public static StandalonePlaneStrike createStandalonePlaneStrike(
            int attackerPlayerId, int targetPlayerId, int targetCityIndex,
            int actionBuildingSlot, WeaponId carrierName, boolean intercepted) {
        validatePlayer(attackerPlayerId);
        validatePlayer(targetPlayerId);
        if (targetCityIndex < 0 || targetCityIndex >= BattlefieldCityLayout.CITIES_PER_PLAYER
                || actionBuildingSlot < 1 || actionBuildingSlot > 2
                || !isStandalonePlane(carrierName)) {
            throw new IllegalArgumentException("Invalid airfield-plane presentation data");
        }

        Point airfield = actionBuildingPosition(attackerPlayerId, actionBuildingSlot);
        Point start = new Point(airfield.x + 10f, airfield.y);
        Point liftOff = new Point(PLANE_LIFTOFF_X[attackerPlayerId],
                PLANE_LIFTOFF_Y[attackerPlayerId]);
        float centerX = PLANE_ORBIT_CENTERS[attackerPlayerId][0];
        float centerY = PLANE_ORBIT_CENTERS[attackerPlayerId][1];
        Point orbitEntry = new Point(centerX + PLANE_ORBIT_FLY_TO_X[attackerPlayerId],
                centerY);
        Point centerOffset = new Point(PLANE_ORBIT_CENTER_OFFSET_X[attackerPlayerId], 0f);
        Point target = new Point(BattlefieldCityLayout.sourceCityX(targetPlayerId,
                targetCityIndex), BattlefieldCityLayout.sourceCityY(targetPlayerId,
                targetCityIndex));
        Point bombWaypoint = intercepted ? target : new Point(target.x, target.y - 100f);
        return new StandalonePlaneStrike(attackerPlayerId, targetPlayerId,
                targetCityIndex, actionBuildingSlot, intercepted,
                carrierName == WeaponId.PLANE1 ? "plane001" : "plane002",
                start, liftOff, orbitEntry, centerOffset, target, bombWaypoint,
                PLANE_ORBIT_START_ANGLES[attackerPlayerId],
                PLANE_ORBIT_DIRECTIONS[attackerPlayerId], 100f, 0.5f, 8f,
                PLANE_X_ACCELERATIONS[attackerPlayerId], PLANE_Y_ACCELERATIONS[attackerPlayerId]);
    }

    /** Returns whether the original Flash resolver launched a satellite unit. */
    public static boolean supportsSatelliteStrike(GameState.CombatEvent event) {
        return event != null && event.type == GameState.CombatEventType.STRIKE_IMPACT
                && event.weaponName == WeaponId.SPACE
                && event.payloadName == WeaponId.SPECIAL_LOAD;
    }

    /** Recreates Battle.createToSpawnUnitsArr's satellite route and city laser target. */
    public static SatelliteStrike createSatelliteStrike(int attackerPlayerId,
                                                         int targetPlayerId,
                                                         int targetCityIndex,
                                                         int attackerColor,
                                                         String religionCode) {
        validatePlayer(attackerPlayerId);
        validatePlayer(targetPlayerId);
        if (targetCityIndex < 0 || targetCityIndex >= BattlefieldCityLayout.CITIES_PER_PLAYER
                || attackerColor < 1 || attackerColor > 5
                || !isSatelliteReligion(religionCode)) {
            throw new IllegalArgumentException("Invalid satellite presentation data");
        }

        float[] orbitPosition = SATELLITE_ORBIT_POSITIONS[attackerPlayerId];
        Point launch = new Point(-120f, SATELLITE_LAUNCH_HEIGHTS[attackerPlayerId]);
        Point orbit = new Point(orbitPosition[0], orbitPosition[1]);
        Point targetCity = new Point(BattlefieldCityLayout.sourceCityX(targetPlayerId,
                targetCityIndex), BattlefieldCityLayout.sourceCityY(targetPlayerId,
                targetCityIndex));
        return new SatelliteStrike(attackerPlayerId, targetPlayerId, targetCityIndex,
                attackerColor, religionCode, launch, orbit, targetCity);
    }

    private static boolean isSatelliteReligion(String religionCode) {
        return "mus".equals(religionCode) || "jew".equals(religionCode)
                || "com".equals(religionCode) || "chr".equals(religionCode)
                || "bhu".equals(religionCode);
    }

    /** Uses the offset assigned inside this source ship record, including intercepted payloads. */
    public static CarrierPlaneStrike createCarrierPlaneStrike(GameState.CombatEvent event) {
        if (!supportsCarrierPlaneStrike(event)) {
            throw new IllegalArgumentException("Expected a resolved ship payload event");
        }
        return createCarrierPlaneStrike(event.attackerPlayerId, event.defenderPlayerId,
                event.cityIndex, event.shipPayloadIndex,
                event.type == GameState.CombatEventType.STRIKE_INTERCEPTED);
    }

    /** Recreates Battle.createToSpawnUnitsArr's carrier, launch offsets, and source waypoints. */
    public static CarrierPlaneStrike createCarrierPlaneStrike(int attackerPlayerId,
                                                               int targetPlayerId,
                                                               int targetCityIndex,
                                                               int planeIndex,
                                                               boolean intercepted) {
        validatePlayer(attackerPlayerId);
        validatePlayer(targetPlayerId);
        if (targetCityIndex < 0 || targetCityIndex >= BattlefieldCityLayout.CITIES_PER_PLAYER
                || planeIndex < 0 || planeIndex >= SHIP_PLANE_START_OFFSETS.length) {
            throw new IllegalArgumentException("Invalid carrier-plane presentation data");
        }

        float[] carrier = CARRIER_POSITIONS[attackerPlayerId];
        float[] offset = SHIP_PLANE_START_OFFSETS[planeIndex];
        Point start = new Point(carrier[0] + offset[0], carrier[1] + offset[1]);
        Point departure = new Point(carrier[0] - 112f, carrier[1] + 54f);
        Point city = new Point(BattlefieldCityLayout.sourceCityX(targetPlayerId,
                targetCityIndex), BattlefieldCityLayout.sourceCityY(targetPlayerId,
                targetCityIndex));

        List<Point> waypoints = new ArrayList<>();
        waypoints.add(departure);
        float verticalDifference = Math.abs(departure.y - city.y);
        if (verticalDifference <= 200f && city.x > departure.x) {
            float detourY = city.y + (departure.y < city.y ? 150f : -150f);
            waypoints.add(new Point(departure.x, detourY));
        }
        // Unit.ship_plane_bomb and Unit.explode both resolve at cityY - 100.
        waypoints.add(new Point(city.x, city.y - 100f));
        return new CarrierPlaneStrike(attackerPlayerId, targetPlayerId, targetCityIndex,
                planeIndex, intercepted, start, waypoints.toArray(new Point[0]), city);
    }

    /** Recreates Battle.createToSpawnUnitsArr's source silo, arc, and impact coordinates. */
    public static RocketStrike createRocketStrike(int attackerPlayerId, int targetPlayerId,
                                                   int targetCityIndex,
                                                   int actionBuildingSlot,
                                                   boolean intercepted) {
        validatePlayer(attackerPlayerId);
        validatePlayer(targetPlayerId);
        if (targetCityIndex < 0 || targetCityIndex >= BattlefieldCityLayout.CITIES_PER_PLAYER
                || actionBuildingSlot < 1 || actionBuildingSlot > 2) {
            throw new IllegalArgumentException("Invalid rocket presentation data");
        }

        Point silo = actionBuildingPosition(attackerPlayerId, actionBuildingSlot);
        float preStartY = silo.y + 25f;
        float startX = silo.x + 10f;
        float startY = preStartY - 21f;
        Point target = new Point(BattlefieldCityLayout.sourceCityX(targetPlayerId,
                targetCityIndex), BattlefieldCityLayout.sourceCityY(targetPlayerId,
                targetCityIndex));
        float ellipseCenterX = Math.min(startX, target.x)
                + Math.abs(startX - target.x) / 2f;
        float ellipseCenterY = Math.min(target.y, preStartY - 42f) - 40f;
        float startAngle = startX > target.x ? 0f : 180f;
        float directionMultiplier = startX > target.x ? 1f : -1f;
        float targetAngle = startAngle == 0f ? -180f : 360f;
        Point launch = new Point(startX, startY);
        Point explosion = new Point(target.x, intercepted ? target.y - 100f : target.y);
        return new RocketStrike(attackerPlayerId, targetPlayerId, targetCityIndex,
                actionBuildingSlot, intercepted, silo, false, launch, target, explosion,
                ellipseCenterX, ellipseCenterY, Math.abs(startX - target.x) / 2f,
                170f, startAngle, directionMultiplier, targetAngle);
    }

    /** Recreates Battle's submarine placement, source launch offset, and 340px ellipse. */
    public static RocketStrike createSubmarineRocketStrike(int attackerPlayerId,
                                                            int targetPlayerId,
                                                            int targetCityIndex) {
        return createSubmarineRocketStrike(attackerPlayerId, targetPlayerId,
                targetCityIndex, false);
    }

    /** Recreates a submarine route whose rocket is intercepted by the defender. */
    public static RocketStrike createSubmarineRocketStrike(int attackerPlayerId,
                                                            int targetPlayerId,
                                                            int targetCityIndex,
                                                            boolean intercepted) {
        validatePlayer(attackerPlayerId);
        validatePlayer(targetPlayerId);
        if (targetCityIndex < 0 || targetCityIndex >= BattlefieldCityLayout.CITIES_PER_PLAYER) {
            throw new IllegalArgumentException("Invalid submarine rocket presentation data");
        }

        float[] submarinePosition = SUBMARINE_POSITIONS[targetPlayerId];
        Point submarine = new Point(submarinePosition[0], submarinePosition[1]);
        Point launch = new Point(submarine.x + 21f, submarine.y + 55f);
        Point target = new Point(BattlefieldCityLayout.sourceCityX(targetPlayerId,
                targetCityIndex), BattlefieldCityLayout.sourceCityY(targetPlayerId,
                targetCityIndex));
        float ellipseCenterX = Math.min(launch.x, target.x)
                + Math.abs(launch.x - target.x) / 2f;
        float ellipseCenterY = Math.min(target.y, launch.y) - 40f;
        boolean launchesFromRight = launch.x > target.x;
        float startAngle = launchesFromRight ? 0f : 180f;
        float directionMultiplier = launchesFromRight ? 1f : -1f;
        float targetAngle = launchesFromRight ? -180f : 360f;
        return new RocketStrike(attackerPlayerId, targetPlayerId, targetCityIndex,
                0, intercepted, submarine, true, launch, target,
                new Point(target.x, intercepted ? target.y - 100f : target.y),
                ellipseCenterX, ellipseCenterY, Math.abs(launch.x - target.x) / 2f,
                170f, startAngle, directionMultiplier, targetAngle);
    }

    /** Builds the source soldier3 Chinook, tank path, and color-specific turret linkage. */
    public static ChinookTankAttack createSoldierThreeAttack(
            int attackerPlayerId, int targetPlayerId, int targetCityIndex,
            int actionBuildingSlot, String attackerColorName,
            Map<String, Point> anchors) {
        validatePlayer(attackerPlayerId);
        validatePlayer(targetPlayerId);
        if (targetCityIndex < 0 || targetCityIndex >= BattlefieldCityLayout.CITIES_PER_PLAYER
                || actionBuildingSlot < 1 || actionBuildingSlot > 2 || anchors == null
                || !isSupportedTankColor(attackerColorName)) {
            throw new IllegalArgumentException("Invalid soldier3 presentation data");
        }

        Point actionBuilding = actionBuildingPosition(attackerPlayerId, actionBuildingSlot);
        // The source stores heliStart at (_x - 15, _y + 25), then applies (+15, -100).
        Point chinookStart = new Point(actionBuilding.x, actionBuilding.y - 75f);
        Point chinookDrop = new Point(LAND_UNIT_POSITIONS[targetPlayerId][0],
                LAND_UNIT_POSITIONS[targetPlayerId][1] - 40f);

        List<Point> tankPath = new ArrayList<>();
        int[] sourceWaypoints = TANK_WAYPOINTS[targetPlayerId][targetCityIndex];
        if (sourceWaypoints[0] != 0) {
            for (int waypoint : sourceWaypoints) {
                Point anchor = anchors.get("twp" + targetPlayerId + "_" + waypoint);
                if (anchor == null) {
                    throw new IllegalArgumentException("Missing source tank waypoint twp"
                            + targetPlayerId + "_" + waypoint);
                }
                tankPath.add(anchor);
            }
        }

        Point fireOffset = tankFireOffset(TANK_END_POSITIONS[targetPlayerId][targetCityIndex]);
        Point city = new Point(BattlefieldCityLayout.sourceCityX(targetPlayerId, targetCityIndex),
                BattlefieldCityLayout.sourceCityY(targetPlayerId, targetCityIndex));
        Point tankFirePoint = new Point(city.x + fireOffset.x, city.y + fireOffset.y);
        tankPath.add(tankFirePoint);

        float[] start = CHINOOK_STARTS[attackerPlayerId];
        Point tankStart = new Point(start[0] - 210f, start[1] - 210f);
        Point turretStart = new Point(start[0] - 40f, start[1] - 40f);
        return new ChinookTankAttack(attackerPlayerId, targetPlayerId, targetCityIndex,
                actionBuildingSlot, actionBuilding, chinookStart, chinookDrop,
                tankStart, turretStart, tankFirePoint, city,
                tankPath.toArray(new Point[0]),
                "tankTop_" + attackerColorName);
    }

    /** Source Battle.createToSpawnUnitsArr consumes one unused turret target draw. */
    public static ChinookTankAttack createSoldierThreeAttack(
            int attackerPlayerId, int targetPlayerId, int targetCityIndex,
            int actionBuildingSlot, String attackerColorName,
            Map<String, Point> anchors, ReferenceRandom presentationRandom) {
        if (presentationRandom == null) {
            throw new IllegalArgumentException("Missing soldier3 presentation random");
        }
        ChinookTankAttack route = createSoldierThreeAttack(attackerPlayerId,
                targetPlayerId, targetCityIndex, actionBuildingSlot,
                attackerColorName, anchors);
        presentationRandom.nextInt(3);
        return route;
    }

    /** Builds the source tank-waypoint path used by the soldier4 suicide unit. */
    public static SuicideBomberAttack createSuicideBomberAttack(
            int attackerPlayerId, int targetPlayerId, int targetCityIndex,
            Map<String, Point> anchors) {
        return createSuicideBomberAttack(attackerPlayerId, targetPlayerId, targetCityIndex,
                1, anchors);
    }

    /** Builds the source unit route, including its launch-building fade-out position. */
    public static SuicideBomberAttack createSuicideBomberAttack(
            int attackerPlayerId, int targetPlayerId, int targetCityIndex,
            int actionBuildingSlot, Map<String, Point> anchors) {
        validatePlayer(attackerPlayerId);
        validatePlayer(targetPlayerId);
        if (targetCityIndex < 0 || targetCityIndex >= BattlefieldCityLayout.CITIES_PER_PLAYER
                || actionBuildingSlot < 1 || actionBuildingSlot > 2 || anchors == null) {
            throw new IllegalArgumentException("Invalid suicide-bomber presentation data");
        }

        List<Point> route = new ArrayList<>();
        int[] sourceWaypoints = TANK_WAYPOINTS[targetPlayerId][targetCityIndex];
        if (sourceWaypoints[0] != 0) {
            for (int waypoint : sourceWaypoints) {
                Point anchor = anchors.get("twp" + targetPlayerId + "_" + waypoint);
                if (anchor == null) {
                    throw new IllegalArgumentException("Missing source tank waypoint twp"
                            + targetPlayerId + "_" + waypoint);
                }
                // Battle.createToSpawnUnitsArr omits anchors whose source x coordinate is zero.
                if (anchor.x != 0f) {
                    route.add(anchor);
                }
            }
        }
        Point city = new Point(BattlefieldCityLayout.sourceCityX(targetPlayerId,
                targetCityIndex), BattlefieldCityLayout.sourceCityY(targetPlayerId,
                targetCityIndex));
        route.add(city);
        Point actionBuilding = actionBuildingPosition(attackerPlayerId, actionBuildingSlot);
        // View.showActionBuildingFromObj stores heliStart at (buildingX - 15, buildingY + 25).
        // The suicide unit starts at heliStart + (25, -50) and fades toward (heliStartX,
        // heliStartY - 70) before it disappears and reappears at the target island.
        Point initialPosition = new Point(actionBuilding.x + 10f, actionBuilding.y - 25f);
        Point disappearPosition = new Point(actionBuilding.x - 15f, actionBuilding.y - 45f);
        return new SuicideBomberAttack(attackerPlayerId, targetPlayerId, targetCityIndex,
                actionBuildingSlot, actionBuilding, initialPosition, disappearPosition,
                // Battle.as uses tr._b (the defending player), not tr._player.
                new Point(SUICIDE_SPAWNS[targetPlayerId][0],
                        SUICIDE_SPAWNS[targetPlayerId][1]), route.toArray(new Point[0]));
    }

    /** Returns the source Flash placement for a nation's first or second action building. */
    public static Point actionBuildingPosition(int playerId, int slot) {
        validatePlayer(playerId);
        if (slot < 1 || slot > 2) {
            throw new IllegalArgumentException("Invalid source action-building slot");
        }
        int offset = (slot - 1) * 2;
        return new Point(ACTION_BUILDINGS[playerId][offset],
                ACTION_BUILDINGS[playerId][offset + 1]);
    }

    /** Builds the source soldier2 Apache route and three marine insertion paths. */
    public static ApacheMarineAttack createSoldierTwoAttack(
            int attackerPlayerId, int targetPlayerId, int targetCityIndex,
            int actionBuildingSlot, Map<String, Point> anchors,
            ReferenceRandom presentationRandom) {
        validatePlayer(attackerPlayerId);
        validatePlayer(targetPlayerId);
        if (targetCityIndex < 0 || targetCityIndex >= BattlefieldCityLayout.CITIES_PER_PLAYER
                || actionBuildingSlot < 1 || actionBuildingSlot > 2
                || anchors == null || presentationRandom == null) {
            throw new IllegalArgumentException("Invalid soldier2 presentation data");
        }

        Point actionBuilding = actionBuildingPosition(attackerPlayerId, actionBuildingSlot);
        // View.showActionBuildingFromObj sets heliStart to (_x - 15, _y + 25),
        // then Unit("apache") adds (+25, -25) when waitForHeliStart releases.
        Point apacheStart = new Point(actionBuilding.x + 10f, actionBuilding.y);
        Point marineBase = new Point(LAND_UNIT_POSITIONS[targetPlayerId][0],
                LAND_UNIT_POSITIONS[targetPlayerId][1]);
        Point unloadPoint = new Point(marineBase.x + 35f, marineBase.y - 10f);

        float cityX = BattlefieldCityLayout.sourceCityX(targetPlayerId, targetCityIndex);
        float cityY = BattlefieldCityLayout.sourceCityY(targetPlayerId, targetCityIndex);
        float[][] offsets = fireOffsets(SOLDIER_END_POSITIONS[targetPlayerId][targetCityIndex]);
        SoldierPath[] marines = new SoldierPath[SOLDIER_COUNT];
        for (int marine = 0; marine < SOLDIER_COUNT; marine++) {
            List<Point> path = new ArrayList<>();
            path.add(marineBase);
            for (int waypoint : SOLDIER_WAYPOINTS[targetPlayerId][targetCityIndex]) {
                if (waypoint == 0) {
                    continue;
                }
                Point anchor = anchors.get("swp" + targetPlayerId + "_" + waypoint);
                if (anchor == null) {
                    throw new IllegalArgumentException("Missing source marine waypoint swp"
                            + targetPlayerId + "_" + waypoint);
                }
                path.add(anchor);
            }
            int offsetX = (int) offsets[marine][0];
            int offsetY = (int) offsets[marine][1];
            path.add(new Point(cityX + offsetX + presentationRandom.nextInt(7) - 3,
                    cityY + offsetY + presentationRandom.nextInt(7) - 3));
            path.add(new Point(cityX, cityY));
            marines[marine] = new SoldierPath(path.toArray(new Point[0]), offsetX, offsetY);
        }

        return new ApacheMarineAttack(attackerPlayerId, targetPlayerId,
                actionBuildingSlot, actionBuilding, apacheStart, unloadPoint, marines);
    }

    /** Builds the source soldier1 boat arrival and three infantry firing routes. */
    public static SoldierOneAttack createSoldierOneAttack(
            int attackerPlayerId, int targetPlayerId, int targetCityIndex,
            Map<String, Point> anchors, ReferenceRandom presentationRandom) {
        validatePlayer(attackerPlayerId);
        validatePlayer(targetPlayerId);
        if (targetCityIndex < 0 || targetCityIndex >= BattlefieldCityLayout.CITIES_PER_PLAYER
                || anchors == null || presentationRandom == null) {
            throw new IllegalArgumentException("Invalid soldier1 presentation data");
        }

        int boatTargetIndex = (int) BOAT_STARTS[targetPlayerId][2];
        int boatIndex = (int) BOAT_STARTS[attackerPlayerId][2];
        List<Point> boatRoute = new ArrayList<>();
        List<Integer> islandIds = new ArrayList<>();
        while (boatIndex != boatTargetIndex) {
            float[] coordinate = BOAT_WAYPOINTS[boatIndex];
            boatRoute.add(new Point(coordinate[0], coordinate[1]));
            islandIds.add(nearestIsland(coordinate[0], coordinate[1]));
            boatIndex = (boatIndex + 1) % BOAT_WAYPOINTS.length;
        }
        float[] targetBoat = BOAT_STARTS[targetPlayerId];
        boatRoute.add(new Point(targetBoat[0], targetBoat[1]));
        islandIds.add(targetPlayerId);

        float cityX = BattlefieldCityLayout.sourceCityX(targetPlayerId, targetCityIndex);
        float cityY = BattlefieldCityLayout.sourceCityY(targetPlayerId, targetCityIndex) - 20f;
        float[][] offsets = fireOffsets(SOLDIER_END_POSITIONS[targetPlayerId][targetCityIndex]);
        SoldierPath[] soldiers = new SoldierPath[SOLDIER_COUNT];
        for (int soldier = 0; soldier < SOLDIER_COUNT; soldier++) {
            List<Point> path = new ArrayList<>();
            path.add(new Point(LAND_UNIT_POSITIONS[targetPlayerId][0],
                    LAND_UNIT_POSITIONS[targetPlayerId][1]));
            for (int waypoint : SOLDIER_WAYPOINTS[targetPlayerId][targetCityIndex]) {
                if (waypoint == 0) {
                    continue;
                }
                Point anchor = anchors.get("swp" + targetPlayerId + "_" + waypoint);
                if (anchor == null) {
                    throw new IllegalArgumentException("Missing source soldier waypoint swp"
                            + targetPlayerId + "_" + waypoint);
                }
                path.add(anchor);
            }
            int offsetX = (int) offsets[soldier][0];
            int offsetY = (int) offsets[soldier][1];
            path.add(new Point(cityX + offsetX + presentationRandom.nextInt(7) - 3,
                    cityY + offsetY + presentationRandom.nextInt(7) - 3));
            path.add(new Point(cityX, cityY));
            soldiers[soldier] = new SoldierPath(path.toArray(new Point[0]), offsetX, offsetY);
        }

        int[] boatIslands = new int[islandIds.size()];
        for (int i = 0; i < boatIslands.length; i++) {
            boatIslands[i] = islandIds.get(i);
        }
        float[] boatStart = BOAT_STARTS[attackerPlayerId];
        return new SoldierOneAttack(attackerPlayerId, targetPlayerId,
                new Point(boatStart[0], boatStart[1]), boatRoute.toArray(new Point[0]),
                boatIslands, soldiers);
    }

    private static float[][] fireOffsets(String position) {
        for (int index = 0; index < FIRE_POSITION_NAMES.length; index++) {
            if (FIRE_POSITION_NAMES[index].equals(position)) {
                return FIRE_OFFSETS[index];
            }
        }
        throw new IllegalStateException("Unknown source soldier fire position " + position);
    }

    private static Point tankFireOffset(String position) {
        for (int index = 0; index < TANK_FIRE_POSITION_NAMES.length; index++) {
            if (TANK_FIRE_POSITION_NAMES[index].equals(position)) {
                return new Point(TANK_FIRE_OFFSETS[index][0], TANK_FIRE_OFFSETS[index][1]);
            }
        }
        throw new IllegalStateException("Unknown source tank fire position " + position);
    }

    private static boolean isSupportedTankColor(String colorName) {
        return "blue".equals(colorName) || "red".equals(colorName)
                || "orange".equals(colorName) || "yellow".equals(colorName)
                || "green".equals(colorName);
    }

    private static int nearestIsland(float x, float y) {
        int nearest = 0;
        float distance = Float.MAX_VALUE;
        for (int player = 0; player < LAND_UNIT_POSITIONS.length; player++) {
            float dx = x - LAND_UNIT_POSITIONS[player][0];
            float dy = y - LAND_UNIT_POSITIONS[player][1];
            float candidate = dx * dx + dy * dy;
            if (candidate < distance) {
                distance = candidate;
                nearest = player;
            }
        }
        return nearest;
    }

    private static void validatePlayer(int playerId) {
        if (playerId < 0 || playerId >= BattlefieldCityLayout.PLAYER_COUNT) {
            throw new IllegalArgumentException("Invalid battle player");
        }
    }
}
