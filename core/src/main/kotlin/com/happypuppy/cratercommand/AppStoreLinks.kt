package com.happypuppy.cratercommand

/**
 * Pure helpers for building Apple App Store links. Kept in `:core` (no platform imports) so the
 * rules are unit-testable on the JVM; the iOS launcher decides how to open the result.
 */
object AppStoreLinks {
    /** App Store (Apple) app ids are purely numeric, for example `1234567890`. */
    fun isValidAppId(appId: String): Boolean =
        appId.isNotEmpty() && appId.all { it in '0'..'9' }

    /**
     * Deep link that opens the App Store "Write a Review" sheet, or null when [appId] is blank or
     * not a valid numeric App Store id (the app has no App Store record yet).
     */
    fun writeReviewUrl(appId: String): String? {
        val id = appId.trim()
        return if (isValidAppId(id)) "https://apps.apple.com/app/id$id?action=write-review" else null
    }
}
