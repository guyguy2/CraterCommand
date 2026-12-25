package com.happypuppy.cratercommand

import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import android.view.WindowInsets
import android.view.WindowManager
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.badlogic.gdx.backends.android.AndroidApplication
import com.badlogic.gdx.backends.android.AndroidApplicationConfiguration

class AndroidLauncher : AndroidApplication() {
    @Volatile
    private var cachedTopInsetPx: Float = 0f

    @Volatile
    private var cachedBottomInsetPx: Float = 0f

    @Volatile
    private var cachedLeftInsetPx: Float = 0f

    @Volatile
    private var cachedRightInsetPx: Float = 0f

    @Volatile
    private var hasAppliedInsets: Boolean = false

    @Volatile
    private var firstFrameRendered: Boolean = false

    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        val splashStartMs = SystemClock.uptimeMillis()
        splashScreen.setKeepOnScreenCondition {
            !firstFrameRendered && (SystemClock.uptimeMillis() - splashStartMs) < SPLASH_MAX_HOLD_MS
        }
        super.onCreate(savedInstanceState)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                } else {
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                }
            }
        }
        if (Build.VERSION.SDK_INT in Build.VERSION_CODES.R until Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            @Suppress("DEPRECATION")
            window.setDecorFitsSystemWindows(false)
            @Suppress("DEPRECATION")
            window.statusBarColor = Color.TRANSPARENT
            @Suppress("DEPRECATION")
            window.navigationBarColor = Color.TRANSPARENT
        }

        val config = AndroidApplicationConfiguration().apply {
            useAccelerometer = false
            useCompass = false
            useImmersiveMode = true
        }

        val bridge = PlatformBridge(
            hapticDriver = AndroidHapticDriver(applicationContext),
            safeInsetsPxProvider = { readWindowSafeInsetsPx() },
            safeHorizontalInsetsPxProvider = { readWindowHorizontalSafeInsetsPx() },
            systemReducedMotionProvider = { readSystemReducedMotion() },
            appVersionName = BuildConfig.VERSION_NAME,
            appVersionCode = BuildConfig.VERSION_CODE,
            rateAppSubtitle = getString(R.string.rate_app_subtitle),
            privacyPolicyUrl = getString(R.string.privacy_policy_url),
            onRateApp = { openPlayStore() },
            onOpenPrivacyPolicy = { openExternalUrl(getString(R.string.privacy_policy_url)) },
            onFirstFrameRendered = { firstFrameRendered = true },
        )

        initialize(CraterCommandGdxGame(bridge = bridge), config)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val decorView = window.decorView
            decorView.setOnApplyWindowInsetsListener { view, windowInsets ->
                val insets = windowInsets.getInsets(SAFE_INSET_TYPES)
                cachedTopInsetPx = insets.top.toFloat()
                cachedBottomInsetPx = insets.bottom.toFloat()
                cachedLeftInsetPx = insets.left.toFloat()
                cachedRightInsetPx = insets.right.toFloat()
                hasAppliedInsets = true
                view.onApplyWindowInsets(windowInsets)
            }
            decorView.requestApplyInsets()
        }
    }

    private fun openPlayStore() {
        runOnUiThread {
            val marketIntent = Intent(
                Intent.ACTION_VIEW,
                Uri.parse("market://details?id=$packageName"),
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            try {
                startActivity(marketIntent)
            } catch (_: ActivityNotFoundException) {
                openExternalUrl("https://play.google.com/store/apps/details?id=$packageName")
            }
        }
    }

    private fun openExternalUrl(url: String) {
        runOnUiThread {
            val webIntent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            try {
                startActivity(webIntent)
            } catch (_: ActivityNotFoundException) {
                // No browser installed; ignore safely.
            }
        }
    }

    private fun readWindowSafeInsetsPx(): Pair<Float, Float> {
        if (hasAppliedInsets) return cachedTopInsetPx to cachedBottomInsetPx
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val rootInsets = window?.decorView?.rootWindowInsets ?: return 0f to 0f
            val insets = rootInsets.getInsets(SAFE_INSET_TYPES)
            return insets.top.toFloat() to insets.bottom.toFloat()
        }
        return 0f to 0f
    }

    private fun readWindowHorizontalSafeInsetsPx(): Pair<Float, Float> {
        if (hasAppliedInsets) return cachedLeftInsetPx to cachedRightInsetPx
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val rootInsets = window?.decorView?.rootWindowInsets ?: return 0f to 0f
            val insets = rootInsets.getInsets(SAFE_INSET_TYPES)
            return insets.left.toFloat() to insets.right.toFloat()
        }
        return 0f to 0f
    }

    private fun readSystemReducedMotion(): Boolean {
        val animScale = try {
            Settings.Global.getFloat(
                contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1.0f,
            )
        } catch (_: Exception) {
            1.0f
        }
        return animScale == 0f
    }

    companion object {
        private const val SPLASH_MAX_HOLD_MS = 1_200L
        private val SAFE_INSET_TYPES: Int = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout()
        } else {
            0
        }
    }
}
