package eu.bcz.micetpvp.match.listener;

import org.junit.Test;
import static org.junit.Assert.*;

public class CriticalHitRulesTest {
    @Test public void fallingMeleeAttackQualifies() {
        assertTrue(CriticalHitRules.isCritical(false, 0.01F, false, false, false, false, false));
    }
    @Test public void risingOrGroundedAttacksDoNotQualify() {
        assertFalse(CriticalHitRules.isCritical(false, 0F, false, false, false, false, false));
        assertFalse(CriticalHitRules.isCritical(false, 1F, true, false, false, false, false));
    }
    @Test public void eachServerExclusionPreventsACritical() {
        assertFalse(CriticalHitRules.isCritical(true, 1F, false, false, false, false, false));
        assertFalse(CriticalHitRules.isCritical(false, 1F, false, true, false, false, false));
        assertFalse(CriticalHitRules.isCritical(false, 1F, false, false, true, false, false));
        assertFalse(CriticalHitRules.isCritical(false, 1F, false, false, false, true, false));
        assertFalse(CriticalHitRules.isCritical(false, 1F, false, false, false, false, true));
    }
}
