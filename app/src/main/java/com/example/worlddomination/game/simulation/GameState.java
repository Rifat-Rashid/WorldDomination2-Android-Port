package com.example.worlddomination.game.simulation;

import com.example.worlddomination.game.ai.OpponentAI;

import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/** Platform independent state and deterministic rules for the native game. */
public final class GameState {
    public enum MatchStatus {
        ONGOING,
        VICTORY,
        DEFEAT
    }

    /** Resolved combat outcomes consumed by the native presentation layer. */
    public enum CombatEventType {
        DIRECT_ATTACK,
        STRIKE_IMPACT,
        STRIKE_INTERCEPTED
    }

    /** What the two participants can recall when planning their next turn. */
    public static class CombatObservation {
        public final CombatEventType type;
        public final int attackerPlayerId;
        public final int defenderPlayerId;
        public final int cityIndex;
        public final int casualtiesMillions;

        private CombatObservation(CombatEventType type, int attackerPlayerId, int defenderPlayerId,
                                  int cityIndex, int casualtiesMillions) {
            this.type = type;
            this.attackerPlayerId = attackerPlayerId;
            this.defenderPlayerId = defenderPlayerId;
            this.cityIndex = cityIndex;
            this.casualtiesMillions = casualtiesMillions;
        }
    }

    public static final class CombatEvent extends CombatObservation {
        public final WeaponId weaponName;
        public final WeaponId payloadName;
        /** Source result _bioload, distinct from canonical city cloud visibility. */
        public final boolean bioload;
        public final WeaponId counterWeaponName;
        /** Source action-building slot used to launch a soldier2 Apache attack (1 or 2). */
        public final int actionBuildingSlot;
        /** Source action-building slot used by the defending anti-air turret (1 or 2). */
        public final int counterActionBuildingSlot;
        /** Launch offset within this ship record, in the source's reverse payload iteration. */
        public final int shipPayloadIndex;
        /** One-based source battle record start number; zero means no matching record. */
        public final int battleStartNum;

        private CombatEvent(Builder builder) {
            super(builder.type, builder.attackerPlayerId, builder.defenderPlayerId,
                    builder.cityIndex, builder.casualtiesMillions);
            weaponName = builder.weaponName;
            payloadName = builder.payloadName;
            bioload = builder.bioload;
            counterWeaponName = builder.counterWeaponName;
            actionBuildingSlot = builder.actionBuildingSlot;
            counterActionBuildingSlot = builder.counterActionBuildingSlot;
            shipPayloadIndex = builder.shipPayloadIndex;
            battleStartNum = builder.battleStartNum;
        }

        public static Builder directAttack(int attacker, int defender, int city, WeaponId weapon,
                                           int casualtiesMillions) {
            return new Builder(CombatEventType.DIRECT_ATTACK, attacker, defender, city,
                    weapon, null, casualtiesMillions);
        }

        public static Builder strikeImpact(int attacker, int defender, int city, WeaponId carrier,
                                           WeaponId payload, int casualtiesMillions) {
            return new Builder(CombatEventType.STRIKE_IMPACT, attacker, defender, city,
                    carrier, payload, casualtiesMillions);
        }

        public static Builder interceptedStrike(int attacker, int defender, int city,
                                                WeaponId carrier, WeaponId payload) {
            return new Builder(CombatEventType.STRIKE_INTERCEPTED, attacker, defender, city,
                    carrier, payload, 0);
        }

        public static final class Builder {
            private final CombatEventType type;
            private final int attackerPlayerId;
            private final int defenderPlayerId;
            private final int cityIndex;
            private final WeaponId weaponName;
            private final WeaponId payloadName;
            private final int casualtiesMillions;
            private WeaponId counterWeaponName;
            private int actionBuildingSlot = -1;
            private int counterActionBuildingSlot = -1;
            private int shipPayloadIndex = -1;
            private int battleStartNum;
            private boolean bioload;

            private Builder(CombatEventType type, int attackerPlayerId, int defenderPlayerId,
                            int cityIndex, WeaponId weaponName, WeaponId payloadName,
                            int casualtiesMillions) {
                this.type = type;
                this.attackerPlayerId = attackerPlayerId;
                this.defenderPlayerId = defenderPlayerId;
                this.cityIndex = cityIndex;
                this.weaponName = weaponName;
                this.payloadName = payloadName;
                this.casualtiesMillions = casualtiesMillions;
            }

            public Builder launchSlot(int slot) {
                actionBuildingSlot = slot;
                return this;
            }

            public Builder counter(WeaponId weapon, int slot) {
                counterWeaponName = weapon;
                counterActionBuildingSlot = slot;
                return this;
            }

            public Builder shipPayloadIndex(int index) {
                shipPayloadIndex = index;
                return this;
            }

            public Builder battleStartNum(int startNum) {
                battleStartNum = startNum;
                return this;
            }

            public Builder bioload(boolean active) {
                bioload = active;
                return this;
            }

            public CombatEvent build() {
                return new CombatEvent(this);
            }
        }
    }

    /** Resolved spy operations kept for source-specific result presentation. */
    public static final class SpyMissionEvent {
        public final int attackerPlayerId;
        public final int defenderPlayerId;
        public final int actionBuildingSlot;
        public final String actionBuildingFrame;
        public final String religionCode;

        private SpyMissionEvent(int attackerPlayerId, int defenderPlayerId,
                                int actionBuildingSlot, String actionBuildingFrame,
                                String religionCode) {
            this.attackerPlayerId = attackerPlayerId;
            this.defenderPlayerId = defenderPlayerId;
            this.actionBuildingSlot = actionBuildingSlot;
            this.actionBuildingFrame = actionBuildingFrame;
            this.religionCode = religionCode;
        }
    }

    /** A resolved propaganda transfer retained for source-specific battlefield playback. */
    public static final class PropagandaEvent {
        public final int attackerPlayerId;
        public final int targetPlayerId;
        public final int targetCityIndex;
        public final int transferredMillions;
        /** Zero-based order of this loss in the target city's source propaganda array. */
        public final int targetLossSequenceIndex;

        private PropagandaEvent(int attackerPlayerId, int targetPlayerId,
                                int targetCityIndex, int transferredMillions,
                                int targetLossSequenceIndex) {
            this.attackerPlayerId = attackerPlayerId;
            this.targetPlayerId = targetPlayerId;
            this.targetCityIndex = targetCityIndex;
            this.transferredMillions = transferredMillions;
            this.targetLossSequenceIndex = targetLossSequenceIndex;
        }
    }

    /** Source action-building clip queued for the latest resolved turn. */
    public static final class ActionBuildingEvent {
        public final int playerId;
        public final Action action;
        /** One-based physical slot, or -1 when this row only schedules its source label. */
        public final int slot;
        public final String frameName;
        public final String religionCode;
        public final int sequenceIndex;
        /** One-based source battle record start number, or zero outside the battle script. */
        public final int battleStartNum;
        public boolean hasPhysicalSlot() {
            return slot > 0;
        }

        private ActionBuildingEvent(int playerId, Action action, int slot,
                                    String frameName, String religionCode,
                                    int sequenceIndex) {
            this(playerId, action, slot, frameName, religionCode, sequenceIndex, 0);
        }

        private ActionBuildingEvent(int playerId, Action action, int slot,
                                    String frameName, String religionCode,
                                    int sequenceIndex, int battleStartNum) {
            this.playerId = playerId;
            this.action = action;
            this.slot = slot;
            this.frameName = frameName;
            this.religionCode = religionCode;
            this.sequenceIndex = sequenceIndex;
            this.battleStartNum = battleStartNum;
        }
    }

    /** Immutable source battle-script record, including records without a visual result. */
    public static final class BattlePresentationRecord {
        public final int startNum;
        public final int playerId;
        public final Action action;
        public final WeaponId weaponName;
        public final boolean prepareCarrier;
        public final boolean pendingBuilding;

        private BattlePresentationRecord(int startNum, ActionOrder order,
                                         boolean pendingBuilding) {
            this.startNum = startNum;
            this.playerId = order.playerId;
            this.action = order.action;
            this.weaponName = order.weaponName;
            this.prepareCarrier = order.prepareCarrier;
            this.pendingBuilding = pendingBuilding;
        }
    }

    public enum Action {
        RESOURCES("Resources"),
        PRODUCTION("Production"),
        RESEARCH("Technology"),
        MASS_MEDIA("Mass Media"),
        ATTACK("Direct Attack"),
        PREPARED_ATTACK("Prepared Attack"),
        DEFENSE("Defense"),
        PROPAGANDA("Propaganda"),
        DIPLOMACY("Diplomacy"),
        SKIP("Skip Action");

        public final String label;

        Action(String label) {
            this.label = label;
        }

        /** Skip is selected through an empty action tube, never a navigation row. */
        public static Action[] navigationValues() {
            return new Action[]{RESOURCES, PRODUCTION, RESEARCH, MASS_MEDIA, ATTACK,
                    PREPARED_ATTACK, DEFENSE, PROPAGANDA, DIPLOMACY};
        }

        public boolean isPorted() {
            return this == RESOURCES || this == PRODUCTION || this == RESEARCH
                    || this == MASS_MEDIA || this == ATTACK || this == PROPAGANDA
                    || this == DIPLOMACY || this == PREPARED_ATTACK || this == DEFENSE || this == SKIP;
        }
    }

    /** A diplomacy proposal waiting for the target nation's response. */
    public static final class DiplomacyProposal {
        public final int proposerId;
        public final int optionIndex;

        private DiplomacyProposal(int proposerId, int optionIndex) {
            this.proposerId = proposerId;
            this.optionIndex = optionIndex;
        }
    }

    private static final class AiDiplomacyResponse {
        final PlayerState target;
        final DiplomacyProposal proposal;
        final boolean accepted;

        AiDiplomacyResponse(PlayerState target, DiplomacyProposal proposal,
                            boolean accepted) {
            this.target = target;
            this.proposal = proposal;
            this.accepted = accepted;
        }
    }

    /** One payload/city pair in the original carrier-ship three strike. */
    public static final class ShipStrike {
        public final int targetPlayerId;
        public final int cityIndex;
        public final WeaponId payloadName;

        public ShipStrike(int targetPlayerId, int cityIndex, WeaponId payloadName) {
            this.targetPlayerId = targetPlayerId;
            this.cityIndex = cityIndex;
            this.payloadName = payloadName;
        }
    }

    /** City image values at the source battle's pre-presentation boundary. */
    public static final class BattleCitySnapshot {
        public final int populationMillions;
        public final int artworkFrame;
        public final boolean bioloaded;
        public final boolean bioloadInBattle;
        public final int propagandaGainMillions;
        public final boolean propagandaExcluded;

        private BattleCitySnapshot(int populationMillions, int artworkFrame,
                                   boolean bioloaded, boolean bioloadInBattle,
                                   int propagandaGainMillions, boolean propagandaExcluded) {
            this.populationMillions = populationMillions;
            this.artworkFrame = artworkFrame;
            this.bioloaded = bioloaded;
            this.bioloadInBattle = bioloadInBattle;
            this.propagandaGainMillions = propagandaGainMillions;
            this.propagandaExcluded = propagandaExcluded;
        }
    }

    public static final class PlayerState {
        public final int id;
        public final boolean human;
        private final int leaderId;
        private final String religionCode;
        private final int playerColor;
        private boolean specialPerson;
        private boolean suicidePerson;
        private int primaryEnemyId = -1;
        private int secondaryEnemyId = -1;
        public int populationMillions;
        public int moneyMillions;
        public int turnMoneyMillions;
        private boolean aiTurnMoneyInvalid;
        public int religion;
        public long score;
        public int spyReadiness = 25;
        public boolean alive = true;
        int satellitesUsed;
        // The source field is undefined until combat records an attacker.
        int lastAttackedByPlayerId = -1;
        int lastAttackedByCasualties;
        private final double[] regardToward = new double[5];
        private final int[] ceasefireTurns = new int[5];
        // Source keeps _status true on the update that decrements _turnsLeft
        // to zero, then clears it on the following result update.
        private final boolean[] ceasefireAtZero = new boolean[5];
        private final int[] diplomacyOfferedLastTurn = new int[5];
        private final DiplomacyProposal[] pendingDiplomacy = new DiplomacyProposal[5];
        // The Flash source uses diplomacyPendingArr in append order; accepted
        // demands spend the receiver's turn budget in that same order.
        private final List<DiplomacyProposal> pendingDiplomacyOrder = new ArrayList<>();
        private final List<CityState> cities = new ArrayList<>(5);
        private final List<Action> lastTurnActions = new ArrayList<>(2);
        private final List<String> shortMessages = new ArrayList<>();
        private final List<String> shortMessagesView = Collections.unmodifiableList(shortMessages);
        private final Set<String> inventedTechnologies = new LinkedHashSet<>();
        private final Map<WeaponId, WeaponState> weapons = new LinkedHashMap<>();
        private final Map<WeaponId, Integer> desiredStock = new LinkedHashMap<>();
        private final Set<Action> bioloadedActions = new LinkedHashSet<>();
        private WeaponId preparedCarrierName;
        private int preparedLaunchSlot = -1;
        private boolean expiredShipPreparation;
        private boolean bioloaded;
        private int turnBattleCasualties;
        private int turnBattleKills;
        private int turnResourcesGained;

        private PlayerState(int id, boolean human, int populationMillions,
                            int moneyMillions, int religion, int leaderId,
                            String religionCode, int playerColor) {
            this.id = id;
            this.human = human;
            this.leaderId = leaderId;
            this.religionCode = religionCode;
            this.playerColor = playerColor;
            this.populationMillions = populationMillions;
            this.moneyMillions = moneyMillions;
            this.turnMoneyMillions = moneyMillions;
            this.religion = religion;
        }

        public boolean hasTechnology(String name) {
            return inventedTechnologies.contains(name);
        }

        public boolean hasTechnology(WeaponId weapon) {
            return weapon != null && hasTechnology(weapon.sourceId());
        }

        /** Source TechTree.techLevel: sum the weights of every invented technology. */
        public int getTechnologyLevel() {
            int level = 0;
            for (TechnologyCatalog.Definition technology : TechnologyCatalog.all()) {
                if (hasTechnology(technology.weaponId)) {
                    level += technology.strengthWeight;
                }
            }
            return level;
        }

        /** Mirrors TechTree.allow_special from the reference game's unlock rule. */
        public boolean allowsSpecialTechnologies() {
            int unlockedSpecialTechCount = hasTechnology(WeaponId.PLANE2) ? 1 : 0;
            for (TechnologyCatalog.Definition technology : TechnologyCatalog.all()) {
                if (technology.level == 4 && hasTechnology(technology.weaponId)) {
                    unlockedSpecialTechCount++;
                }
            }
            return unlockedSpecialTechCount >= 4;
        }

        public int getLeaderId() {
            return leaderId;
        }

        public String getReligionCode() {
            return religionCode;
        }

        public int getPlayerColor() {
            return playerColor;
        }

        public boolean isSpecialPerson() {
            return specialPerson;
        }

        public boolean isSuicidePerson() {
            return suicidePerson;
        }

        public int getPrimaryEnemyId() {
            return primaryEnemyId;
        }

        public int getSecondaryEnemyId() {
            return secondaryEnemyId;
        }

        public Set<String> getInventedTechnologies() {
            return Collections.unmodifiableSet(inventedTechnologies);
        }

        /** Source AI strength: technology weight, weapon stock strength and funds. */
        public int getStrength() {
            int technologyWeight = 0;
            for (String technologyName : inventedTechnologies) {
                TechnologyCatalog.Definition technology = TechnologyCatalog.byName(technologyName);
                if (technology != null) {
                    technologyWeight += technology.strengthWeight;
                }
            }
            int weaponStrength = 0;
            for (WeaponState weapon : weapons.values()) {
                // Flash Player.weaponStockStrength iterates WeaponStock.weaponArr;
                // antiAir and antiRocket live in the separate counterArr.
                if (!weapon.definition.id.isCounter()) {
                    weaponStrength += weapon.inStock * weapon.definition.level;
                }
            }
            return technologyWeight + weaponStrength + moneyMillions;
        }

        public Map<WeaponId, WeaponState> getWeapons() {
            return Collections.unmodifiableMap(weapons);
        }

        public List<CityState> getCities() {
            return Collections.unmodifiableList(cities);
        }

        public List<Action> getLastTurnActions() {
            return Collections.unmodifiableList(lastTurnActions);
        }

        public int getWeaponStockByName(WeaponId weaponName) {
            WeaponState weapon = weapons.get(weaponName);
            return weapon == null ? 0 : weapon.inStock;
        }

        public int getSatellitesUsed() {
            return satellitesUsed;
        }

        public int getLastAttackedByPlayerId() {
            return lastAttackedByPlayerId;
        }

        public int getLastAttackedByCasualties() {
            return lastAttackedByCasualties;
        }

        public CityState getCity(int index) {
            return index < 0 || index >= cities.size() ? null : cities.get(index);
        }

        public int getRegardToward(int playerId) {
            return (int) getRegardTowardExact(playerId);
        }

        /** Exact relationship value; combat and third-party reactions can be fractional. */
        public double getRegardTowardExact(int playerId) {
            if (playerId < 0 || playerId >= regardToward.length) {
                throw new IllegalArgumentException("Invalid player index");
            }
            return regardToward[playerId];
        }

        public boolean hasCeasefireWith(int playerId) {
            if (playerId < 0 || playerId >= ceasefireTurns.length) {
                throw new IllegalArgumentException("Invalid player index");
            }
            return ceasefireTurns[playerId] > 0 || ceasefireAtZero[playerId];
        }

        public int getCeasefireTurnsWith(int playerId) {
            if (playerId < 0 || playerId >= ceasefireTurns.length) {
                throw new IllegalArgumentException("Invalid player index");
            }
            return ceasefireTurns[playerId];
        }

        public int getDiplomacyOfferedLastTurn(int playerId) {
            if (playerId < 0 || playerId >= diplomacyOfferedLastTurn.length) {
                throw new IllegalArgumentException("Invalid player index");
            }
            return diplomacyOfferedLastTurn[playerId];
        }

        public int getDesiredStock(WeaponId weaponName) {
            Integer desire = desiredStock.get(weaponName);
            return desire == null ? 0 : desire;
        }

        /**
         * The reference AI's production target sums an empty investment row,
         * making its remaining ActionScript turnMoney NaN for later targets.
         */
        public boolean hasInvalidAiTurnMoney() {
            return aiTurnMoneyInvalid;
        }

        /** Marks the source's remaining AI planning budget as NaN. */
        public void invalidateAiTurnMoney() {
            aiTurnMoneyInvalid = true;
        }

        private void resetAiTurnMoneyValidity() {
            aiTurnMoneyInvalid = false;
        }

        public DiplomacyProposal getPendingDiplomacyFrom(int playerId) {
            if (playerId < 0 || playerId >= pendingDiplomacy.length) {
                throw new IllegalArgumentException("Invalid player index");
            }
            return pendingDiplomacy[playerId];
        }

        /** The source's consumed carrier that is staged for a prepared strike. */
        public WeaponId getPreparedCarrierName() {
            return preparedCarrierName;
        }

        /** Model.getTarget can still see the ship type after an unlaunched preparation expires. */
        public boolean hasExpiredShipPreparation() {
            return expiredShipPreparation;
        }

        public boolean isBioloaded() {
            return bioloaded;
        }

        public boolean isActionBioloaded(Action action) {
            return bioloadedActions.contains(action);
        }

        public Set<Action> getBioloadedActions() {
            return Collections.unmodifiableSet(bioloadedActions);
        }
    }

    public static final class WeaponState {
        public final WeaponCatalog.Definition definition;
        public int inStock;
        public int investmentMillions;
        public boolean active;
        public boolean bioloaded;

        private WeaponState(WeaponCatalog.Definition definition) {
            this.definition = definition;
            this.inStock = definition.initialStock;
        }
    }

    private static final class ActionOrder {
        final int playerId;
        final Action action;
        final Map<String, Integer> productionBudgets;
        // Non-null only for a human action entered through the source slider.
        Map<String, Double> sliderProductionBudgets;
        final List<String> technologies;
        final int reservedMillions;
        final int targetPlayerId;
        final int targetCityIndex;
        final WeaponId weaponName;
        final WeaponId payloadName;
        boolean checkpointEmptyWeapon;
        final boolean prepareCarrier;
        final String spyBuilding;
        final int diplomacyOption;
        final List<ShipStrike> shipStrikes;
        int humanActionSlot = -1;
        int actionBuildingSlot = -1;
        String actionBuildingFrameName;
        boolean actionBuildingResolved;
        int battleStartNum;
        // Presenter settles these after elimination, only if the human survives.
        int battleRegardLoss;
        boolean hasBattleRegardResult;

        ActionOrder(int playerId, Action action,
                    Map<String, Integer> productionBudgets, List<String> technologies,
                    int reservedMillions, int targetPlayerId,
                    int targetCityIndex, WeaponId weaponName, WeaponId payloadName,
                    boolean prepareCarrier, String spyBuilding, int diplomacyOption) {
            this(playerId, action, productionBudgets, technologies, reservedMillions,
                    targetPlayerId, targetCityIndex, weaponName, payloadName, prepareCarrier,
                    spyBuilding, diplomacyOption, Collections.<ShipStrike>emptyList());
        }

        ActionOrder(int playerId, Action action,
                    Map<String, Integer> productionBudgets, List<String> technologies,
                    int reservedMillions, int targetPlayerId,
                    int targetCityIndex, WeaponId weaponName, WeaponId payloadName,
                    boolean prepareCarrier, String spyBuilding, int diplomacyOption,
                    List<ShipStrike> shipStrikes) {
            this.playerId = playerId;
            this.action = action;
            this.productionBudgets = productionBudgets;
            this.technologies = technologies;
            this.reservedMillions = reservedMillions;
            this.targetPlayerId = targetPlayerId;
            this.targetCityIndex = targetCityIndex;
            this.weaponName = weaponName;
            this.payloadName = payloadName;
            this.prepareCarrier = prepareCarrier;
            this.spyBuilding = spyBuilding;
            this.diplomacyOption = diplomacyOption;
            this.shipStrikes = Collections.unmodifiableList(new ArrayList<>(shipStrikes));
        }
    }

    /** Population changes settle after every action in the source turn has resolved. */
    private static final class TurnPopulationChanges {
        private final Map<Integer, Integer> battleCasualties = new LinkedHashMap<>();
        private final Map<Integer, List<Integer>> propagandaLosses = new LinkedHashMap<>();
        private final Map<Integer, Integer> propagandaGains = new LinkedHashMap<>();
        private final Set<Integer> propagandaExcluded = new LinkedHashSet<>();

        int remainingAfterBattle(CityState city) {
            return Math.max(0, city.populationMillions - battleCasualtiesFor(city));
        }

        int battleCasualtiesFor(CityState city) {
            Integer casualties = battleCasualties.get(city.id);
            return casualties == null ? 0 : casualties;
        }

        int addBattleCasualties(CityState city, int rolledCasualties) {
            int remaining = remainingAfterBattle(city);
            if (rolledCasualties > remaining) {
                propagandaExcluded.add(city.id);
            }
            int casualties = Math.min(Math.max(0, rolledCasualties), remaining);
            battleCasualties.put(city.id, battleCasualtiesFor(city) + casualties);
            return casualties;
        }

        void addPropagandaLoss(CityState city, int loss) {
            List<Integer> losses = propagandaLosses.get(city.id);
            if (losses == null) {
                losses = new ArrayList<>(2);
                propagandaLosses.put(city.id, losses);
            }
            losses.add(loss);
        }

        List<Integer> propagandaLossesFor(CityState city) {
            List<Integer> losses = propagandaLosses.get(city.id);
            return losses == null ? Collections.<Integer>emptyList() : losses;
        }

        boolean isPropagandaExcluded(CityState city) {
            return propagandaExcluded.contains(city.id);
        }

        void addPropagandaGain(CityState city, int gain) {
            Integer current = propagandaGains.get(city.id);
            propagandaGains.put(city.id, (current == null ? 0 : current) + gain);
        }

        int propagandaGainFor(CityState city) {
            Integer gain = propagandaGains.get(city.id);
            return gain == null ? 0 : gain;
        }
    }

    private static final class BiologicalEffect {
        final int targetPlayerId;
        final int cityIndex;
        final Set<Action> disabledActions = new LinkedHashSet<>();
        final Set<WeaponId> disabledWeapons = new LinkedHashSet<>();

        BiologicalEffect(int targetPlayerId, int cityIndex) {
            this.targetPlayerId = targetPlayerId;
            this.cityIndex = cityIndex;
        }
    }

    private static final class ShipStrikeResult {
        final ShipStrike strike;
        final WeaponId payloadName;
        final int rolledCasualties;
        final boolean intercepted;
        final int sourcePlaneIndex;

        ShipStrikeResult(ShipStrike strike, WeaponId payloadName, int rolledCasualties,
                         boolean intercepted, int sourcePlaneIndex) {
            this.strike = strike;
            this.payloadName = payloadName;
            this.rolledCasualties = rolledCasualties;
            this.intercepted = intercepted;
            this.sourcePlaneIndex = sourcePlaneIndex;
        }
    }

    private static final class ProductionResult {
        final Map<WeaponId, Integer> purchases = new LinkedHashMap<>();
        long refundMillions;
    }

    private static final class SpyOutcome {
        final PlayerState attacker;
        final PlayerState defender;
        final long money;
        final List<WeaponState> weapons;

        SpyOutcome(PlayerState attacker, PlayerState defender, long money,
                   List<WeaponState> weapons) {
            this.attacker = attacker;
            this.defender = defender;
            this.money = money;
            this.weapons = weapons;
        }
    }

    private static final int[] PLAYER_START_MONEY = {80, 65, 55};
    private static final int[] ENEMY_START_MONEY = {50, 65, 60};
    private static final int[] PLAYER_START_POPULATION = {500, 450, 400};
    private static final int[] ENEMY_START_POPULATION = {450, 450, 450};
    /** Presenter.set_player_vars human desireArr in WeaponStock.weaponArr order. */
    private static final int[] HUMAN_DESIRE_PROFILE = {
            3, 2, 2, 15, 2, 3, 2, 15, 2, 3, 2, 15, 2, 3, 2, 15,
            1, 2, 2, 2, 1, 15, 0, 2, 15, 15
    };
    private static final int[] PLAYER_RESOURCE_DIVISOR = {9, 11, 13};
    private static final int[] ENEMY_RESOURCE_DIVISOR = {9, 10, 12};
    private static final int[] PLAYER_RELIGION_ADDITION = {30, 30, 25};
    private static final int[] ENEMY_RELIGION_ADDITION = {45, 35, 25};
    private static final String PRODUCTION_REFUND_PREFIX = "Money returned from production: ";
    private static final WeaponId[] STARTING_TECHNOLOGIES = {
            WeaponId.ROCKET1, WeaponId.WARHEAD1, WeaponId.BIOLOAD1,
            WeaponId.SOLDIER1, WeaponId.SPY1, WeaponId.PLANE1,
            WeaponId.ANTI_AIR, WeaponId.ANTI_ROCKET
    };
    private static final String[] STARTING_PRODUCTION_CATEGORIES = {
            "rockets", "warhead", "bioload", "soldier", "spy", "planes", "special", "defense"
    };
    private static final String[] SOURCE_PRODUCTION_REVERSE_ORDER = {
            "defense", "spy", "soldier", "bioload", "warhead", "special", "planes", "rockets"
    };
    private static final int[] PRODUCTION_GROUPS = {1, 2, 3, 4, 5, 6, 7, 8};
    private static final int PLAYER_STOCK_CAP = 4;
    private static final int MAX_TURN_ACTIONS = 2;
    private static final int MAX_CHECKPOINT_MESSAGES = 65_536;
    private static final int MAX_CHECKPOINT_DIPLOMACY_PROPOSALS = 32;
    private static final int SOURCE_SHIP_REGARD_LOSS_FALLBACK = 40;
    private static final int[][] SPY_STATISTICS = {
            {5, 20}, {7, 40}, {9, 60}, {12, 80}
    };
    private static final int[] SPY_MONEY_CAP = {90, 120, 150};
    private static final int[] DIPLOMACY_DURATION = {3, 6, 10, 3, 6, 10};
    private static final int[] DIPLOMACY_AMOUNT = {10, 50, 90, 10, 50, 90};
    private static final int[] STARTING_REGARD = {80, 65, 50};
    private static final int DIPLOMACY_BONUS = 3;
    private static final String[] SPY_BUILDINGS = {
            "spyCenter", "tech", "religion", "resources", "factory"
    };
    private static final String[] SPY_ACTION_CATEGORIES = {
            "diplomacy", "factory", "tech", "religion", "resources"
    };
    private static final Action[] BIO_DISABLED_ACTIONS = {
            Action.RESOURCES, Action.PRODUCTION, Action.RESEARCH, Action.MASS_MEDIA,
            Action.PROPAGANDA, Action.DIPLOMACY
    };
    private static final int[] BIO_DISABLED_STOCK_ATTEMPTS = {0, 6, 10, 17, 30};

