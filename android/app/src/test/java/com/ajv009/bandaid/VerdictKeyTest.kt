package com.ajv009.bandaid

import com.ajv009.bandaid.bridge.CallerGuard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/** The caller-verdict cache key changes when a uid's packages change, so a reused uid is checked again. */
class VerdictKeyTest {
    @Test fun sameStateSameKey() = assertEquals(CallerGuard.verdictKey(10, listOf("a" to 1L)), CallerGuard.verdictKey(10, listOf("a" to 1L)))

    @Test fun otherPackageOrUpdateOrUidChangesKey() {
        val base = CallerGuard.verdictKey(10, listOf("a" to 1L))
        assertNotEquals(base, CallerGuard.verdictKey(10, listOf("b" to 1L)))
        assertNotEquals(base, CallerGuard.verdictKey(10, listOf("a" to 2L)))
        assertNotEquals(base, CallerGuard.verdictKey(11, listOf("a" to 1L)))
        assertNotEquals(base, CallerGuard.verdictKey(10, emptyList()))
    }
}
