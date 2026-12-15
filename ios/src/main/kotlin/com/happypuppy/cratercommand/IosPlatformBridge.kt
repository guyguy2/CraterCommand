package com.happypuppy.cratercommand

import org.robovm.apple.dispatch.DispatchQueue
import org.robovm.apple.foundation.NSThread
import org.robovm.apple.uikit.UIImpactFeedbackGenerator
import org.robovm.apple.uikit.UIImpactFeedbackStyle
import org.robovm.apple.uikit.UINotificationFeedbackGenerator
import org.robovm.apple.uikit.UINotificationFeedbackType

class IosPlatformBridge : HapticDriver {
    private var lightImpact: UIImpactFeedbackGenerator? = null
    private var softImpact: UIImpactFeedbackGenerator? = null
    private var mediumImpact: UIImpactFeedbackGenerator? = null
    private var heavyImpact: UIImpactFeedbackGenerator? = null
    private var notificationGenerator: UINotificationFeedbackGenerator? = null

    override fun trigger(kind: HapticKind) {
        if (NSThread.isCurrentThreadMainThread()) {
            triggerOnMainThread(kind)
        } else {
            try {
                DispatchQueue.getMainQueue().async { triggerOnMainThread(kind) }
            } catch (_: Throwable) {
            }
        }
    }

    private fun triggerOnMainThread(kind: HapticKind) {
        try {
            when (kind) {
                HapticKind.UI_TAP -> {
                    val g = lightImpact ?: createImpact(UIImpactFeedbackStyle.Light).also { lightImpact = it }
                    g.prepare(); g.impactOccurred()
                }
                HapticKind.AIM_DETENT -> {
                    val g = softImpact ?: createImpact(UIImpactFeedbackStyle.Soft).also { softImpact = it }
                    g.prepare(); g.impactOccurred(0.55)
                }
                HapticKind.FIRE_LIGHT -> {
                    val g = mediumImpact ?: createImpact(UIImpactFeedbackStyle.Medium).also { mediumImpact = it }
                    g.prepare(); g.impactOccurred()
                }
                HapticKind.FIRE_HEAVY, HapticKind.EXPLOSION -> {
                    val g = heavyImpact ?: createImpact(UIImpactFeedbackStyle.Heavy).also { heavyImpact = it }
                    g.prepare(); g.impactOccurred()
                }
                HapticKind.MATCH_OVER -> {
                    val g = notificationGenerator ?: UINotificationFeedbackGenerator().also { notificationGenerator = it }
                    g.prepare(); g.notificationOccurred(UINotificationFeedbackType.Success)
                }
            }
        } catch (_: Throwable) {
        }
    }

    @Suppress("DEPRECATION")
    private fun createImpact(style: UIImpactFeedbackStyle): UIImpactFeedbackGenerator =
        UIImpactFeedbackGenerator(style)
}