    private final int difficulty;
    private final boolean opponentTurnsEnabled;
    private final PlayerState[] players = new PlayerState[5];
    private final SourceHiddenCommands hiddenCommands = new SourceHiddenCommands();
    private final List<ActionOrder> queuedActions = new ArrayList<>(MAX_TURN_ACTIONS);
    private final List<CombatEvent> lastTurnCombatEvents = new ArrayList<>();
    private final List<BattlePresentationRecord> lastTurnBattleRecords = new ArrayList<>();
    // Presenter_interface moves answered human proposals out of the modal now;
    // Presenter.updatePlayerVars_2 applies their results on the next turn.
    private final List<DiplomacyProposal> acceptedHumanDiplomacy = new ArrayList<>();
    private final List<DiplomacyProposal> rejectedHumanDiplomacy = new ArrayList<>();
    private List<AiDiplomacyResponse> pendingAiDiplomacyResponses;
    private List<List<Action>> pendingPreviousActions = Collections.emptyList();
    private final List<CombatObservation> previousCombat = new ArrayList<>();
    private List<List<TurnPlan.Order>> lastCommittedOrders = Collections.emptyList();
    final Object planIdentity = new Object();
    private ReferenceRandom lastTurnBattleRandom;
    private final BattleCitySnapshot[] lastTurnBattleCities = new BattleCitySnapshot[25];
    private boolean hasLastTurnBattleCities;
    private final List<WeaponState> battleStockUses = new ArrayList<>();
    private final int[] battleSatelliteLaunches = new int[5];
    private final List<SpyMissionEvent> lastTurnSpyMissions = new ArrayList<>();
    private final List<PropagandaEvent> lastTurnPropagandaEvents = new ArrayList<>();
    private final List<ActionBuildingEvent> lastTurnActionBuildings = new ArrayList<>();
    private List<String> researchChoicesCache = Collections.emptyList();
    private boolean researchChoicesDirty = true;
    private final Random random;
    private final ReferenceRandom initialOutcomeRandom;
    private final int initialPlayerCount;
    private Action selectedAction;
    private boolean selectedActionTargetConfirmed;
    private boolean propagandaCitySelected;
    private String selectedProductionCategory = "soldier";
    private final Map<String, Integer> selectedProductionPercentages = new LinkedHashMap<>();
    private boolean selectedProductionUsesSlider;
    private final Set<String> selectedResearchTechnologies = new LinkedHashSet<>();
    private int selectedTargetPlayer = 1;
    private int selectedTargetCity;
    private WeaponId selectedAttackWeapon = WeaponId.SOLDIER1;
    private WeaponId selectedPreparedCarrier;
    private WeaponId selectedPreparedPayload;
    private final List<ShipStrike> selectedShipStrikes = new ArrayList<>(3);
    private WeaponId selectedDefenseWeapon;
    // Legacy checkpoints distinguish an uninitialized selection from an empty equipment list.
    private boolean checkpointEmptyAttackWeapon;
    private boolean checkpointEmptyDefenseWeapon;
    private String selectedSpyBuilding = "spyCenter";
    private int selectedDiplomacyOption;
    private int turn;
    private int selectedIsland = -1;
    private int selectedMapCityOwner = -1;
    private int selectedMapCityIndex = -1;
    private MatchStatus matchStatus = MatchStatus.ONGOING;
    private FinalScoreBreakdown finalScoreBreakdown;

    /** Difficulty indices follow the recovered source: 0 easy, 1 normal, 2 hard. */
    public GameState(int difficulty) {
        this(difficulty, 0L, true, null);
    }

    /** Seed injection keeps gameplay rules reproducible in JVM tests. */
    public GameState(int difficulty, long seed) {
        this(difficulty, seed, true, null);
    }

    /** Builds a match from the native setup selections. */
    public GameState(GameSetup setup, long seed) {
        this(setupDifficulty(setup), seed, true, setup);
    }

    /** Starts a match with the source random stream advanced by setup choices. */
    public GameState(GameSetup setup) {
        this(setupDifficulty(setup), setup.copyGameplayRandom(), true, setup);
    }

    /** Package-private explicit stream injection for setup parity tests. */
    GameState(GameSetup setup, Random random) {
        this(setupDifficulty(setup), random, true, setup);
    }

    /** Package-private quiet-opponent mode isolates player-rule tests from AI turns. */
    GameState(int difficulty, long seed, boolean opponentTurnsEnabled) {
        this(difficulty, seed, opponentTurnsEnabled, null);
    }

    private GameState(int difficulty, long seed, boolean opponentTurnsEnabled,
                      GameSetup setup) {
        this(difficulty, new ReferenceRandom(seed), opponentTurnsEnabled, setup);
    }

    /**
     * Builds a simulation with a caller-supplied random stream for deterministic
     * parity tests and reproducible simulations.
     */
    public GameState(int difficulty, Random random) {
        this(difficulty, random, true, null);
    }

    /** Package-private quiet-opponent mode for source upkeep/RNG regression tests. */
    GameState(int difficulty, Random random, boolean opponentTurnsEnabled) {
        this(difficulty, random, opponentTurnsEnabled, null);
    }

    private GameState(int difficulty, Random random, boolean opponentTurnsEnabled,
                      GameSetup setup) {
        if (difficulty < 0 || difficulty > 2) {
            throw new IllegalArgumentException("Difficulty must be 0, 1 or 2");
        }
        if (random == null) {
            throw new IllegalArgumentException("Random stream cannot be null");
        }
        if (setup != null && !setup.canStart()) {
            throw new IllegalArgumentException("Select at least one opponent before starting");
        }
        this.difficulty = difficulty;
        this.opponentTurnsEnabled = opponentTurnsEnabled;
        this.random = random;
        players[0] = new PlayerState(0, true, PLAYER_START_POPULATION[difficulty],
                PLAYER_START_MONEY[difficulty], PLAYER_START_MONEY[difficulty], -1,
                setup == null ? "chr" : setup.getHumanReligionCode(),
                setup == null ? 1 : setup.getPlayerColor());
        List<Integer> opponentIds = setup == null
                ? Collections.<Integer>emptyList() : setup.getSelectedOpponentIds();
        initialPlayerCount = setup == null ? players.length : opponentIds.size() + 1;
        List<Integer> availableColors = new ArrayList<>(5);
        for (int color = 1; color <= 5; color++) {
            if (color != players[0].playerColor) {
                availableColors.add(color);
            }
        }
        boolean specialPersonAssigned = false;
        boolean suicidePersonAssigned = false;
        for (int i = 1; i < players.length; i++) {
            boolean active = setup == null || i <= opponentIds.size();
            int leaderId = setup == null ? -1 : active ? opponentIds.get(i - 1) : -1;
            String religionCode = setup == null ? "chr"
                    : active ? GameSetup.leader(leaderId).religionCode : "chr";
            int color = setup == null ? i + 1
                    : active ? availableColors.remove(random.nextInt(availableColors.size())) : 0;
            players[i] = new PlayerState(i, false, ENEMY_START_POPULATION[difficulty],
                    ENEMY_START_MONEY[difficulty], new int[]{30, 40, 60}[difficulty],
                    leaderId, religionCode, color);
            if (!active) {
                players[i].alive = false;
                players[i].populationMillions = 0;
                players[i].moneyMillions = 0;
                players[i].turnMoneyMillions = 0;
            } else {
                // Presenter_gameMenu.init_main_interface assigns at most one
                // special and one suicide AI, in player order, using 1-in-3 rolls.
                if (random.nextInt(3) + 1 == 2 && !specialPersonAssigned) {
                    players[i].specialPerson = true;
                    specialPersonAssigned = true;
                } else if (random.nextInt(3) + 1 == 2 && !suicidePersonAssigned) {
                    players[i].suicidePerson = true;
                    suicidePersonAssigned = true;
                }
            }
        }
        for (PlayerState player : players) {
            for (int other = 0; other < players.length; other++) {
                player.regardToward[other] = player.specialPerson
                        ? 70 : STARTING_REGARD[difficulty];
            }
            initializeInventory(player);
        }
        applyWeaponDesireProfile(players[0], HUMAN_DESIRE_PROFILE);
        for (PlayerState player : players) {
            if (!player.human && player.alive) {
                initializeAiDesires(player, random);
                initializeAiEnemies(player);
            }
        }
        initializeDifficultyTechnologies();
        if (difficulty == 2) {
            initializeHardDifficultyOpponents();
        }
        initializeSpecialPersonRegard();
        initializeCities();
        addMessage(getHuman(), "Welcome, commander. Select two actions.");
        // The phone Lifecycle isolates score animation RNG at match creation.
        initialOutcomeRandom = random instanceof ReferenceRandom
                ? ((ReferenceRandom) random).copy() : null;
    }

    private GameState(DataInput input, int checkpointVersion) throws IOException {
        difficulty = readCheckpointInt(input, 0, 2, "difficulty");
        opponentTurnsEnabled = input.readBoolean();
        initialPlayerCount = readCheckpointInt(input, 2, players.length, "nation count");
        turn = readCheckpointInt(input, 0, Integer.MAX_VALUE, "turn");
        random = ReferenceRandom.readCheckpoint(input);
        initialOutcomeRandom = ReferenceRandom.readCheckpoint(input);
        boolean scoreCorrupt = input.readBoolean();
        EnumSet<SourceHiddenCommands.Flag> flags = EnumSet.noneOf(SourceHiddenCommands.Flag.class);
        readCheckpointEnums(input, flags, SourceHiddenCommands.Flag.class,
                SourceHiddenCommands.Flag.values().length);
        hiddenCommands.restore(flags, scoreCorrupt);
        boolean hasLivingOpponent = false;
        for (int playerId = 0; playerId < players.length; playerId++) {
            players[playerId] = readCheckpointPlayer(input, playerId, checkpointVersion >= 2);
            hasLivingOpponent |= playerId != 0 && players[playerId].alive;
        }
        if (!getHuman().alive || !hasLivingOpponent) {
            throw new IOException("Saved match is already over");
        }
        readCheckpointProposals(input, acceptedHumanDiplomacy, 0);
        readCheckpointProposals(input, rejectedHumanDiplomacy, 0);
        int orderCount = readCheckpointInt(input, 0, MAX_TURN_ACTIONS, "queued action count");
        int previousSlot = -1;
        for (int i = 0; i < orderCount; i++) {
            ActionOrder order = readCheckpointOrder(input);
            if (order.humanActionSlot <= previousSlot) {
                throw new IOException("Invalid queued action slot order");
            }
            previousSlot = order.humanActionSlot;
            queuedActions.add(order);
        }
        readCheckpointSelection(input);
        if (checkpointVersion >= 3) readCombatMemory(input);
    }

    /** Writes the platform-independent payload understood by the versioned save codec. */
    public void writeCheckpoint(DataOutput output) throws IOException {
        writeCheckpoint(output, true);
    }

    public void writeCheckpoint(DataOutput output, boolean includeCombatMemory) throws IOException {
        if (!includeCombatMemory && hasCombatMemory()) {
            throw new IOException("Cannot omit combat observations from this checkpoint");
        }
        if (isOpponentPlanningPending()) {
            throw new IOException("Cannot save while confirming a turn");
        }
        if (matchStatus != MatchStatus.ONGOING) {
            throw new IOException("Only an ongoing match can be saved");
        }
        if (!(random instanceof ReferenceRandom) || initialOutcomeRandom == null) {
            throw new IOException("This match uses an unsupported random stream");
        }
        output.writeInt(difficulty);
        output.writeBoolean(opponentTurnsEnabled);
        output.writeInt(initialPlayerCount);
        output.writeInt(turn);
        ((ReferenceRandom) random).writeCheckpoint(output);
        initialOutcomeRandom.writeCheckpoint(output);
        output.writeBoolean(hiddenCommands.isScoreCorrupt());
        EnumSet<SourceHiddenCommands.Flag> flags = EnumSet.noneOf(SourceHiddenCommands.Flag.class);
        for (SourceHiddenCommands.Flag flag : SourceHiddenCommands.Flag.values()) {
            if (hiddenCommands.isActive(flag)) flags.add(flag);
        }
        writeCheckpointEnums(output, flags);
        for (PlayerState player : players) writeCheckpointPlayer(output, player);
        writeCheckpointProposals(output, acceptedHumanDiplomacy);
        writeCheckpointProposals(output, rejectedHumanDiplomacy);
        output.writeInt(queuedActions.size());
        for (ActionOrder order : queuedActions) writeCheckpointOrder(output, order);
        writeCheckpointSelection(output);
        if (includeCombatMemory) {
            output.writeInt(previousCombat.size());
            for (CombatObservation combat : previousCombat) {
                output.writeUTF(combat.type.name());
                output.writeInt(combat.attackerPlayerId);
                output.writeInt(combat.defenderPlayerId);
                output.writeInt(combat.cityIndex);
                output.writeInt(combat.casualtiesMillions);
            }
        }
    }

    /** Reconstructs a new match directly from a validated save payload. */
    public static GameState readCheckpoint(DataInput input) throws IOException {
        return readCheckpoint(input, 3);
    }

    /** Version-one payloads did not record expired ship preparation. */
    public static GameState readCheckpoint(DataInput input, boolean hasExpiredShipState) throws IOException {
        return readCheckpoint(input, hasExpiredShipState ? 2 : 1);
    }

    public static GameState readCheckpoint(DataInput input, int version) throws IOException {
        if (version < 1 || version > 3) throw new IOException("Unsupported checkpoint version");
        return new GameState(input, version);
    }

    private void readCombatMemory(DataInput input) throws IOException {
        // Each of the two orders per nation can launch at most three ship payloads.
        int count = readCheckpointInt(input, 0, players.length * MAX_TURN_ACTIONS * 3,
                "combat observation count");
        for (int i = 0; i < count; i++) {
            CombatEventType type = readCheckpointEnum(input.readUTF(), CombatEventType.class);
            int from = readCheckpointInt(input, 0, players.length - 1, "combat attacker");
            int to = readCheckpointInt(input, 0, players.length - 1, "combat defender");
            int city = readCheckpointInt(input, 0, players[to].getCities().size() - 1, "combat city");
            int casualties = readCheckpointInt(input, 0, Integer.MAX_VALUE, "combat casualties");
            if (type == CombatEventType.STRIKE_INTERCEPTED && casualties != 0) {
                throw new IOException("Invalid saved combat observation");
            }
            previousCombat.add(new CombatObservation(type, from, to, city, casualties));
        }
    }

    public boolean hasCombatMemory() {
        return !previousCombat.isEmpty();
    }

    private static void writeCheckpointPlayer(DataOutput output, PlayerState player)
            throws IOException {
        output.writeInt(player.leaderId);
        output.writeUTF(player.religionCode);
        output.writeInt(player.playerColor);
        output.writeBoolean(player.specialPerson);
        output.writeBoolean(player.suicidePerson);
        output.writeInt(player.primaryEnemyId);
        output.writeInt(player.secondaryEnemyId);
        output.writeInt(player.populationMillions);
        output.writeInt(player.moneyMillions);
        output.writeInt(player.turnMoneyMillions);
        output.writeBoolean(player.aiTurnMoneyInvalid);
        output.writeInt(player.religion);
        output.writeLong(player.score);
        output.writeInt(player.spyReadiness);
        output.writeBoolean(player.alive);
        output.writeInt(player.satellitesUsed);
        output.writeInt(player.lastAttackedByPlayerId);
        output.writeInt(player.lastAttackedByCasualties);
        for (int other = 0; other < player.regardToward.length; other++) {
            output.writeDouble(player.regardToward[other]);
            output.writeInt(player.ceasefireTurns[other]);
            output.writeBoolean(player.ceasefireAtZero[other]);
            output.writeInt(player.diplomacyOfferedLastTurn[other]);
        }
        writeCheckpointProposals(output, player.pendingDiplomacyOrder);
        for (CityState city : player.cities) {
            output.writeInt(city.populationMillions);
            output.writeInt(city.getDeathFrame());
            output.writeBoolean(city.bioloaded);
            output.writeBoolean(city.bioloadInBattle);
        }
        writeCheckpointEnums(output, player.lastTurnActions);
        if (player.shortMessages.size() > MAX_CHECKPOINT_MESSAGES) {
            throw new IOException("Too many messages in saved match");
        }
        writeCheckpointStrings(output, player.shortMessages);
        writeCheckpointStrings(output, player.inventedTechnologies);
        output.writeInt(player.weapons.size());
        for (WeaponState weapon : player.weapons.values()) {
            output.writeUTF(weapon.definition.id.sourceId());
            output.writeInt(weapon.inStock);
            output.writeInt(weapon.investmentMillions);
            output.writeBoolean(weapon.active);
            output.writeBoolean(weapon.bioloaded);
        }
        output.writeInt(player.desiredStock.size());
        for (Map.Entry<WeaponId, Integer> stock : player.desiredStock.entrySet()) {
            output.writeUTF(stock.getKey().sourceId());
            output.writeInt(stock.getValue());
        }
        writeCheckpointEnums(output, player.bioloadedActions);
        writeCheckpointWeapon(output, player.preparedCarrierName);
        output.writeInt(player.preparedLaunchSlot);
        output.writeBoolean(player.bioloaded);
        output.writeInt(player.turnBattleCasualties);
        output.writeInt(player.turnBattleKills);
        output.writeInt(player.turnResourcesGained);
        output.writeBoolean(player.expiredShipPreparation);
    }

    private PlayerState readCheckpointPlayer(DataInput input, int playerId, boolean hasExpiredShipState)
            throws IOException {
        int leaderId = readCheckpointInt(input, -1, GameSetup.leaders().size() - 1, "leader");
        String religionCode = input.readUTF();
        if (!Arrays.asList("bhu", "chr", "com", "jew", "mus").contains(religionCode)) {
            throw new IOException("Invalid saved nation religion");
        }
        int color = readCheckpointInt(input, 0, 5, "nation color");
        if ((playerId < initialPlayerCount) != (color != 0)) {
            throw new IOException("Invalid saved nation assignment");
        }
        boolean special = input.readBoolean();
        boolean suicide = input.readBoolean();
        int primaryEnemy = readCheckpointPlayerId(input);
        int secondaryEnemy = readCheckpointPlayerId(input);
        int population = input.readInt();
        int money = input.readInt();
        int turnMoney = input.readInt();
        boolean budgetInvalid = input.readBoolean();
        int religion = input.readInt();
        PlayerState player = new PlayerState(playerId, playerId == 0, population, money,
                religion, leaderId, religionCode, color);
        player.specialPerson = special;
        player.suicidePerson = suicide;
        player.primaryEnemyId = primaryEnemy;
        player.secondaryEnemyId = secondaryEnemy;
        player.turnMoneyMillions = turnMoney;
        player.aiTurnMoneyInvalid = budgetInvalid;
        player.score = input.readLong();
        player.spyReadiness = input.readInt();
        player.alive = input.readBoolean();
        if (color == 0 && player.alive) throw new IOException("Inactive nation is marked alive");
        player.satellitesUsed = input.readInt();
        player.lastAttackedByPlayerId = readCheckpointPlayerId(input);
        player.lastAttackedByCasualties = input.readInt();
        for (int other = 0; other < players.length; other++) {
            player.regardToward[other] = readCheckpointDouble(input);
            player.ceasefireTurns[other] = input.readInt();
            player.ceasefireAtZero[other] = input.readBoolean();
            player.diplomacyOfferedLastTurn[other] = input.readInt();
        }
        readCheckpointProposals(input, player.pendingDiplomacyOrder, playerId);
        for (DiplomacyProposal proposal : player.pendingDiplomacyOrder) {
            player.pendingDiplomacy[proposal.proposerId] = proposal;
        }
        for (int index = 0; index < 5; index++) {
            int cityPopulation = input.readInt();
            int deathFrame = input.readInt();
            if (deathFrame != -1 && (deathFrame < 10 || deathFrame > 15 || cityPopulation > 0)) {
                throw new IOException("Invalid saved city ruin frame");
            }
            // Older checkpoints can contain a negative settled city population.
            CityState city = new CityState(playerId * 5 + index, playerId, index,
                    Math.max(0, cityPopulation), deathFrame);
            city.bioloaded = input.readBoolean();
            city.bioloadInBattle = input.readBoolean();
            player.cities.add(city);
        }
        readCheckpointEnums(input, player.lastTurnActions, Action.class, MAX_TURN_ACTIONS);
        int messages = readCheckpointInt(input, 0, MAX_CHECKPOINT_MESSAGES, "message count");
        for (int i = 0; i < messages; i++) player.shortMessages.add(input.readUTF());
        readCheckpointTechnologies(input, player.inventedTechnologies);
        readCheckpointInt(input, WeaponCatalog.all().size(), WeaponCatalog.all().size(),
                "weapon count");
        for (WeaponCatalog.Definition definition : WeaponCatalog.all()) {
            if (!definition.id.sourceId().equals(input.readUTF())) {
                throw new IOException("Unexpected weapon in saved inventory");
            }
            WeaponState weapon = new WeaponState(definition);
            weapon.inStock = input.readInt();
            weapon.investmentMillions = input.readInt();
            weapon.active = input.readBoolean();
            weapon.bioloaded = input.readBoolean();
            player.weapons.put(definition.id, weapon);
        }
        int preferences = readCheckpointInt(input, 0, WeaponCatalog.all().size(), "stock preference count");
        for (int index = 0; index < preferences; index++) {
            WeaponId id = WeaponId.findSavedId(input.readUTF());
            if (id == null || player.desiredStock.put(id, input.readInt()) != null) {
                throw new IOException("Invalid saved stock preference");
            }
        }
        readCheckpointEnums(input, player.bioloadedActions, Action.class, Action.values().length);
        player.preparedCarrierName = readCheckpointWeapon(input);
        if (player.preparedCarrierName != null
                && !isCarrier(player.weapons.get(player.preparedCarrierName))) {
            throw new IOException("Invalid saved prepared carrier");
        }
        player.preparedLaunchSlot = readCheckpointInt(input, -1, 2, "prepared launch slot");
        player.bioloaded = input.readBoolean();
        player.turnBattleCasualties = input.readInt();
        player.turnBattleKills = input.readInt();
        player.turnResourcesGained = input.readInt();
        player.expiredShipPreparation = hasExpiredShipState && input.readBoolean();
        if (player.expiredShipPreparation && player.preparedCarrierName != null) {
            throw new IOException("A ready carrier cannot also have an expired ship preparation");
        }
        return player;
    }

    private static void writeCheckpointOrder(DataOutput output, ActionOrder order)
            throws IOException {
        output.writeInt(order.humanActionSlot);
        output.writeUTF(order.action.name());
        writeCheckpointAmounts(output, order.productionBudgets);
        output.writeBoolean(order.sliderProductionBudgets != null);
        if (order.sliderProductionBudgets != null) {
            output.writeInt(order.sliderProductionBudgets.size());
            for (Map.Entry<String, Double> entry : order.sliderProductionBudgets.entrySet()) {
                output.writeUTF(entry.getKey());
                output.writeDouble(entry.getValue());
            }
        }
        writeCheckpointStrings(output, order.technologies);
        output.writeInt(order.reservedMillions);
        output.writeInt(order.targetPlayerId);
        output.writeInt(order.targetCityIndex);
        writeCheckpointWeapon(output, order.weaponName, order.checkpointEmptyWeapon);
        writeCheckpointWeapon(output, order.payloadName);
        output.writeBoolean(order.prepareCarrier);
        output.writeUTF(order.spyBuilding);
        output.writeInt(order.diplomacyOption);
        writeCheckpointStrikes(output, order.shipStrikes);
    }

    private ActionOrder readCheckpointOrder(DataInput input) throws IOException {
        int slot = readCheckpointInt(input, 0, MAX_TURN_ACTIONS - 1, "queued action slot");
        Action action = readCheckpointEnum(input.readUTF(), Action.class);
        Map<String, Integer> production = new LinkedHashMap<>();
        readCheckpointAmounts(input, production);
        Map<String, Double> sliderProduction = null;
        if (input.readBoolean()) {
            sliderProduction = new LinkedHashMap<>();
            int count = readCheckpointInt(input, 0, PRODUCTION_GROUPS.length, "slider count");
            for (int i = 0; i < count; i++) {
                String category = readCheckpointCategory(input);
                if (sliderProduction.put(category, readCheckpointDouble(input)) != null) {
                    throw new IOException("Repeated saved production category");
                }
            }
        }
        List<String> technologies = new ArrayList<>();
        readCheckpointTechnologies(input, technologies);
        int reservation = input.readInt();
        int target = readCheckpointPlayerId(input);
        int city = readCheckpointCityIndex(input);
        String savedWeapon = readCheckpointString(input);
        WeaponId weapon = checkpointWeaponFromSourceId(savedWeapon, true);
        WeaponId payload = readCheckpointWeapon(input);
        boolean prepareCarrier = input.readBoolean();
        String spyBuilding = readCheckpointSpyBuilding(input);
        int diplomacyOption = readCheckpointDiplomacyOption(input);
        List<ShipStrike> strikes = new ArrayList<>();
        readCheckpointStrikes(input, strikes);
        ActionOrder order = new ActionOrder(0, action, production, technologies, reservation,
                target, city, weapon, payload, prepareCarrier, spyBuilding, diplomacyOption,
                strikes);
        order.checkpointEmptyWeapon = "".equals(savedWeapon);
        order.humanActionSlot = slot;
        order.sliderProductionBudgets = sliderProduction;
        validateCheckpointOrder(order);
        return order;
    }

    private void validateCheckpointOrder(ActionOrder order) throws IOException {
        WeaponState weapon = getHuman().weapons.get(order.weaponName);
        switch (order.action) {
            case ATTACK:
                if (order.targetPlayerId <= 0 || order.targetCityIndex < 0
                        || (weapon == null || !(weapon.definition.id.isSoldier() || weapon.definition.id.isSpy()))) {
                    throw new IOException("Invalid saved direct attack");
                }
                break;
            case PREPARED_ATTACK:
                if (!isCarrier(weapon)) throw new IOException("Invalid saved strike carrier");
                if (order.prepareCarrier) break;
                if (order.targetPlayerId <= 0 || order.targetCityIndex < 0) {
                    throw new IOException("Invalid saved strike target");
                }
                if (order.weaponName == WeaponId.SHIP) {
                    if (order.shipStrikes.isEmpty()) throw new IOException("Missing saved ship payload");
                    int target = order.shipStrikes.get(0).targetPlayerId;
                    for (ShipStrike strike : order.shipStrikes) {
                        if (strike.targetPlayerId != target || !isCompatiblePayload(weapon,
                                getHuman().weapons.get(strike.payloadName))) {
                            throw new IOException("Invalid saved ship payload");
                        }
                    }
                } else if (!isCompatiblePayload(weapon, getHuman().weapons.get(order.payloadName))) {
                    throw new IOException("Invalid saved strike payload");
                }
                break;
            case PROPAGANDA:
                if (order.targetPlayerId <= 0 || order.targetCityIndex < 0) {
                    throw new IOException("Invalid saved propaganda target");
                }
                break;
            case DIPLOMACY:
                if (order.targetPlayerId <= 0) throw new IOException("Invalid saved diplomacy target");
                break;
            case DEFENSE:
                if (weapon == null || !weapon.definition.id.isCounter()) throw new IOException("Invalid saved defense weapon");
                break;
            case RESEARCH:
                if (order.technologies.isEmpty()) throw new IOException("Missing saved research choice");
                break;
            default:
                break;
        }
    }

