package com.happypuppy.cratercommand

import com.badlogic.gdx.backends.iosrobovm.IOSApplication
import com.badlogic.gdx.backends.iosrobovm.IOSApplicationConfiguration
import com.badlogic.gdx.graphics.glutils.HdpiMode
import org.robovm.apple.dispatch.DispatchQueue
import org.robovm.apple.foundation.NSAutoreleasePool
import org.robovm.apple.foundation.NSBundle
import org.robovm.apple.foundation.NSThread
import org.robovm.apple.foundation.NSURL
import org.robovm.apple.uikit.UIAccessibilityGlobals
import org.robovm.apple.uikit.UIApplication
import org.robovm.apple.uikit.UIApplicationOpenURLOptions
import org.robovm.objc.ObjCClass
import org.robovm.objc.block.VoidBooleanBlock

class IOSLauncher : IOSApplication.Delegate() {
    internal var iosApplication: IOSApplication? = null
        private set

    override fun createApplication(): IOSApplication {
        val config = IOSApplicationConfiguration().apply {
            useAccelerometer = false
            useCompass = false
            useHaptics = false
            allowIpod = true
            statusBarVisible = false
            orientationPortrait = false
            orientationLandscape = true
            hdpiMode = HdpiMode.Logical
        }
        val (versionName, versionCode) = readBundleVersion()
        val bridge = PlatformBridge(
            hapticDriver = IosPlatformBridge(),
            safeInsetsPxProvider = { readSafeAreaInsets() },
            safeHorizontalInsetsPxProvider = { readSafeHorizontalInsets() },
            systemReducedMotionProvider = { readSystemReducedMotion() },
            appVersionName = versionName,
            appVersionCode = versionCode,
            rateAppSubtitle = APP_STORE_RATE_SUBTITLE,
            onRateApp = { openRateApp() },
            onOpenPrivacyPolicy = { openUrl(PRIVACY_POLICY_URL) },
        )
        return IOSApplication(CraterCommandGdxGame(bridge = bridge), config).also { iosApplication = it }
    }

    private fun openRateApp() {
        runOnMainThread {
            try {
                val reviewUrl = AppStoreLinks.writeReviewUrl(APPLE_APP_ID)
                if (reviewUrl != null) {
                    UIApplication.getSharedApplication().openURL(
                        NSURL(reviewUrl),
                        UIApplicationOpenURLOptions(),
                        VoidBooleanBlock { },
                    )
                } else {
                    @Suppress("DEPRECATION")
                    org.robovm.apple.storekit.SKStoreReviewController.requestReview()
                }
            } catch (_: Throwable) {
                // Rating is best-effort; never crash the game over it.
            }
        }
    }

    private fun openUrl(url: String) {
        runOnMainThread {
            try {
                UIApplication.getSharedApplication().openURL(
                    NSURL(url),
                    UIApplicationOpenURLOptions(),
                    VoidBooleanBlock { },
                )
            } catch (_: Throwable) {
            }
        }
    }

    private fun runOnMainThread(block: () -> Unit) {
        if (NSThread.isCurrentThreadMainThread()) block()
        else DispatchQueue.getMainQueue().async { block() }
    }

    private fun readBundleVersion(): Pair<String, Int> {
        return try {
            val bundle = NSBundle.getMainBundle()
            val vName = bundle.getInfoDictionaryObject("CFBundleShortVersionString")?.toString()?.takeIf { it.isNotBlank() } ?: "1.0.0"
            val vCode = bundle.getInfoDictionaryObject("CFBundleVersion")?.toString()?.toIntOrNull() ?: 1
            vName to vCode
        } catch (_: Throwable) {
            "1.0.0" to 1
        }
    }

    private fun readSafeAreaInsets(): Pair<Float, Float> {
        return try {
            val insets = iosApplication?.uiWindow?.safeAreaInsets ?: return 0f to 0f
            insets.top.toFloat() to insets.bottom.toFloat()
        } catch (_: Throwable) {
            0f to 0f
        }
    }

    /**
     * Left and right safe-area insets in points (landscape notch / Dynamic Island clearance).
     * libGDX reports zero insets on iOS 27 full-screen windows, so we read UIWindow directly.
     */
    private fun readSafeHorizontalInsets(): Pair<Float, Float> {
        return try {
            val insets = iosApplication?.uiWindow?.safeAreaInsets ?: return 0f to 0f
            insets.left.toFloat() to insets.right.toFloat()
        } catch (_: Throwable) {
            0f to 0f
        }
    }

    private fun readSystemReducedMotion(): Boolean {
        return try {
            UIAccessibilityGlobals.isReduceMotionEnabled()
        } catch (_: Throwable) {
            false
        }
    }

    companion object {
        private const val APP_STORE_RATE_SUBTITLE = "Rate Crater Command on the App Store"
        private const val PRIVACY_POLICY_URL = "https://guyguy2.github.io/CraterCommand/privacy.html"

        // Numeric Apple app id from App Store Connect (cicd/apps.json `apple_app_id`). Leave blank
        // until the App Store record exists; openRateApp() then uses the system review prompt.
        private const val APPLE_APP_ID = ""

        @JvmStatic
        fun main(argv: Array<String>) {
            val pool = NSAutoreleasePool()
            ObjCClass.getByType(IOSSceneDelegate::class.java)
            UIApplication.main<UIApplication, IOSLauncher>(argv, null, IOSLauncher::class.java)
            pool.close()
        }
    }
}
