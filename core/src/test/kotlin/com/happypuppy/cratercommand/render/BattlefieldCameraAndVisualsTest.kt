package com.happypuppy.cratercommand.render

import com.happypuppy.cratercommand.sim.ArenaSwipeMode
import com.happypuppy.cratercommand.sim.BattlefieldCameraState
import com.happypuppy.cratercommand.sim.TankSymbol
import com.happypuppy.cratercommand.sim.TerrainField
import com.happypuppy.cratercommand.sim.WallMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BattlefieldCameraAndVisualsTest {

    @Test
    fun zoomOutAndPanUpRevealUpperSkyAndStayPutWithoutSnappingBack() {
        val viewports = listOf(
            960f to 540f,    // 16:9
            1212f to 540f,   // 20:9 Pixel 10
            960f to 720f,    // 4:3 tablet
            2400f to 540f,   // ultra-wide split-screen
        )
        for ((w, h) in viewports) {
            val fitZoom = BattlefieldCameraState.computeFitZoom(w, h)
            val maxZoom = BattlefieldCameraState.computeMaxZoom(w, h)
            assertTrue("maxZoom ($maxZoom) must exceed fitZoom ($fitZoom) for ${w}x$h", maxZoom > fitZoom * 1.4f)

            val cam = BattlefieldCameraState()
            cam.resetCamera(w, h, lowestAliveTankY = 330f)
            val initialY = cam.cameraY
            assertFalse("resetCamera starts in auto mode", cam.manualCameraView)

            // 1. Pan UP at default fitZoom (e.g. 2-finger drag down) -> camera rises into upper sky & stays put
            cam.adjustCamera(deltaZoom = 0f, deltaWorldX = 0f, deltaWorldY = 320f, viewW = w, viewH = h)
            assertTrue("Panning up must increase cameraY (was $initialY, now ${cam.cameraY}) for ${w}x$h", cam.cameraY > initialY + 120f)
            assertTrue("Panning up in AIM mode must keep manualCameraView=true so it does not snap back", cam.manualCameraView)
            val pannedY = cam.cameraY
            val visibleTopY = pannedY + h * cam.cameraZoom * 0.5f - BattlefieldCameraState.TOP_HUD_WORLD_H * cam.cameraZoom
            assertTrue("Panned-up view must reveal upper sky above 680u (got $visibleTopY) for ${w}x$h", visibleTopY >= 680f)

            // Stepping auto-follow must NOT pull the manually panned camera back down
            repeat(30) {
                cam.stepAutoFollow(
                    dt = 1f / 60f,
                    viewW = w,
                    viewH = h,
                    reducedMotion = false,
                    hasProjectile = false,
                    projX = 0f,
                    projY = 0f,
                    hasActiveTank = true,
                    activeTankX = 400f,
                    activeTankY = 330f,
                    lowestAliveTankY = 330f,
                )
            }
            assertEquals("Auto-follow must not snap back a manually panned camera", pannedY, cam.cameraY, 0.01f)

            // 2. Pinch / step zoom OUT past fitZoom -> zoom increases, bedrock stays flush above bottom rail
            cam.resetCamera(w, h, lowestAliveTankY = 330f)
            repeat(6) { cam.zoomStep(zoomOut = true, viewW = w, viewH = h) }
            assertEquals("Repeated zoom-out reaches maxZoom for ${w}x$h", maxZoom, cam.cameraZoom, 0.01f)
            assertTrue("Zooming out must mark isZoomedOut=true", cam.isZoomedOut(w, h))
            assertTrue("Zooming out must keep manualCameraView=true", cam.manualCameraView)
            assertTrue("Zoom display ratio reflects zoom-out (< 0.8x)", cam.zoomDisplayRatio(w, h) < 0.8f)

            val railWorldY = cam.cameraY - h * cam.cameraZoom * 0.5f + BattlefieldCameraState.BOTTOM_RAIL_WORLD_H * cam.cameraZoom
            assertTrue("Zoomed-out view must not expose void below bedrock y=0 (railWorldY=$railWorldY)", railWorldY >= -0.5f)
            val zoomedOutSkyTop = cam.cameraY + h * cam.cameraZoom * 0.5f - BattlefieldCameraState.TOP_HUD_WORLD_H * cam.cameraZoom
            assertTrue("Zoomed-out view must expose full WORLD_H sky >= 720u (got $zoomedOutSkyTop)", zoomedOutSkyTop >= TerrainField.WORLD_H - 1f)
        }
    }

    @Test
    fun smartDefaultFramingLiftsHighMesaTanksAndProtectsLowCraterTanks() {
        val w = 1212f
        val h = 540f
        val fitZoom = BattlefieldCameraState.computeFitZoom(w, h)
        val baseY = BattlefieldCameraState.computeFitCenterY(h, fitZoom)

        // Canyon mesa tanks at y = 330 should get lifted framing with > 180u sky above tanks
        val mesaY = BattlefieldCameraState.computeSmartDefaultCenterY(h, fitZoom, lowestAliveTankY = 330f)
        assertTrue("Elevated mesa tanks must lift default cameraY above baseY ($mesaY > $baseY)", mesaY > baseY + 60f)
        val mesaSkyTop = BattlefieldRenderer.computeUnobstructedSkyTopY(mesaY, h, fitZoom, topHudBarH = 68f)
        assertTrue("Elevated mesa must leave >= 190u sky above tanks (skyTop=$mesaSkyTop)", mesaSkyTop - 330f >= 190f)
        val mesaRailY = mesaY - h * fitZoom * 0.5f + BattlefieldCameraState.BOTTOM_RAIL_WORLD_H * fitZoom
        assertTrue("Elevated mesa framing must keep canyon chasm floor (144u) visible (railY=$mesaRailY)", mesaRailY <= 130f)

        // Deep crater tank at y = 30 must keep camera low so the tank is never clipped behind bottom rail
        val craterY = BattlefieldCameraState.computeSmartDefaultCenterY(h, fitZoom, lowestAliveTankY = 30f)
        assertEquals("Low crater tank must keep base fit framing", baseY, craterY, 1f)
    }

    @Test
    fun mapModePreservesZoomForImmediateSkyPanAndShotFollowsHighArcs() {
        val w = 1212f
        val h = 540f
        val cam = BattlefieldCameraState()
        cam.resetCamera(w, h, lowestAliveTankY = 330f)
        val fitZoom = cam.cameraZoom

        // Tapping MAP at full view must NOT force zoom-in; keeps full width while letting player pan straight up
        cam.toggleSwipeMode(activeTankX = 400f, activeTankY = 330f, viewW = w, viewH = h, lowestAliveTankY = 330f)
        assertEquals(ArenaSwipeMode.PAN_MAP, cam.swipeMode)
        assertEquals("Entering MAP mode must preserve current zoom", fitZoom, cam.cameraZoom, 0.001f)

        // Pan up while keeping tank visible above bottom rail, then return to AIM -> view is preserved
        cam.adjustCamera(deltaZoom = 0f, deltaWorldX = 0f, deltaWorldY = 120f, viewW = w, viewH = h)
        val pannedY = cam.cameraY
        cam.toggleSwipeMode(activeTankX = 400f, activeTankY = 330f, viewW = w, viewH = h, lowestAliveTankY = 330f)
        assertEquals(ArenaSwipeMode.AIM_GUN, cam.swipeMode)
        assertEquals("Returning to AIM while tank is still visible preserves sky pan", pannedY, cam.cameraY, 0.01f)
        assertTrue("manualCameraView stays true for preserved sky pan", cam.manualCameraView)

        // Firing while zoomed out keeps the zoomed-out overview so player watches the whole trajectory
        cam.zoomStep(zoomOut = true, viewW = w, viewH = h)
        cam.zoomStep(zoomOut = true, viewW = w, viewH = h)
        assertTrue(cam.isZoomedOut(w, h))
        cam.onShotFired(w, h)
        assertTrue("Zoomed-out overview persists when firing", cam.manualCameraView)

        // Firing at default fit zoom releases manual lock and follows high projectiles past WORLD_H - 120
        cam.resetCamera(w, h, lowestAliveTankY = 330f)
        cam.onShotFired(w, h)
        repeat(60) {
            cam.stepAutoFollow(
                dt = 1f / 30f,
                viewW = w,
                viewH = h,
                reducedMotion = false,
                hasProjectile = true,
                projX = 640f,
                projY = 820f,
                hasActiveTank = true,
                activeTankX = 400f,
                activeTankY = 330f,
                lowestAliveTankY = 330f,
            )
        }
        assertTrue("Auto-follow tracks high-arc projectiles above old 600u cap (got ${cam.cameraY})", cam.cameraY > 700f)
    }

    @Test
    fun turnChangedClearsUnmodifiedMapModeAndZoomRoundTripDoesNotRatchetLowTanks() {
        val w = 1212f
        val h = 540f
        val cam = BattlefieldCameraState()
        cam.resetCamera(w, h, lowestAliveTankY = 90f)
        val initialY = cam.cameraY

        // Tapping MAP without panning/zooming, then turn ends -> manualCameraView resets cleanly
        cam.toggleSwipeMode(activeTankX = 400f, activeTankY = 90f, viewW = w, viewH = h, lowestAliveTankY = 90f)
        assertTrue(cam.manualCameraView)
        cam.onTurnChanged(w, h, lowestAliveTankY = 90f)
        assertEquals(ArenaSwipeMode.AIM_GUN, cam.swipeMode)
        assertFalse("TurnChanged on unmodified camera must clear manualCameraView", cam.manualCameraView)

        // Zoom out to maxZoom (which raises minCamY), then zoom back in -> cameraY returns to initialY without ratcheting
        repeat(6) { cam.zoomStep(zoomOut = true, viewW = w, viewH = h) }
        assertTrue(cam.cameraY > initialY + 120f)
        while (cam.cameraZoom > BattlefieldCameraState.computeFitZoom(w, h) + 0.02f) {
            cam.zoomStep(zoomOut = false, viewW = w, viewH = h)
        }
        assertTrue(
            "Zooming back in must not strand low tanks below bottom rail (initialY=$initialY, now=${cam.cameraY})",
            cam.cameraY <= initialY + 16f,
        )
    }

    @Test
    fun autoFollowZoomNeverThrowsOnUltraWideSplitScreenWindows() {
        val viewports = listOf(
            960f to 540f,    // 16:9
            1200f to 540f,   // 20:9
            960f to 720f,    // 4:3
            1800f to 540f,   // 3.33:1 split-screen
            2400f to 540f,   // 4.44:1 ultra-wide split-screen
            3200f to 540f,   // extreme wide
        )
        for ((w, h) in viewports) {
            val fitZoom = BattlefieldRenderer.computeFitZoom(w, h)
            val followZoom = BattlefieldRenderer.computeAutoFollowZoom(fitZoom)
            assertTrue("fitZoom ($fitZoom) must be positive for ${w}x$h", fitZoom > 0f)
            assertTrue(
                "followZoom ($followZoom) must stay <= fitZoom ($fitZoom) for ${w}x$h",
                followZoom <= fitZoom + 0.001f,
            )
            assertTrue(
                "followZoom ($followZoom) must stay >= 0.45f for ${w}x$h",
                followZoom >= 0.45f,
            )
        }
    }

    @Test
    fun windStreaksAndCeilingWallIndicatorStayVisibleAcrossAspectRatios() {
        val viewports = listOf(
            Triple(960f, 540f, 0f),    // 16:9
            Triple(1200f, 540f, 0f),   // 20:9
            Triple(1212f, 540f, 12f),  // 20:9 Pixel 10 with top inset
            Triple(960f, 720f, 24f),   // 4:3 tablet
        )
        for ((w, h, safeTop) in viewports) {
            val fitZoom = BattlefieldRenderer.computeFitZoom(w, h)
            val camY = BattlefieldRenderer.computeFitCenterY(h, fitZoom)
            val skyTop = BattlefieldRenderer.computeUnobstructedSkyTopY(
                cameraY = camY,
                viewH = h,
                cameraZoom = fitZoom,
                topHudBarH = 68f,
                safeTop = safeTop,
            )
            for (i in 0 until 12) {
                val isJet = i < 6
                val y = BattlefieldRenderer.computeWindStreakY(i, isJet, skyTop)
                assertTrue(
                    "${w}x$h streak $i (isJet=$isJet) y=$y must stay below unobstructed skyTop=$skyTop",
                    y < skyTop,
                )
                assertTrue(
                    "${w}x$h streak $i (isJet=$isJet) y=$y must stay above ground band (>=160)",
                    y >= 160f,
                )
            }
        }

        // On 20:9, WORLD_H (720) is above visible skyTop -> ceiling indicator must activate for solid/bouncy walls
        val zoom209 = BattlefieldRenderer.computeFitZoom(1200f, 540f)
        val camY209 = BattlefieldRenderer.computeFitCenterY(540f, zoom209)
        val skyTop209 = BattlefieldRenderer.computeUnobstructedSkyTopY(camY209, 540f, zoom209)
        assertTrue(BattlefieldRenderer.shouldShowCeilingIndicator(WallMode.CONCRETE, skyTop209))
        assertTrue(BattlefieldRenderer.shouldShowCeilingIndicator(WallMode.SPRING, skyTop209))
        assertFalse(BattlefieldRenderer.shouldShowCeilingIndicator(WallMode.OPEN_SKY, skyTop209))
        assertFalse(BattlefieldRenderer.shouldShowCeilingIndicator(WallMode.WRAP, skyTop209))
        // When full WORLD_H is visible, ceiling indicator is not needed
        assertFalse(BattlefieldRenderer.shouldShowCeilingIndicator(WallMode.CONCRETE, TerrainField.WORLD_H))
    }

    @Test
    fun allSixTankSymbolsMapToDistinctGeometriesAndHighContrastEnlargesWithBacking() {
        val geometries = TankSymbol.entries.map { BattlefieldRenderer.tankSymbolGeometry(it) }
        assertEquals("All 6 tank symbols must map to distinct geometries", 6, geometries.toSet().size)
        assertNotEquals(
            "TankSymbol.STAR must not share geometry with TankSymbol.TRIANGLE",
            BattlefieldRenderer.tankSymbolGeometry(TankSymbol.STAR),
            BattlefieldRenderer.tankSymbolGeometry(TankSymbol.TRIANGLE),
        )

        val normal = BattlefieldRenderer.tankSymbolVisualSpec(TankSymbol.STAR, highContrast = false)
        val hc = BattlefieldRenderer.tankSymbolVisualSpec(TankSymbol.STAR, highContrast = true)
        assertFalse(normal.drawBackingBadge)
        assertTrue("High contrast mode must draw backing badge", hc.drawBackingBadge)
        assertTrue("High contrast mode must enlarge symbol scale (${hc.scale} > ${normal.scale})", hc.scale >= 1.3f && hc.scale > normal.scale)
        assertTrue("High contrast mode must thicken HP bar outline", hc.hpBarOutlineThickness > normal.hpBarOutlineThickness)
    }

    @Test
    fun terrainPixmapRendererUsesManagedTextureDataForGlContextRestore() {
        val src = java.io.File("core/src/main/kotlin/com/happypuppy/cratercommand/render/TerrainPixmapRenderer.kt")
            .takeIf { it.exists() }
            ?: java.io.File("src/main/kotlin/com/happypuppy/cratercommand/render/TerrainPixmapRenderer.kt")
        val text = src.readText()
        assertTrue("TerrainPixmapRenderer must use ManagedPixmapTextureData", text.contains("ManagedPixmapTextureData"))
        assertTrue("ManagedPixmapTextureData must return isManaged() = true", text.contains("override fun isManaged(): Boolean = true"))
        assertTrue("ManagedPixmapTextureData must keep pixmap owned (disposePixmap = false)", text.contains("override fun disposePixmap(): Boolean = false"))
        assertTrue("TerrainPixmapRenderer must upload via glTexSubImage2D (not Texture.draw on managed texture)", text.contains("glTexSubImage2D") && !text.contains("texture.draw("))
        assertTrue("TerrainPixmapRenderer must expose onResume()", text.contains("fun onResume()"))
    }
}
