package com.happypuppy.cratercommand

enum class HapticKind {
    UI_TAP,
    AIM_DETENT,
    FIRE_LIGHT,
    FIRE_HEAVY,
    EXPLOSION,
    MATCH_OVER,
}

interface HapticDriver {
    fun trigger(kind: HapticKind)
}

object NoOpHapticDriver : HapticDriver {
    override fun trigger(kind: HapticKind) = Unit
}

interface PreferencesStore {
    fun getString(key: String, default: String = ""): String
    fun putString(key: String, value: String)
    fun flush()
}

class InMemoryPreferencesStore : PreferencesStore {
    private val map = mutableMapOf<String, String>()
    override fun getString(key: String, default: String): String = map[key] ?: default
    override fun putString(key: String, value: String) {
        map[key] = value
    }
    override fun flush() = Unit
}

data class PlatformBridge(
    val hapticDriver: HapticDriver = NoOpHapticDriver,
    val safeInsetsPxProvider: () -> Pair<Float, Float> = { 0f to 0f },
    val safeHorizontalInsetsPxProvider: () -> Pair<Float, Float> = { 0f to 0f },
    val systemReducedMotionProvider: () -> Boolean = { false },
    val appVersionName: String = "1.0.0",
    val appVersionCode: Int = 1,
    val rateAppSubtitle: String = "Rate Crater Command on Google Play",
    val privacyPolicyUrl: String = "https://guyguy2.github.io/CraterCommand/privacy.html",
    val onRateApp: () -> Unit = {},
    val onOpenPrivacyPolicy: () -> Unit = {},
    val onFirstFrameRendered: () -> Unit = {},
)
