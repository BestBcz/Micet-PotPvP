package eu.bcz.micetpvp.nomisplace;

import net.hylist.profile.CraftKnockbackProfile;
import net.hylist.profile.KnockbackProfile;
import org.junit.Test;

import static org.junit.Assert.*;

public class KbSelectionTest {
    @Test
    public void customCopiesGlobalDefaultsWithoutChangingTheBase() {
        CraftKnockbackProfile base = new CraftKnockbackProfile("global");
        base.setFriction(1.75);
        base.setHorizontal(0.35);
        base.setExtraHorizontal(0.61);
        base.setProjectileVertical(0.27);
        base.setStrafeDirectionInfluence(0.3);
        base.setReplaceExistingVelocity(true);
        base.setKnockbackDelayMillis(25);

        KbSelection selected = KbSelection.customFromBase(base, -0.2, 0.0, 0.42);
        KnockbackProfile matchProfile = selected.resolve();

        assertEquals(-0.2, matchProfile.getHorizontal(), 0.0);
        assertEquals(0.0, matchProfile.getVertical(), 0.0);
        assertEquals(0.42, matchProfile.getVerticalLimit(), 0.0);
        assertEquals(1.75, matchProfile.getFriction(), 0.0);
        assertEquals(0.61, matchProfile.getExtraHorizontal(), 0.0);
        assertEquals(0.27, matchProfile.getProjectileVertical(), 0.0);
        assertEquals(0.3, matchProfile.getStrafeDirectionInfluence(), 0.0);
        assertTrue(matchProfile.isReplaceExistingVelocity());
        assertEquals(25, matchProfile.getKnockbackDelayMillis());
        assertEquals(0.35, base.getHorizontal(), 0.0);

        base.setFriction(9.0);
        assertEquals(1.75, selected.resolve().getFriction(), 0.0);
        matchProfile.setFriction(12.0);
        assertEquals(1.75, selected.resolve().getFriction(), 0.0);
    }

    @Test
    public void customEqualityIncludesTheDefaultSnapshot() {
        CraftKnockbackProfile first = new CraftKnockbackProfile("first");
        CraftKnockbackProfile second = new CraftKnockbackProfile("second");
        assertEquals(KbSelection.customFromBase(first, -0.2, 0.0, 0.42),
                KbSelection.customFromBase(second, -0.2, -0.0, 0.42));
        second.setFriction(3.0);
        assertNotEquals(KbSelection.customFromBase(first, -0.2, 0.0, 0.42),
                KbSelection.customFromBase(second, -0.2, 0.0, 0.42));
    }

    @Test
    public void customRejectsNonFiniteValues() {
        CraftKnockbackProfile base = new CraftKnockbackProfile("global");
        for (double invalid : new double[] { Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY }) {
            try {
                KbSelection.customFromBase(base, invalid, 0.2, 0.3);
                fail("Expected rejection for " + invalid);
            } catch (IllegalArgumentException expected) {
                assertTrue(expected.getMessage().contains("finite"));
            }
        }
    }

    @Test
    public void chatInputRequiresThreeFiniteDecimalNumbers() {
        CraftKnockbackProfile base = new CraftKnockbackProfile("global");
        assertEquals(-0.2, KbSelection.parseCustomFromBase(base, "-0.2 0 4.2e-1")
                .resolve().getHorizontal(), 0.0);
        for (String invalid : new String[] { "0.2 0.3", "NaN 0 0", "Infinity 0 0",
                "0x1.0p2 0 0", "1e999 0 0" }) {
            try {
                KbSelection.parseCustomFromBase(base, invalid);
                fail("Expected rejection for " + invalid);
            } catch (IllegalArgumentException expected) {
                // Invalid chat input stays in the input flow for another attempt.
            }
        }
    }

    @Test
    public void matchContextKeepsTheChoiceThroughMapUpdates() {
        KbSelection selected = KbSelection.preset(KbSelection.SYUU);
        eu.bcz.micetpvp.match.MatchContext context = eu.bcz.micetpvp.match.MatchContext.GENERIC
                .withKbSelection(selected).withMapRange(java.util.Collections.singleton("Arena"));
        assertSame(selected, context.getKbSelection());
        assertNull(eu.bcz.micetpvp.match.MatchContext.GENERIC.getKbSelection());
    }
}
