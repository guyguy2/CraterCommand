package com.happypuppy.cratercommand.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * JVM verification of Crater Command's icon-over-text control registry, touch targets,
 * gaps, symmetric close-button clearance, and pure-Kotlin isolation.
 */
class UiIconControlsTest {

    @Test
    fun registryHasUniqueIdsDescriptionsAndValidTouchFloors() {
        val ids = HashSet<String>()
        for (spec in CraterUiControls.ALL) {
            assertTrue("Duplicate control id '${spec.id}'", ids.add(spec.id))
            assertTrue("Empty contentDescription on '${spec.id}'", spec.contentDescription.isNotBlank())
            assertTrue(
                "Control '${spec.id}' minSize ${spec.minSize} must be >= ${CraterUiControls.MIN_TOUCH_TARGET}",
                spec.minSize >= CraterUiControls.MIN_TOUCH_TARGET,
            )
        }
        assertEquals(ControlPresentationTier.ICON_ONLY, CraterUiControls.HUD_PAUSE.tier)
        assertEquals(ControlPresentationTier.ICON_AND_LABEL, CraterUiControls.HUD_CAMERA_MODE.tier)
        assertEquals(ControlPresentationTier.ICON_AND_LABEL, CraterUiControls.HUD_CAMERA_FIT.tier)
        assertEquals(ControlPresentationTier.ICON_ONLY, CraterUiControls.HUD_ZOOM_OUT.tier)
        assertEquals(ControlPresentationTier.ICON_ONLY, CraterUiControls.HUD_ZOOM_IN.tier)
        assertEquals(ControlPresentationTier.ICON_ONLY, CraterUiControls.RAIL_GUIDE.tier)
        assertEquals(ControlPresentationTier.ICON_ONLY, CraterUiControls.RAIL_FUSE.tier)
        assertEquals(ControlPresentationTier.ICON_AND_LABEL, CraterUiControls.RAIL_POWER_SLIDER.tier)
        assertTrue("RAIL_POWER_SLIDER minSize must be >= 60", CraterUiControls.RAIL_POWER_SLIDER.minSize >= 60f)
        assertEquals(ControlPresentationTier.ICON_ONLY, CraterUiControls.RAIL_DRIVE_LEFT.tier)
        assertEquals(ControlPresentationTier.ICON_ONLY, CraterUiControls.RAIL_DRIVE_RIGHT.tier)
        assertEquals(ControlPresentationTier.ICON_ONLY, CraterUiControls.RAIL_FIRE.tier)
        assertTrue("RAIL_FIRE minSize must be >= 64", CraterUiControls.RAIL_FIRE.minSize >= 64f)
        assertEquals(ControlPresentationTier.ICON_ONLY, CraterUiControls.CAMPAIGN_STAGE_LOCKED.tier)
        assertEquals(ControlPresentationTier.ICON_ONLY, CraterUiControls.SETUP_PLAYERS_MINUS.tier)
        assertEquals(ControlPresentationTier.ICON_ONLY, CraterUiControls.SETUP_PLAYERS_PLUS.tier)
        assertEquals(ControlPresentationTier.ICON_AND_LABEL, CraterUiControls.SETUP_TOGGLE_DIRT.tier)
        assertEquals(ControlPresentationTier.ICON_AND_LABEL, CraterUiControls.SETUP_TOGGLE_WEATHER.tier)
        assertEquals(ControlPresentationTier.ICON_AND_LABEL, CraterUiControls.SETUP_TOGGLE_MARKET.tier)
        assertEquals(ControlPresentationTier.ICON_AND_LABEL, CraterUiControls.SHOP_AUTO_EQUIP.tier)
        assertTrue("SHOP_AUTO_EQUIP minSize must be >= 64", CraterUiControls.SHOP_AUTO_EQUIP.minSize >= 64f)
        assertEquals(ControlPresentationTier.ICON_AND_LABEL, CraterUiControls.SHOP_TAB_ARTILLERY.tier)
        assertEquals(ControlPresentationTier.ICON_AND_LABEL, CraterUiControls.SHOP_TAB_CLUSTER.tier)
        assertEquals(ControlPresentationTier.ICON_AND_LABEL, CraterUiControls.SHOP_TAB_EARTH.tier)
        assertEquals(ControlPresentationTier.ICON_AND_LABEL, CraterUiControls.SHOP_TAB_ENERGY.tier)
        assertEquals(ControlPresentationTier.ICON_AND_LABEL, CraterUiControls.SHOP_TAB_DEFENSE.tier)
        assertEquals(ControlPresentationTier.ICON_ONLY, CraterUiControls.SETTINGS_CLOSE.tier)
        assertEquals(ControlPresentationTier.ICON_ONLY, CraterUiControls.ABOUT_CLOSE.tier)
        assertEquals(ControlPresentationTier.ICON_AND_LABEL, CraterUiControls.HUD_FAST_FORWARD.tier)
    }

