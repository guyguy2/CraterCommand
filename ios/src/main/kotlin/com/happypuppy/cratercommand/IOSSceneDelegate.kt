package com.happypuppy.cratercommand

import org.robovm.apple.uikit.UIApplication
import org.robovm.apple.uikit.UIScene
import org.robovm.apple.uikit.UISceneConnectionOptions
import org.robovm.apple.uikit.UISceneSession
import org.robovm.apple.uikit.UIWindowScene
import org.robovm.apple.uikit.UIWindowSceneDelegateAdapter
import org.robovm.objc.annotation.CustomClass

@CustomClass("IOSSceneDelegate")
class IOSSceneDelegate : UIWindowSceneDelegateAdapter() {

    private fun launcher(): IOSLauncher? =
        UIApplication.getSharedApplication().delegate as? IOSLauncher

    override fun willConnect(
        scene: UIScene,
        session: UISceneSession,
        connectionOptions: UISceneConnectionOptions,
    ) {
        val windowScene = scene as? UIWindowScene ?: return
        val window = launcher()?.iosApplication?.uiWindow ?: return
        window.windowScene = windowScene
        setWindow(window)
        window.makeKeyAndVisible()
    }

    override fun sceneWillEnterForeground(scene: UIScene) {
        launcher()?.willEnterForeground(UIApplication.getSharedApplication())
    }

    override fun sceneDidBecomeActive(scene: UIScene) {
        launcher()?.didBecomeActive(UIApplication.getSharedApplication())
    }

    override fun sceneWillResignActive(scene: UIScene) {
        launcher()?.willResignActive(UIApplication.getSharedApplication())
    }
}
