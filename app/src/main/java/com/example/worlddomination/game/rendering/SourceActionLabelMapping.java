package com.example.worlddomination.game.rendering;

import com.example.worlddomination.game.simulation.GameState;

import java.util.List;

/** Labels selected by Sub_model's building_names_to_actions_arr, not by the order's action. */
public final class SourceActionLabelMapping {
    private SourceActionLabelMapping() { }

    /** Ships contribute a label interval but get_playerAB_mc skips their clip. */
    public static boolean selectsBuilding(String frameName, GameState.Action label) {
        return label != null && label == actionForFrame(frameName) && !"ship".equals(frameName);
    }

    /** Returns null when the source building has no matching action-name entry. */
    public static GameState.Action actionForFrame(String frameName) {
        if (frameName == null) return null;
        switch (frameName) {
            case "resources": return GameState.Action.RESOURCES;
            case "factory": return GameState.Action.PRODUCTION;
            case "tech":
            case "technology": return GameState.Action.RESEARCH;
            case "religion": return GameState.Action.MASS_MEDIA;
            case "sub":
            case "space":
            case "ship":
            case "silo":
            case "airfield": return GameState.Action.PREPARED_ATTACK;
            case "base":
            case "helipad":
            case "____":
            case "hatch": return GameState.Action.ATTACK;
            case "propaganda": return GameState.Action.PROPAGANDA;
            case "diplomacy": return GameState.Action.DIPLOMACY;
            case "antiAir_still":
            case "antiRocket_still": return GameState.Action.DEFENSE;
            default: return null;
        }
    }

    /** Finds the physical slot referenced by the source's logical reveal lookup. */
    public static int selectionSlot(List<GameState.ActionBuildingEvent> buildings,
                                    int playerId, GameState.Action label) {
        if (label == null) return 0;
        int selectedSlot = 0;
        int preparedPriority = Integer.MAX_VALUE;
        // Presenter fills the highest empty row for each nation first. The
        // model's descending key scan therefore visits registrations in order.
        for (int index = 0; index < buildings.size(); index++) {
            GameState.ActionBuildingEvent building = buildings.get(index);
            if (building.playerId != playerId || actionForFrame(building.frameName) != label) {
                continue;
            }
            if (label != GameState.Action.PREPARED_ATTACK) return building.slot;
            int priority = preparedSelectionPriority(building.frameName);
            if (priority < preparedPriority) {
                preparedPriority = priority;
                selectedSlot = building.slot;
            }
        }
        return selectedSlot;
    }

    private static int preparedSelectionPriority(String frameName) {
        switch (frameName) {
            case "silo": return 0;
            case "airfield": return 1;
            case "sub": return 2;
            case "space": return 3;
            default: return Integer.MAX_VALUE;
        }
    }
}