    @Test
    fun topHudIconButtonsMeetTouchFloorsAndEightUnitGaps() {
        val top = CraterUiLayout.topHud(960f, 540f, 0f, 0f, 0f)
        for ((name, rect) in listOf(
            "ff" to top.ffBtn,
            "cam" to top.camBtn,
            "pause" to top.pauseBtn,
            "fit" to top.fitBtn,
            "zoomOut" to top.zoomOutBtn,
            "zoomIn" to top.zoomInBtn,
            "modePill" to top.modePill,
        )) {
            assertTrue("$name w >= 48", rect.w >= CraterUiControls.MIN_TOUCH_TARGET)
            assertTrue("$name h >= 48", rect.h >= CraterUiControls.MIN_TOUCH_TARGET)
        }
        assertTrue("gap ff->cam >= 8", top.camBtn.x - (top.ffBtn.x + top.ffBtn.w) >= CraterUiControls.MIN_CONTROL_GAP)
        assertTrue("gap cam->pause >= 8", top.pauseBtn.x - (top.camBtn.x + top.camBtn.w) >= CraterUiControls.MIN_CONTROL_GAP)
        assertTrue("gap topBar->fit >= 8", top.topBarY - (top.fitBtn.y + top.fitBtn.h) >= CraterUiControls.MIN_CONTROL_GAP)
        assertTrue("gap fit->zoomOut >= 8", top.fitBtn.y - (top.zoomOutBtn.y + top.zoomOutBtn.h) >= CraterUiControls.MIN_CONTROL_GAP)
        assertTrue("gap zoomOut->zoomIn >= 8", top.zoomOutBtn.y - (top.zoomInBtn.y + top.zoomInBtn.h) >= CraterUiControls.MIN_CONTROL_GAP)
        assertTrue("gap modePill->fit >= 8", top.fitBtn.x - (top.modePill.x + top.modePill.w) >= CraterUiControls.MIN_CONTROL_GAP)
    }

    @Test
    fun bottomRailIconButtonsMeetTouchFloorsAndEightUnitGaps() {
        val rail = CraterUiLayout.bottomRail(960f, 540f, 0f, 0f, 0f, 0f)
        assertTrue("fire w >= 64", rail.fire.w >= CraterUiControls.RAIL_FIRE.minSize)
        assertTrue("fire h >= 64", rail.fire.h >= CraterUiControls.RAIL_FIRE.minSize)
        for ((name, rect) in listOf(
            "ammo" to rail.ammo,
            "guide" to rail.guide,
            "fuse" to rail.fuse,
            "powerSlider" to rail.powerSlider,
            "driveLeft" to rail.driveLeft,
            "driveRight" to rail.driveRight,
        )) {
            assertTrue("$name w >= 48", rect.w >= CraterUiControls.MIN_TOUCH_TARGET)
            assertTrue("$name h >= 48", rect.h >= CraterUiControls.MIN_TOUCH_TARGET)
        }
        assertTrue("powerSlider w >= 180", rail.powerSlider.w >= 180f)
        assertTrue("powerSlider h >= 60", rail.powerSlider.h >= 60f)
        assertTrue("powerSlider track span > 140", rail.powerTrackRightX - rail.powerTrackLeftX > 140f)
        assertTrue("gap ammo->guide >= 8", rail.guide.x - (rail.ammo.x + rail.ammo.w) >= CraterUiControls.MIN_CONTROL_GAP)
        assertTrue("gap guide->fuse >= 8", rail.fuse.x - (rail.guide.x + rail.guide.w) >= CraterUiControls.MIN_CONTROL_GAP)
        assertTrue("gap fuse->powerSlider >= 8", rail.powerSlider.x - (rail.fuse.x + rail.fuse.w) >= CraterUiControls.MIN_CONTROL_GAP)
        assertTrue("gap powerSlider->driveLeft >= 8", rail.driveLeft.x - (rail.powerSlider.x + rail.powerSlider.w) >= CraterUiControls.MIN_CONTROL_GAP)
        assertTrue("gap driveLeft->driveRight >= 8", rail.driveRight.x - (rail.driveLeft.x + rail.driveLeft.w) >= CraterUiControls.MIN_CONTROL_GAP)
        assertTrue("gap driveRight->fire >= 8", rail.fire.x - (rail.driveRight.x + rail.driveRight.w) >= CraterUiControls.MIN_CONTROL_GAP)
        assertTrue("center clear gap fuse->driveLeft >= 8", rail.driveLeft.x - (rail.fuse.x + rail.fuse.w) >= CraterUiControls.MIN_CONTROL_GAP)
    }

