package com.example.worlddomination.game.rendering;

import com.example.worlddomination.game.simulation.GameState;
import com.example.worlddomination.game.simulation.WeaponId;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

public final class SourceCombatAnimationMappingTest {
    @Test
    public void allWarheadAndBioloadLevelsUseTheirOriginalSymbols() {
        for (int level = 1; level <= 4; level++) {
            assertEquals("explosion_warhead_" + level,
                    SourceCombatAnimationMapping.linkageFor(
                            GameState.CombatEventType.STRIKE_IMPACT,
                            WeaponId.fromSourceId("warhead" + level), null));
            assertEquals("explosion_bioload_" + level,
                    SourceCombatAnimationMapping.linkageFor(
                            GameState.CombatEventType.STRIKE_IMPACT,
                            WeaponId.fromSourceId("bioload" + level), null));
        }
        assertEquals("explosion_bioload_4",
                SourceCombatAnimationMapping.linkageFor(
                        GameState.CombatEventType.STRIKE_IMPACT,
                        WeaponId.SPECIAL_LOAD, null));
    }

    @Test
    public void interceptionSymbolsFollowTheMatchingCounterWeapon() {
        assertEquals("explosion002", SourceCombatAnimationMapping.linkageFor(
                GameState.CombatEventType.STRIKE_INTERCEPTED, WeaponId.WARHEAD1, WeaponId.ANTI_ROCKET));
        assertEquals("explosion003", SourceCombatAnimationMapping.linkageFor(
                GameState.CombatEventType.STRIKE_INTERCEPTED, WeaponId.BIOLOAD4, WeaponId.ANTI_AIR));
        assertNull(SourceCombatAnimationMapping.linkageFor(
                GameState.CombatEventType.STRIKE_INTERCEPTED, WeaponId.WARHEAD1, null));
    }

    @Test
    public void unsupportedPayloadsAndDirectAttacksDoNotInventAnAnimation() {
        assertNull(SourceCombatAnimationMapping.linkageFor(
                GameState.CombatEventType.STRIKE_IMPACT, WeaponId.ROCKET1, null));
        assertNull(SourceCombatAnimationMapping.linkageFor(
                GameState.CombatEventType.STRIKE_IMPACT, null, null));
        assertNull(SourceCombatAnimationMapping.linkageFor(
                GameState.CombatEventType.DIRECT_ATTACK, null, null));
    }
}