    private void writeCheckpointSelection(DataOutput output) throws IOException {
        writeCheckpointString(output, selectedAction == null ? null : selectedAction.name());
        output.writeBoolean(selectedActionTargetConfirmed);
        output.writeBoolean(propagandaCitySelected);
        output.writeUTF(selectedProductionCategory);
        writeCheckpointAmounts(output, selectedProductionPercentages);
        output.writeBoolean(selectedProductionUsesSlider);
        writeCheckpointStrings(output, selectedResearchTechnologies);
        output.writeInt(selectedTargetPlayer);
        output.writeInt(selectedTargetCity);
        writeCheckpointWeapon(output, selectedAttackWeapon, checkpointEmptyAttackWeapon);
        writeCheckpointWeapon(output, selectedPreparedCarrier);
        writeCheckpointWeapon(output, selectedPreparedPayload);
        writeCheckpointStrikes(output, selectedShipStrikes);
        writeCheckpointWeapon(output, selectedDefenseWeapon, checkpointEmptyDefenseWeapon);
        output.writeUTF(selectedSpyBuilding);
        output.writeInt(selectedDiplomacyOption);
        output.writeInt(selectedIsland);
        output.writeInt(selectedMapCityOwner);
        output.writeInt(selectedMapCityIndex);
    }

    private void readCheckpointSelection(DataInput input) throws IOException {
        String action = readCheckpointString(input);
        selectedAction = action == null ? null : readCheckpointEnum(action, Action.class);
        selectedActionTargetConfirmed = input.readBoolean();
        propagandaCitySelected = input.readBoolean();
        selectedProductionCategory = readCheckpointCategory(input);
        readCheckpointAmounts(input, selectedProductionPercentages);
        int totalPercentage = 0;
        for (int percent : selectedProductionPercentages.values()) {
            if (percent <= 0 || percent > 100) {
                throw new IOException("Invalid saved production percentage");
            }
            totalPercentage += percent;
        }
        if (totalPercentage > 100) throw new IOException("Saved production exceeds 100 percent");
        selectedProductionUsesSlider = input.readBoolean();
        readCheckpointTechnologies(input, selectedResearchTechnologies);
        selectedTargetPlayer = readCheckpointPlayerId(input);
        selectedTargetCity = readCheckpointCityIndex(input);
        String savedAttackWeapon = readCheckpointString(input);
        selectedAttackWeapon = checkpointWeaponFromSourceId(savedAttackWeapon, true);
        checkpointEmptyAttackWeapon = "".equals(savedAttackWeapon);
        selectedPreparedCarrier = readCheckpointWeapon(input);
        selectedPreparedPayload = readCheckpointWeapon(input);
        readCheckpointStrikes(input, selectedShipStrikes);
        String savedDefenseWeapon = readCheckpointString(input);
        selectedDefenseWeapon = checkpointWeaponFromSourceId(savedDefenseWeapon, true);
        checkpointEmptyDefenseWeapon = "".equals(savedDefenseWeapon);
        selectedSpyBuilding = readCheckpointSpyBuilding(input);
        selectedDiplomacyOption = readCheckpointDiplomacyOption(input);
        selectedIsland = readCheckpointPlayerId(input);
        selectedMapCityOwner = readCheckpointPlayerId(input);
        selectedMapCityIndex = readCheckpointCityIndex(input);
    }

    private static void writeCheckpointProposals(DataOutput output, List<DiplomacyProposal> proposals)
            throws IOException {
        if (proposals.size() > MAX_CHECKPOINT_DIPLOMACY_PROPOSALS) {
            throw new IOException("Too many diplomacy proposals in saved match");
        }
        output.writeInt(proposals.size());
        for (DiplomacyProposal proposal : proposals) {
            output.writeInt(proposal.proposerId);
            output.writeInt(proposal.optionIndex);
        }
    }

    private static void readCheckpointProposals(DataInput input, List<DiplomacyProposal> proposals,
                                                 int receiver) throws IOException {
        int count = readCheckpointInt(input, 0, MAX_CHECKPOINT_DIPLOMACY_PROPOSALS,
                "diplomacy proposal count");
        for (int i = 0; i < count; i++) {
            int proposer = readCheckpointInt(input, 0, 4, "diplomacy proposer");
            if (proposer == receiver) throw new IOException("Invalid saved diplomacy parties");
            proposals.add(new DiplomacyProposal(proposer, readCheckpointDiplomacyOption(input)));
        }
    }

    private static void writeCheckpointStrikes(DataOutput output, List<ShipStrike> strikes)
            throws IOException {
        output.writeInt(strikes.size());
        for (ShipStrike strike : strikes) {
            output.writeInt(strike.targetPlayerId);
            output.writeInt(strike.cityIndex);
            output.writeUTF(strike.payloadName.sourceId());
        }
    }

    private static void readCheckpointStrikes(DataInput input, List<ShipStrike> strikes)
            throws IOException {
        int count = readCheckpointInt(input, 0, 3, "ship strike count");
        for (int i = 0; i < count; i++) {
            int player = readCheckpointInt(input, 1, 4, "ship strike nation");
            int city = readCheckpointInt(input, 0, 4, "ship strike city");
            WeaponId payload = WeaponId.findSavedId(input.readUTF());
            if (payload == null) {
                throw new IOException("Unknown saved ship payload");
            }
            strikes.add(new ShipStrike(player, city, payload));
        }
    }

    private static void writeCheckpointAmounts(DataOutput output, Map<String, Integer> amounts)
            throws IOException {
        output.writeInt(amounts.size());
        for (Map.Entry<String, Integer> amount : amounts.entrySet()) {
            output.writeUTF(amount.getKey());
            output.writeInt(amount.getValue());
        }
    }

    private static void readCheckpointAmounts(DataInput input, Map<String, Integer> amounts)
            throws IOException {
        int count = readCheckpointInt(input, 0, PRODUCTION_GROUPS.length, "amount count");
        for (int i = 0; i < count; i++) {
            String key = readCheckpointCategory(input);
            if (amounts.put(key, input.readInt()) != null) {
                throw new IOException("Repeated saved amount");
            }
        }
    }

    private static void writeCheckpointStrings(DataOutput output, Collection<String> values)
            throws IOException {
        output.writeInt(values.size());
        for (String value : values) output.writeUTF(value);
    }

    private static void readCheckpointTechnologies(DataInput input, Collection<String> technologies)
            throws IOException {
        int count = readCheckpointInt(input, 0, TechnologyCatalog.all().size(), "technology count");
        for (int i = 0; i < count; i++) {
            String technology = input.readUTF();
            if (TechnologyCatalog.byName(technology) == null || technologies.contains(technology)) {
                throw new IOException("Invalid saved technology");
            }
            technologies.add(technology);
        }
    }

    private static void writeCheckpointEnums(DataOutput output, Collection<? extends Enum<?>> values)
            throws IOException {
        output.writeInt(values.size());
        for (Enum<?> value : values) output.writeUTF(value.name());
    }

    private static <E extends Enum<E>> void readCheckpointEnums(DataInput input, Collection<E> values,
                                                                 Class<E> type, int maximum)
            throws IOException {
        int count = readCheckpointInt(input, 0, maximum, "enumeration count");
        for (int i = 0; i < count; i++) {
            if (!values.add(readCheckpointEnum(input.readUTF(), type))) {
                throw new IOException("Repeated saved " + type.getSimpleName());
            }
        }
    }

    private static <E extends Enum<E>> E readCheckpointEnum(String name, Class<E> type)
            throws IOException {
        try {
            return Enum.valueOf(type, name);
        } catch (IllegalArgumentException invalid) {
            throw new IOException("Unknown saved " + type.getSimpleName(), invalid);
        }
    }

    private static void writeCheckpointString(DataOutput output, String value) throws IOException {
        output.writeBoolean(value != null);
        if (value != null) output.writeUTF(value);
    }

    private static String readCheckpointString(DataInput input) throws IOException {
        return input.readBoolean() ? input.readUTF() : null;
    }

    private static void writeCheckpointWeapon(DataOutput output, WeaponId id) throws IOException {
        writeCheckpointString(output, id == null ? null : id.sourceId());
    }

    private static void writeCheckpointWeapon(DataOutput output, WeaponId id, boolean legacyEmpty)
            throws IOException {
        if (id == null && legacyEmpty) writeCheckpointString(output, "");
        else writeCheckpointWeapon(output, id);
    }

    private static WeaponId readCheckpointWeapon(DataInput input) throws IOException {
        return checkpointWeaponFromSourceId(readCheckpointString(input), false);
    }

    private static WeaponId checkpointWeaponFromSourceId(String name, boolean allowEmpty) throws IOException {
        if (name == null || allowEmpty && name.isEmpty()) return null;
        WeaponId weapon = WeaponId.findSavedId(name);
        if (weapon == null) throw new IOException("Unknown saved weapon");
        return weapon;
    }

    private static String readCheckpointCategory(DataInput input) throws IOException {
        String category = input.readUTF();
        if (productionGroup(category) == 0) throw new IOException("Invalid saved production category");
        return category;
    }

    private static String readCheckpointSpyBuilding(DataInput input) throws IOException {
        String building = input.readUTF();
        if (!Arrays.asList(SPY_BUILDINGS).contains(building)) {
            throw new IOException("Invalid saved spy building");
        }
        return building;
    }

    private static int readCheckpointDiplomacyOption(DataInput input) throws IOException {
        return readCheckpointInt(input, 0, DIPLOMACY_AMOUNT.length - 1, "diplomacy option");
    }

    private static int readCheckpointPlayerId(DataInput input) throws IOException {
        return readCheckpointInt(input, -1, 4, "nation index");
    }

    private static int readCheckpointCityIndex(DataInput input) throws IOException {
        return readCheckpointInt(input, -1, 4, "city index");
    }

    private static int readCheckpointInt(DataInput input, int min, int max, String name)
            throws IOException {
        int value = input.readInt();
        if (value < min || value > max) throw new IOException("Invalid saved " + name);
        return value;
    }

    private static double readCheckpointDouble(DataInput input) throws IOException {
        double value = input.readDouble();
        if (!Double.isFinite(value)) throw new IOException("Invalid saved numeric value");
        return value;
    }

    private void initializeAiEnemies(PlayerState player) {
        player.primaryEnemyId = chooseRandomEnemy(player, -1);
        player.secondaryEnemyId = chooseRandomEnemy(player, player.primaryEnemyId);
        if (player.primaryEnemyId >= 0) {
            player.regardToward[player.primaryEnemyId] = 45;
        }
        if (player.secondaryEnemyId >= 0) {
            player.regardToward[player.secondaryEnemyId] = 50;
        }
    }

    private int chooseRandomEnemy(PlayerState player, int excludedPlayerId) {
        List<PlayerState> candidates = new ArrayList<>(players.length - 1);
        for (PlayerState candidate : players) {
            if (candidate != null && candidate.alive && candidate.id != player.id
                    && candidate.id != excludedPlayerId) {
                candidates.add(candidate);
            }
        }
        return sourceRandomEnemyNumber(candidates, random);
    }

    /**
     * The Flash helper stores the random slot in its filtered opponent list as
     * the enemy number instead of reading that slot's player number. Preserve
     * that quirk because these values drive AI target priorities.
     */
    static int sourceRandomEnemyNumber(List<PlayerState> candidates, Random random) {
        if (candidates.isEmpty()) {
            // Model.get_random_set_enemy still calls Tools.randRange(0, -1).
            // Its zero-width range returns slot zero after consuming Math.random().
            random.nextDouble();
            return 0;
        }
        return random.nextInt(candidates.size());
    }

    private void reassignDeadPlayerEnemies(PlayerState player) {
        if (!player.alive) {
            return;
        }
        // The source runs these checks for the human too. Human enemy IDs start
        // unset, so its first upkeep selects two source target slots and consumes
        // the corresponding random draws before religion decay.
        if (player.primaryEnemyId < 0 || player.primaryEnemyId >= players.length
                || !players[player.primaryEnemyId].alive) {
            player.primaryEnemyId = chooseRandomEnemy(player, player.secondaryEnemyId);
        }
        if (player.secondaryEnemyId < 0 || player.secondaryEnemyId >= players.length
                || !players[player.secondaryEnemyId].alive) {
            player.secondaryEnemyId = chooseRandomEnemy(player, player.primaryEnemyId);
        }
    }

    private void initializeDifficultyTechnologies() {
        if (difficulty == 1) {
            for (PlayerState player : players) {
                if (!player.alive) {
                    continue;
                }
                inventTechnologiesThroughLevel(player, 1);
                setWeaponStockPerLevel(player, 1, 1);
            }
            return;
        }
        int humanTechnologyLevel = difficulty == 0 ? 2 : 1;
        inventTechnologiesThroughLevel(players[0], humanTechnologyLevel);
        for (int playerId = 1; playerId < players.length; playerId++) {
            PlayerState opponent = players[playerId];
            if (!opponent.alive) {
                continue;
            }
            int opponentTechnologyLevel = difficulty == 2 ? 2 : 1;
            inventTechnologiesThroughLevel(opponent, opponentTechnologyLevel);
            if (difficulty == 2) {
                setWeaponStockPerLevel(opponent, 1, 2);
                setWeaponStockPerLevel(opponent, 2, 1);
            }
        }
    }

    private static void inventTechnologiesThroughLevel(PlayerState player, int level) {
        for (TechnologyCatalog.Definition technology : TechnologyCatalog.all()) {
            if (technology.group == 7 || technology.level > level) {
                continue;
            }
            player.inventedTechnologies.add(technology.name);
            WeaponState weapon = player.weapons.get(technology.weaponId);
            if (weapon != null) {
                weapon.active = true;
            }
        }
    }

    private static void setWeaponStockPerLevel(PlayerState player, int level, int stock) {
        for (WeaponState weapon : player.weapons.values()) {
            // The source helper iterates WeaponStock.weaponArr. The defense
            // counters live in counterArr and retain their constructor stock.
            if (weapon.definition.productionGroup != 8 && weapon.definition.level == level) {
                weapon.inStock = stock;
            }
        }
    }

    private void initializeHardDifficultyOpponents() {
        // Flash's `for (key in playerArr)` visits array indices in descending
        // order. Each random regard roll must stay attached to that player.
        for (int playerId = players.length - 1; playerId >= 1; playerId--) {
            PlayerState opponent = players[playerId];
            if (!opponent.alive) {
                continue;
            }
            opponent.primaryEnemyId = 0;
            opponent.secondaryEnemyId = 0;
            opponent.regardToward[0] = 15 + random.nextInt(46);
        }
    }

    private void initializeSpecialPersonRegard() {
        for (PlayerState special : players) {
            if (!special.specialPerson || !special.alive) {
                continue;
            }
            for (PlayerState other : players) {
                if (other.alive) {
                    other.regardToward[special.id] = 70;
                    special.regardToward[other.id] = 70;
                }
            }
        }
    }

    private static int setupDifficulty(GameSetup setup) {
        if (setup == null) {
            throw new IllegalArgumentException("Game setup cannot be null");
        }
        return setup.getDifficulty();
    }

    static void initializeAiDesires(PlayerState player, Random random) {
        // The source asks randRange(1, 2) and selects its first option for 1.
        // nextInt(2) is the zero-based equivalent of that inclusive draw.
        boolean rocketCarrier = random.nextInt(2) == 0;
        boolean warheadPayload = random.nextInt(2) == 0;
        boolean conventionalUnits = random.nextInt(2) == 0;
        for (WeaponState weapon : player.weapons.values()) {
            player.desiredStock.put(weapon.definition.id, 0);
        }
        setDesireLine(player, WeaponId.Family.ROCKET, rocketCarrier ? new int[]{2, 2, 2, 5}
                : new int[]{0, 0, 0, 0});
        setDesireLine(player, WeaponId.Family.WARHEAD, warheadPayload ? new int[]{2, 2, 2, 5}
                : new int[]{0, 0, 0, 0});
        setDesireLine(player, WeaponId.Family.BIOLOAD, warheadPayload ? new int[]{0, 0, 0, 0}
                : new int[]{2, 2, 2, 5});
        setDesireLine(player, WeaponId.Family.SOLDIER, conventionalUnits ? new int[]{1, 1, 1, 5}
                : new int[]{0, 0, 0, 0});
        setDesireLine(player, WeaponId.Family.SPY, new int[]{1, 1, 1, 5});
        player.desiredStock.put(WeaponId.PLANE1, rocketCarrier ? 0 : 2);
        player.desiredStock.put(WeaponId.PLANE2, rocketCarrier ? 0 : 5);
        // The recovered ActionScript calls a misspelled random helper for this
        // choice; its fallback profile invests in the space carrier line.
        player.desiredStock.put(WeaponId.SUB, 1);
        player.desiredStock.put(WeaponId.SHIP, 1);
        player.desiredStock.put(WeaponId.SPACE, 5);
        player.desiredStock.put(WeaponId.SPECIAL_LOAD, 5);
        if (player.specialPerson) {
            applyWeaponDesireProfile(player, new int[]{
                    0, 0, 0, 0, 1, 1, 15, 0, 0, 0, 0, 0, 0,
                    0, 0, 0, 0, 0, 0, 0, 0, 0, 1, 15, 0, 0
            });
        } else if (player.suicidePerson) {
            applyWeaponDesireProfile(player, new int[]{
                    0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 1,
                    1, 1, 4, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0
            });
        }
    }

    /** Copies a source desireArr into each weapon and its related technology. */
    private static void applyWeaponDesireProfile(PlayerState player, int[] sourceDesires) {
        int index = 0;
        for (WeaponCatalog.Definition definition : WeaponCatalog.all()) {
            if (definition.productionGroup == 8) {
                continue;
            }
            int desire = sourceDesires[index++];
            player.desiredStock.put(definition.id, desire);
        }
        if (index != sourceDesires.length) {
            throw new IllegalStateException("AI personality desire table does not match weapon catalog");
        }
    }

    private static void setDesireLine(PlayerState player, WeaponId.Family family, int[] desires) {
        for (WeaponCatalog.Definition weapon : WeaponCatalog.all()) {
            if (weapon.id.family() == family) {
                player.desiredStock.put(weapon.id, desires[weapon.level - 1]);
            }
        }
    }

    private static void initializeInventory(PlayerState player) {
        if (player.alive) {
            for (WeaponId weapon : STARTING_TECHNOLOGIES) {
                player.inventedTechnologies.add(weapon.sourceId());
            }
        }
        for (WeaponCatalog.Definition definition : WeaponCatalog.all()) {
            WeaponState weapon = new WeaponState(definition);
            if (!player.alive) {
                weapon.inStock = 0;
            }
            weapon.active = player.alive && player.hasTechnology(definition.id);
            player.weapons.put(definition.id, weapon);
        }
    }

    /** The source distributes each active nation's starting population across five cities. */
    private void initializeCities() {
        // Presenter.spawn_cities also iterates Model.playerArr with ActionScript
        // `for-in`, which the recovered runtime exposes in reverse key order.
        for (int playerId = players.length - 1; playerId >= 0; playerId--) {
            PlayerState player = players[playerId];
            int[] populations = sourceStartingCityPopulations(player.populationMillions,
                    player.alive, random);
            for (int cityIndex = 0; cityIndex < 5; cityIndex++) {
                player.cities.add(new CityState(player.id * 5 + cityIndex,
                        player.id, cityIndex, populations[cityIndex]));
            }
        }
    }

    /** Mirrors the source's five randRange calls, including the discarded final draw. */
    static int[] sourceStartingCityPopulations(int initialPopulation, boolean active,
                                              Random random) {
        if (initialPopulation < 0) {
            throw new IllegalArgumentException("Starting population cannot be negative");
        }
        int[] populations = new int[5];
        if (!active) {
            return populations;
        }

        int remaining = initialPopulation;
        for (int cityIndex = 0; cityIndex < populations.length; cityIndex++) {
            int minimum = Math.min(40, remaining);
            double maximum = Math.min(initialPopulation / 4.0, remaining);
            int drawnPopulation = (int) Math.floor(
                    random.nextDouble() * (maximum - minimum + 1.0)) + minimum;
            if (cityIndex < populations.length - 1) {
                populations[cityIndex] = drawnPopulation;
                remaining -= drawnPopulation;
            } else {
                populations[cityIndex] = remaining;
            }
        }
        return populations;
    }

    public int getDifficulty() {
        return difficulty;
    }

    public int getTurn() {
        return turn;
    }

    /** Match-owned source command flags; battle presentation must take its own copy. */
    public SourceHiddenCommands getHiddenCommands() { return hiddenCommands; }

    public MatchStatus getMatchStatus() {
        return matchStatus;
    }

    public FinalScoreBreakdown getFinalScoreBreakdown() {
        return finalScoreBreakdown;
    }

    /** Returns the score shown on the end screen, including source bonuses. */
    public long getFinalScore() {
        return finalScoreBreakdown == null
                ? Math.max(0L, getHuman().score) : finalScoreBreakdown.getFinalScore();
    }

    public PlayerState getHuman() {
        return players[0];
    }

    public PlayerState[] getPlayers() {
        return players.clone();
    }

    public PlayerState getPlayerState(int playerId) {
        return playerById(playerId);
    }

    public WeaponId getPreparedCarrierName(int playerId) {
        return playerById(playerId).preparedCarrierName;
    }

    public boolean isActionBioloaded(int playerId, Action action) {
        return action != null && playerById(playerId).bioloadedActions.contains(action);
    }

    /** The source HUD compares the literal hazard name to the button's action name. */
    public boolean isHumanActionControlBioloaded(Action action) {
        // The hazard records "technology", but the Technology button is named "research".
        return action != Action.RESEARCH && isActionBioloaded(0, action);
    }

    public Action getSelectedAction() {
        return selectedAction;
    }

    public int getSelectedIsland() {
        return selectedIsland;
    }

    public int getSelectedMapCityOwner() {
        return selectedMapCityOwner;
    }

    public int getSelectedMapCityIndex() {
        return selectedMapCityIndex;
    }

    /** True only after the current action explicitly configured a city target. */
    public boolean hasSelectedActionCityTarget() {
        return selectedActionTargetConfirmed;
    }

    public void selectIsland(int island) {
        if (island < 0 || island >= 5) {
            throw new IllegalArgumentException("Island index must be between 0 and 4");
        }
        selectedIsland = island;
        selectedMapCityOwner = -1;
        selectedMapCityIndex = -1;
    }

    /** Clears an unconfirmed city marker without selecting a different island. */
    public void clearBattlefieldCitySelection() {
        selectedActionTargetConfirmed = false;
        selectedMapCityOwner = -1;
        selectedMapCityIndex = -1;
    }

    /** Selects a populated, living city tapped on the original battlefield. */
    public boolean selectBattlefieldCity(int playerId, int cityIndex) {
        if (playerId < 0 || playerId >= players.length || cityIndex < 0 || cityIndex >= 5) {
            return false;
        }
        PlayerState owner = players[playerId];
        CityState city = owner.getCity(cityIndex);
        if (!owner.alive || city == null || city.populationMillions <= 0) {
            return false;
        }
        if (selectedAction == Action.PROPAGANDA && !configurePropaganda(playerId, cityIndex)) {
            return false;
        }
        selectedIsland = playerId;
        selectedMapCityOwner = playerId;
        selectedMapCityIndex = cityIndex;
        if (playerId > 0) {
            selectedTargetPlayer = playerId;
            selectedTargetCity = cityIndex;
        }
        return true;
    }

    public void selectAction(Action action) {
        if (matchStatus != MatchStatus.ONGOING) {
            return;
        }
        if (action == null || (!action.isPorted() && action != Action.PREPARED_ATTACK
                && action != Action.DEFENSE)) {
            cancelSelection();
            return;
        }
        if (isHumanActionControlBioloaded(action) || queuedActions.size() >= MAX_TURN_ACTIONS) {
            // The source blocks a new selection while this action or the queue is locked.
            return;
        }
        if (selectedAction == action) {
            cancelSelection();
            return;
        }
        selectedAction = action;
        selectedActionTargetConfirmed = false;
        propagandaCitySelected = false;
        selectedResearchTechnologies.clear();
        resetTargetFromMapSelection();
        resetSelectedAttackWeapon();
        selectedPreparedCarrier = null;
        selectedPreparedPayload = null;
        selectedShipStrikes.clear();
        resetSelectedDefenseWeapon();
        selectedSpyBuilding = "spyCenter";
        selectedDiplomacyOption = 0;
        resetProductionSelection();
    }

    /** Selects one production row without changing its already allocated share. */
    public void selectProductionCategory(String category) {
        if (selectedAction != Action.PRODUCTION) {
            throw new IllegalStateException("Select Production before choosing a category");
        }
        if (productionGroup(category) == 0) {
            throw new IllegalArgumentException("Unknown production category: " + category);
        }
        selectedProductionCategory = category;
    }

    public boolean isProductionCategoryUnlocked(String category) {
        int group = productionGroup(category);
        return group != 0 && isProductionGroupUnlocked(getHuman(), group);
    }

    /** Sets one unlocked category's share while preserving the total 100 percent budget. */
    public boolean configureProduction(String category, int percent) {
        return configureProductionShare(category, percent, false);
    }

    /** Original human slider keeps its fractional per-category allocation. */
    public boolean configureProductionSlider(String category, int percent) {
        return configureProductionShare(category, percent, true);
    }

    private boolean configureProductionShare(String category, int percent, boolean slider) {
        if (selectedAction != Action.PRODUCTION) {
            throw new IllegalStateException("Select Production before setting its investment");
        }
        int group = productionGroup(category);
        if (group == 0) {
            throw new IllegalArgumentException("Unknown production category: " + category);
        }
        if (percent < 0 || percent > 100) {
            throw new IllegalArgumentException("Production percentage must be 0..100");
        }
        if (!isProductionGroupUnlocked(getHuman(), group)) {
            return false;
        }
        if (percent > getProductionMaximumPercent(category)) {
            throw new IllegalArgumentException("Production allocations cannot exceed 100 percent");
        }
        selectedProductionCategory = category;
        selectedProductionUsesSlider = slider;
        if (percent == 0) {
            selectedProductionPercentages.remove(category);
        } else {
            selectedProductionPercentages.put(category, percent);
        }
        return true;
    }

    /** Toggles the next technology in one research group, as the source interface does. */
    public boolean selectResearchTechnology(String technology) {
        if (selectedAction != Action.RESEARCH) {
            return false;
        }
        if (selectedResearchTechnologies.remove(technology)) {
            return true;
        }
        TechnologyCatalog.Definition definition = TechnologyCatalog.byName(technology);
        if (!isResearchChoice(technology)) {
            return false;
        }
        if (definition.group == 7 && !getHuman().allowsSpecialTechnologies()) {
            return false;
        }
        if (definition.costMillions > getHuman().turnMoneyMillions
                - getSelectedResearchCostMillions()) {
            return false;
        }
        selectedResearchTechnologies.add(technology);
        return true;
    }

    /** Next unresearched entry in each source research group, including locked choices. */
    public List<String> getResearchChoices() {
        if (!researchChoicesDirty) {
            return researchChoicesCache;
        }
        List<String> choices = new ArrayList<>(7);
        for (int group = 1; group <= 7; group++) {
            String candidate = nextUnresearchedTechnology(group);
            if (candidate != null) {
                choices.add(candidate);
            }
        }
        researchChoicesCache = Collections.unmodifiableList(choices);
        researchChoicesDirty = false;
        return researchChoicesCache;
    }

    public List<String> getAvailableResearch() {
        List<String> available = new ArrayList<>();
        for (String choice : getResearchChoices()) {
            if (isResearchAvailable(choice)) {
                available.add(choice);
            }
        }
        return Collections.unmodifiableList(available);
    }

    public boolean isResearchAvailable(String technology) {
        TechnologyCatalog.Definition definition = TechnologyCatalog.byName(technology);
        if (definition == null || !isResearchChoice(technology)) {
            return false;
        }
        if (definition.group == 7 && !getHuman().allowsSpecialTechnologies()) {
            return false;
        }
        if (selectedResearchTechnologies.contains(technology)) {
            return true;
        }
        int remaining = getHuman().turnMoneyMillions;
        if (selectedAction == Action.RESEARCH) {
            remaining -= getSelectedResearchCostMillions();
        }
        if (definition.prerequisite != null
                && !getHuman().hasTechnology(definition.prerequisite)) {
            return false;
        }
        return definition.costMillions <= remaining;
    }

