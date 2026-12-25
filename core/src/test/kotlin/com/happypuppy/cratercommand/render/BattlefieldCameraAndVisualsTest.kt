package com.happypuppy.cratercommand.render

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
