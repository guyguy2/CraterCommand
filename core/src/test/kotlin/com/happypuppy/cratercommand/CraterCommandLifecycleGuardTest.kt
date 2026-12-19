package com.happypuppy.cratercommand

import org.junit.Test

/**
 * Reproduces the iOS libGDX launch sequence where UIWindow.setRootViewController triggers
 * viewDidLayoutSubviews() -> resize() before create() finishes initializing viewports.
 */
class CraterCommandLifecycleGuardTest {
    @Test
    fun resizeAndLifecycleCallbacksBeforeCreateDoNotThrow() {
        val game = CraterCommandGdxGame(
            bridge = PlatformBridge(),
            storeFactory = { InMemoryPreferencesStore() },
        )
        game.resize(874, 402)
        game.resize(0, 0)
        game.pause()
        game.resume()
        game.dispose()
    }
}