    private boolean isResearchChoice(String technology) {
        TechnologyCatalog.Definition definition = TechnologyCatalog.byName(technology);
        return definition != null && definition.group >= 1 && definition.group <= 7
                && !getHuman().hasTechnology(definition.weaponId)
                && technology.equals(nextUnresearchedTechnology(definition.group));
    }

    private String nextUnresearchedTechnology(int group) {
        for (TechnologyCatalog.Definition definition : TechnologyCatalog.all()) {
            if (definition.group == group && !getHuman().hasTechnology(definition.weaponId)) {
                return definition.name;
            }
        }
        return null;
    }

    private void invalidateResearchChoices() {
        researchChoicesDirty = true;
    }

    public boolean isResearchTechnologySelected(String technology) {
        return selectedResearchTechnologies.contains(technology);
    }

    public List<String> getSelectedResearchTechnologies() {
        return Collections.unmodifiableList(
                new ArrayList<>(selectedResearchTechnologies));
    }

    public int getSelectedResearchCostMillions() {
        int total = 0;
        for (String technology : selectedResearchTechnologies) {
            total += getTechnologyCost(technology);
        }
        return total;
    }

    public int getTechnologyCost(String technology) {
        TechnologyCatalog.Definition definition = TechnologyCatalog.byName(technology);
        return definition == null ? 0 : definition.costMillions;
    }

    public String getTechnologyLabel(String technology) {
        TechnologyCatalog.Definition definition = TechnologyCatalog.byName(technology);
        return definition == null ? technology : definition.prettyName;
    }

    public String getSelectedTechnology() {
        return selectedResearchTechnologies.isEmpty()
                ? null : selectedResearchTechnologies.iterator().next();
    }

    public int getSelectedTargetPlayer() {
        return selectedTargetPlayer;
    }

    public int getSelectedTargetCity() {
        return selectedTargetCity;
    }

    public int getSelectedDiplomacyOption() {
        return selectedDiplomacyOption;
    }

    public String getDiplomacyOptionType(int optionIndex) {
        validateDiplomacyOption(optionIndex);
        return optionIndex < 3 ? "offer" : "demand";
    }

    public int getDiplomacyOptionAmount(int optionIndex) {
        validateDiplomacyOption(optionIndex);
        return DIPLOMACY_AMOUNT[optionIndex];
    }

    public int getDiplomacyOptionDuration(int optionIndex) {
        validateDiplomacyOption(optionIndex);
        return DIPLOMACY_DURATION[optionIndex];
    }

    public int getSelectedDiplomacyAmount() {
        return getDiplomacyOptionAmount(selectedDiplomacyOption);
    }

    public int getSelectedDiplomacyDuration() {
        return getDiplomacyOptionDuration(selectedDiplomacyOption);
    }

    private static void validateDiplomacyOption(int optionIndex) {
        if (optionIndex < 0 || optionIndex >= DIPLOMACY_AMOUNT.length) {
            throw new IllegalArgumentException("Diplomacy option must be 0..5");
        }
    }

    public void cycleDiplomacyOption(int direction) {
        if (direction != 0 && selectedAction == Action.DIPLOMACY) {
            selectedDiplomacyOption = Math.floorMod(selectedDiplomacyOption
                    + Integer.signum(direction), DIPLOMACY_AMOUNT.length);
        }
    }

    public void cycleDiplomacyTarget(int direction) {
        if (direction == 0 || selectedAction != Action.DIPLOMACY) {
            return;
        }
        for (int step = 1; step < players.length; step++) {
            int candidate = 1 + Math.floorMod(selectedTargetPlayer - 1
                    + Integer.signum(direction) * step, players.length - 1);
            if (players[candidate].alive) {
                selectedTargetPlayer = candidate;
                return;
            }
        }
    }

    public boolean canAcceptDiplomacy() {
        if (selectedAction != Action.DIPLOMACY || !isDiplomacyTargetAvailable(selectedTargetPlayer)) {
            return false;
        }
        return selectedDiplomacyOption >= 3
                || DIPLOMACY_AMOUNT[selectedDiplomacyOption] <= getHuman().turnMoneyMillions;
    }

    private boolean isDiplomacyTargetAvailable(int playerId) {
        // The prior offer is answered at turn resolution. Its recipient stays
        // selectable during planning until a ceasefire actually takes effect.
        return playerId > 0 && playerId < players.length && players[playerId].alive
                && !getHuman().hasCeasefireWith(playerId);
    }

    public DiplomacyProposal getPendingDiplomacyProposal(int targetPlayerId) {
        return playerById(targetPlayerId).pendingDiplomacy[0];
    }

    public DiplomacyProposal getPendingDiplomacyProposal(int targetPlayerId,
                                                          int proposerPlayerId) {
        return playerById(targetPlayerId).pendingDiplomacy[proposerPlayerId];
    }

    public DiplomacyProposal getPendingHumanDiplomacyProposal() {
        for (DiplomacyProposal proposal : players[0].pendingDiplomacyOrder) {
            if (proposal != null && proposal.proposerId > 0) {
                return proposal;
            }
        }
        return null;
    }

    public boolean canAcceptPendingHumanDiplomacy() {
        DiplomacyProposal proposal = getPendingHumanDiplomacyProposal();
        return proposal != null && (proposal.optionIndex < 3
                || getHuman().turnMoneyMillions >= DIPLOMACY_AMOUNT[proposal.optionIndex]);
    }

    /** Validates an interactive proposal request before adding it to the source queue. */
    public boolean submitDiplomacyProposal(int proposerPlayerId, int targetPlayerId,
                                           int optionIndex) {
        validateDiplomacyOption(optionIndex);
        if (proposerPlayerId == targetPlayerId || proposerPlayerId < 0
                || proposerPlayerId >= players.length || targetPlayerId < 0
                || targetPlayerId >= players.length) {
            return false;
        }
        PlayerState proposer = players[proposerPlayerId];
        PlayerState target = players[targetPlayerId];
        if (!proposer.alive || !target.alive || target.pendingDiplomacy[proposerPlayerId] != null
                || (!proposer.human
                && proposer.diplomacyOfferedLastTurn[targetPlayerId] > 0)
                || proposer.hasCeasefireWith(targetPlayerId)
                || (optionIndex < 3 && proposer.moneyMillions < DIPLOMACY_AMOUNT[optionIndex])) {
            return false;
        }
        recordDiplomacyProposal(proposer, target, optionIndex);
        return true;
    }

    /** Settles a committed proposal whose budget was checked before combat. */
    private void resolveDiplomacy(ActionOrder order) {
        int proposerPlayerId = order.playerId;
        int targetPlayerId = order.targetPlayerId;
        validateDiplomacyOption(order.diplomacyOption);
        if (proposerPlayerId == targetPlayerId || proposerPlayerId < 0
                || proposerPlayerId >= players.length || targetPlayerId < 0
                || targetPlayerId >= players.length) {
            return;
        }
        PlayerState proposer = players[proposerPlayerId];
        PlayerState target = players[targetPlayerId];
        // Settle the committed record even if this battle eliminated either
        // nation or an earlier answer established a ceasefire.
        recordDiplomacyProposal(proposer, target, order.diplomacyOption);
    }

    private void recordDiplomacyProposal(PlayerState proposer, PlayerState target,
                                         int optionIndex) {
        if (optionIndex < 3) {
            proposer.moneyMillions -= DIPLOMACY_AMOUNT[optionIndex];
        }
        DiplomacyProposal proposal = new DiplomacyProposal(proposer.id, optionIndex);
        target.pendingDiplomacy[proposer.id] = proposal;
        target.pendingDiplomacyOrder.add(proposal);
        proposer.diplomacyOfferedLastTurn[target.id] = 2;
        applyDiplomacySentRegard(proposer, target, optionIndex);
    }

    /** Resolves the current human-facing proposal using the target's available funds. */
    public boolean respondToDiplomacyProposal(boolean accept) {
        DiplomacyProposal proposal = getPendingHumanDiplomacyProposal();
        if (proposal == null) {
            return false;
        }
        if (accept && !canAcceptPendingHumanDiplomacy()) {
            return false;
        }
        // Presenter_interface.accept_pending_diplomacy reserves a demanded
        // payment in turnMoney immediately; the actual transfer is a result
        // on the next turn, after the opponents have chosen their actions.
        if (accept && proposal.optionIndex >= 3) {
            getHuman().turnMoneyMillions -= DIPLOMACY_AMOUNT[proposal.optionIndex];
        }
        removePendingDiplomacy(players[0], proposal);
        (accept ? acceptedHumanDiplomacy : rejectedHumanDiplomacy).add(proposal);
        return true;
    }

    private void settleHumanDiplomacyResponses() {
        for (DiplomacyProposal proposal : rejectedHumanDiplomacy) {
            resolveDiplomacyResponse(getHuman(), proposal, false, false);
        }
        for (DiplomacyProposal proposal : acceptedHumanDiplomacy) {
            resolveDiplomacyResponse(getHuman(), proposal, true, false);
        }
    }

    public WeaponId getSelectedAttackWeapon() {
        return selectedAttackWeapon;
    }

    /** Selects a stocked soldier or ready spy from the equipment panel. */
    public boolean selectAttackWeapon(WeaponId weaponName) {
        if (selectedAction != Action.ATTACK) {
            return false;
        }
        return configureAttack(selectedTargetPlayer, selectedTargetCity, weaponName);
    }

    /** Equipment preview must not depend on the previously selected map target. */
    public boolean previewAttackWeapon(WeaponId weaponName) {
        if (selectedAction != Action.ATTACK || !getAvailableAttackWeapons().contains(weaponName)) {
            return false;
        }
        selectedAttackWeapon = weaponName;
        checkpointEmptyAttackWeapon = false;
        return true;
    }

    public boolean selectDiplomacyTarget(int playerId) {
        if (selectedAction != Action.DIPLOMACY || !isDiplomacyTargetAvailable(playerId)) return false;
        selectedTargetPlayer = playerId;
        return true;
    }

    public boolean selectDiplomacyOption(int optionIndex) {
        if (selectedAction != Action.DIPLOMACY || optionIndex < 0
                || optionIndex >= DIPLOMACY_AMOUNT.length) return false;
        selectedDiplomacyOption = optionIndex;
        return true;
    }

    public boolean selectSpyBuilding(String building) {
        if (!isSelectedAttackSpy()) return false;
        for (String candidate : SPY_BUILDINGS) {
            if (candidate.equals(building)) {
                selectedSpyBuilding = building;
                return true;
            }
        }
        return false;
    }

    public WeaponId getSelectedPreparedCarrier() { return selectedPreparedCarrier; }
    public WeaponId getSelectedPreparedPayload() { return selectedPreparedPayload; }
    public WeaponId getSelectedDefenseWeapon() { return selectedDefenseWeapon; }

    /** Source cancelPreAttack discards the already consumed carrier without a refund. */
    public boolean cancelPreparedAttack() {
        if (selectedAction != Action.PREPARED_ATTACK || getHuman().preparedCarrierName == null
                || getHuman().preparedCarrierName == WeaponId.SHIP) return false;
        getHuman().preparedCarrierName = null;
        getHuman().preparedLaunchSlot = -1;
        cancelSelection();
        return true;
    }

    public int getSpyReadiness() {
        return getHuman().spyReadiness;
    }

    public String getSelectedSpyBuilding() {
        return selectedSpyBuilding;
    }

    public boolean isSelectedAttackSpy() {
        WeaponState weapon = getHuman().weapons.get(selectedAttackWeapon);
        return selectedAction == Action.ATTACK && weapon != null
                && weapon.definition.id.isSpy();
    }

    public void cycleSpyBuilding(int direction) {
        if (direction == 0 || !isSelectedAttackSpy()) {
            return;
        }
        int current = 0;
        for (int i = 0; i < SPY_BUILDINGS.length; i++) {
            if (SPY_BUILDINGS[i].equals(selectedSpyBuilding)) {
                current = i;
                break;
            }
        }
        int next = Math.floorMod(current + Integer.signum(direction), SPY_BUILDINGS.length);
        selectedSpyBuilding = SPY_BUILDINGS[next];
    }

    public List<WeaponId> getAvailableAttackWeapons() {
        List<WeaponId> available = new ArrayList<>();
        for (WeaponState weapon : getHuman().weapons.values()) {
            boolean soldier = weapon.definition.id.isSoldier();
            boolean readySpy = weapon.definition.id.isSpy()
                    && weapon.definition.level <= getHuman().spyReadiness / 25;
            if (weapon.active && availableWeaponStock(0, weapon) > 0
                    && (soldier || readySpy)) {
                available.add(weapon.definition.id);
            }
        }
        return Collections.unmodifiableList(available);
    }

    public boolean configureAttack(int targetPlayerId, int cityIndex, WeaponId weaponName) {
        if (selectedAction != Action.ATTACK || targetPlayerId <= 0
                || targetPlayerId >= players.length || cityIndex < 0 || cityIndex >= 5) {
            return false;
        }
        PlayerState target = players[targetPlayerId];
        CityState city = target.getCity(cityIndex);
        WeaponState weapon = getHuman().weapons.get(weaponName);
        boolean soldier = weapon != null && weapon.definition.id.isSoldier();
        if (!target.alive || totalPopulation(target) <= 0 || city == null
                || city.populationMillions <= 0
                || weapon == null || !weapon.active || availableWeaponStock(0, weapon) <= 0
                || (!soldier && !canUseSpy(getHuman(), weapon))
                || (soldier && target.hasCeasefireWith(getHuman().id))) {
            return false;
        }
        selectedTargetPlayer = targetPlayerId;
        selectedTargetCity = cityIndex;
        selectedAttackWeapon = weaponName;
        checkpointEmptyAttackWeapon = false;
        selectedActionTargetConfirmed = true;
        return true;
    }

    /** Available carrier stock that can be paired with a researched payload. */
    public List<WeaponId> getAvailablePreparedCarriers(int playerId) {
        PlayerState player = playerById(playerId);
        List<WeaponId> available = new ArrayList<>();
        for (WeaponState weapon : player.weapons.values()) {
            if (isCarrier(weapon) && weapon.active
                    && availableWeaponStock(playerId, weapon) > 0
                    && !getAvailablePreparedPayloads(playerId,
                    weapon.definition.id).isEmpty()) {
                available.add(weapon.definition.id);
            }
        }
        return Collections.unmodifiableList(available);
    }

    /** Whether this stock routes to Prepared Attack, before releasing an older order. */
    public boolean isPreparedAttackEquipmentChoice(WeaponId weaponName) {
        PlayerState human = getHuman();
        WeaponState weapon = human.weapons.get(weaponName);
        return human.preparedCarrierName == null ? isCarrier(weapon)
                : isCompatiblePayload(human.weapons.get(human.preparedCarrierName), weapon);
    }

    /** Human stock selection permits preparing a carrier before acquiring its payload. */
    public List<WeaponId> getAvailablePreparedCarrierStock(int playerId) {
        PlayerState player = playerById(playerId);
        List<WeaponId> available = new ArrayList<>();
        for (WeaponState weapon : player.weapons.values()) {
            if (isCarrier(weapon) && weapon.active && availableWeaponStock(playerId, weapon) > 0)
                available.add(weapon.definition.id);
        }
        return Collections.unmodifiableList(available);
    }

    /** Compatible stocked payloads for a carrier, in source catalog order. */
    public List<WeaponId> getAvailablePreparedPayloads(int playerId, WeaponId carrierName) {
        PlayerState player = playerById(playerId);
        WeaponState carrier = player.weapons.get(carrierName);
        List<WeaponId> available = new ArrayList<>();
        if (!isCarrier(carrier)) {
            return Collections.unmodifiableList(available);
        }
        for (WeaponState payload : player.weapons.values()) {
            if (isCompatiblePayload(carrier, payload) && payload.active
                    && availableWeaponStock(playerId, payload) > 0) {
                available.add(payload.definition.id);
            }
        }
        return Collections.unmodifiableList(available);
    }

    /** Anti-air and anti-rocket stocks available for a source defense action. */
    public List<WeaponId> getAvailableDefenseWeapons(int playerId) {
        PlayerState player = playerById(playerId);
        List<WeaponId> available = new ArrayList<>(2);
        addAvailableDefense(player, WeaponId.ANTI_AIR, available);
        addAvailableDefense(player, WeaponId.ANTI_ROCKET, available);
        return Collections.unmodifiableList(available);
    }

    /** Best stocked counter for any enemy carrier currently in launch-ready state. */
    public WeaponId getCounterWeaponForPreparedThreat(int defenderId) {
        for (int attackerId : getPreparedThreatPlayerIds(defenderId)) {
            WeaponId counter = getCounterWeaponForThreat(defenderId, attackerId);
            if (counter != null) {
                return counter;
            }
        }
        return null;
    }

    /** Counter weapon for one specific prepared enemy, or null if no counter is ready. */
    public WeaponId getCounterWeaponForThreat(int defenderId, int attackerId) {
        if (attackerId < 0 || attackerId >= players.length) {
            return null;
        }
        PlayerState defender = playerById(defenderId);
        PlayerState attacker = players[attackerId];
        if (!attacker.alive || attacker.id == defenderId
                || defender.hasCeasefireWith(attacker.id)
                || attacker.preparedCarrierName == null) {
            return null;
        }
        WeaponState carrier = attacker.weapons.get(attacker.preparedCarrierName);
        if (carrier == null || carrier.definition.counteredBy == null) {
            return null;
        }
        WeaponState counter = defender.weapons.get(carrier.definition.counteredBy);
        return counter != null && counter.active && counter.inStock > 0
                ? counter.definition.id : null;
    }

    /** Living, non-ceasefire opponents with a carrier currently prepared to launch. */
    public List<Integer> getPreparedThreatPlayerIds(int defenderId) {
        PlayerState defender = playerById(defenderId);
        List<Integer> threats = new ArrayList<>();
        for (PlayerState attacker : players) {
            if (attacker.alive && attacker.id != defenderId
                    && !defender.hasCeasefireWith(attacker.id)
                    && attacker.preparedCarrierName != null) {
                threats.add(attacker.id);
            }
        }
        return Collections.unmodifiableList(threats);
    }

    private void addAvailableDefense(PlayerState player, WeaponId name,
                                     List<WeaponId> destination) {
        WeaponState weapon = player.weapons.get(name);
        if (weapon != null && weapon.active
                && availableWeaponStock(player.id, weapon) > 0) {
            destination.add(name);
        }
    }

    private void resetSelectedDefenseWeapon() {
        List<WeaponId> available = getAvailableDefenseWeapons(0);
        checkpointEmptyDefenseWeapon = available.isEmpty();
        selectedDefenseWeapon = checkpointEmptyDefenseWeapon ? null : available.get(0);
    }

    /** Selects a carrier for the first half of a strike. */
    public boolean configurePreparedCarrier(WeaponId carrierName) {
        if (selectedAction != Action.PREPARED_ATTACK || getHuman().preparedCarrierName != null
                || !getAvailablePreparedCarrierStock(0).contains(carrierName)) {
            return false;
        }
        selectedPreparedCarrier = carrierName;
        selectedPreparedPayload = null;
        selectedShipStrikes.clear();
        return true;
    }

    /** Selects the target and payload for a previously prepared strike. */
    public boolean configurePreparedLaunch(int targetPlayerId, int cityIndex,
                                           WeaponId payloadName) {
        if (selectedAction != Action.PREPARED_ATTACK
                || getHuman().preparedCarrierName == null
                || targetPlayerId <= 0 || targetPlayerId >= players.length
                || cityIndex < 0 || cityIndex >= 5) {
            return false;
        }
        PlayerState target = players[targetPlayerId];
        CityState city = target.getCity(cityIndex);
        WeaponState carrier = getHuman().weapons.get(getHuman().preparedCarrierName);
        WeaponState payload = getHuman().weapons.get(payloadName);
        if (!target.alive || city == null || city.populationMillions <= 0
                || target.hasCeasefireWith(0)
                || carrier == null || carrier.definition.id == WeaponId.SHIP
                || !isCompatiblePayload(carrier, payload) || !payload.active
                || availableWeaponStock(0, payload) <= 0) {
            return false;
        }
        selectedPreparedCarrier = getHuman().preparedCarrierName;
        selectedPreparedPayload = payloadName;
        selectedTargetPlayer = targetPlayerId;
        selectedTargetCity = cityIndex;
        selectedActionTargetConfirmed = true;
        return true;
    }

    /** Adds one same-nation payload/city pair for a prepared carrier ship. */
    public boolean configurePreparedShipStrike(int targetPlayerId, int cityIndex,
                                                WeaponId payloadName) {
        if (selectedAction != Action.PREPARED_ATTACK
                || getHuman().preparedCarrierName == null
                || targetPlayerId <= 0 || targetPlayerId >= players.length
                || cityIndex < 0 || cityIndex >= 5) {
            return false;
        }
        PlayerState target = players[targetPlayerId];
        CityState city = target.getCity(cityIndex);
        WeaponState carrier = getHuman().weapons.get(getHuman().preparedCarrierName);
        WeaponState payload = getHuman().weapons.get(payloadName);
        if (carrier == null || carrier.definition.id != WeaponId.SHIP
                || !target.alive || city == null || city.populationMillions <= 0
                || target.hasCeasefireWith(0)
                || !selectedShipStrikes.isEmpty()
                && selectedShipStrikes.get(0).targetPlayerId != targetPlayerId
                || !isCompatiblePayload(carrier, payload) || !payload.active
                || availableShipPayloadStock(payloadName,
                selectedShipStrikes.size() == 3) <= 0) {
            return false;
        }
        if (selectedShipStrikes.size() == 3) {
            selectedShipStrikes.remove(0);
        }
        selectedShipStrikes.add(new ShipStrike(targetPlayerId, cityIndex, payloadName));
        selectedPreparedCarrier = getHuman().preparedCarrierName;
        selectedPreparedPayload = null;
        selectedTargetPlayer = targetPlayerId;
        selectedTargetCity = cityIndex;
        return true;
    }

    private int availableShipPayloadStock(WeaponId payloadName, boolean replacingOldest) {
        WeaponState payload = getHuman().weapons.get(payloadName);
        if (payload == null) {
            return 0;
        }
        int selected = 0;
        for (ShipStrike strike : selectedShipStrikes) {
            if (strike.payloadName.equals(payloadName)) {
                selected++;
            }
        }
        if (replacingOldest && selectedShipStrikes.get(0).payloadName.equals(payloadName)) {
            selected--;
        }
        return availableWeaponStock(0, payload) - selected;
    }

    public int getSelectedShipStrikeCount() {
        return selectedShipStrikes.size();
    }

    /** Read-only count for source city markers without allocating a list view. */
    public int getSelectedShipCityUseCount(int playerId, int cityIndex) {
        int count = 0;
        for (int index = 0; index < selectedShipStrikes.size(); index++) {
            ShipStrike strike = selectedShipStrikes.get(index);
            if (strike.targetPlayerId == playerId && strike.cityIndex == cityIndex) count++;
        }
        return count;
    }

    /** Source userSelectedShipCityPlrNum, without allocating a list view while drawing. */
    public int getSelectedShipTargetPlayerId() {
        return selectedShipStrikes.isEmpty() ? -1 : selectedShipStrikes.get(0).targetPlayerId;
    }

    /** Current preview reservations for one ship payload, without a list wrapper. */
    public int getSelectedShipPayloadUseCount(WeaponId payloadName) {
        int count = 0;
        for (int index = 0; index < selectedShipStrikes.size(); index++) {
            if (selectedShipStrikes.get(index).payloadName.equals(payloadName)) count++;
        }
        return count;
    }

    public List<ShipStrike> getSelectedShipStrikes() {
        return Collections.unmodifiableList(selectedShipStrikes);
    }

    /** Chooses an anti-air or anti-rocket device for this turn's defense slot. */
    public boolean configureDefense(WeaponId weaponName) {
        if (selectedAction != Action.DEFENSE
                || !getAvailableDefenseWeapons(0).contains(weaponName)) {
            return false;
        }
        selectedDefenseWeapon = weaponName;
        checkpointEmptyDefenseWeapon = false;
        return true;
    }

    public boolean canAcceptPreparedAttack() {
        if (selectedAction != Action.PREPARED_ATTACK) {
            return false;
        }
        if (getHuman().preparedCarrierName == null) {
            return selectedPreparedCarrier != null
                    && getAvailablePreparedCarrierStock(0).contains(selectedPreparedCarrier);
        }
        WeaponState carrier = getHuman().weapons.get(getHuman().preparedCarrierName);
        if (carrier != null && carrier.definition.id == WeaponId.SHIP) {
            return canAcceptPreparedShipAttack();
        }
        PlayerState target = selectedTargetPlayer > 0 && selectedTargetPlayer < players.length
                ? players[selectedTargetPlayer] : null;
        CityState city = target == null ? null : target.getCity(selectedTargetCity);
        WeaponState payload = getHuman().weapons.get(selectedPreparedPayload);
        return target != null && target.alive && city != null && city.populationMillions > 0
                && !target.hasCeasefireWith(0)
                && isCompatiblePayload(carrier, payload) && payload.active
                && availableWeaponStock(0, payload) > 0;
    }

    private boolean canAcceptPreparedShipAttack() {
        if (selectedShipStrikes.isEmpty() || selectedShipStrikes.size() > 3) {
            return false;
        }
        int targetId = selectedShipStrikes.get(0).targetPlayerId;
        PlayerState target = playerById(targetId);
        WeaponState carrier = getHuman().weapons.get(getHuman().preparedCarrierName);
        if (!target.alive || target.hasCeasefireWith(0) || carrier == null) {
            return false;
        }
        Map<WeaponId, Integer> selectedPayloads = new LinkedHashMap<>();
        for (ShipStrike strike : selectedShipStrikes) {
            CityState city = target.getCity(strike.cityIndex);
            WeaponState payload = getHuman().weapons.get(strike.payloadName);
            if (strike.targetPlayerId != targetId || city == null
                    || city.populationMillions <= 0
                    || !isCompatiblePayload(carrier, payload)
                    || !payload.active) {
                return false;
            }
            Integer count = selectedPayloads.get(strike.payloadName);
            selectedPayloads.put(strike.payloadName, count == null ? 1 : count + 1);
        }
        for (Map.Entry<WeaponId, Integer> selected : selectedPayloads.entrySet()) {
            WeaponState payload = getHuman().weapons.get(selected.getKey());
            if (availableWeaponStock(0, payload) < selected.getValue()) {
                return false;
            }
        }
        return true;
    }

    public boolean canAcceptDefense() {
        return selectedAction == Action.DEFENSE && selectedDefenseWeapon != null
                && getAvailableDefenseWeapons(0).contains(selectedDefenseWeapon);
    }

    static boolean isCarrier(WeaponState weapon) {
        if (weapon == null) {
            return false;
        }
        return weapon.definition.id.isCarrier();
    }

    static boolean isCompatiblePayload(WeaponState carrier, WeaponState payload) {
        if (!isCarrier(carrier) || payload == null) {
            return false;
        }
        if (carrier.definition.id == WeaponId.SPACE) {
            return payload.definition.id == WeaponId.SPECIAL_LOAD;
        }
        return payload.definition.id.isRocketLoad()
                && payload.definition.level <= carrier.definition.level;
    }

    public void cycleAttackTarget(int direction) {
        if (direction == 0 || selectedAction != Action.ATTACK) {
            return;
        }
        for (int step = 1; step < players.length; step++) {
            int candidate = 1 + Math.floorMod(selectedTargetPlayer - 1
                    + Integer.signum(direction) * step, players.length - 1);
            PlayerState player = players[candidate];
            if (!player.alive) {
                continue;
            }
            int cityIndex = firstPopulatedCity(player, selectedTargetCity);
            if (cityIndex >= 0) {
                configureAttack(candidate, cityIndex, selectedAttackWeapon);
                return;
            }
        }
    }

    public void cycleAttackCity(int direction) {
        if (direction == 0 || selectedAction != Action.ATTACK || isSelectedAttackSpy()) {
            return;
        }
        PlayerState target = players[selectedTargetPlayer];
        for (int step = 1; step <= target.cities.size(); step++) {
            int cityIndex = Math.floorMod(selectedTargetCity
                    + Integer.signum(direction) * step, target.cities.size());
            CityState city = target.getCity(cityIndex);
            if (city.populationMillions > 0) {
                configureAttack(selectedTargetPlayer, cityIndex, selectedAttackWeapon);
                return;
            }
        }
    }

