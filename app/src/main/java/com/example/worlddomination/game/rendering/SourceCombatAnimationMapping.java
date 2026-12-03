package com.example.worlddomination.game.rendering;

import com.example.worlddomination.game.simulation.GameState;
import com.example.worlddomination.game.simulation.WeaponCatalog;
import com.example.worlddomination.game.simulation.WeaponId;

/** Resolves completed source combat events to their Flash library symbols. */
public final class SourceCombatAnimationMapping {
    private SourceCombatAnimationMapping() { }

    public static String linkageFor(GameState.CombatEvent event) {
        if (event == null) {
            return null;
        }
        if (event.type == GameState.CombatEventType.STRIKE_IMPACT
                && event.weaponName == WeaponId.SPACE
                && event.payloadName == WeaponId.SPECIAL_LOAD) {
            // Unit.satellite_explosion attaches explosion_warhead_4 directly.
            return "explosion_warhead_4";
        }
        return linkageFor(event.type, event.payloadName, event.counterWeaponName);
    }

    public static String linkageFor(GameState.CombatEventType type, WeaponId payloadName,
                                    WeaponId counterWeaponName) {
        if (type == null) {
            return null;
        }
        if (type == GameState.CombatEventType.STRIKE_IMPACT) {
            if (payloadName == WeaponId.SPECIAL_LOAD) {
                // WeaponStock.specialLoad declares the Flash bioload level-four impact clip.
                return "explosion_bioload_4";
            }
            if (payloadName != null && (payloadName.isWarhead() || payloadName.isBioload())) {
                return linkageForPayload(payloadName);
            }
            return null;
        }
        if (type == GameState.CombatEventType.STRIKE_INTERCEPTED) {
            if (counterWeaponName == WeaponId.ANTI_ROCKET) {
                return "explosion002";
            }
            if (counterWeaponName == WeaponId.ANTI_AIR) {
                return "explosion003";
            }
        }
        return null;
    }

    private static String linkageForPayload(WeaponId payload) {
        String prefix = payload.isBioload() ? "explosion_bioload_" : "explosion_warhead_";
        return prefix + WeaponCatalog.byId(payload).level;
    }
}
