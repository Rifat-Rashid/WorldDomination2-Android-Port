package com.example.worlddomination.game.rendering;

import com.example.worlddomination.game.simulation.ReferenceRandom;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

public final class SourceCityImpactStateTest {
    @Test
    public void hiddenDestroyAfterDamageUsesPopulationFieldAndDoesNotReplayDeathRng() {
        SourceCityImpactState city = new SourceCityImpactState(154, 6);
        ReferenceRandom random = new ReferenceRandom(0);
        for (int i = 0; i < 73; i++) random.nextDouble();
        assertNull(city.apply(10, random));
        assertEquals(154, city.getPrivatePopulation());
        SourceCityImpactState.Transition death = city.destroyHidden(random);
        assertEquals(15, death.targetFrame);
        assertEquals(69099, death.randomName); // Independent original callback trace.
        assertEquals(164.0, city.getCumulativeCasualties(), 0.0);
        assertEquals(0, city.getPrivatePopulation());
        ReferenceRandom confirmed = random.copy();
        assertNull(city.destroyHidden(random));
        assertEquals(164.0, city.getCumulativeCasualties(), 0.0);
        assertEquals(confirmed.nextDouble(), random.nextDouble(), 0.0);
    }

    @Test
    public void legalTankHitChangesCitySevenFromFrameFourToThree() {
        // Legal seed-zero soldier3 battle: the next source draw at global tick
        // 379 is Python Random(0)'s zero-based draw 272.
        ReferenceRandom random = new ReferenceRandom(0);
        for (int draw = 0; draw < 272; draw++) random.nextDouble();
        SourceCityImpactState city = new SourceCityImpactState(47, 4);

        SourceCityImpactState.Transition transition = city.apply(12, random);
        assertNotNull(transition);
        assertEquals(3, transition.targetFrame);
        assertEquals(65848, transition.randomName);
        assertEquals(3, city.getTargetFrame());
        assertEquals(12.0, city.getCumulativeCasualties(), 0.0);
        assertEquals(0.041202949506209285, random.nextDouble(), 0.0);
    }

    @Test
    public void unchangedAndCappedFramesDoNotDrawOrStartTransition() {
        SourceCityImpactState city = new SourceCityImpactState(200, 6);
        ReferenceRandom random = new ReferenceRandom(17);
        ReferenceRandom untouched = random.copy();

        assertNull(city.apply(10.5, random));
        assertNull(city.apply(109.5, random));
        assertEquals(6, city.getTargetFrame());
        assertEquals(120.0, city.getCumulativeCasualties(), 0.0);
        assertEquals(untouched.nextDouble(), random.nextDouble(), 0.0);

        SourceCityImpactState.Transition transition = city.apply(21, random);
        assertNotNull(transition);
        assertEquals(4, transition.targetFrame);
        assertEquals(4, city.getTargetFrame());
    }

    @Test
    public void fractionalCasualtiesAccumulateBeforeCrossingFrameBoundary() {
        SourceCityImpactState city = new SourceCityImpactState(47, 4);
        ReferenceRandom random = new ReferenceRandom(23);
        ReferenceRandom untouched = random.copy();

        assertNull(city.apply(0.4, random));
        assertNull(city.apply(0.6, random));
        assertEquals(4, city.getTargetFrame());
        assertEquals(1.0, city.getCumulativeCasualties(), 0.0);
        assertEquals(untouched.nextDouble(), random.nextDouble(), 0.0);
        assertEquals(3, city.apply(11, random).targetFrame);
    }

    @Test
    public void deathUsesPreviousFramePlusNineAndNeverReplays() {
        SourceCityImpactState city = new SourceCityImpactState(20, 2);
        ReferenceRandom random = new ReferenceRandom(7);
        assertEquals(1, city.apply(19, random).targetFrame);

        SourceCityImpactState.Transition death = city.apply(1, random);
        assertNotNull(death);
        assertEquals(10, death.targetFrame);
        assertEquals(10, city.getTargetFrame());
        ReferenceRandom afterDeath = random.copy();
        assertNull(city.apply(5, random));
        assertEquals(20.0, city.getCumulativeCasualties(), 0.0);
        assertEquals(afterDeath.nextDouble(), random.nextDouble(), 0.0);
    }

    @Test
    public void repeatedPropagandaRefreshReplaysTheSourceDustDrawOrder() {
        // Guarded seed-91 Hard turn-17 source. The first propaganda callback at
        // host tick 231 sees draw 1838, then the two senders run in source order.
        ReferenceRandom random = new ReferenceRandom(91L);
        for (int draw = 0; draw < 1838; draw++) random.nextDouble();
        assertEquals(0.4540583868603164, random.copy().nextDouble(), 0d);
        SourceCityImpactState target = new SourceCityImpactState(80, 6);
        SourceCityImpactState firstRecipient = new SourceCityImpactState(74, 5);
        SourceCityImpactState secondRecipient = new SourceCityImpactState(45, 3);

        assertNull(target.apply(0, random));
        SourceCityImpactState.Transition first = target.apply(11, random);
        assertEquals(5, first.targetFrame);
        assertEquals(50865, first.randomName);
        assertEquals(6, target.refreshImageFrame());
        assertEquals(5, target.getTargetFrame());
        assertEquals(16250, firstRecipient.apply(-2, random).randomName);

        SourceCityImpactState.Transition repeated = target.apply(0, random);
        assertEquals(5, repeated.targetFrame);
        assertEquals(59373, repeated.randomName);
        SourceCityImpactState.Transition latest = target.apply(11, random);
        assertEquals(4, latest.targetFrame);
        assertEquals(67054, latest.randomName);
        assertEquals(6, target.refreshImageFrame());
        assertEquals(4, target.getTargetFrame());
        assertEquals(22, target.getCumulativeCasualties(), 0d);
        assertEquals(80, target.getPrivatePopulation());
        assertEquals(73718, secondRecipient.apply(-3, random).randomName);
        assertEquals(0.2099886474157997, random.copy().nextDouble(), 0d);
    }

    @Test
    public void alreadyDeadCityDoesNotStartAnotherShrink() {
        SourceCityImpactState city = new SourceCityImpactState(0, 13);
        ReferenceRandom random = new ReferenceRandom(11);
        ReferenceRandom untouched = random.copy();
        assertNull(city.apply(5, random));
        assertEquals(13, city.getTargetFrame());
        assertEquals(0.0, city.getCumulativeCasualties(), 0.0);
        assertEquals(untouched.nextDouble(), random.nextDouble(), 0.0);
    }

    @Test
    public void overCapBranchUpdatesPreviousFrameWithoutStartingShrink() {
        // Deliberately inconsistent initial artwork isolates City.as' >6 branch.
        SourceCityImpactState city = new SourceCityImpactState(200, 2);
        ReferenceRandom random = new ReferenceRandom(29);
        ReferenceRandom untouched = random.copy();

        assertNull(city.apply(10, random)); // Remaining 190 exceeds six frames.
        assertEquals(2, city.getTargetFrame());
        assertNull(city.apply(110, random)); // Remaining 80 computes frame six.
        assertEquals(untouched.nextDouble(), random.nextDouble(), 0.0);
        assertEquals(5, city.apply(10, random).targetFrame);
    }
}