    public void cycleAttackWeapon(int direction) {
        if (direction == 0 || selectedAction != Action.ATTACK) {
            return;
        }
        List<WeaponId> available = getAvailableAttackWeapons();
        if (available.isEmpty()) {
            return;
        }
        int current = available.indexOf(selectedAttackWeapon);
        int next = Math.floorMod((current < 0 ? 0 : current)
                + Integer.signum(direction), available.size());
        configureAttack(selectedTargetPlayer, selectedTargetCity, available.get(next));
    }

    private static int firstPopulatedCity(PlayerState player, int preferredIndex) {
        for (int offset = 0; offset < player.cities.size(); offset++) {
            int index = Math.floorMod(preferredIndex + offset, player.cities.size());
            if (player.getCity(index).populationMillions > 0) {
                return index;
            }
        }
        return -1;
    }

    public boolean canAcceptAttack() {
        PlayerState target = selectedTargetPlayer > 0 && selectedTargetPlayer < players.length
                ? players[selectedTargetPlayer] : null;
        CityState city = target == null ? null : target.getCity(selectedTargetCity);
        WeaponState weapon = getHuman().weapons.get(selectedAttackWeapon);
        return target != null && target.alive && totalPopulation(target) > 0 && city != null
                && city.populationMillions > 0
                && weapon != null && weapon.active
                && availableWeaponStock(0, weapon) > 0
                && (weapon.definition.id.isSoldier()
                ? !target.hasCeasefireWith(getHuman().id)
                : canUseSpy(getHuman(), weapon));
    }

    private void resetSelectedAttackWeapon() {
        List<WeaponId> available = getAvailableAttackWeapons();
        checkpointEmptyAttackWeapon = available.isEmpty();
        selectedAttackWeapon = checkpointEmptyAttackWeapon ? null : available.get(0);
    }

    /** Stock already marked in-use by queued source turn actions. */
    private int availableWeaponStock(int playerId, WeaponState weapon) {
        if (weapon == null) {
            return 0;
        }
        int reserved = 0;
        for (ActionOrder order : queuedActions) {
            if (order.playerId != playerId) {
                continue;
            }
            if ((order.action == Action.ATTACK || order.action == Action.DEFENSE
                    || (order.action == Action.PREPARED_ATTACK && order.prepareCarrier))
                    && weapon.definition.id.equals(order.weaponName)) {
                reserved++;
            }
            if (order.action == Action.PREPARED_ATTACK) {
                if (weapon.definition.id.equals(order.payloadName)) {
                    reserved++;
                }
                for (ShipStrike strike : order.shipStrikes) {
                    if (weapon.definition.id.equals(strike.payloadName)) {
                        reserved++;
                    }
                }
            }
        }
        return Math.max(0, weapon.inStock - reserved);
    }

    public int getCityPopulationMillions(int playerId, int cityIndex) {
        CityState city = playerById(playerId).getCity(cityIndex);
        if (city == null) {
            throw new IllegalArgumentException("Invalid city index");
        }
        return city.populationMillions;
    }

    public String getSelectedProductionCategory() {
        return selectedProductionCategory;
    }

    public int getSelectedProductionPercent() {
        return getProductionPercent(selectedProductionCategory);
    }

    public int getProductionPercent(String category) {
        Integer percent = selectedProductionPercentages.get(category);
        return percent == null ? 0 : percent;
    }

    public int getSelectedProductionMaximumPercent() {
        return getProductionMaximumPercent(selectedProductionCategory);
    }

    private int getProductionMaximumPercent(String category) {
        int allocatedElsewhere = 0;
        for (Map.Entry<String, Integer> allocation : selectedProductionPercentages.entrySet()) {
            if (!allocation.getKey().equals(category)) {
                allocatedElsewhere += allocation.getValue();
            }
        }
        return Math.max(0, 100 - allocatedElsewhere);
    }

    public int getSelectedProductionAllocatedPercent() {
        int total = 0;
        for (Integer percent : selectedProductionPercentages.values()) {
            total += percent;
        }
        return total;
    }

    public Map<String, Integer> getSelectedProductionInvestments() {
        return Collections.unmodifiableMap(
                new LinkedHashMap<>(selectedProductionPercentages));
    }

    public int getSelectedProductionBudgetMillions() {
        return sourceProductionBudgetMillions(getHuman().turnMoneyMillions,
                getSelectedProductionPercent());
    }

    /** Exact source slider row value before the action reserves its total. */
    public double getProductionSliderBudgetMillions(String category) {
        return (getHuman().turnMoneyMillions / 100.0d) * getProductionPercent(category);
    }

    public double getSelectedProductionSliderBudgetMillions() {
        return getProductionSliderBudgetMillions(selectedProductionCategory);
    }

    /** Source display rounds its percentage total independently of reservation. */
    public int getSelectedProductionSliderDisplayTotalBudgetMillions() {
        return (int) Math.round((getHuman().turnMoneyMillions / 100.0d)
                * getSelectedProductionAllocatedPercent());
    }

    public int getSelectedProductionTotalBudgetMillions() {
        if (selectedProductionUsesSlider) {
            double total = 0d;
            // TurnAction.productionMoneySpend enumerates the source rows in
            // reverse display order, then the phone UI reserves the rounded sum.
            for (String category : SOURCE_PRODUCTION_REVERSE_ORDER) {
                total += getProductionSliderBudgetMillions(category);
            }
            return (int) Math.round(total);
        }
        return getSelectedProductionSliderDisplayTotalBudgetMillions();
    }

    /** Floored allocation used by AI and the existing scripted entry, not the human slider. */
    public static int sourceProductionBudgetMillions(int turnMoneyMillions, int percentage) {
        return (int) Math.floor((turnMoneyMillions / 100.0d) * percentage);
    }

    public int getTurnMoneyMillions() {
        return getHuman().turnMoneyMillions;
    }

    public boolean acceptSelectedAction() {
        if (selectedAction == null || queuedActions.size() >= MAX_TURN_ACTIONS) {
            return false;
        }
        if (isHumanActionControlBioloaded(selectedAction)) {
            addMessage(selectedAction.label + " is unavailable due to biological contamination.");
            return false;
        }
        int reserved = 0;
        if (selectedAction == Action.RESEARCH) {
            if (selectedResearchTechnologies.isEmpty()) {
                addMessage("Choose an available technology to research.");
                return false;
            }
            for (String technology : selectedResearchTechnologies) {
                if (!isResearchAvailable(technology)) {
                    addMessage("Choose an available technology to research.");
                    return false;
                }
            }
            reserved = getSelectedResearchCostMillions();
        } else if (selectedAction == Action.PRODUCTION) {
            // The authored footer requires a nonempty slider draft.
            if (selectedProductionUsesSlider && selectedProductionPercentages.isEmpty()) return false;
            if (!selectedProductionPercentages.isEmpty()) {
                for (Map.Entry<String, Integer> investment
                        : selectedProductionPercentages.entrySet()) {
                    if (!isProductionGroupUnlocked(getHuman(),
                            productionGroup(investment.getKey()))) {
                        addMessage("You have not yet invented this Technology");
                        return false;
                    }
                }
                reserved = getSelectedProductionTotalBudgetMillions();
            }
        } else if (selectedAction == Action.ATTACK && !canAcceptAttack()) {
            addMessage("Choose a living target city and an available unit.");
            return false;
        } else if (selectedAction == Action.PREPARED_ATTACK
                && !canAcceptPreparedAttack()) {
            addMessage(getHuman().preparedCarrierName == null
                    ? "Choose an available carrier to prepare."
                    : "Choose a living target city and compatible payload.");
            return false;
        } else if (selectedAction == Action.DEFENSE && !canAcceptDefense()) {
            addMessage("Choose available anti-air or anti-rocket defense stock.");
            return false;
        } else if (selectedAction == Action.PROPAGANDA && !canAcceptPropaganda()) {
            addMessage("Choose a living opponent and a populated city.");
            return false;
        } else if (selectedAction == Action.DIPLOMACY && !canAcceptDiplomacy()) {
            addMessage("Choose a living nation and an affordable diplomacy option.");
            return false;
        } else if (selectedAction == Action.DIPLOMACY
                && selectedDiplomacyOption < 3) {
            reserved = DIPLOMACY_AMOUNT[selectedDiplomacyOption];
        }
        // Source free/stock actions do not compare their zero cost with a
        // negative balance left by previously accepted diplomacy payments.
        if (reserved != 0 && reserved > getHuman().turnMoneyMillions) {
            addMessage("The selected action exceeds the remaining budget.");
            return false;
        }
        Map<String, Integer> productionBudgets = new LinkedHashMap<>();
        if (selectedAction == Action.PRODUCTION) {
            for (String category : STARTING_PRODUCTION_CATEGORIES) {
                int percent = getProductionPercent(category);
                if (percent > 0) {
                    productionBudgets.put(category,
                            sourceProductionBudgetMillions(
                                    getHuman().turnMoneyMillions, percent));
                }
            }
        }
        List<String> technologies = new ArrayList<>();
        if (selectedAction == Action.RESEARCH) {
            for (TechnologyCatalog.Definition definition : TechnologyCatalog.all()) {
                if (selectedResearchTechnologies.contains(definition.name)) {
                    technologies.add(definition.name);
                }
            }
        }
        ActionOrder order = new ActionOrder(0, selectedAction, productionBudgets,
                technologies, reserved,
                selectedTargetPlayer, selectedTargetCity,
                selectedAction == Action.PREPARED_ATTACK
                        ? selectedPreparedCarrier : (selectedAction == Action.DEFENSE
                        ? selectedDefenseWeapon : selectedAttackWeapon),
                selectedPreparedPayload,
                selectedAction == Action.PREPARED_ATTACK
                        && getHuman().preparedCarrierName == null,
                selectedSpyBuilding, selectedDiplomacyOption, selectedShipStrikes);
        if (selectedAction == Action.DEFENSE) {
            order.checkpointEmptyWeapon = checkpointEmptyDefenseWeapon;
        } else if (selectedAction != Action.PREPARED_ATTACK) {
            order.checkpointEmptyWeapon = checkpointEmptyAttackWeapon;
        }
        if (selectedAction == Action.PRODUCTION && selectedProductionUsesSlider) {
            order.sliderProductionBudgets = new LinkedHashMap<>();
            for (String category : STARTING_PRODUCTION_CATEGORIES) {
                int percent = getProductionPercent(category);
                if (percent > 0) order.sliderProductionBudgets.put(category,
                        getProductionSliderBudgetMillions(category));
            }
        }
        order.humanActionSlot = getNextActionSlot();
        queuedActions.add(order.humanActionSlot, order);
        if (selectedAction == Action.RESEARCH) {
            invalidateResearchChoices();
        }
        getHuman().turnMoneyMillions -= reserved;
        selectedAction = null;
        selectedActionTargetConfirmed = false;
        selectedResearchTechnologies.clear();
        resetTargetFromMapSelection();
        resetSelectedAttackWeapon();
        selectedPreparedCarrier = null;
        selectedPreparedPayload = null;
        selectedShipStrikes.clear();
        resetSelectedDefenseWeapon();
        selectedDiplomacyOption = 0;
        resetProductionSelection();
        return true;
    }

    public void cancelSelection() {
        selectedAction = null;
        selectedActionTargetConfirmed = false;
        selectedResearchTechnologies.clear();
        resetTargetFromMapSelection();
        resetSelectedAttackWeapon();
        resetProductionSelection();
        selectedDiplomacyOption = 0;
        selectedPreparedCarrier = null;
        selectedPreparedPayload = null;
        selectedShipStrikes.clear();
        selectedDefenseWeapon = null;
        checkpointEmptyDefenseWeapon = false;
        selectedSpyBuilding = "spyCenter";
    }

    private void resetProductionSelection() {
        selectedProductionPercentages.clear();
        selectedProductionCategory = "soldier";
        selectedProductionUsesSlider = false;
    }

    private void resetTargetFromMapSelection() {
        CityState mapCity = selectedMapCityOwner > 0
                && selectedMapCityOwner < players.length
                && selectedMapCityIndex >= 0 && selectedMapCityIndex < 5
                ? players[selectedMapCityOwner].getCity(selectedMapCityIndex) : null;
        boolean mapCityIsTargetable = mapCity != null
                && players[selectedMapCityOwner].alive && mapCity.populationMillions > 0;
        if (mapCityIsTargetable) {
            selectedTargetPlayer = selectedMapCityOwner;
            selectedTargetCity = selectedMapCityIndex;
            return;
        }
        selectedTargetPlayer = selectedIsland > 0 && selectedIsland < players.length
                && players[selectedIsland].alive
                ? selectedIsland : firstLivingOpponentId();
        selectedTargetCity = 0;
    }

    private int firstLivingOpponentId() {
        for (int playerId = 1; playerId < players.length; playerId++) {
            if (players[playerId].alive) {
                return playerId;
            }
        }
        return 1;
    }

    public void removeQueuedAction(int slot) {
        ActionOrder removed = queuedOrderAt(slot);
        if (removed != null) {
            queuedActions.remove(removed);
            if (removed.action == Action.RESEARCH) {
                invalidateResearchChoices();
            }
            getHuman().turnMoneyMillions = Math.min(getHuman().moneyMillions,
                    getHuman().turnMoneyMillions + removed.reservedMillions);
        }
    }

    public void clearQueuedActions() {
        queuedActions.clear();
        invalidateResearchChoices();
        getHuman().turnMoneyMillions = getHuman().moneyMillions;
        cancelSelection();
    }

    public int getQueuedActionCount() {
        return queuedActions.size();
    }

    public Action getQueuedAction(int slot) {
        ActionOrder order = queuedOrderAt(slot);
        return order == null ? null : order.action;
    }

    /** Read-only target data for source battlefield order markers. */
    public int getQueuedTargetPlayer(int slot) {
        ActionOrder order = queuedOrderAt(slot);
        return order == null ? -1 : order.targetPlayerId;
    }

    public int getQueuedTargetCity(int slot) {
        ActionOrder order = queuedOrderAt(slot);
        return order == null ? -1 : order.targetCityIndex;
    }

    public WeaponId getQueuedWeaponName(int slot) {
        ActionOrder order = queuedOrderAt(slot);
        return order == null ? null : order.weaponName;
    }

    public boolean isQueuedCarrierPreparation(int slot) {
        ActionOrder order = queuedOrderAt(slot);
        return order != null && order.prepareCarrier;
    }

    public int getQueuedShipStrikeCount(int slot) {
        ActionOrder order = queuedOrderAt(slot);
        return order == null ? 0 : order.shipStrikes.size();
    }

    public int getQueuedShipStrikePlayer(int slot, int strikeIndex) {
        ActionOrder order = queuedOrderAt(slot);
        return order == null || strikeIndex < 0 || strikeIndex >= order.shipStrikes.size()
                ? -1 : order.shipStrikes.get(strikeIndex).targetPlayerId;
    }

    public int getQueuedShipStrikeCity(int slot, int strikeIndex) {
        ActionOrder order = queuedOrderAt(slot);
        return order == null || strikeIndex < 0 || strikeIndex >= order.shipStrikes.size()
                ? -1 : order.shipStrikes.get(strikeIndex).cityIndex;
    }

    public int getResourceIncomeMillions() {
        return resourceIncome(players[0]);
    }

    public int getResourceIncomeMillions(int playerId) {
        if (playerId < 0 || playerId >= players.length) {
            throw new IllegalArgumentException("Invalid player index");
        }
        return resourceIncome(players[playerId]);
    }

    private int resourceIncome(PlayerState player) {
        int[] divisors = player.human ? PLAYER_RESOURCE_DIVISOR : ENEMY_RESOURCE_DIVISOR;
        return Math.round((float) player.populationMillions / divisors[difficulty]);
    }

    /** Source Player.getNextTurnAction returns the first unassigned fixed slot. */
    public int getNextActionSlot() {
        for (int slot = 0; slot < MAX_TURN_ACTIONS; slot++) {
            if (queuedOrderAt(slot) == null) return slot;
        }
        return -1;
    }

    private ActionOrder queuedOrderAt(int slot) {
        if (slot < 0 || slot >= MAX_TURN_ACTIONS) return null;
        for (ActionOrder order : queuedActions) {
            if (order.humanActionSlot == slot) return order;
        }
        return null;
    }

    /** Sub_Presenter_interface previews the source gain after its ten-point upkeep. */
    public int getMassMediaPreviewGain() {
        return Math.max(0, Math.min(100 - getHuman().religion,
                PLAYER_RELIGION_ADDITION[difficulty] - 10));
    }

    public int getMassMediaGain() {
        return PLAYER_RELIGION_ADDITION[difficulty];
    }

    public int getMassMediaGain(int playerId) {
        if (playerId < 0 || playerId >= players.length) {
            throw new IllegalArgumentException("Invalid player index");
        }
        return (players[playerId].human ? PLAYER_RELIGION_ADDITION : ENEMY_RELIGION_ADDITION)
                [difficulty];
    }

    public int getWeaponStock(int playerId, WeaponId name) {
        PlayerState player = playerById(playerId);
        WeaponState weapon = player.weapons.get(name);
        return weapon == null ? 0 : weapon.inStock;
    }

    public boolean isWeaponActive(int playerId, WeaponId name) {
        PlayerState player = playerById(playerId);
        WeaponState weapon = player.weapons.get(name);
        return weapon != null && weapon.active;
    }

    /** Returns whether a weapon is temporarily unavailable due to biological contamination. */
    public boolean isWeaponBioloaded(int playerId, WeaponId name) {
        WeaponState weapon = playerById(playerId).weapons.get(name);
        return weapon != null && weapon.bioloaded;
    }

    /** Available human stock excludes already queued orders, as source inUse does. */
    public int getAvailableWeaponStock(int playerId, WeaponId name) {
        PlayerState player = playerById(playerId);
        WeaponState weapon = player.weapons.get(name);
        return weapon == null ? 0 : Math.max(0, availableWeaponStock(playerId, weapon));
    }

    public int getWeaponStock(WeaponId name) {
        return getWeaponStock(0, name);
    }

    private PlayerState playerById(int playerId) {
        if (playerId < 0 || playerId >= players.length) {
            throw new IllegalArgumentException("Invalid player index");
        }
        return players[playerId];
    }

    public List<String> getMessages() {
        return getMessages(0);
    }

    /** Returns the Flash shortMSG_arr equivalent for the requested player. */
    public List<String> getMessages(int playerId) {
        return playerById(playerId).shortMessagesView;
    }

    public String getLatestMessage() {
        List<String> humanMessages = getHuman().shortMessages;
        return humanMessages.isEmpty() ? "Choose two actions, then confirm."
                : humanMessages.get(humanMessages.size() - 1);
    }

    private void addMessage(String message) {
        addMessage(getHuman(), message);
    }

    private void addMessage(PlayerState player, String message) {
        player.shortMessages.add(message);
    }

    /** Returns the combat outcomes from the most recently resolved turn. */
    public List<CombatEvent> getLastTurnCombatEvents() {
        return Collections.unmodifiableList(lastTurnCombatEvents);
    }

    /** Returns canonical source action-group/player/slot battle records for the last turn. */
    public List<BattlePresentationRecord> getLastTurnBattleRecords() {
        return Collections.unmodifiableList(new ArrayList<>(lastTurnBattleRecords));
    }

    /**
     * Reverse-resolution outcome view retained for compatibility.
     * This is not the source's physical Unit construction order.
     */
    @Deprecated
    public List<CombatEvent> getLastTurnCombatEventsInSourcePresentationOrder() {
        List<CombatEvent> presentationOrder = new ArrayList<>(lastTurnCombatEvents);
        Collections.reverse(presentationOrder);
        return Collections.unmodifiableList(presentationOrder);
    }

    /**
     * Battle groups turn-result records before building its reverse spawn array;
     * Presenter reverses that array again. Keep each record's resolved payload
     * order while following its source action-group/player/slot start number.
     */
    public List<CombatEvent> getLastTurnCombatEventsInUnitConstructionOrder() {
        List<CombatEvent> events = new ArrayList<>(lastTurnCombatEvents);
        events.sort((left, right) -> Integer.compare(left.battleStartNum, right.battleStartNum));
        return Collections.unmodifiableList(events);
    }

    /** Returns resolved spy missions from the latest turn in source order. */
    public List<SpyMissionEvent> getLastTurnSpyMissions() {
        return Collections.unmodifiableList(lastTurnSpyMissions);
    }

    /** Returns resolved propaganda city effects from the latest turn in source order. */
    public List<PropagandaEvent> getLastTurnPropagandaEvents() {
        return Collections.unmodifiableList(lastTurnPropagandaEvents);
    }

    /** Returns source-ordered original action-building clips for the last turn. */
    public List<ActionBuildingEvent> getLastTurnActionBuildings() {
        return Collections.unmodifiableList(lastTurnActionBuildings);
    }

    /**
     * Copies the reference-compatible RNG state for deterministic battle presentation.
     * Presentation draws remain isolated from future simulation turns.
     */
    public ReferenceRandom createPresentationRandomCopy() {
        return ((ReferenceRandom) random).copy();
    }

    /** SetupMenu.restart inherits the resolved game's RNG, independent of score animation. */
    public GameSetup createRestartSetup() {
        return new GameSetup(((ReferenceRandom) random).copy());
    }

    /** Returns a private copy of the match-start score-animation stream. */
    public ReferenceRandom createOutcomePresentationRandomCopy() {
        if (initialOutcomeRandom == null) {
            throw new IllegalStateException("Outcome playback requires reference-compatible random");
        }
        return initialOutcomeRandom.copy();
    }

    /**
     * Copies the source battle's pre-route random stream, after script timer and
     * result draws but before later production/research updates. The live turn
     * RNG and this retained snapshot are never advanced by presentation code.
     * Available for resolved turns using the reference-compatible stream.
     */
    public ReferenceRandom createBattlePresentationRandomCopy() {
        if (lastTurnBattleRandom == null) {
            throw new IllegalStateException("No resolved reference-random battle presentation");
        }
        return lastTurnBattleRandom.copy();
    }

    /** Immutable city population and image captured before resolved damage is applied. */
    public BattleCitySnapshot getBattlePresentationCity(int playerId, int cityIndex) {
        if (!hasLastTurnBattleCities) {
            throw new IllegalStateException("No resolved battle city presentation snapshot");
        }
        if (playerId < 0 || playerId >= players.length || cityIndex < 0 || cityIndex >= 5) {
            throw new IllegalArgumentException("Invalid battle city address");
        }
        return lastTurnBattleCities[playerId * 5 + cityIndex];
    }

    /** Presenter.explode_all/self scan the snapshot's occupied cities in reverse keys. */
    public int[] getBattlePresentationPopulatedCities(boolean human) {
        if (!hasLastTurnBattleCities) {
            throw new IllegalStateException("No resolved battle city presentation snapshot");
        }
        int[] addresses = new int[human ? 5 : 20];
        int count = 0;
        for (int playerId = human ? 0 : players.length - 1;
             playerId >= (human ? 0 : 1); playerId--) {
            if (players[playerId].getPlayerColor() == 0) continue;
            for (int cityIndex = 4; cityIndex >= 0; cityIndex--) {
                int address = playerId * 5 + cityIndex;
                if (lastTurnBattleCities[address].populationMillions > 0)
                    addresses[count++] = address;
            }
        }
        return Arrays.copyOf(addresses, count);
    }

    /** Resolves human and opponent actions using the source turn order. */
    public void confirmTurn() {
        beginOpponentPlanning(false);
        finishOpponentPlanning(Collections.emptyMap());
    }

    public boolean isOpponentPlanningPending() {
        return pendingAiDiplomacyResponses != null;
    }

    /** Enters the source planning boundary after reserving pending diplomacy demands. */
    public void beginOpponentPlanning() {
        beginOpponentPlanning(true);
    }

    private void beginOpponentPlanning(boolean captureMemory) {
        if (isOpponentPlanningPending() || matchStatus != MatchStatus.ONGOING) {
            throw new IllegalStateException("Cannot begin opponent planning now");
        }
        if (queuedActions.size() != MAX_TURN_ACTIONS) {
            throw new IllegalStateException("Choose two actions before confirming the turn");
        }
        if (captureMemory) {
            pendingPreviousActions = new ArrayList<>(players.length);
            for (PlayerState actor : players) {
                pendingPreviousActions.add(new ArrayList<>(actor.lastTurnActions));
            }
        }
        // Sub_presenter.turnResults resets reports and counters for active nations.
        for (PlayerState player : players) {
            if (!player.alive) {
                continue;
            }
            player.shortMessages.clear();
            player.turnBattleCasualties = 0;
            player.turnBattleKills = 0;
            player.turnResourcesGained = 0;
        }
        lastTurnCombatEvents.clear();
        lastTurnBattleRecords.clear();
        battleStockUses.clear();
        Arrays.fill(battleSatelliteLaunches, 0);
        lastTurnSpyMissions.clear();
        lastTurnPropagandaEvents.clear();
        lastTurnActionBuildings.clear();
        for (PlayerState player : players) {
            player.lastTurnActions.clear();
            player.lastAttackedByCasualties = 0;
        }
        initializeAiTurnMoney();
        pendingAiDiplomacyResponses = resolvePendingAiDiplomacy();
    }

    public List<Action> getPriorOwnActions(int playerId) {
        return pendingPreviousActions.isEmpty() ? playerById(playerId).getLastTurnActions()
                : Collections.unmodifiableList(pendingPreviousActions.get(playerId));
    }

    public List<CombatObservation> getPriorKnownCombat(int playerId) {
        List<CombatObservation> visible = new ArrayList<>();
        for (CombatObservation combat : previousCombat) {
            if (combat.attackerPlayerId == playerId || combat.defenderPlayerId == playerId) {
                visible.add(combat);
            }
        }
        return Collections.unmodifiableList(visible);
    }

    /** Audit of settled orders for headless replay. Do not use in policy inputs. */
    public List<TurnPlan.Order> getLastCommittedOrders(int playerId) {
        return lastCommittedOrders.isEmpty() ? Collections.emptyList()
                : Collections.unmodifiableList(lastCommittedOrders.get(playerId));
    }

