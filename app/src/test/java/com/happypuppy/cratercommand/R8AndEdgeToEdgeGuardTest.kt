package com.happypuppy.cratercommand

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class R8AndEdgeToEdgeGuardTest {
    private fun resolveAppDir(): File {
        val cwd = File(System.getProperty("user.dir") ?: ".")
        return if (File(cwd, "proguard-rules.pro").exists()) cwd else File(cwd, "app")
    }

    @Test
    fun manifestHasZeroInternetPermissionAndSensorLandscape() {
        val manifestXml = File(resolveAppDir(), "src/main/AndroidManifest.xml").readText()
        assertFalse(
            "AndroidManifest.xml must not request INTERNET permission",
            manifestXml.contains("android.permission.INTERNET"),
        )
        assertTrue(
            "AndroidLauncher must use sensorLandscape orientation",
            manifestXml.contains("sensorLandscape"),
        )
        assertTrue(
            "AndroidManifest.xml must declare android:appCategory=\"game\" for Android 16 large-screen support",
            manifestXml.contains("android:appCategory=\"game\""),
        )
        assertTrue(
            "AndroidLauncher configChanges must include smallestScreenSize",
            manifestXml.contains("smallestScreenSize"),
        )
        assertTrue(
            "AndroidLauncher configChanges must include uiMode",
            manifestXml.contains("uiMode"),
        )
    }

    @Test
    fun androidLauncherWiresHorizontalSafeInsetsProvider() {
        val launcherKt = File(resolveAppDir(), "src/main/java/com/happypuppy/cratercommand/AndroidLauncher.kt").readText()
        assertTrue(
            "AndroidLauncher must pass safeHorizontalInsetsPxProvider into PlatformBridge",
            launcherKt.contains("safeHorizontalInsetsPxProvider"),
        )
        assertTrue(
            "AndroidLauncher must read insets.left and insets.right",
            launcherKt.contains("insets.left") && launcherKt.contains("insets.right"),
        )
    }

    @Test
    fun buildGradleEnforcesPlayTargetSdkFloor() {
        val gradleKts = File(resolveAppDir(), "build.gradle.kts").readText()
        assertTrue(
            "app/build.gradle.kts must enforce targetSdk >= 36",
            gradleKts.contains("minPlayTargetSdk = 36") || gradleKts.contains("targetSdk = 36"),
        )
    }

    @Test
    fun proguardRulesAvoidBlanketLibgdxKeepWildcards() {
        val proguardRules = File(resolveAppDir(), "proguard-rules.pro").readText()
        val activeLines = proguardRules.lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") }
            .joinToString("\n")

        assertFalse(activeLines.contains("com.badlogic.gdx.backends.android.**"))
        assertFalse(activeLines.contains("com.badlogic.gdx.graphics.**"))
        assertFalse(activeLines.contains("com.badlogic.gdx.utils.**"))
        assertFalse(activeLines.contains("-dontwarn com.badlogic.gdx.**"))
        assertTrue(
            "proguard-rules.pro must preserve JNI native methods and descriptors",
            activeLines.contains("-keepclasseswithmembernames,includedescriptorclasses") &&
                activeLines.contains("native <methods>;"),
        )
    }

    @Test
    fun api28AndApi35StylesEnforceEdgeToEdgeAndCutoutModes() {
        val stylesV28 = File(resolveAppDir(), "src/main/res/values-v28/styles.xml").readText()
        assertTrue("values-v28/styles.xml must set shortEdges", stylesV28.contains("shortEdges"))

        val stylesV35File = File(resolveAppDir(), "src/main/res/values-v35/styles.xml")
        assertTrue("values-v35/styles.xml must exist", stylesV35File.exists())
        val stylesV35Xml = stylesV35File.readText()
        assertTrue(stylesV35Xml.contains("Theme.CraterCommand"))
        assertTrue(stylesV35Xml.contains("android:windowBackground"))
        assertTrue(stylesV35Xml.contains("always"))
        assertFalse(stylesV35Xml.contains("android:statusBarColor"))
        assertFalse(stylesV35Xml.contains("android:navigationBarColor"))
    }
}
