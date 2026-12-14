package com.kitsumed.shizucallrecorder.billing

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SubscriptionTierTest {

    @Test
    fun tierHierarchyGatesCorrectly() {
        assertFalse(SubscriptionTier.FREE.hasPlusAccess)
        assertFalse(SubscriptionTier.FREE.hasProAccess)

        assertTrue(SubscriptionTier.PLUS.hasPlusAccess)
        assertFalse(SubscriptionTier.PLUS.hasProAccess)

        assertTrue(SubscriptionTier.PRO.hasPlusAccess)
        assertTrue(SubscriptionTier.PRO.hasProAccess)
    }

    @Test
    fun resolveTierPrioritizesProAndLegacyGrandfathering() {
        assertEquals(
            SubscriptionTier.FREE,
            ProEntitlement.resolveTier(hasActivePlusSub = false, hasActiveProSub = false, hasLegacyOneTimePro = false)
        )
        assertEquals(
            SubscriptionTier.PLUS,
            ProEntitlement.resolveTier(hasActivePlusSub = true, hasActiveProSub = false, hasLegacyOneTimePro = false)
        )
        assertEquals(
            SubscriptionTier.PRO,
            ProEntitlement.resolveTier(hasActivePlusSub = true, hasActiveProSub = true, hasLegacyOneTimePro = false)
        )
        assertEquals(
            SubscriptionTier.PRO,
            ProEntitlement.resolveTier(hasActivePlusSub = false, hasActiveProSub = false, hasLegacyOneTimePro = true)
        )
    }

    @Test
    fun formatSubscriptionPriceAppendsExpectedPeriodSuffix() {
        assertEquals("$2.99/mo", ProEntitlement.formatSubscriptionPrice("$2.99", "P1M"))
        assertEquals("$3.99/mo", ProEntitlement.formatSubscriptionPrice("$3.99", "P1M"))
        assertEquals("$19.99/yr", ProEntitlement.formatSubscriptionPrice("$19.99", "P1Y"))
        assertEquals("$2.99/mo", ProEntitlement.formatSubscriptionPrice("$2.99/mo", "P1M"))
        assertEquals("$2.99", ProEntitlement.formatSubscriptionPrice("$2.99", null))
    }

    @Test
    fun fallbackPricesMatchConfiguredMonthlyTiers() {
        assertEquals("$2.99/mo", ProEntitlement.FALLBACK_PLUS_PRICE_LABEL)
        assertEquals("$3.99/mo", ProEntitlement.FALLBACK_PRO_PRICE_LABEL)
    }
}