    /** Applies a complete optional plan per actor, filling other seats with the source AI. */
    public Set<Integer> finishOpponentPlanning(Map<Integer, TurnPlan> selectedPlans) {
        if (!isOpponentPlanningPending()) {
            throw new IllegalStateException("No opponent planning is pending");
        }
        List<AiDiplomacyResponse> diplomacyResponses = pendingAiDiplomacyResponses;
        boolean captureOrders = !pendingPreviousActions.isEmpty();
        Map<Integer, TurnPlan> acceptedPlans = new LinkedHashMap<>();
        if (opponentTurnsEnabled) {
            for (int playerId = 1; playerId < players.length; playerId++) {
                TurnPlan plan = selectedPlans.get(playerId);
                if (TurnPlanner.isLegal(this, playerId, plan)) {
                    acceptedPlans.put(playerId, plan);
                }
            }
        }
        pendingAiDiplomacyResponses = null;
        pendingPreviousActions = Collections.emptyList();
        List<ActionOrder> turnOrders = new ArrayList<>(players.length * MAX_TURN_ACTIONS);
        turnOrders.addAll(queuedActions);
        for (ActionOrder order : queuedActions) {
            getHuman().lastTurnActions.add(order.action);
        }
        if (opponentTurnsEnabled) {
            List<OpponentAI.Decision> baseline = OpponentAI.planTurn(this, random,
                    acceptedPlans.keySet());
            for (int playerId = 1; playerId < players.length; playerId++) {
                PlayerState player = players[playerId];
                TurnPlan selected = acceptedPlans.get(playerId);
                if (selected != null) {
                    for (TurnPlan.Order order : selected.orders) {
                        turnOrders.add(toActionOrder(playerId, order));
                        player.turnMoneyMillions -= order.reservedMillions;
                        if (order.action == Action.PRODUCTION) player.invalidateAiTurnMoney();
                        player.lastTurnActions.add(order.action);
                    }
                    continue;
                }
                for (OpponentAI.Decision decision : baseline) {
                    if (decision.playerId != playerId) continue;
                    turnOrders.add(new ActionOrder(player.id, decision.action,
                            decision.productionBudgets, decision.technologies,
                            decision.reservedMillions, decision.targetPlayerId,
                            decision.targetCityIndex, decision.weaponName,
                            decision.payloadName, decision.prepareCarrier,
                            decision.spyBuilding == null ? "spyCenter" : decision.spyBuilding,
                            decision.diplomacyOption, decision.shipStrikes));
                    player.lastTurnActions.add(decision.action);
                }
            }
        }
        if (captureOrders) {
            List<List<TurnPlan.Order>> capturedOrders = new ArrayList<>(players.length);
            for (PlayerState player : players) capturedOrders.add(new ArrayList<>(MAX_TURN_ACTIONS));
            for (ActionOrder order : turnOrders) {
                capturedOrders.get(order.playerId).add(new TurnPlan.Order(order.action,
                        order.reservedMillions, order.productionBudgets, order.technologies,
                        order.targetPlayerId, order.targetCityIndex, order.weaponName,
                        order.payloadName, order.prepareCarrier, order.diplomacyOption,
                        order.shipStrikes, order.spyBuilding));
            }
            lastCommittedOrders = capturedOrders;
        } else {
            lastCommittedOrders = Collections.emptyList();
        }
        assignActionBuildingSlots(turnOrders);
        collectBattlePresentationRecords(turnOrders);
        // Model.doTurn plans every AI action before Sub_presenter.turnResults
        // advances readiness, relations, religion, and offer cooldowns.
        updateTurnUpkeep();
        clearPreviousBiologicalEffects();
        long[] spyMoneyBases = new long[players.length];
        Map<Integer, Map<WeaponId, Integer>> spyWeaponStockBases = new LinkedHashMap<>();
        for (PlayerState player : players) {
            spyMoneyBases[player.id] = player.moneyMillions;
            Map<WeaponId, Integer> weaponStocks = new LinkedHashMap<>();
            for (WeaponState weapon : player.weapons.values()) {
                weaponStocks.put(weapon.definition.id, weapon.inStock);
            }
            spyWeaponStockBases.put(player.id, weaponStocks);
        }
        List<ActionOrder> resolvedDefenses = new ArrayList<>();
        ActionOrder[] carrierPreparations = new ActionOrder[players.length];
        List<BiologicalEffect> biologicalEffects = new ArrayList<>();
        TurnPopulationChanges populationChanges = new TurnPopulationChanges();
        List<SpyOutcome> spyOutcomes = new ArrayList<>();
        Map<Integer, Set<String>> newlyInvented = new LinkedHashMap<>();
        for (ActionOrder order : turnOrders) {
            if (order.action == Action.DEFENSE) {
                resolveDefense(order, resolvedDefenses);
            }
        }
        // Roll every battle before the later presentation result callbacks.
        // The Flash builds turn-result records in reverse active-player order,
        // then Presenter.turnResults walks that array backward. Side effects
        // such as spy theft and casualty rolls therefore resolve by ascending
        // player id while preserving each player's action-slot order.
        for (int playerIndex = 0; playerIndex < players.length; playerIndex++) {
            PlayerState actor = players[playerIndex];
            if (!actor.alive) {
                continue;
            }
            for (ActionOrder order : turnOrders) {
                if (order.playerId != actor.id) {
                    continue;
                }
                if (order.action == Action.ATTACK) {
                    resolveAttack(order, turnOrders, populationChanges,
                            spyMoneyBases, spyWeaponStockBases, spyOutcomes);
                } else if (order.action == Action.PREPARED_ATTACK) {
                    resolvePreparedAttack(order, resolvedDefenses, biologicalEffects,
                            populationChanges, carrierPreparations);
                }
            }
        }
        // Planning can still recall this turn after the presentation clips have been discarded.
        previousCombat.clear();
        previousCombat.addAll(lastTurnCombatEvents);
        // turnResults expires old ready carriers even when defeat later
        // prevents updatePlayerVars_2 from settling this turn's preparations.
        expirePreparedAttacks();
        // The source calculates strike casualties and their immediate score
        // draws during turnResults, then creates the battle script and consumes
        // its 15 presentation timer values before later result scoring.
        consumeSourceBattleTimerDraws();
        // Battle.createBattleScriptVars walks the sorted result list backwards:
        // propaganda, battle (including spy theft), religion, then resources.
        for (int playerIndex = players.length - 1; playerIndex >= 0; playerIndex--) {
            PlayerState actor = players[playerIndex];
            if (!actor.alive) {
                continue;
            }
            for (ActionOrder order : turnOrders) {
                if (order.playerId == actor.id && order.action == Action.PROPAGANDA) {
                    // Battle.createBattleScriptVars publishes all propaganda
                    // before battle casualties, despite the earlier damage rolls.
                    resolvePropaganda(order, populationChanges, 0);
                }
            }
        }
        // Roll every theft before settlement, then transfer and report in source order.
        for (int index = spyOutcomes.size() - 1; index >= 0; index--) {
            applySpyOutcome(spyOutcomes.get(index), newlyInvented);
        }
        for (int playerIndex = players.length - 1; playerIndex >= 0; playerIndex--) {
            PlayerState actor = players[playerIndex];
            if (!actor.alive) {
                continue;
            }
            for (ActionOrder order : turnOrders) {
                if (order.playerId == actor.id && order.action == Action.MASS_MEDIA) {
                    resolveMassMedia(actor);
                }
            }
        }
        for (int playerIndex = players.length - 1; playerIndex >= 0; playerIndex--) {
            PlayerState actor = players[playerIndex];
            if (!actor.alive) {
                continue;
            }
            for (ActionOrder order : turnOrders) {
                if (order.playerId == actor.id && order.action == Action.RESOURCES) {
                    resolveResources(actor);
                }
            }
        }
        // Playback's createToSpawnUnitsArr follows createBattleScriptVars on
        // an isolated snapshot. Retain that boundary, before later turn draws.
        lastTurnBattleRandom = random instanceof ReferenceRandom
                ? ((ReferenceRandom) random).copy() : null;
        for (int playerId = 0; playerId < players.length; playerId++) {
            for (int cityIndex = 0; cityIndex < 5; cityIndex++) {
                CityState city = players[playerId].getCity(cityIndex);
                lastTurnBattleCities[playerId * 5 + cityIndex] =
                        new BattleCitySnapshot(city.populationMillions, city.getArtworkFrame(),
                                city.bioloaded, city.bioloadInBattle,
                                populationChanges.propagandaGainFor(city),
                                populationChanges.isPropagandaExcluded(city));
            }
        }
        hasLastTurnBattleCities = true;
        // The Flash applies battle and propaganda population changes before
        // Presenter.updatePlayerVars_2. If the human is eliminated, that
        // result phase is skipped, including research and production.
        applyPopulationChanges(populationChanges);
        String[] retainedProductionRefunds = new String[players.length];
        for (PlayerState player : players) {
            if (player.populationMillions <= 0) {
                if (player.alive) {
                    eliminatePlayer(player);
                } else {
                    // Keep the saved refund line for the production phase. Like
                    // the final battle counters, the source never resets it for
                    // a defeated nation.
                    for (String message : player.shortMessages) {
                        if (message.startsWith(PRODUCTION_REFUND_PREFIX)) {
                            retainedProductionRefunds[player.id] = message;
                            break;
                        }
                    }
                    // Player.kill clears earlier messages again before summaries.
                    player.shortMessages.clear();
                }
            }
        }
        boolean humanSurvivedBattle = getHuman().alive;
        if (humanSurvivedBattle) {
            publishCarrierPreparations(carrierPreparations);
            // Presenter.updatePlayerVars_2 reduces battle stock after city
            // elimination checks; that phase does not run after human defeat.
            for (WeaponState used : battleStockUses) {
                // Source reduceWeaponByID subtracts even when a simultaneous
                // spy stole this already-committed payload during settlement.
                used.inStock--;
            }
            for (PlayerState player : players) {
                player.satellitesUsed += battleSatelliteLaunches[player.id];
            }
            for (SpyOutcome outcome : spyOutcomes) {
                outcome.attacker.spyReadiness = 0;
            }
            applyBiologicalEffects(biologicalEffects);
        }
        // updatePlayerVars_2 consumes research, diplomacy and propaganda results in
        // player and action-slot order. Human diplomacy answers follow the
        // human's results, before the next player's results. Production belongs
        // to the later updatePlayerVars_3 phase. A sent proposal's regard bonus
        // must be visible to a following propaganda or combat regard result.
        Set<String> settledResearch = new LinkedHashSet<>();
        for (int playerIndex = 0; humanSurvivedBattle
                && playerIndex < players.length; playerIndex++) {
            PlayerState actor = players[playerIndex];
            settledResearch.clear();
            // Source settles already-created results even if their AI actor
            // died in battle; only human defeat skips these result phases.
            for (ActionOrder order : turnOrders) {
                if (order.playerId != actor.id) {
                    continue;
                }
                if (order.hasBattleRegardResult) {
                    applyTurnResultBattleHostilityEffects(actor,
                            playerById(order.targetPlayerId), order.battleRegardLoss);
                } else if (order.action == Action.PROPAGANDA) {
                    PlayerState defender = playerById(order.targetPlayerId);
                    applyPropagandaHostilityEffects(actor, defender);
                } else if (order.action == Action.RESEARCH) {
                    resolveResearch(order, settledResearch, newlyInvented);
                } else if (order.action == Action.DIPLOMACY) {
                    resolveDiplomacy(order);
                }
            }
            if (actor.human) {
                settleHumanDiplomacyResponses();
            }
            // The source appends AI answers before that player's action
            // records, then visits the results backward. Settle answers after
            // these actions, so they cannot change an earlier observer reaction
            // or retroactively protect a queued attack with a new ceasefire.
            for (AiDiplomacyResponse response : diplomacyResponses) {
                if (response.target == actor) {
                    resolveDiplomacyResponse(response.target, response.proposal,
                            response.accepted, false);
                }
            }
        }
        for (int playerIndex = 0; humanSurvivedBattle
                && playerIndex < players.length; playerIndex++) {
            PlayerState actor = players[playerIndex];
            ProductionResult production = null;
            for (ActionOrder order : turnOrders) {
                if (order.playerId != actor.id) {
                    continue;
                }
                if (order.action == Action.PRODUCTION) {
                    if (production == null) {
                        production = new ProductionResult();
                    }
                    resolveProduction(order, production);
                } else if (order.action != Action.RESOURCES
                        && order.action != Action.MASS_MEDIA
                        && order.action != Action.ATTACK
                        && order.action != Action.PREPARED_ATTACK
                        && order.action != Action.DEFENSE
                        && order.action != Action.PROPAGANDA
                        && order.action != Action.RESEARCH
                        && order.action != Action.DIPLOMACY
                        && order.action != Action.SKIP) {
                    throw new IllegalStateException("Unported action entered the turn queue: "
                            + order.action);
                }
            }
            if (production != null) {
                appendProductionMessages(actor, production);
            } else if (retainedProductionRefunds[playerIndex] != null) {
                addMessage(actor, retainedProductionRefunds[playerIndex]);
            }
        }
        // Sub_presenter.turnResults clears both answered arrays even when the
        // human died and updatePlayerVars_2 did not run.
        acceptedHumanDiplomacy.clear();
        rejectedHumanDiplomacy.clear();
        for (PlayerState player : players) {
            player.religion = Math.min(100, Math.max(0, player.religion));
            // resetPlayersForNewturn is reached only after a surviving human's
            // result phases, and copies budgets only for active players.
            if (humanSurvivedBattle && player.alive) {
                player.turnMoneyMillions = player.moneyMillions;
                player.resetAiTurnMoneyValidity();
            }
        }
        if (humanSurvivedBattle) {
            tickCeasefires();
        }
        refreshMatchStatus();
        // Presenter.updatePlayerVars_1 skips the later summaries on human defeat.
        if (humanSurvivedBattle) {
            appendTurnSummaryMessages(newlyInvented);
        }
        for (PlayerState player : players) {
            // The comparison value clears in Presenter.updatePlayerVars_4,
            // which runs only when the human survives the battle.
            if (humanSurvivedBattle) {
                player.lastAttackedByCasualties = 0;
            }
            // Game.advance only clamps the settled city model once all
            // source combat, propaganda and result callbacks are complete.
            for (CityState city : player.cities) {
                if (city.populationMillions < 0) city.setPopulationMillions(0);
            }
        }
        collectActionBuildingEvents(turnOrders);
        turn++;
        queuedActions.clear();
        invalidateResearchChoices();
        cancelSelection();
        return Collections.unmodifiableSet(acceptedPlans.keySet());
    }

    /** Headless human seat uses the same queues, reservations, and settlement as touch play. */
    public boolean queueHumanPlan(TurnPlan plan) {
        if (!queuedActions.isEmpty() || !TurnPlanner.isLegal(this, 0, plan)) return false;
        for (TurnPlan.Order choice : plan.orders) {
            ActionOrder order = toActionOrder(0, choice);
            order.humanActionSlot = getNextActionSlot();
            queuedActions.add(order);
            getHuman().turnMoneyMillions -= order.reservedMillions;
        }
        invalidateResearchChoices();
        cancelSelection();
        return true;
    }

    private static ActionOrder toActionOrder(int playerId, TurnPlan.Order order) {
        return new ActionOrder(playerId, order.action, order.productionBudgets,
                order.technologies, order.reservedMillions, order.targetPlayerId,
                order.targetCityIndex, order.weaponName, order.payloadName, order.prepareCarrier,
                order.spyBuilding == null ? "spyCenter" : order.spyBuilding,
                order.diplomacyOption, order.shipStrikes);
    }

    /** Adds the per-player economy and battle summaries built by Presenter.updatePlayerVars_4. */
    private void appendTurnSummaryMessages(Map<Integer, Set<String>> newlyInvented) {
        List<TechnologyCatalog.Definition> catalog = TechnologyCatalog.all();
        for (PlayerState player : players) {
            Set<String> inventions = newlyInvented.get(player.id);
            if (inventions != null) {
                // TechTree.shortMSG scans the original technology array in descending key order.
                List<String> labels = new ArrayList<>(inventions.size());
                for (int index = catalog.size() - 1; index >= 0; index--) {
                    TechnologyCatalog.Definition technology = catalog.get(index);
                    if (inventions.contains(technology.name)) {
                        labels.add(technology.prettyName);
                    }
                }
                addMessage(player, "Technologies invented: " + String.join(", ", labels));
            }
            if (player.turnBattleCasualties > 0) {
                addMessage(player, "You LOST " + player.turnBattleCasualties
                        + ".000.000 citizens in battle.");
            }
            if (player.turnBattleKills > 0) {
                addMessage(player, "You KILLED " + player.turnBattleKills
                        + ".000.000 citizens in battle.");
            }
            if (player.turnResourcesGained > 0) {
                addMessage(player, "You GAINED $ " + player.turnResourcesGained
                        + ".000.000 from resources");
            }
        }
    }

    void initializeAiTurnMoney() {
        for (PlayerState player : players) {
            if (player.human || !player.alive) {
                continue;
            }
            player.turnMoneyMillions = player.moneyMillions;
            player.resetAiTurnMoneyValidity();
        }
    }

    /** Applies the source special-leader income after all opponent plans are chosen. */
    void applySpecialAiIncome() {
        for (PlayerState player : players) {
            applySpecialAiIncome(player);
        }
    }

    private void applySpecialAiIncome(PlayerState player) {
        if (opponentTurnsEnabled && player.alive && !player.human
                && player.specialPerson) {
            player.moneyMillions += 3;
        }
    }

    private List<AiDiplomacyResponse> resolvePendingAiDiplomacy() {
        List<AiDiplomacyResponse> responses = new ArrayList<>();
        for (int targetId = 1; targetId < players.length; targetId++) {
            PlayerState target = players[targetId];
            if (!target.alive) {
                continue;
            }
            // Model.doTurn iterates diplomacyPendingArr through ASArray.keys(),
            // which visits array indices from last to first. Accepted demands
            // reserve turn money as each proposal is considered.
            List<DiplomacyProposal> pendingInArrivalOrder =
                    new ArrayList<>(target.pendingDiplomacyOrder);
            target.pendingDiplomacyOrder.clear();
            Arrays.fill(target.pendingDiplomacy, null);
            List<AiDiplomacyResponse> accepted = new ArrayList<>();
            List<AiDiplomacyResponse> rejected = new ArrayList<>();
            for (int index = pendingInArrivalOrder.size() - 1; index >= 0; index--) {
                DiplomacyProposal proposal = pendingInArrivalOrder.get(index);
                boolean accept = shouldAiAccept(target, proposal);
                if (accept && proposal.optionIndex >= 3) {
                    target.turnMoneyMillions -= DIPLOMACY_AMOUNT[proposal.optionIndex];
                }
                (accept ? accepted : rejected).add(
                        new AiDiplomacyResponse(target, proposal, accept));
            }
            // The source groups accepted and rejected turn results, then
            // Presenter.updatePlayerVars_2 visits the full array in reverse:
            // rejected decisions settle first, each group in decision order.
            responses.addAll(rejected);
            responses.addAll(accepted);
        }
        return responses;
    }

    private boolean shouldAiAccept(PlayerState receiver, DiplomacyProposal proposal) {
        PlayerState proposer = players[proposal.proposerId];
        int optionIndex = proposal.optionIndex;
        return AiDiplomacyResponseRules.shouldAccept(
                receiver.getRegardTowardExact(proposer.id),
                strength(receiver), strength(proposer),
                receiver.populationMillions, proposer.populationMillions,
                receiver.moneyMillions, receiver.turnMoneyMillions,
                optionIndex, DIPLOMACY_AMOUNT[optionIndex]);
    }

    private int strength(PlayerState player) {
        return player.getStrength();
    }

    private void resolveDiplomacyResponse(PlayerState target, DiplomacyProposal proposal,
                                          boolean accepted) {
        resolveDiplomacyResponse(target, proposal, accepted, true);
    }

    private void resolveDiplomacyResponse(PlayerState target, DiplomacyProposal proposal,
                                          boolean accepted, boolean updateTurnMoney) {
        int proposerId = proposal.proposerId;
        PlayerState proposer = players[proposerId];
        int optionIndex = proposal.optionIndex;
        int amount = DIPLOMACY_AMOUNT[optionIndex];
        // The source checks affordability when the answer is selected (or the
        // AI decides), then applies that result without another balance test.
        removePendingDiplomacy(target, proposal);
        if (accepted) {
            target.regardToward[proposerId] += DIPLOMACY_BONUS;
            proposer.regardToward[target.id] += DIPLOMACY_BONUS;
            if (optionIndex < 3) {
                target.moneyMillions += amount;
                if (updateTurnMoney) {
                    target.turnMoneyMillions += amount;
                }
            } else {
                proposer.moneyMillions += amount;
                target.moneyMillions -= amount;
                if (updateTurnMoney) {
                    proposer.turnMoneyMillions += amount;
                    target.turnMoneyMillions = Math.max(0,
                            target.turnMoneyMillions - amount);
                }
            }
            int duration = DIPLOMACY_DURATION[optionIndex];
            target.ceasefireTurns[proposerId] = duration;
            proposer.ceasefireTurns[target.id] = duration;
            target.ceasefireAtZero[proposerId] = false;
            proposer.ceasefireAtZero[target.id] = false;
            // Presenter.updatePlayerVars_2 appends the answer to the proposer.
            addMessage(proposer, optionIndex < 3 ? "Diplomacy was accepted."
                    : "Diplomacy was accepted. $ " + amount
                            + ".000.000 was added to you bank account.");
        } else {
            target.regardToward[proposerId] -= DIPLOMACY_BONUS;
            proposer.regardToward[target.id] -= DIPLOMACY_BONUS;
            if (optionIndex < 3) {
                proposer.moneyMillions += amount;
                if (updateTurnMoney) {
                    proposer.turnMoneyMillions += amount;
                }
            }
            addMessage(proposer, "Diplomacy was rejected.");
        }
    }

    private void removePendingDiplomacy(PlayerState target, DiplomacyProposal proposal) {
        target.pendingDiplomacyOrder.remove(proposal);
        int proposerId = proposal.proposerId;
        target.pendingDiplomacy[proposerId] = null;
        for (DiplomacyProposal remaining : target.pendingDiplomacyOrder) {
            if (remaining.proposerId == proposerId) {
                target.pendingDiplomacy[proposerId] = remaining;
                break;
            }
        }
    }

    private static void applyDiplomacySentRegard(PlayerState proposer, PlayerState target,
                                                  int optionIndex) {
        int adjustment = optionIndex < 3 ? optionIndex * 5 : -optionIndex;
        proposer.regardToward[target.id] += adjustment;
        target.regardToward[proposer.id] += adjustment;
    }

    /** Tracks source attacker attribution and the per-player casualties shown at turn end. */
    private static void recordLargestBattle(PlayerState attacker, PlayerState defender,
                                            int casualties) {
        attacker.turnBattleKills += casualties;
        defender.turnBattleCasualties += casualties;
        if (casualties > defender.lastAttackedByCasualties) {
            defender.lastAttackedByCasualties = casualties;
            defender.lastAttackedByPlayerId = attacker.id;
        }
    }

    void applyBattleHostilityEffects(PlayerState attacker, PlayerState defender,
                                     int casualties) {
        // Model.calcBattle's fixed penalty is a distinct source stage. The
        // ordinary turn-result path applies casualties through Presenter only.
        applyModelBattleHostilityPenalty(attacker, defender);
        applyTurnResultBattleHostilityEffects(attacker, defender, casualties);
    }

    private void applyModelBattleHostilityPenalty(PlayerState attacker,
                                                  PlayerState defender) {
        if (!attacker.human && attacker.regardToward[defender.id] > 0) {
            attacker.regardToward[defender.id] -= 8;
        }
        if (!defender.human && defender.regardToward[attacker.id] > 0) {
            defender.regardToward[attacker.id] -= 8;
        }
    }

    /** Applies the Presenter turn-result relation changes after combat. */
    private void applyTurnResultBattleHostilityEffects(PlayerState attacker,
                                                       PlayerState defender,
                                                       int casualties) {
        attacker.regardToward[defender.id] -= casualties;
        defender.regardToward[attacker.id] -= casualties;

        if (defender.specialPerson && !attacker.human) {
            for (PlayerState player : players) {
                if (player.alive) {
                    player.regardToward[attacker.id] -= 7;
                }
            }
        }

        double thirdPartyAdjustment = casualties / 20.0d;
        for (PlayerState observer : players) {
            if (!observer.alive || observer == attacker || observer == defender
                    || !observer.hasCeasefireWith(attacker.id)) {
                continue;
            }
            if (observer.regardToward[defender.id] > observer.regardToward[attacker.id]) {
                observer.regardToward[attacker.id] -= thirdPartyAdjustment;
            } else {
                observer.regardToward[attacker.id] += thirdPartyAdjustment;
            }
        }
    }

    private void applyPropagandaHostilityEffects(PlayerState attacker, PlayerState defender) {
        int regardLoss = random.nextInt(6) + 5;
        attacker.regardToward[defender.id] -= regardLoss;
        defender.regardToward[attacker.id] -= regardLoss;

        double thirdPartyAdjustment = regardLoss / 5.0d;
        for (PlayerState observer : players) {
            if (!observer.alive || observer == attacker || observer == defender) {
                continue;
            }
            if (observer.regardToward[attacker.id] > observer.regardToward[defender.id]) {
                observer.regardToward[attacker.id] += thirdPartyAdjustment;
            } else {
                observer.regardToward[attacker.id] -= thirdPartyAdjustment;
            }
        }
    }

    /** Applies source upkeep in active-player order after AI planning. */
    private void updateTurnUpkeep() {
        // ActionScript keys() visits array indices from last to first. The
        // source active-player array is in player-id order, so keep the same
        // reverse order when assigning religion and retargeting random draws.
        for (int playerIndex = players.length - 1; playerIndex >= 0; playerIndex--) {
            PlayerState player = players[playerIndex];
            if (!player.alive) {
                continue;
            }
            advanceSpyReadiness(player);
            updateDiplomacyRelations(player);
            reassignDeadPlayerEnemies(player);
            decayReligion(player);
            // Sub_presenter.turnResults repairs negative cash after planning,
            // before special income and result callbacks. The reserved turn
            // budget remains unchanged until the normal new-turn boundary.
            if (player.moneyMillions < 0) {
                player.moneyMillions = 1;
            }
            applySpecialAiIncome(player);
            tickDiplomacyOfferCooldowns(player);
        }
    }

    /**
     * The Flash battle setup always consumes 15 randRange(50, 60) values for
     * its battle timer before resolving turn-result events. Those values only
     * drive presentation, but they share the source gameplay RNG and affect
     * later decisions, so advance the stream here without involving rendering.
     */
    private void consumeSourceBattleTimerDraws() {
        for (int timerIndex = 0; timerIndex < 15; timerIndex++) {
            random.nextInt(11);
        }
    }

    private void updateDiplomacyRelations(PlayerState player) {
        for (int otherId = 0; otherId < players.length; otherId++) {
            double regard = player.regardToward[otherId];
            if (player.hasCeasefireWith(otherId)) {
                regard += 2;
            }
            if (regard < 100) {
                regard += difficulty == 0 ? 3 : difficulty == 1 ? 2 : 1;
            }
            if (regard < 50) {
                regard += difficulty == 0 ? 2 : 1;
            }
            if (regard < 30) {
                regard++;
            }
            player.regardToward[otherId] = Math.min(100, regard);
            if (!player.human) {
                // Sub_presenter.turnResults nests the AI-to-AI adjustment
                // inside the loop for each regard entry. It therefore applies
                // the difficulty increment once per relation, not once per
                // turn, and it runs after that entry's clamp.
                for (int targetId = 1; targetId < players.length; targetId++) {
                    player.regardToward[targetId] += difficulty;
                }
            }
        }
    }

    private void tickDiplomacyOfferCooldowns(PlayerState player) {
        for (int otherId = 0; otherId < players.length; otherId++) {
            if (player.diplomacyOfferedLastTurn[otherId] > 0) {
                player.diplomacyOfferedLastTurn[otherId]--;
            }
        }
    }

    private void tickCeasefires() {
        for (PlayerState player : players) {
            for (int otherId = 0; otherId < players.length; otherId++) {
                if (player.ceasefireTurns[otherId] > 0) {
                    player.ceasefireTurns[otherId]--;
                    player.ceasefireAtZero[otherId] = player.ceasefireTurns[otherId] == 0;
                } else {
                    player.ceasefireAtZero[otherId] = false;
                }
            }
        }
    }

    private void decayReligion(PlayerState player) {
        if (player.religion > 11) {
            player.religion -= 5 + random.nextInt(6);
        }
    }

    private void resolveResources(PlayerState player) {
        int income = resourceIncome(player);
        // Source resource callbacks credit money; the later new-turn reset
        // copies the spendable budget, and is skipped on human defeat.
        player.moneyMillions += income;
        addToHighscore(player, 5, income);
        player.turnResourcesGained += income;
    }

    private void resolveMassMedia(PlayerState player) {
        int gain = getMassMediaGain(player.id);
        player.religion += gain;
        addToHighscore(player, 6, gain);
    }

    private void resolveResearch(ActionOrder order, Set<String> settledResearch,
                                 Map<Integer, Set<String>> newlyInvented) {
        PlayerState researcher = playerById(order.playerId);
        for (String technologyName : order.technologies) {
            TechnologyCatalog.Definition technology = TechnologyCatalog.byName(technologyName);
            if (technology == null) {
                continue;
            }
            // Presenter.updatePlayerVars_2 scores each research result before
            // checking live funds. A spy can unlock the technology first, but
            // the committed purchase still charges if the funds are available.
            addToHighscore(researcher, 4, technology.level);
            // Native queues can repeat a technology in both slots.
            // Charge only the first successful purchase in that case.
            if (settledResearch.contains(technology.name)
                    || (technology.group == 7 && !researcher.allowsSpecialTechnologies())
                    || researcher.moneyMillions < technology.costMillions
                    || (technology.prerequisite != null
                    && !researcher.hasTechnology(technology.prerequisite))) {
                continue;
            }
            if (researcher.inventedTechnologies.add(technology.name)) {
                newlyInvented.computeIfAbsent(researcher.id, id -> new LinkedHashSet<>())
                        .add(technology.name);
            }
            if (researcher.id == 0) {
                invalidateResearchChoices();
            }
            WeaponState weapon = researcher.weapons.get(technology.weaponId);
            if (weapon != null) {
                weapon.active = true;
            }
            researcher.moneyMillions -= technology.costMillions;
            settledResearch.add(technology.name);
        }
    }

