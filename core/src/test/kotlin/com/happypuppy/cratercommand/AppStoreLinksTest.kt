package com.happypuppy.cratercommand

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppStoreLinksTest {
    @Test
    fun writeReviewUrlReturnsDeepLinkForNumericId() {
        assertEquals(
            "https://apps.apple.com/app/id1234567890?action=write-review",
            AppStoreLinks.writeReviewUrl("1234567890"),
        )
    }

    @Test
    fun writeReviewUrlTrimsWhitespace() {
        assertEquals(
            "https://apps.apple.com/app/id42?action=write-review",
            AppStoreLinks.writeReviewUrl("  42 \n"),
        )
    }

    @Test
    fun writeReviewUrlRejectsBlankAndInvalidIds() {
        assertNull(AppStoreLinks.writeReviewUrl(""))
        assertNull(AppStoreLinks.writeReviewUrl("   "))
        assertNull(AppStoreLinks.writeReviewUrl("id1234567890"))
        assertNull(AppStoreLinks.writeReviewUrl("12 34"))
        assertNull(AppStoreLinks.writeReviewUrl("123?action=x"))
    }

    @Test
    fun isValidAppIdRequiresDigitsOnly() {
        assertTrue(AppStoreLinks.isValidAppId("0"))
        assertTrue(AppStoreLinks.isValidAppId("1234567890"))
        assertFalse(AppStoreLinks.isValidAppId(""))
        assertFalse(AppStoreLinks.isValidAppId("-1"))
        assertFalse(AppStoreLinks.isValidAppId("12a"))
    }
}