    @Test
    fun modalCloseButtonsMeetTouchFloorsAndClearTitles() {
        val settings = CraterUiLayout.settings(960f, 540f)
        assertTrue(settings.closeX.w >= 48f && settings.closeX.h >= 48f)
        assertTrue(settings.closeX.x + settings.closeX.w <= settings.card.x + settings.card.w - 8f)
        assertTrue(settings.closeX.y >= settings.music.y + settings.music.h + 8f)
        // Symmetric clearance from centered title centerX
        val settingsTitleHalfApprox = 76f
        assertTrue(
            "Settings title clears closeX symmetrically",
            settings.card.centerX + settingsTitleHalfApprox <= settings.closeX.x - 16f,
        )

        val about = CraterUiLayout.about(960f, 540f)
        assertTrue(about.closeX.w >= 48f && about.closeX.h >= 48f)
        assertTrue(about.closeX.x + about.closeX.w <= about.card.x + about.card.w - 8f)
        assertFalse(
            "About closeX must not overlap logo",
            overlaps(about.closeX, HitRect(about.card.centerX - 48f, about.logoBottomY, 96f, about.logoH)),
        )
    }

    @Test
    fun matchSetupArmoryAndCampaignIconControlsMeetTouchFloorsAndNonOverlap() {
        val setup = CraterUiLayout.matchSetup(960f, 540f)
        for ((name, rect) in listOf(
            "minusPlayer" to setup.minusPlayer,
            "plusPlayer" to setup.plusPlayer,
            "dirtToggle" to setup.dirtToggle,
            "weatherToggle" to setup.weatherToggle,
            "marketToggle" to setup.marketToggle,
        )) {
            assertTrue("$name w >= 48", rect.w >= CraterUiControls.MIN_TOUCH_TARGET)
            assertTrue("$name h >= 48", rect.h >= CraterUiControls.MIN_TOUCH_TARGET)
        }
        assertTrue(
            "gap minus->plus >= 8",
            setup.plusPlayer.x - (setup.minusPlayer.x + setup.minusPlayer.w) >= CraterUiControls.MIN_CONTROL_GAP,
        )
        assertTrue(
            "gap dirt->weather >= 8",
            setup.weatherToggle.x - (setup.dirtToggle.x + setup.dirtToggle.w) >= CraterUiControls.MIN_CONTROL_GAP,
        )
        assertTrue(
            "gap weather->market >= 8",
            setup.marketToggle.x - (setup.weatherToggle.x + setup.weatherToggle.w) >= CraterUiControls.MIN_CONTROL_GAP,
        )

        val shop = CraterUiLayout.armoryShop(960f, 540f)
        assertTrue("autoEquip w >= 64", shop.autoEquip.w >= CraterUiControls.SHOP_AUTO_EQUIP.minSize)
        assertTrue("autoEquip h >= 64", shop.autoEquip.h >= CraterUiControls.SHOP_AUTO_EQUIP.minSize)
        assertTrue("gap ready->autoEquip >= 8", shop.autoEquip.y - (shop.ready.y + shop.ready.h) >= CraterUiControls.MIN_CONTROL_GAP)
        assertEquals(5, shop.tabs.size)
        for (i in shop.tabs.indices) {
            val tab = shop.tabs[i]
            assertTrue("shop tab $i w >= 48", tab.w >= CraterUiControls.MIN_TOUCH_TARGET)
            assertTrue("shop tab $i h >= 48", tab.h >= CraterUiControls.MIN_TOUCH_TARGET)
            if (i > 0) {
                assertFalse("shop tabs ${i - 1} and $i must not overlap", overlaps(shop.tabs[i - 1], tab))
            }
        }

        val campaign = CraterUiLayout.campaign(960f, 540f)
        for (i in campaign.stages.indices) {
            val tile = campaign.stages[i]
            assertTrue("campaign stage $i w >= 64", tile.w >= CraterUiControls.CAMPAIGN_STAGE_LOCKED.minSize)
            assertTrue("campaign stage $i h >= 64", tile.h >= CraterUiControls.CAMPAIGN_STAGE_LOCKED.minSize)
            // Padlock icon centered at (tile.centerX, tile.centerY - 14f) stays cleanly inside tile
            val lockBox = HitRect(tile.centerX - 8f, tile.centerY - 14f - 9f, 16f, 19f)
            assertTrue("padlock fits inside stage tile $i", lockBox.y >= tile.y + 4f && lockBox.y + lockBox.h <= tile.centerY + 4f)
        }
    }

    private fun overlaps(a: HitRect, b: HitRect): Boolean =
        a.x < b.x + b.w - 0.01f && a.x + a.w > b.x + 0.01f &&
            a.y < b.y + b.h - 0.01f && a.y + a.h > b.y + 0.01f
}