    /** Source attack casualties are a rounded random 50%-100% of unit maxKills. */
    private void resolveAttack(ActionOrder order, List<ActionOrder> turnOrders,
                               TurnPopulationChanges populationChanges,
                               long[] spyMoneyBases,
                               Map<Integer, Map<WeaponId, Integer>> spyWeaponStockBases,
                               List<SpyOutcome> spyOutcomes) {
        PlayerState attacker = playerById(order.playerId);
        PlayerState defender = playerById(order.targetPlayerId);
        CityState city = defender.getCity(order.targetCityIndex);
        WeaponState weapon = attacker.weapons.get(order.weaponName);
        // The source can pair a prepared strike with an undefined direct
        // weapon. Its NaN casualty roll still consumes a draw in slot order,
        // but causes no damage or score.
        if (order.weaponName == null && defender.alive && city != null) {
            random.nextDouble();
            // Presenter treats the undefined casualty value as 40 for regard
            // loss, independently of its zero population/score effect.
            order.battleRegardLoss = 40;
            order.hasBattleRegardResult = true;
            return;
        }
        boolean spyMission = weapon != null && weapon.definition.id.isSpy();
        // Readiness constrains mission selection. The source's high-cash spy-alert
        // override can dispatch the highest stocked spy regardless of readiness, and
        // the battle result handler does not revalidate readiness for queued missions.
        if (!defender.alive || city == null
                || (!spyMission && city.populationMillions <= 0)
                || weapon == null || !weapon.active || weapon.inStock <= 0) {
            addMessage(attacker, "Attack cancelled: target or weapon is no longer available.");
            return;
        }
        if (spyMission) {
            resolveSpyAttack(attacker, defender, weapon, turnOrders,
                    spyMoneyBases[defender.id], spyWeaponStockBases.get(defender.id),
                    spyOutcomes);
            // Presenter processes spy missions as zero-casualty battle results.
            // They still trigger the special-person diplomatic penalty.
            order.battleRegardLoss = 0;
            order.hasBattleRegardResult = true;
            battleStockUses.add(weapon);
            order.actionBuildingResolved = true;
            lastTurnSpyMissions.add(new SpyMissionEvent(attacker.id, defender.id,
                    order.actionBuildingSlot,
                    order.actionBuildingFrameName == null
                            ? order.spyBuilding : order.actionBuildingFrameName,
                    attacker.religionCode));
            return;
        }
        if (defender.hasCeasefireWith(attacker.id)) {
            addMessage(attacker, "Attack cancelled: a ceasefire is active with nation "
                    + defender.id + ".");
            return;
        }
        int casualties = 0;
        if (weapon.definition.id.isSoldier()) {
            int rolledCasualties = sourceDirectAttackCasualties(
                    weapon.definition.maxKillsMillions, random);
            casualties = populationChanges.addBattleCasualties(city,
                    rolledCasualties);
            lastTurnCombatEvents.add(CombatEvent.directAttack(attacker.id, defender.id,
                            city.index, weapon.definition.id, casualties)
                    .launchSlot(order.actionBuildingSlot)
                    .battleStartNum(order.battleStartNum)
                    .build());
            recordLargestBattle(attacker, defender, casualties);
            order.battleRegardLoss = casualties;
            order.hasBattleRegardResult = true;
            // Source scores a successful casualty roll before treating a city
            // as visually empty. A roll can be clamped to zero by earlier
            // attacks on the same city and still consumes its score draw.
            if (rolledCasualties > 0) {
                addToHighscore(attacker, 1, casualties);
            }
        } else {
            throw new IllegalStateException("Direct attack only supports soldier units");
        }
        battleStockUses.add(weapon);
    }

    /** Assigns source action-building frames and the two per-player Flash positions. */
    private void assignActionBuildingSlots(List<ActionOrder> turnOrders) {
        boolean[] shipPreparation = new boolean[players.length];
        ActionOrder[] firstInitialVisit = new ActionOrder[players.length];
        for (ActionOrder order : turnOrders) {
            if (order.playerId < 0 || order.playerId >= players.length) {
                continue;
            }
            WeaponState weapon = playerById(order.playerId).weapons.get(order.weaponName);
            order.actionBuildingFrameName = sourceActionBuildingFrame(order, weapon);
            boolean blankShipVisit = isShipPreparation(order);
            if (blankShipVisit) shipPreparation[order.playerId] = true;
            if (order.actionBuildingFrameName != null && firstInitialVisit[order.playerId] == null
                    && (blankShipVisit || sourceActionBuildingPriority(order) == 0)) {
                firstInitialVisit[order.playerId] = order;
            }
        }

        // Presenter.initBattle replaces a duplicate selected spy frame with the
        // generic center clip before it checks for same-player duplicate frames.
        for (ActionOrder spyOrder : turnOrders) {
            if (spyOrder.action != Action.ATTACK || spyOrder.actionBuildingFrameName == null
                    || !isSpyWeapon(spyOrder)) {
                continue;
            }
            for (ActionOrder other : turnOrders) {
                if (other != spyOrder && other.playerId == spyOrder.playerId
                        && spyOrder.actionBuildingFrameName.equals(
                        other.actionBuildingFrameName)) {
                    spyOrder.actionBuildingFrameName = "spyCenter";
                    break;
                }
            }
        }

        @SuppressWarnings("unchecked")
        Map<String, Integer>[] slotsByPlayer = new Map[players.length];
        int[] nextSlotByPlayer = new int[players.length];
        // The source's fixed-location launch reuses the previous preparation clip.
        // Reserve it before visiting the companion action's frame.
        for (ActionOrder order : turnOrders) {
            if (order.playerId < 0 || order.playerId >= players.length
                    || order.action != Action.PREPARED_ATTACK || order.prepareCarrier
                    || !usesFixedPreparedLaunchSlot(order.actionBuildingFrameName)) continue;
            PlayerState player = playerById(order.playerId);
            if (!order.weaponName.equals(player.preparedCarrierName)
                    || player.preparedLaunchSlot < 1 || player.preparedLaunchSlot > 2) continue;
            if (slotsByPlayer[order.playerId] == null)
                slotsByPlayer[order.playerId] = new LinkedHashMap<>();
            slotsByPlayer[order.playerId].put(order.actionBuildingFrameName, player.preparedLaunchSlot);
        }
        for (ActionOrder order : sourceActionBuildingOrder(turnOrders)) {
            if (order.playerId < 0 || order.playerId >= players.length
                    || order.actionBuildingFrameName == null) {
                continue;
            }
            if (isSpaceStrikeWithoutPhysicalSlot(order)) continue;
            if (shipPreparation[order.playerId]) {
                // The ship's dummy battle record visits an empty frame in the
                // init queue. Later visits reuse slot two until the next turn.
                order.actionBuildingSlot = order == firstInitialVisit[order.playerId]
                        && !isShipPreparation(order) ? 1 : 2;
                continue;
            }
            Map<String, Integer> slots = slotsByPlayer[order.playerId];
            if (slots == null) {
                slots = new LinkedHashMap<>();
                slotsByPlayer[order.playerId] = slots;
            }
            Integer existingSlot = slots.get(order.actionBuildingFrameName);
            if (existingSlot != null) {
                order.actionBuildingSlot = existingSlot;
            } else {
                int slot = nextSlotByPlayer[order.playerId] % 2 + 1;
                if (slots.size() < 2 && slots.containsValue(slot)) slot = 3 - slot;
                nextSlotByPlayer[order.playerId]++;
                slots.put(order.actionBuildingFrameName, slot);
                order.actionBuildingSlot = slot;
            }
        }
    }

    private static boolean isShipPreparation(ActionOrder order) {
        return order.prepareCarrier
                && SourceCarrierBuildingFrames.AIRCRAFT_CARRIER.equals(order.actionBuildingFrameName);
    }

    private static String sourceActionBuildingFrame(ActionOrder order, WeaponState weapon) {
        switch (order.action) {
            case RESOURCES:
                return "resources";
            case PRODUCTION:
                return "factory";
            case RESEARCH:
                return "tech";
            case MASS_MEDIA:
                return "religion";
            case PROPAGANDA:
                return "propaganda";
            case DIPLOMACY:
                return "diplomacy";
            case ATTACK:
                if (weapon == null) {
                    return null;
                }
                if (weapon.definition.id.isSpy()) {
                    return order.spyBuilding == null ? "spyCenter" : order.spyBuilding;
                }
                return weapon.definition.id.isSoldier()
                        ? sourceDirectAttackBuildingFrame(weapon.definition.id) : null;
            case PREPARED_ATTACK:
                if (weapon == null) {
                    return null;
                }
                if (weapon.definition.id.isRocket()) {
                    return SourceCarrierBuildingFrames.SILO;
                }
                if (weapon.definition.id.isPlane()) {
                    return SourceCarrierBuildingFrames.AIRFIELD;
                }
                if (weapon.definition.id == WeaponId.SUB) {
                    return SourceCarrierBuildingFrames.SUBMARINE;
                }
                if (weapon.definition.id == WeaponId.SHIP) {
                    return SourceCarrierBuildingFrames.AIRCRAFT_CARRIER;
                }
                if (weapon.definition.id == WeaponId.SPACE) {
                    return SourceCarrierBuildingFrames.SPACE_ROCKET;
                }
                return null;
            case DEFENSE:
                return weapon == null ? null
                        : sourceDefenseBuildingFrame(weapon.definition.id);
            default:
                return null;
        }
    }

    private boolean isSpyWeapon(ActionOrder order) {
        WeaponState weapon = playerById(order.playerId).weapons.get(order.weaponName);
        return weapon != null && weapon.definition.id.isSpy();
    }

    /** Battle.createBattleScriptVars groups eligible records, then retains player/slot order. */
    private void collectBattlePresentationRecords(List<ActionOrder> turnOrders) {
        List<ActionOrder> eligible = new ArrayList<>();
        for (ActionOrder order : turnOrders) {
            if (playerById(order.playerId).alive && battleRecordPriority(order) >= 0) {
                eligible.add(order);
            }
        }
        // Java's stable sort keeps each player's original action-slot order.
        Collections.sort(eligible, (left, right) -> {
            int group = Integer.compare(battleRecordPriority(left),
                    battleRecordPriority(right));
            return group != 0 ? group : Integer.compare(left.playerId, right.playerId);
        });
        for (ActionOrder order : eligible) {
            order.battleStartNum = lastTurnBattleRecords.size() + 1;
            lastTurnBattleRecords.add(new BattlePresentationRecord(order.battleStartNum,
                    order, battleRecordSpawnsBuilding(order)));
        }
    }

    private int battleRecordPriority(ActionOrder order) {
        switch (order.action) {
            case RESOURCES:
                return 0;
            case MASS_MEDIA:
                return 1;
            case ATTACK:
                return 2;
            case PREPARED_ATTACK:
                if (!order.prepareCarrier) return 2;
                WeaponState carrier = playerById(order.playerId).weapons.get(order.weaponName);
                return carrier != null && (carrier.definition.id == WeaponId.SUB
                        || carrier.definition.id == WeaponId.SHIP) ? 2 : -1;
            case PROPAGANDA:
                return 3;
            case DIPLOMACY:
                return 4;
            default:
                return -1;
        }
    }

    private boolean battleRecordSpawnsBuilding(ActionOrder order) {
        if (order.action == Action.RESOURCES || order.action == Action.MASS_MEDIA
                || order.action == Action.PROPAGANDA || order.action == Action.DIPLOMACY) {
            return true;
        }
        if (order.action == Action.ATTACK) return isSpyWeapon(order);
        if (order.action == Action.PREPARED_ATTACK) {
            WeaponState carrier = playerById(order.playerId).weapons.get(order.weaponName);
            return carrier != null && carrier.definition.id == WeaponId.SUB;
        }
        return false;
    }

    private void collectActionBuildingEvents(List<ActionOrder> turnOrders) {
        Set<String> seen = new LinkedHashSet<>();
        for (ActionOrder order : sourceActionBuildingOrder(turnOrders)) {
            if (order.actionBuildingFrameName == null || order.actionBuildingSlot > 2
                    || (order.actionBuildingSlot < 1 && !isSpaceStrike(order))) {
                continue;
            }
            if (order.action == Action.ATTACK && isSpyWeapon(order)
                    && !order.actionBuildingResolved) {
                continue;
            }
            String frameName = resolvedActionBuildingFrame(order);
            String key = order.playerId + ":" + frameName;
            if (!seen.add(key)) {
                continue;
            }
            lastTurnActionBuildings.add(new ActionBuildingEvent(order.playerId,
                    order.action, order.actionBuildingSlot,
                    frameName,
                    playerById(order.playerId).getReligionCode(),
                    lastTurnActionBuildings.size(), order.battleStartNum));
        }
    }

    private String resolvedActionBuildingFrame(ActionOrder order) {
        if (order.action != Action.DEFENSE) return order.actionBuildingFrameName;
        for (CombatEvent event : lastTurnCombatEvents) {
            if (event.defenderPlayerId == order.playerId
                    && event.counterActionBuildingSlot == order.actionBuildingSlot
                    && order.weaponName.equals(event.counterWeaponName)) {
                return sourceDefenseBuildingFrame(order.weaponName);
            }
        }
        // fireDefense changes a matched counter's still clip to its fire clip.
        // An unused defense retains the source label-bearing still artwork.
        if (order.weaponName == WeaponId.ANTI_AIR) return "antiAir_still";
        if (order.weaponName == WeaponId.ANTI_ROCKET) return "antiRocket_still";
        return order.actionBuildingFrameName;
    }

    /**
     * Presenter.initBattle concatenates the source init, last, in-battle, and
     * spawned-building queues. Keep the corresponding order here so per-player
     * slot assignment does not depend on the order in which the player tapped.
     */
    private List<ActionOrder> sourceActionBuildingOrder(List<ActionOrder> turnOrders) {
        List<ActionOrder> ordered = new ArrayList<>(turnOrders);
        Collections.sort(ordered, (left, right) -> Integer.compare(
                sourceActionBuildingPriority(left), sourceActionBuildingPriority(right)));
        return ordered;
    }

    private int sourceActionBuildingPriority(ActionOrder order) {
        switch (order.action) {
            case ATTACK:
                // Spy previews come from spawned records after Resources and Media.
                return isSpyWeapon(order) ? 9 : 0;
            case PREPARED_ATTACK:
                // Submarine preparation emits a dummy battle record, so the
                // init queue assigns its building before the last queue.
                return !order.prepareCarrier
                        || SourceCarrierBuildingFrames.SUBMARINE.equals(order.actionBuildingFrameName)
                        ? 0 : 4;
            case PRODUCTION:
            case RESEARCH:
            case DEFENSE:
                return 3;
            case PROPAGANDA:
            case DIPLOMACY:
                // Both frames share the in-battle queue. Its reverse traversal
                // restores the original slot order within each nation.
                return 5;
            case RESOURCES:
                return 7;
            case MASS_MEDIA:
                return 8;
            default:
                return Integer.MAX_VALUE;
        }
    }

    private static ActionOrder findCounterDefense(List<ActionOrder> defenses,
                                                   int defenderId,
                                                   WeaponId counterName) {
        if (counterName == null) {
            return null;
        }
        for (ActionOrder defense : defenses) {
            if (defense.playerId == defenderId && counterName.equals(defense.weaponName)) {
                return defense;
            }
        }
        return null;
    }

    private static String sourceDirectAttackBuildingFrame(WeaponId weaponName) {
        if (weaponName == WeaponId.SOLDIER1) {
            return "base";
        }
        if (weaponName == WeaponId.SOLDIER2 || weaponName == WeaponId.SOLDIER3) {
            return "helipad";
        }
        if (weaponName == WeaponId.SOLDIER4) {
            return "hatch";
        }
        return null;
    }

    static String sourceDefenseBuildingFrame(WeaponId weaponName) {
        if (weaponName == WeaponId.ANTI_AIR) {
            return "antiAir_fire";
        }
        if (weaponName == WeaponId.ANTI_ROCKET) {
            return "antiRocket_fire";
        }
        return null;
    }

    private void resolveDefense(ActionOrder order, List<ActionOrder> resolvedDefenses) {
        PlayerState defender = playerById(order.playerId);
        WeaponState counter = defender.weapons.get(order.weaponName);
        if (counter == null || !counter.active || counter.inStock <= 0
                || !counter.definition.id.isCounter()) {
            addMessage(defender, "Defense cancelled: counter stock is no longer available.");
            return;
        }
        battleStockUses.add(counter);
        resolvedDefenses.add(order);
    }

    private void resolvePreparedAttack(ActionOrder order,
                                       List<ActionOrder> resolvedDefenses,
                                       List<BiologicalEffect> biologicalEffects,
                                       TurnPopulationChanges populationChanges,
                                       ActionOrder[] carrierPreparations) {
        PlayerState attacker = playerById(order.playerId);
        if (order.prepareCarrier) {
            WeaponState carrier = attacker.weapons.get(order.weaponName);
            if (attacker.preparedCarrierName != null || carrierPreparations[attacker.id] != null
                    || !isCarrier(carrier) || !carrier.active || carrier.inStock <= 0) {
                addMessage(attacker, "Strike preparation cancelled: carrier or payload is unavailable.");
                return;
            }
            battleStockUses.add(carrier);
            carrierPreparations[attacker.id] = order;
            return;
        }

        PlayerState defender = playerById(order.targetPlayerId);
        WeaponState carrier = attacker.weapons.get(order.weaponName);
        if (carrier != null && carrier.definition.id == WeaponId.SHIP) {
            resolveShipPreparedAttack(order, attacker, defender, carrier,
                    resolvedDefenses, biologicalEffects, populationChanges);
            return;
        }
        CityState city = defender.getCity(order.targetCityIndex);
        WeaponState payload = attacker.weapons.get(order.payloadName);
        if (!order.weaponName.equals(attacker.preparedCarrierName)
                || !defender.alive || city == null || city.populationMillions <= 0
                || defender.hasCeasefireWith(attacker.id)
                || !isCompatiblePayload(carrier, payload) || !payload.active
                || payload.inStock <= 0) {
            addMessage(attacker, "Prepared strike cancelled: target or payload is unavailable.");
            return;
        }

        attacker.preparedCarrierName = null;
        attacker.preparedLaunchSlot = -1;
        battleStockUses.add(payload);
        if (carrier.definition.id == WeaponId.SPACE) {
            battleSatelliteLaunches[attacker.id]++;
        }
        int rolledCasualties = sourceStrikeCasualties(payload.definition.maxKillsMillions,
                attacker.human, defender.human);
        boolean intercepted = false;
        WeaponId counterName = carrier.definition.counteredBy;
        ActionOrder counterDefense = findCounterDefense(resolvedDefenses, defender.id,
                counterName);
        if (counterDefense != null) {
            intercepted = counterIntercepts(random);
        }
        if (intercepted) {
            // Source still emits a zero-casualty battle result. Its update2
            // callback applies special-leader hostility even after interception.
            order.battleRegardLoss = attacker.human ? 40 : 0;
            order.hasBattleRegardResult = true;
            lastTurnCombatEvents.add(CombatEvent.interceptedStrike(attacker.id, defender.id,
                            city.index, carrier.definition.id, payload.definition.id)
                    .launchSlot(order.actionBuildingSlot)
                    .counter(counterName, counterDefense.actionBuildingSlot)
                    .battleStartNum(order.battleStartNum)
                    .build());
            return;
        }

        if (order.payloadName.isBioload()) {
            int bioLevel = payload.definition.level;
            biologicalEffects.add(createBiologicalEffect(defender, city, bioLevel));
        }
        int casualties = populationChanges.addBattleCasualties(city, rolledCasualties);
        CombatEvent.Builder strike = CombatEvent.strikeImpact(attacker.id, defender.id,
                        city.index, carrier.definition.id, payload.definition.id, casualties)
                .launchSlot(order.actionBuildingSlot)
                .battleStartNum(order.battleStartNum)
                .bioload(payload.definition.id.isBioload());
        if (counterDefense != null) strike.counter(counterName, counterDefense.actionBuildingSlot);
        lastTurnCombatEvents.add(strike.build());
        recordLargestBattle(attacker, defender, casualties);
        // Human orders retain an empty source ship_attack_arr. The presenter's
        // missing three casualty entries produce its 40-point regard fallback.
        // AI non-ship orders leave that array undefined and use actual casualties.
        order.battleRegardLoss = attacker.human ? 40 : casualties;
        order.hasBattleRegardResult = true;
        if (rolledCasualties > 0) {
            addToHighscore(attacker, 1, casualties);
        }
    }

    private void resolveShipPreparedAttack(ActionOrder order, PlayerState attacker,
                                          PlayerState defender, WeaponState carrier,
                                          List<ActionOrder> resolvedDefenses,
                                          List<BiologicalEffect> biologicalEffects,
                                          TurnPopulationChanges populationChanges) {
        if (!order.weaponName.equals(attacker.preparedCarrierName)
                || !defender.alive || defender.hasCeasefireWith(attacker.id)
                || order.shipStrikes.isEmpty() || order.shipStrikes.size() > 3) {
            addMessage(attacker, "Ship strike cancelled: target or payload sequence is unavailable.");
            return;
        }
        Map<WeaponId, Integer> payloadUse = new LinkedHashMap<>();
        for (ShipStrike strike : order.shipStrikes) {
            CityState city = defender.getCity(strike.cityIndex);
            WeaponState payload = attacker.weapons.get(strike.payloadName);
            if (strike.targetPlayerId != defender.id || city == null
                    || city.populationMillions <= 0
                    || !isCompatiblePayload(carrier, payload) || !payload.active) {
                addMessage(attacker, "Ship strike cancelled: target or payload sequence is unavailable.");
                return;
            }
            Integer count = payloadUse.get(strike.payloadName);
            payloadUse.put(strike.payloadName, count == null ? 1 : count + 1);
        }
        for (Map.Entry<WeaponId, Integer> used : payloadUse.entrySet()) {
            WeaponState payload = attacker.weapons.get(used.getKey());
            if (payload.inStock < used.getValue()) {
                addMessage(attacker, "Ship strike cancelled: selected payload stock is unavailable.");
                return;
            }
        }

        WeaponId counterName = carrier.definition.counteredBy;
        ActionOrder counterDefense = findCounterDefense(resolvedDefenses, defender.id,
                counterName);
        boolean hasMatchingDefense = counterDefense != null;
        List<ShipStrikeResult> results = new ArrayList<>(3);
        for (int strikeIndex = 0; strikeIndex < order.shipStrikes.size(); strikeIndex++) {
            ShipStrike strike = order.shipStrikes.get(strikeIndex);
            WeaponState payload = attacker.weapons.get(strike.payloadName);
            int rolledCasualties = sourceShipStrikeCasualties(
                    payload.definition.maxKillsMillions, random);
            boolean counterRollIntercepts = shipCounterRollIntercepts(random);
            boolean intercepted = hasMatchingDefense && counterRollIntercepts;
            if (!intercepted && payload.definition.id.isBioload()) {
                int level = payload.definition.level;
                biologicalEffects.add(createBiologicalEffect(defender,
                        defender.getCity(strike.cityIndex), level));
            }
            results.add(new ShipStrikeResult(strike, payload.definition.id,
                    rolledCasualties, intercepted,
                    order.shipStrikes.size() - 1 - strikeIndex));
        }

        // Sub_presenter.turnResults enumerates the ship's attack array with
        // for-in for the second deactivation pass. Flash visits the indexes
        // backward, so mixed payload levels consume different slices of RNG.
        for (int index = order.shipStrikes.size() - 1; index >= 0; index--) {
            ShipStrike strike = order.shipStrikes.get(index);
            if (!strike.payloadName.isBioload()) {
                continue;
            }
            int level = WeaponCatalog.byId(strike.payloadName).level;
            biologicalEffects.add(createBiologicalEffect(defender,
                    defender.getCity(strike.cityIndex), level));
        }

        attacker.preparedCarrierName = null;
        attacker.preparedLaunchSlot = -1;
        for (ShipStrike strike : order.shipStrikes) {
            battleStockUses.add(attacker.weapons.get(strike.payloadName));
        }
        int totalCasualties = 0;
        for (ShipStrikeResult result : results) {
            ShipStrike strike = result.strike;
            CityState city = defender.getCity(strike.cityIndex);
            int casualties;
            if (result.intercepted) {
                casualties = 0;
                lastTurnCombatEvents.add(CombatEvent.interceptedStrike(attacker.id, defender.id,
                                city.index, carrier.definition.id, result.payloadName)
                        .counter(counterName, counterDefense.actionBuildingSlot)
                        .shipPayloadIndex(result.sourcePlaneIndex)
                        .battleStartNum(order.battleStartNum)
                        .bioload(result.payloadName.isBioload())
                        .build());
            } else {
                casualties = populationChanges.addBattleCasualties(city,
                        result.rolledCasualties);
                CombatEvent.Builder impact = CombatEvent.strikeImpact(attacker.id, defender.id,
                                city.index, carrier.definition.id, result.payloadName, casualties)
                        .shipPayloadIndex(result.sourcePlaneIndex)
                        .battleStartNum(order.battleStartNum)
                        .bioload(result.payloadName.isBioload());
                if (hasMatchingDefense) impact.counter(counterName, counterDefense.actionBuildingSlot);
                lastTurnCombatEvents.add(impact.build());
                totalCasualties += casualties;
                recordLargestBattle(attacker, defender, casualties);
                // The source checks the un-clamped ship result before applying
                // city population limits, then scores the clamped casualty
                // amount (including zero) for every non-intercepted hit.
                if (result.rolledCasualties > 0) {
                    addToHighscore(attacker, 1, casualties);
                }
            }
        }
        // Presenter_updatePlayerVars_2 reads casualties from the ship's input
        // attack array, whose entries contain only city/weapon IDs. Its sum is
        // NaN and the source falls back to 40 for regard loss, even though the
        // resolved sortie results may have a different casualty total.
        order.battleRegardLoss = SOURCE_SHIP_REGARD_LOSS_FALLBACK;
        order.hasBattleRegardResult = true;
    }

    /** Source ship counter roll uses randRange(1, 3) == 2: one of three strikes. */
    static boolean shipCounterRollIntercepts(Random random) {
        return random.nextInt(3) + 1 == 2;
    }

    /** Source soldier casualties: Math.round(Tools.randRange(maxKills/2, maxKills)). */
    static int sourceDirectAttackCasualties(int maximum, Random random) {
        return sourceRandRangeRounded(maximum / 2f, maximum, random);
    }

    /** Source Tools.randRange(maxKills/2, maxKills), followed by Math.round. */
    static int sourceShipStrikeCasualties(int maximum, Random random) {
        float minimum = maximum / 2f;
        return sourceRandRangeRounded(minimum, maximum, random);
    }

    /** Source Tools.randRange(1, 9) != 5: eight outcomes intercept. */
    static boolean counterIntercepts(Random random) {
        return random.nextInt(9) + 1 != 5;
    }

    /** Mirrors Flash's inclusive integer randRange followed by Math.round. */
    static int sourceStrikeCasualties(int maximum, boolean attackerIsHuman,
                                     boolean targetIsHuman, Random random) {
        boolean aiAttackingHuman = targetIsHuman && !attackerIsHuman;
        float minimum = aiAttackingHuman ? maximum : maximum / 1.5f;
        float upper = aiAttackingHuman ? maximum * 1.2f : maximum;
        return sourceRandRangeRounded(minimum, upper, random);
    }

    /** Flash Tools.randRange floors an inclusive random offset before Math.round. */
    private static int sourceRandRangeRounded(float minimum, float maximum, Random random) {
        int offset = (int) Math.floor(random.nextDouble() * (maximum - minimum + 1.0));
        return (int) Math.floor(minimum + offset + 0.5);
    }

    private int sourceStrikeCasualties(int maximum, boolean attackerIsHuman,
                                       boolean targetIsHuman) {
        return sourceStrikeCasualties(maximum, attackerIsHuman, targetIsHuman, random);
    }

    private BiologicalEffect createBiologicalEffect(PlayerState target, CityState city,
                                                    int level) {
        if (level < 1 || level >= BIO_DISABLED_STOCK_ATTEMPTS.length) {
            level = 1;
        }
        BiologicalEffect effect = new BiologicalEffect(target.id, city.index);
        // Sub_presenter marks the resolved city before BattlePlayback copies it.
        city.bioloadInBattle = true;
        for (int i = 0; i < level; i++) {
            effect.disabledActions.add(BIO_DISABLED_ACTIONS[random.nextInt(
                    BIO_DISABLED_ACTIONS.length)]);
        }

        // Sub_model.createBioHazardArr samples the local human's 26-entry weaponArr;
        // Presenter then applies those IDs to the contaminated target's stock.
        List<WeaponState> sourceWeaponArray = new ArrayList<>(26);
        for (WeaponState weapon : getHuman().weapons.values()) {
            if (weapon.definition.productionGroup != 8) {
                sourceWeaponArray.add(weapon);
            }
        }
        int attempts = BIO_DISABLED_STOCK_ATTEMPTS[level];
        for (int i = 0; i < attempts && !sourceWeaponArray.isEmpty(); i++) {
            WeaponState weapon = sourceWeaponArray.get(random.nextInt(sourceWeaponArray.size()));
            if (weapon.active) {
                effect.disabledWeapons.add(weapon.definition.id);
            }
        }
        return effect;
    }

    private void applyBiologicalEffects(List<BiologicalEffect> effects) {
        for (BiologicalEffect effect : effects) {
            PlayerState target = playerById(effect.targetPlayerId);
            target.bioloaded = true;
            target.bioloadedActions.addAll(effect.disabledActions);
            for (WeaponId weaponName : effect.disabledWeapons) {
                WeaponState weapon = target.weapons.get(weaponName);
                // Presenter.deactivateAfterBio tests the numeric _stock field's
                // truthiness. rocket1 has source weaponID 0, so its sampled
                // entry consumes RNG but does not disable the target's stock.
                if (weapon != null && weaponName != WeaponId.ROCKET1) {
                    weapon.active = false;
                    weapon.bioloaded = true;
                }
            }
        }
    }

    /** Sub_presenter.turnResults clears last turn's contamination on active players. */
    private void clearPreviousBiologicalEffects() {
        for (PlayerState player : players) {
            if (!player.alive) {
                continue;
            }
            player.bioloadedActions.clear();
            player.bioloaded = false;
            for (WeaponState weapon : player.weapons.values()) {
                if (weapon.bioloaded) {
                    weapon.bioloaded = false;
                    weapon.active = true;
                }
            }
            for (CityState city : player.cities) {
                city.bioloaded = false;
            }
        }
    }

    private static boolean isSpaceStrike(ActionOrder order) {
        return order.action == Action.PREPARED_ATTACK && order.weaponName == WeaponId.SPACE
                && !order.prepareCarrier;
    }

    private boolean isSpaceStrikeWithoutPhysicalSlot(ActionOrder order) {
        // The phone adapter discards the private preparation's preLocation.
        // Older Android checkpoints may explicitly carry that launch location.
        if (!isSpaceStrike(order)) return false;
        PlayerState player = playerById(order.playerId);
        return player.preparedCarrierName != WeaponId.SPACE || player.preparedLaunchSlot < 1;
    }

    private static boolean usesFixedPreparedLaunchSlot(String frame) {
        return SourceCarrierBuildingFrames.SILO.equals(frame)
                || SourceCarrierBuildingFrames.AIRFIELD.equals(frame)
                || SourceCarrierBuildingFrames.AIRCRAFT_CARRIER.equals(frame)
                || SourceCarrierBuildingFrames.SPACE_ROCKET.equals(frame);
    }

    private void publishCarrierPreparations(ActionOrder[] carrierPreparations) {
        for (ActionOrder preparation : carrierPreparations) {
            if (preparation == null) {
                continue;
            }
            PlayerState player = playerById(preparation.playerId);
            player.preparedCarrierName = preparation.weaponName;
            player.expiredShipPreparation = false;
            player.preparedLaunchSlot = preparation.weaponName != WeaponId.SPACE
                    && usesFixedPreparedLaunchSlot(preparation.actionBuildingFrameName)
                    ? preparation.actionBuildingSlot : -1;
        }
    }

    private void expirePreparedAttacks() {
        for (PlayerState player : players) {
            if (!player.alive || player.preparedCarrierName == null) {
                continue;
            }
            // Sub_presenter.turnResults cancels an unused carrier by changing
            // its status. A completed launch has already cleared the ready slot.
            player.expiredShipPreparation = player.preparedCarrierName == WeaponId.SHIP;
            player.preparedCarrierName = null;
            player.preparedLaunchSlot = -1;
        }
    }

    private void resolveSpyAttack(PlayerState attacker, PlayerState defender,
                                  WeaponState spy, List<ActionOrder> turnOrders,
                                  long sourceMoneyBase,
                                  Map<WeaponId, Integer> sourceWeaponStock,
                                  List<SpyOutcome> outcomes) {
        int level = spy.definition.level;
        int[] statistics = SPY_STATISTICS[level - 1];
        int weaponCount = 1 + random.nextInt(statistics[0]);
        int moneyPercent = level * 10
                + random.nextInt(statistics[1] - level * 10 + 1);
        // Sub_presenter creates every spy result array before Presenter applies
        // any of them, so concurrent missions calculate their offers and theft
        // candidates from the same pre-battle defender snapshot. Transfers and
        // stock removal below still clamp to live balances, as the source result
        // handler does.
        long moneyAmount = Math.round((sourceMoneyBase / 100.0d) * moneyPercent);
        moneyAmount = Math.min(moneyAmount, SPY_MONEY_CAP[difficulty]);
        if (defender.specialPerson) {
            // The source stores the money amount before its later local $20M adjustment.
            weaponCount = 1;
        }

        List<String> availableSpyActions = new ArrayList<>();
        Collections.addAll(availableSpyActions, SPY_ACTION_CATEGORIES);
        for (ActionOrder planned : turnOrders) {
            if (planned.playerId == attacker.id) {
                String excluded = spyActionCategory(planned.action);
                if (excluded != null) {
                    availableSpyActions.remove(excluded);
                }
            }
        }
        if (!availableSpyActions.isEmpty()) {
            // Flash records a nonempty objective in _spyArr[1] even when
            // the mission steals nothing. Preserve its draw before item selection.
            random.nextInt(availableSpyActions.size());
        }

        List<WeaponState> availableTargets = new ArrayList<>();
        List<WeaponState> defenderWeapons = new ArrayList<>(defender.weapons.values());
        // Sub_presenter.createSpyStealArray enumerates WeaponStock.weaponArr
        // with ActionScript keys(), which visits array slots from last to first.
        for (int index = defenderWeapons.size() - 1; index >= 0; index--) {
            WeaponState targetWeapon = defenderWeapons.get(index);
            int maximumTargetLevel = defender.specialPerson ? 1 : level;
            Integer sourceStock = sourceWeaponStock.get(targetWeapon.definition.id);
            if (sourceStock != null && sourceStock > 0
                    && targetWeapon.definition.level <= maximumTargetLevel
                    && !targetWeapon.definition.id.isSpy()
                    // Source counter weapons live in WeaponStock.counterArr,
                    // outside the weaponArr searched by createSpyStealArray.
                    && !targetWeapon.definition.id.isCounter()) {
                availableTargets.add(targetWeapon);
            }
        }
        weaponCount = Math.min(weaponCount, availableTargets.size());
        List<WeaponState> stolenWeapons = new ArrayList<>(weaponCount);
        for (int i = 0; i < weaponCount; i++) {
            stolenWeapons.add(availableTargets.remove(random.nextInt(availableTargets.size())));
            addToHighscore(attacker, 2, 1);
        }
        outcomes.add(new SpyOutcome(attacker, defender, moneyAmount, stolenWeapons));
    }

    private void applySpyOutcome(SpyOutcome outcome, Map<Integer, Set<String>> newlyInvented) {
        PlayerState attacker = outcome.attacker;
        PlayerState defender = outcome.defender;
        int stolenMoney = (int) Math.min(defender.moneyMillions, outcome.money);
        defender.moneyMillions -= stolenMoney;
        attacker.moneyMillions += stolenMoney;
        StringBuilder attackerDetails = new StringBuilder();
        StringBuilder defenderDetails = new StringBuilder();
        for (WeaponState targetWeapon : outcome.weapons) {
            WeaponState matchingWeapon = attacker.weapons.get(targetWeapon.definition.id);
            String prettyName = targetWeapon.definition.sourceDisplayName();
            if (matchingWeapon.active) {
                matchingWeapon.inStock++;
                if (targetWeapon.inStock > 0) {
                    targetWeapon.inStock--;
                }
                attackerDetails.append("WEAPON: ").append(prettyName).append(" <br/> ");
                defenderDetails.append("STOLEN: ").append(prettyName).append(" <br/> ");
            } else {
                matchingWeapon.active = true;
                String technology = targetWeapon.definition.technology;
                if (attacker.inventedTechnologies.add(technology)) {
                    newlyInvented.computeIfAbsent(attacker.id, id -> new LinkedHashSet<>())
                            .add(technology);
                }
                if (attacker.id == 0) {
                    invalidateResearchChoices();
                }
                attackerDetails.append(" TECHNOLOGY: ").append(prettyName).append(" <br/> ");
            }
        }
        // doTR_from_battle publishes both messages before later turn summaries.
        addMessage(attacker, formatSpyMissionResult(true, stolenMoney, attackerDetails));
        addMessage(defender, formatSpyMissionResult(false, stolenMoney, defenderDetails));
    }

    static String formatSpyMissionResult(boolean sentMission, int stolenMoneyMillions, CharSequence details) {
        if (stolenMoneyMillions > 0) {
            String intro = sentMission ? "YOUR SPY STOLE" : "AN ENEMY SPY STOLE";
            return intro + " <br/> $" + stolenMoneyMillions + ".000.000,<br/> " + details;
        }
        // The source still has an objective string when nothing was stolen.
        String intro = sentMission ? "YOUR SPY STOLE" : "A ENEMY SPY STOLE";
        return intro + " <br/>" + details;
    }

    private static String spyActionCategory(Action action) {
        switch (action) {
            case RESOURCES:
                return "resources";
            case PRODUCTION:
                // Source production results are "produce2" and
                // "production_building", neither of which removes "factory"
                // from the spy-action choices.
                return null;
            case RESEARCH:
                return "tech";
            case MASS_MEDIA:
                return "religion";
            case DIPLOMACY:
                return "diplomacy";
            default:
                return null;
        }
    }

    private void advanceSpyReadiness(PlayerState player) {
        player.spyReadiness = Math.min(100, player.spyReadiness + 25);
    }

    static boolean canUseSpy(PlayerState player, WeaponState weapon) {
        return weapon.definition.id.isSpy()
                && weapon.definition.level <= player.spyReadiness / 25;
    }

    /**
     * Recovered Presenter.doTR_from_battle propaganda calculation. Influence is
     * limited by the acting nation's religion and population advantage, then
     * the selected enemy city loses citizens that are distributed across the
     * acting nation's populated cities using the source's rounded per-city share.
     */
    private void resolvePropaganda(ActionOrder order,
                                   TurnPopulationChanges populationChanges,
                                   int publishedBattleCasualties) {
        PlayerState attacker = playerById(order.playerId);
        PlayerState defender = playerById(order.targetPlayerId);
        CityState targetCity = defender.getCity(order.targetCityIndex);
        if (!defender.alive || targetCity == null || targetCity.populationMillions <= 0) {
            addMessage(attacker, "Propaganda cancelled: target city is no longer available.");
            return;
        }

        int transfer = calculatePropagandaTransfer(attacker, defender,
                Math.max(0, targetCity.populationMillions - publishedBattleCasualties));
        int targetLossSequenceIndex = populationChanges
                .propagandaLossesFor(targetCity).size();
        // Source passes the Player object where addToHighscore expects a player
        // ID. That still consumes its 0..50 RNG draw, but its NaN score update
        // is discarded; reproduce this source quirk for seeded parity.
        random.nextInt(51);
        populationChanges.addPropagandaLoss(targetCity, transfer);
        lastTurnPropagandaEvents.add(new PropagandaEvent(attacker.id, defender.id,
                order.targetCityIndex, transfer, targetLossSequenceIndex));
        int recipientCount = 0;
        for (CityState city : attacker.cities) {
            if (city.populationMillions > 0
                    && !populationChanges.isPropagandaExcluded(city)) {
                recipientCount++;
            }
        }
        if (recipientCount > 0) {
            int share = Math.round((float) transfer / recipientCount);
            for (CityState city : attacker.cities) {
                if (city.populationMillions > 0
                        && !populationChanges.isPropagandaExcluded(city)) {
                    populationChanges.addPropagandaGain(city, share);
                }
            }
        }
        if (transfer > 0) {
            addMessage(attacker, "You gained " + transfer
                    + ".000.000 citizens from propaganda");
            addMessage(defender, "You lost " + transfer
                    + ".000.000 citizens from propaganda");
        }
    }

    public boolean configurePropaganda(int targetPlayerId, int cityIndex) {
        if (selectedAction != Action.PROPAGANDA
                || !canTargetPropagandaCity(targetPlayerId, cityIndex)) {
            return false;
        }
        selectedTargetPlayer = targetPlayerId;
        selectedTargetCity = cityIndex;
        propagandaCitySelected = true;
        selectedActionTargetConfirmed = true;
        return true;
    }

    /** Source attackable-city selection excludes the human and active ceasefires. */
    public boolean canTargetPropagandaCity(int targetPlayerId, int cityIndex) {
        if (targetPlayerId <= 0 || targetPlayerId >= players.length
                || cityIndex < 0 || cityIndex >= 5) {
            return false;
        }
        PlayerState target = players[targetPlayerId];
        CityState city = target.getCity(cityIndex);
        return target.alive && city != null && city.populationMillions > 0
                && !getHuman().hasCeasefireWith(targetPlayerId);
    }

    public void cyclePropagandaTarget(int direction) {
        if (direction == 0 || selectedAction != Action.PROPAGANDA) {
            return;
        }
        for (int step = 1; step < players.length; step++) {
            int candidate = 1 + Math.floorMod(selectedTargetPlayer - 1
                    + Integer.signum(direction) * step, players.length - 1);
            int cityIndex = firstPopulatedCity(players[candidate], selectedTargetCity);
            if (canTargetPropagandaCity(candidate, cityIndex)) {
                configurePropaganda(candidate, cityIndex);
                return;
            }
        }
    }

    public void cyclePropagandaCity(int direction) {
        if (direction == 0 || selectedAction != Action.PROPAGANDA) {
            return;
        }
        PlayerState target = players[selectedTargetPlayer];
        for (int step = 1; step <= target.cities.size(); step++) {
            int cityIndex = Math.floorMod(selectedTargetCity
                    + Integer.signum(direction) * step, target.cities.size());
            if (target.getCity(cityIndex).populationMillions > 0) {
                configurePropaganda(selectedTargetPlayer, cityIndex);
                return;
            }
        }
    }

    public boolean canAcceptPropaganda() {
        return selectedAction == Action.PROPAGANDA && propagandaCitySelected
                && canTargetPropagandaCity(selectedTargetPlayer, selectedTargetCity);
    }

    /** Source upper bound used by the propaganda action preview, in millions. */
    public int getPropagandaTransferEstimate(int targetPlayerId, int cityIndex) {
        if (targetPlayerId <= 0 || targetPlayerId >= players.length
                || cityIndex < 0 || cityIndex >= 5) {
            return 0;
        }
        PlayerState attacker = getHuman();
        PlayerState defender = players[targetPlayerId];
        CityState city = defender.getCity(cityIndex);
        if (!defender.alive || city.populationMillions <= 0) {
            return 0;
        }
        return calculatePropagandaTransfer(attacker, defender, city);
    }

    private static int calculatePropagandaTransfer(PlayerState attacker,
                                                   PlayerState defender,
                                                   CityState city) {
        return calculatePropagandaTransfer(attacker, defender,
                city.populationMillions);
    }

    private static int calculatePropagandaTransfer(PlayerState attacker,
                                                   PlayerState defender,
                                                   int cityPopulationAfterBattle) {
        int religionAdvantage = Math.max(0, attacker.religion - defender.religion);
        int populationShift = 0;
        int populationAdvantage = attacker.populationMillions - defender.populationMillions;
        if (populationAdvantage > 80) {
            populationShift = -4;
        } else if (populationAdvantage > 40) {
            populationShift = -2;
        } else if (populationAdvantage > 20) {
            populationShift = -1;
        } else if (populationAdvantage < -80) {
            populationShift = 4;
        } else if (populationAdvantage < -40) {
            populationShift = 2;
        } else if (populationAdvantage < -20) {
            populationShift = 1;
        }

        int influence = attacker.religion > defender.religion ? religionAdvantage : 0;
        influence = Math.min(attacker.human ? 15 : 25, influence);
        influence = defender.religion == 100 ? 0 : Math.max(0, influence + populationShift);
        // Presenter.doTR_from_battle divides first using doubles. Reordering
        // this expression changes half-boundaries (58M at influence 20).
        // The recovered runtime implements Math.round as floor(value + .5).
        double loss = (cityPopulationAfterBattle / 100.0d) * (influence + 5);
        int roundedLoss = Math.min((int) Math.floor(loss + 0.5d), 40);
        return (int) Math.floor(roundedLoss / 2.0d + 0.5d);
    }

    private void applyPopulationChanges(TurnPopulationChanges changes) {
        // The battle removes destroyed cities before checking for defeat.
        // The later result phase commits changes to surviving cities only
        // when the human still has a city.
        boolean humanSurvives = false;
        for (CityState city : getHuman().cities) {
            if (!isCityDestroyedAtBattleEnd(city, changes)) {
                humanSurvives = true;
                break;
            }
        }
        for (PlayerState player : players) {
            for (CityState city : player.cities) {
                if (!humanSurvives) {
                    if (isCityDestroyedAtBattleEnd(city, changes)) {
                        city.setPopulationMillions(0);
                    }
                    continue;
                }
                city.setPopulationMillions(city.populationMillions
                        - changes.battleCasualtiesFor(city));
                for (int loss : changes.propagandaLossesFor(city)) {
                    if (city.populationMillions <= 0) {
                        break;
                    }
                    city.setPopulationMillions(city.populationMillions - loss);
                }
                city.setPopulationMillions(city.populationMillions
                        + changes.propagandaGainFor(city));
            }
            player.populationMillions = totalPopulation(player);
        }
    }

    private static boolean isCityDestroyedAtBattleEnd(CityState city, TurnPopulationChanges changes) {
        int population = city.populationMillions - changes.battleCasualtiesFor(city)
                + changes.propagandaGainFor(city);
        for (int loss : changes.propagandaLossesFor(city)) {
            population -= loss;
        }
        return population <= 0;
    }

    private static int totalPopulation(PlayerState player) {
        int population = 0;
        for (CityState city : player.cities) {
            population += Math.max(0, city.populationMillions);
        }
        return population;
    }

    private void refreshMatchStatus() {
        for (PlayerState player : players) {
            player.populationMillions = totalPopulation(player);
            if (player.populationMillions <= 0 && player.alive) {
                eliminatePlayer(player);
            }
        }
        if (!getHuman().alive) {
            matchStatus = MatchStatus.DEFEAT;
            captureFinalScore();
            return;
        }
        for (int playerId = 1; playerId < players.length; playerId++) {
            if (players[playerId].alive) {
                return;
            }
        }
        matchStatus = MatchStatus.VICTORY;
        captureFinalScore();
    }

    /** Matches Model.killPlayer cleanup without changing prior victims' flag credit. */
    private void eliminatePlayer(PlayerState eliminated) {
        // Player.kill discards this nation's early battle reports. If the
        // human survived, updatePlayerVars_4 can still append fresh summaries.
        eliminated.shortMessages.clear();
        for (CityState city : eliminated.cities) {
            city.setPopulationMillions(0);
            city.bioloaded = false;
        }
        // Model.killPlayer writes lastattackedby_num, a separate unused field.
        // Flags and endgame score still read the original lastAttackedBy_num.
        eliminated.populationMillions = 0;
        eliminated.alive = false;
    }

    private void captureFinalScore() {
        if (finalScoreBreakdown != null) {
            return;
        }
        int humanCreditedFlags = 0;
        // Source playerArr contains only nations selected for this match.
        for (int playerId = 0; playerId < initialPlayerCount; playerId++) {
            if (players[playerId].lastAttackedByPlayerId == 0) {
                humanCreditedFlags++;
            }
        }
        finalScoreBreakdown = FinalScoreBreakdown.calculate(getHuman().score,
                getHuman().satellitesUsed, humanCreditedFlags);
    }

    private void resolveProduction(ActionOrder order, ProductionResult result) {
        PlayerState producer = playerById(order.playerId);
        Map<String, Double> amounts = new LinkedHashMap<>();
        if (order.sliderProductionBudgets != null) amounts.putAll(order.sliderProductionBudgets);
        else for (Map.Entry<String, Integer> entry : order.productionBudgets.entrySet())
            amounts.put(entry.getKey(), entry.getValue().doubleValue());
        List<Map.Entry<String, Double>> investments = new ArrayList<>(amounts.entrySet());
        investments.sort((left, right) -> Integer.compare(
                sourceProductionInvestmentOrder(left.getKey()),
                sourceProductionInvestmentOrder(right.getKey())));
        // The Flash's productionInvestmentArr has a fixed display order that
        // differs from weapon group numbers. Turn results preserve that order.
        for (Map.Entry<String, Double> investment : investments) {
            result.refundMillions += resolveProductionInvestment(producer, investment.getKey(),
                    investment.getValue(), result.purchases);
        }
    }

    private void appendProductionMessages(PlayerState producer, ProductionResult result) {
        if (!result.purchases.isEmpty()) {
            StringBuilder summary = new StringBuilder("Weapons produced:  <br />");
            List<WeaponCatalog.Definition> catalog = WeaponCatalog.all();
            // WeaponStock.boughtMSG scans regular stock backward and appends the counters.
            for (int index = catalog.size() - 1; index >= 0; index--) {
                WeaponCatalog.Definition weapon = catalog.get(index);
                if (weapon.productionGroup != 8) {
                    appendProductionPurchase(summary, result.purchases, weapon);
                }
            }
            appendProductionPurchase(summary, result.purchases, WeaponCatalog.byId(WeaponId.ANTI_AIR));
            appendProductionPurchase(summary, result.purchases, WeaponCatalog.byId(WeaponId.ANTI_ROCKET));
            addMessage(producer, summary.toString());
        }
        if (result.refundMillions > 0) {
            addMessage(producer, PRODUCTION_REFUND_PREFIX + result.refundMillions + ".000.000");
        }
    }

    private static void appendProductionPurchase(StringBuilder summary, Map<WeaponId, Integer> purchases,
                                                  WeaponCatalog.Definition weapon) {
        Integer count = purchases.get(weapon.id);
        if (count != null) {
            summary.append(" -- ").append(weapon.productionLabel()).append(" x").append(count).append(" <br />");
        }
    }

    private static int sourceProductionInvestmentOrder(String category) {
        switch (category) {
            case "rockets": return 0;
            case "planes": return 1;
            case "special": return 2;
            case "warhead": return 3;
            case "bioload": return 4;
            case "soldier": return 5;
            case "spy": return 6;
            case "defense": return 7;
            default: return Integer.MAX_VALUE;
        }
    }

    private long resolveProductionInvestment(PlayerState producer, String category, double budget,
                                             Map<WeaponId, Integer> purchases) {
        int group = productionGroup(category);
        // A positive allocation visits the source candidate loop even when
        // its budget floors to zero. Its empty draw still advances the RNG.
        if (group == 0 || budget < 0) {
            return 0;
        }
        List<WeaponState> candidates = new ArrayList<>();
        int minimumCost = Integer.MAX_VALUE;
        for (WeaponState weapon : producer.weapons.values()) {
            WeaponCatalog.Definition definition = weapon.definition;
            // Presenter.updatePlayerVars_3 explicitly inserts both defense
            // counters before considering budget or active state for every
            // producer, including scripted and AI actions.
            if (definition.productionGroup == group
                    && (group == 8
                    || (weapon.active && (group == 7 || definition.costMillions < budget)))) {
                candidates.add(weapon);
                minimumCost = Math.min(minimumCost, definition.costMillions);
            }
        }
        // The Flash computes its minimum candidate cost before removing items at
        // the stock cap. That stale minimum controls how long its random purchase
        // loop continues after the remaining budget can no longer buy the sole
        // uncapped item.
        // The Flash removes capped items while walking forward. It increments
        // the index after splice, so the item shifted into a removed slot is
        // skipped. That source quirk matters when a category has multiple
        // weapons: a capped lower tier can be removed while the next tier is
        // still eligible for the purchase loop.
        for (int index = 0; index < candidates.size(); index++) {
            if (candidates.get(index).inStock >= PLAYER_STOCK_CAP) {
                candidates.remove(index);
            }
        }
        if (candidates.isEmpty()) {
            // Presenter_updatePlayerVars_3 still calls randRange(0, -1) once
            // for an empty filtered production list. Tools.randRange consumes
            // one random() draw and returns zero for that zero-width range.
            random.nextDouble();
            return 0;
        }
        double remaining = budget;
        int attempts = 0;
        while (!candidates.isEmpty()) {
            WeaponState weapon = candidates.get(random.nextInt(candidates.size()));
            if (weapon.inStock <= PLAYER_STOCK_CAP) {
                if (group == 7) {
                    int denominator = 2 + random.nextInt(24);
                    int investment = (int) Math.round(remaining / (double) denominator);
                    weapon.investmentMillions += investment;
                    producer.moneyMillions -= investment;
                    remaining -= investment;
                    int unitsBought = 0;
                    while (weapon.investmentMillions >= weapon.definition.costMillions
                            && unitsBought < 15) {
                        weapon.inStock++;
                        weapon.investmentMillions -= weapon.definition.costMillions;
                        purchases.merge(weapon.definition.id, 1, Integer::sum);
                        unitsBought++;
                    }
                } else if (weapon.definition.costMillions <= remaining) {
                    // Source Easy AI scores selections of spy3/spy4 but does
                    // not purchase them or spend their production budget.
                    boolean blockedEasyAiSpy = !producer.human && difficulty == 0
                            && (weapon.definition.id == WeaponId.SPY3
                            || weapon.definition.id == WeaponId.SPY4);
                    if (!blockedEasyAiSpy) {
                        weapon.inStock++;
                        producer.moneyMillions -= weapon.definition.costMillions;
                        remaining -= weapon.definition.costMillions;
                        purchases.merge(weapon.definition.id, 1, Integer::sum);
                    }
                    addToHighscore(producer, 3, weapon.definition.level);
                }
            }
            if ((group == 7 ? remaining <= 0 : remaining < minimumCost)
                    || attempts > 30) {
                break;
            }
            attempts++;
        }
        return remaining > 0 && !candidates.isEmpty() ? Math.round(remaining) : 0;
    }

    void addToHighscore(PlayerState player, int actionIndex, int multiplier) {
        int[] sourceWeights = {151, 1213, 1001, 2001, 3002, 200, 101, 910};
        long points = sourceWeights[actionIndex] + random.nextInt(51);
        int effectiveMultiplier = multiplier == 0 ? 1 : multiplier;
        // The source difficulty buttons are numbered 1..3, but the menu stores
        // button number minus one. Preserve that source 0..2 multiplier here.
        player.score += points * effectiveMultiplier * difficulty;
    }

    static int productionGroup(String category) {
        for (int index = 0; index < STARTING_PRODUCTION_CATEGORIES.length; index++) {
            if (STARTING_PRODUCTION_CATEGORIES[index].equals(category)) {
                return PRODUCTION_GROUPS[index];
            }
        }
        return 0;
    }

    static boolean isProductionGroupUnlocked(PlayerState player, int group) {
        if (group == 8) {
            return true;
        }
        for (TechnologyCatalog.Definition technology : TechnologyCatalog.all()) {
            if (technology.group == group && player.hasTechnology(technology.weaponId)) {
                return true;
            }
        }
        return false;
    }

}
