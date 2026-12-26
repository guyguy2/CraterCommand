package com.happypuppy.cratercommand.ui

import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.g2d.BitmapFont
import com.badlogic.gdx.graphics.g2d.GlyphLayout
import com.badlogic.gdx.graphics.g2d.SpriteBatch
import com.badlogic.gdx.graphics.glutils.ShapeRenderer
import com.happypuppy.cratercommand.PlatformBridge
import com.happypuppy.cratercommand.input.CraterInputController
import com.happypuppy.cratercommand.render.BattlefieldRenderer
import com.happypuppy.cratercommand.render.CraterSprites
import com.happypuppy.cratercommand.sim.ActiveSwipeIntent
import com.happypuppy.cratercommand.sim.AiPersonality
import com.happypuppy.cratercommand.sim.ArenaSwipeMode
import com.happypuppy.cratercommand.sim.Biome
import com.happypuppy.cratercommand.sim.CampaignCatalog
import com.happypuppy.cratercommand.sim.CraterEngine
import com.happypuppy.cratercommand.sim.GamePhase
import com.happypuppy.cratercommand.sim.GearId
import com.happypuppy.cratercommand.sim.MatchConfig
import com.happypuppy.cratercommand.sim.OrdnanceCatalog
import com.happypuppy.cratercommand.sim.PlayerSlotConfig
import com.happypuppy.cratercommand.sim.SaveState
import com.happypuppy.cratercommand.sim.ShopTab
import com.happypuppy.cratercommand.sim.TankState
import com.happypuppy.cratercommand.sim.TurnMode
import com.happypuppy.cratercommand.sim.WallMode
import com.happypuppy.cratercommand.sim.WeaponId
import com.happypuppy.cratercommand.sim.formatCurrency
import kotlin.math.abs
import kotlin.math.roundToInt

sealed class HudAction {
    data object PlayBlitz : HudAction()
    data object OpenCampaign : HudAction()
    data object CloseCampaign : HudAction()
    data class LaunchCampaignStage(val stageNumber: Int) : HudAction()
    data object OpenMatchSetup : HudAction()
    data object CloseMatchSetup : HudAction()
    data class SelectPreset(val presetId: String) : HudAction()
    data class AdjustPlayerCount(val delta: Int) : HudAction()
    data class CycleSlotRole(val slotIndex: Int) : HudAction()
    data object ToggleTurnMode : HudAction()
    data object CycleBiome : HudAction()
    data object CycleWallMode : HudAction()
    data object ToggleFallingDirt : HudAction()
    data object ToggleWeather : HudAction()
    data object ToggleFreeMarket : HudAction()
    data object StartCustomMatch : HudAction()
    data object DismissPassCurtain : HudAction()
    data object PauseGame : HudAction()
    data object ResumeGame : HudAction()
    data object RestartMatch : HudAction()
    data object ReturnToTitle : HudAction()
    data object ToggleFastForward : HudAction()
    data object ToggleCameraMode : HudAction()
    data object FitCamera : HudAction()
    data object ZoomOut : HudAction()
    data object ZoomIn : HudAction()
    data class SelectWeapon(val weaponId: WeaponId) : HudAction()
    data object OpenArmory : HudAction()
    data class SelectShopTab(val tab: ShopTab) : HudAction()
    data class BuyWeapon(val weaponId: WeaponId) : HudAction()
    data class BuyGear(val gearId: GearId) : HudAction()
    data object AutoEquipShop : HudAction()
    data object FinishShopTurn : HudAction()
    data object OpenSettings : HudAction()
    data object CloseSettings : HudAction()
    data object ToggleMusic : HudAction()
    data object ToggleSound : HudAction()
    data object ToggleHaptics : HudAction()
    data object ToggleTrajectory : HudAction()
    data object ToggleGhostShot : HudAction()
    data object ToggleAutoFf : HudAction()
    data object ToggleReducedMotion : HudAction()
    data object ToggleHighContrast : HudAction()
    data object RequestResetProgress : HudAction()
    data object CancelResetProgress : HudAction()
    data object ConfirmResetProgress : HudAction()
    data object OpenAbout : HudAction()
    data object CloseAbout : HudAction()
    data object RateApp : HudAction()
    data object OpenPrivacy : HudAction()
}

/**
 * Option A dark-first HUD, Title, Campaign, Match Setup, Privacy Curtain,
 * 5-Tab Armory Shop, Pause, Settings, Reset Confirm, and About screens.
 */
class CraterHudAndModals(
    private val sprites: CraterSprites,
    private val fontScaleFactor: Float,
    private val bridge: PlatformBridge,
) {
    private val layout = GlyphLayout()
    private val scratchColor = Color()
    private var cachedRailAngle = -1
    private var cachedRailPower = -1
    private var cachedRailMaxPower = -1
    private var cachedRailTelemetry = ""

    private fun railTelemetryText(angleDeg: Int, power: Int, maxAllowedPower: Int): String {
        if (angleDeg != cachedRailAngle || power != cachedRailPower || maxAllowedPower != cachedRailMaxPower) {
            cachedRailAngle = angleDeg
            cachedRailPower = power
            cachedRailMaxPower = maxAllowedPower
            cachedRailTelemetry = if (maxAllowedPower < TankState.MAX_POWER) {
                "ANG $angleDeg  |  PWR $power/$maxAllowedPower"
            } else {
                "ANG $angleDeg  |  PWR $power"
            }
        }
        return cachedRailTelemetry
    }

    // Cached pure-Kotlin layouts (recomputed only when viewport or safe insets change)
    private var cachedW = -1f
    private var cachedH = -1f
    private var cachedSafeTop = -1f
    private var cachedSafeBottom = -1f
    private var cachedSafeLeft = -1f
    private var cachedSafeRight = -1f
    private var titleGeo = CraterUiLayout.title(960f, 540f)
    private var settingsGeo = CraterUiLayout.settings(960f, 540f)
    private var aboutGeo = CraterUiLayout.about(960f, 540f)
    private var resetGeo = CraterUiLayout.resetConfirm(960f, 540f)
    private var pauseGeo = CraterUiLayout.pause(960f, 540f)
    private var passGeo = CraterUiLayout.passCurtain(960f, 540f)
    private var campaignGeo = CraterUiLayout.campaign(960f, 540f)
    private var setupGeo = CraterUiLayout.matchSetup(960f, 540f)
    private var shopGeo = CraterUiLayout.armoryShop(960f, 540f)
    private var roundGeo = CraterUiLayout.roundSummary(960f, 540f)
    private var matchOverGeo = CraterUiLayout.matchOver(960f, 540f)
    private var topHudGeo = CraterUiLayout.topHud(960f, 540f, 0f, 0f, 0f)

    private fun ensureLayouts(
        worldW: Float,
        worldH: Float,
        safeTop: Float,
        safeBottom: Float,
        safeLeft: Float,
        safeRight: Float,
    ) {
        if (worldW != cachedW || worldH != cachedH ||
            safeTop != cachedSafeTop || safeBottom != cachedSafeBottom ||
            safeLeft != cachedSafeLeft || safeRight != cachedSafeRight
        ) {
            cachedW = worldW
            cachedH = worldH
            cachedSafeTop = safeTop
            cachedSafeBottom = safeBottom
            cachedSafeLeft = safeLeft
            cachedSafeRight = safeRight
            titleGeo = CraterUiLayout.title(worldW, worldH, safeTop, safeBottom, safeLeft, safeRight)
            settingsGeo = CraterUiLayout.settings(worldW, worldH, safeTop, safeBottom, safeLeft, safeRight)
            aboutGeo = CraterUiLayout.about(worldW, worldH, safeTop, safeBottom, safeLeft, safeRight)
            resetGeo = CraterUiLayout.resetConfirm(worldW, worldH, safeTop, safeBottom, safeLeft, safeRight)
            pauseGeo = CraterUiLayout.pause(worldW, worldH, safeTop, safeBottom, safeLeft, safeRight)
            passGeo = CraterUiLayout.passCurtain(worldW, worldH, safeTop, safeBottom, safeLeft, safeRight)
            campaignGeo = CraterUiLayout.campaign(worldW, worldH, safeTop, safeBottom, safeLeft, safeRight)
            setupGeo = CraterUiLayout.matchSetup(worldW, worldH, safeTop, safeBottom, safeLeft, safeRight)
            shopGeo = CraterUiLayout.armoryShop(worldW, worldH, safeTop, safeBottom, safeLeft, safeRight)
            roundGeo = CraterUiLayout.roundSummary(worldW, worldH, safeTop, safeBottom, safeLeft, safeRight)
            matchOverGeo = CraterUiLayout.matchOver(worldW, worldH, safeTop, safeBottom, safeLeft, safeRight)
            topHudGeo = CraterUiLayout.topHud(worldW, worldH, safeTop, safeLeft, safeRight)
        }
    }

    var settingsOpen = false
    var aboutOpen = false
    var campaignOpen = false
    var resetConfirmOpen = false
    var selectedShopTab: ShopTab = ShopTab.ARTILLERY
    var selectedCampaignStage: Int = 1

    // Editable Match Setup state
    var setupConfig: MatchConfig = CampaignCatalog.quickPresets[1].config

    // Hit rects
    private val cardRect = HitRect()
    private val pauseBtnRect = HitRect()
    private val camBtnRect = HitRect()
    private val ffBtnRect = HitRect()
    private val fitBtnRect = HitRect()
    private val zoomOutBtnRect = HitRect()
    private val zoomInBtnRect = HitRect()
    private val modePillRect = HitRect()
    private var fitBtnVisible = false
    private var modePillClickable = false

    // Title buttons
    private val playBlitzRect = HitRect()
    private val campaignBtnRect = HitRect()
    private val customBtnRect = HitRect()
    private val settingsBtnRect = HitRect()
    private val aboutBtnRect = HitRect()

    // Modal action rects
    private val modalPrimaryRect = HitRect()
    private val modalSecondaryRect = HitRect()
    private val modalTertiaryRect = HitRect()
    private val modalQuaternaryRect = HitRect()

    // Setup rects
    private val presetRects = Array(5) { HitRect() }
    private val slotRects = Array(6) { HitRect() }
    private val minusPlayerRect = HitRect()
    private val plusPlayerRect = HitRect()
    private val turnModeRect = HitRect()
    private val biomeRect = HitRect()
    private val wallRect = HitRect()
    private val dirtToggleRect = HitRect()
    private val weatherToggleRect = HitRect()
    private val marketToggleRect = HitRect()

    // Campaign rects
    private val stageRects = Array(15) { HitRect() }

    // Shop rects
    private val shopTabRects = Array(5) { HitRect() }
    private val shopItemRects = Array(10) { HitRect() }
    private val shopAutoEquipRect = HitRect()
    private val shopReadyRect = HitRect()

    // Weapon quick drawer rects
    private val drawerItemRects = mutableListOf<Pair<WeaponId, HitRect>>()

    // Settings toggle rects
    private val setMusicRect = HitRect()
    private val setSoundRect = HitRect()
    private val setHapticsRect = HitRect()
    private val setTrajRect = HitRect()
    private val setGhostRect = HitRect()
    private val setAutoFfRect = HitRect()
    private val setMotionRect = HitRect()
    private val setContrastRect = HitRect()
    private val setResetRect = HitRect()
    private val setCloseRect = HitRect()
    private val setCloseXRect = HitRect()
    private val aboutCloseXRect = HitRect()

    private fun measureTextWidth(font: BitmapFont, text: String, scale: Float): Float {
        font.data.setScale(scale)
        layout.setText(font, text)
        return layout.width
    }

    private fun drawCenteredTextWithIconOffset(
        batch: SpriteBatch,
        font: BitmapFont,
        text: String,
        rect: HitRect,
        scale: Float,
        color: Color,
        iconW: Float,
        gap: Float,
    ) {
        GameUiPrimitives.drawCenteredText(
            batch, font, layout, text,
            rect.centerX + (iconW + gap) * 0.5f, rect.centerY,
            scale = scale, color = color,
        )
    }

    private fun iconCenterXForLabelButton(
        font: BitmapFont,
        text: String,
        rect: HitRect,
        scale: Float,
        iconW: Float,
        gap: Float,
    ): Float {
        val textW = measureTextWidth(font, text, scale)
        val totalW = iconW + gap + textW
        return rect.centerX - totalW * 0.5f + iconW * 0.5f
    }

    fun isBlockingModalOpen(phase: GamePhase): Boolean =
        settingsOpen || aboutOpen || campaignOpen || resetConfirmOpen || phase != GamePhase.PLAYING

    fun renderStartupSplash(
        batch: SpriteBatch,
        shapes: ShapeRenderer,
        font: BitmapFont,
        worldW: Float,
        worldH: Float,
        backdropAlpha: Float,
        contentAlpha: Float,
        contentScale: Float,
        progress: Float,
    ) {
        GameUiPrimitives.enableAlphaBlend()
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = scratchColor.set(GameUiPalette.BG_CANVAS.r, GameUiPalette.BG_CANVAS.g, GameUiPalette.BG_CANVAS.b, backdropAlpha)
        shapes.rect(0f, 0f, worldW, worldH)
        if (contentAlpha > 0.02f) {
            val barW = 220f
            val barH = 6f
            val barX = (worldW - barW) * 0.5f
            val barY = worldH * 0.16f
            shapes.color = scratchColor.set(GameUiPalette.SURFACE_ELEVATED.r, GameUiPalette.SURFACE_ELEVATED.g, GameUiPalette.SURFACE_ELEVATED.b, contentAlpha)
            GameUiPrimitives.drawRoundedRectFilled(shapes, barX, barY, barW, barH, 3f, scratchColor)
            shapes.color = scratchColor.set(GameUiPalette.ACCENT_PRIMARY.r, GameUiPalette.ACCENT_PRIMARY.g, GameUiPalette.ACCENT_PRIMARY.b, contentAlpha)
            GameUiPrimitives.drawRoundedRectFilled(shapes, barX, barY, (barW * progress).coerceAtLeast(6f), barH, 3f, scratchColor)
        }
        shapes.end()

        if (contentAlpha > 0.02f) {
            batch.begin()
            sprites.happyPuppyLogo?.let { logo ->
                val aspect = logo.width.toFloat() / logo.height.coerceAtLeast(1).toFloat()
                val drawH = 128f * contentScale
                val drawW = drawH * aspect
                batch.setColor(1f, 1f, 1f, contentAlpha)
                batch.draw(logo, worldW * 0.5f - drawW * 0.5f, worldH * 0.53f, drawW, drawH)
                batch.setColor(1f, 1f, 1f, 1f)
            }
            GameUiPrimitives.drawCenteredText(
                batch, font, layout, "HAPPY PUPPY APPS PRESENTS",
                worldW * 0.5f, worldH * 0.43f,
                scale = fontScaleFactor * UiTypography.SUBTITLE,
                color = scratchColor.set(GameUiPalette.TEXT_SECONDARY.r, GameUiPalette.TEXT_SECONDARY.g, GameUiPalette.TEXT_SECONDARY.b, contentAlpha),
            )
            GameUiPrimitives.drawCenteredText(
                batch, font, layout, "CRATER COMMAND",
                worldW * 0.5f, worldH * 0.33f,
                scale = fontScaleFactor * UiTypography.HERO_SPLASH,
                color = scratchColor.set(1f, 1f, 1f, contentAlpha),
            )
            GameUiPrimitives.drawCenteredText(
                batch, font, layout, "TAP TO SKIP",
                worldW * 0.5f, worldH * 0.10f,
                scale = fontScaleFactor * UiTypography.SUBTITLE,
                color = scratchColor.set(GameUiPalette.ACCENT_PRIMARY.r, GameUiPalette.ACCENT_PRIMARY.g, GameUiPalette.ACCENT_PRIMARY.b, contentAlpha),
            )
            batch.end()
        }
    }

    fun render(
        batch: SpriteBatch,
        shapes: ShapeRenderer,
        font: BitmapFont,
        worldW: Float,
        worldH: Float,
        safeTop: Float,
        safeBottom: Float,
        engine: CraterEngine,
        input: CraterInputController,
        battlefieldRenderer: BattlefieldRenderer,
        save: SaveState,
        safeLeft: Float = 0f,
        safeRight: Float = 0f,
    ) {
        ensureLayouts(worldW, worldH, safeTop, safeBottom, safeLeft, safeRight)
        when {
            resetConfirmOpen -> renderResetConfirm(batch, shapes, font, worldW, worldH)
            aboutOpen -> renderAbout(batch, shapes, font, worldW, worldH)
            settingsOpen -> renderSettings(batch, shapes, font, worldW, worldH, save)
            campaignOpen -> renderCampaign(batch, shapes, font, worldW, worldH, save)
            engine.phase == GamePhase.READY -> renderTitle(batch, shapes, font, worldW, worldH, save)
            engine.phase == GamePhase.MATCH_SETUP -> renderMatchSetup(batch, shapes, font, worldW, worldH)
            engine.phase == GamePhase.PASS_CURTAIN -> renderPassCurtain(batch, shapes, font, worldW, worldH, engine)
            engine.phase == GamePhase.PAUSED -> {
                renderPlayingHud(batch, shapes, font, worldW, worldH, safeTop, safeBottom, safeLeft, safeRight, engine, input, battlefieldRenderer)
                renderPauseModal(batch, shapes, font, worldW, worldH)
            }
            engine.phase == GamePhase.ROUND_SUMMARY -> renderRoundSummary(batch, shapes, font, worldW, worldH, engine)
            engine.phase == GamePhase.ARMORY_SHOP -> renderArmoryShop(batch, shapes, font, worldW, worldH, engine)
            engine.phase == GamePhase.MATCH_OVER -> renderMatchOver(batch, shapes, font, worldW, worldH, engine)
            engine.phase == GamePhase.PLAYING -> renderPlayingHud(batch, shapes, font, worldW, worldH, safeTop, safeBottom, safeLeft, safeRight, engine, input, battlefieldRenderer)
            else -> Unit
        }
    }

    fun handleTouchDown(
        uiX: Float,
        uiY: Float,
        engine: CraterEngine,
        input: CraterInputController,
        maxUnlockedStage: Int = CampaignCatalog.stages.size,
    ): HudAction? {
        if (resetConfirmOpen) {
            if (modalPrimaryRect.contains(uiX, uiY)) return HudAction.CancelResetProgress
            if (modalSecondaryRect.contains(uiX, uiY)) return HudAction.ConfirmResetProgress
            return null
        }
        if (aboutOpen) {
            if (aboutCloseXRect.contains(uiX, uiY)) return HudAction.CloseAbout
            if (modalPrimaryRect.contains(uiX, uiY)) return HudAction.RateApp
            if (modalSecondaryRect.contains(uiX, uiY)) return HudAction.OpenPrivacy
            if (modalTertiaryRect.contains(uiX, uiY)) return HudAction.CloseAbout
            return null
        }
        if (settingsOpen) {
            return when {
                setCloseXRect.contains(uiX, uiY) -> HudAction.CloseSettings
                setMusicRect.contains(uiX, uiY) -> HudAction.ToggleMusic
                setSoundRect.contains(uiX, uiY) -> HudAction.ToggleSound
                setHapticsRect.contains(uiX, uiY) -> HudAction.ToggleHaptics
                setTrajRect.contains(uiX, uiY) -> HudAction.ToggleTrajectory
                setGhostRect.contains(uiX, uiY) -> HudAction.ToggleGhostShot
                setAutoFfRect.contains(uiX, uiY) -> HudAction.ToggleAutoFf
                setMotionRect.contains(uiX, uiY) -> HudAction.ToggleReducedMotion
                setContrastRect.contains(uiX, uiY) -> HudAction.ToggleHighContrast
                setResetRect.contains(uiX, uiY) -> HudAction.RequestResetProgress
                setCloseRect.contains(uiX, uiY) -> HudAction.CloseSettings
                else -> null
            }
        }
        if (campaignOpen) {
            for (i in 0 until 15) {
                if (stageRects[i].contains(uiX, uiY)) {
                    val stageNum = i + 1
                    if (!CampaignCatalog.isStageUnlocked(stageNum, maxUnlockedStage)) {
                        return null
                    }
                    selectedCampaignStage = stageNum
                    return HudAction.LaunchCampaignStage(stageNum)
                }
            }
            if (modalSecondaryRect.contains(uiX, uiY)) return HudAction.CloseCampaign
            return null
        }

        return when (engine.phase) {
            GamePhase.READY -> when {
                playBlitzRect.contains(uiX, uiY) -> HudAction.PlayBlitz
                campaignBtnRect.contains(uiX, uiY) -> HudAction.OpenCampaign
                customBtnRect.contains(uiX, uiY) -> HudAction.OpenMatchSetup
                settingsBtnRect.contains(uiX, uiY) -> HudAction.OpenSettings
                aboutBtnRect.contains(uiX, uiY) -> HudAction.OpenAbout
                else -> null
            }
            GamePhase.MATCH_SETUP -> {
                for (i in CampaignCatalog.quickPresets.indices) {
                    if (presetRects[i].contains(uiX, uiY)) {
                        return HudAction.SelectPreset(CampaignCatalog.quickPresets[i].id)
                    }
                }
                if (minusPlayerRect.contains(uiX, uiY)) return HudAction.AdjustPlayerCount(-1)
                if (plusPlayerRect.contains(uiX, uiY)) return HudAction.AdjustPlayerCount(+1)
                for (i in setupConfig.players.indices) {
                    if (slotRects[i].contains(uiX, uiY)) return HudAction.CycleSlotRole(i)
                }
                when {
                    turnModeRect.contains(uiX, uiY) -> HudAction.ToggleTurnMode
                    biomeRect.contains(uiX, uiY) -> HudAction.CycleBiome
                    wallRect.contains(uiX, uiY) -> HudAction.CycleWallMode
                    dirtToggleRect.contains(uiX, uiY) -> HudAction.ToggleFallingDirt
                    weatherToggleRect.contains(uiX, uiY) -> HudAction.ToggleWeather
                    marketToggleRect.contains(uiX, uiY) -> HudAction.ToggleFreeMarket
                    modalPrimaryRect.contains(uiX, uiY) -> HudAction.StartCustomMatch
                    modalSecondaryRect.contains(uiX, uiY) -> HudAction.CloseMatchSetup
                    else -> null
                }
            }
            GamePhase.PASS_CURTAIN -> {
                if (modalPrimaryRect.contains(uiX, uiY) || cardRect.contains(uiX, uiY)) {
                    HudAction.DismissPassCurtain
                } else {
                    null
                }
            }
            GamePhase.PAUSED -> when {
                modalPrimaryRect.contains(uiX, uiY) -> HudAction.ResumeGame
                modalSecondaryRect.contains(uiX, uiY) -> HudAction.OpenSettings
                modalTertiaryRect.contains(uiX, uiY) -> HudAction.RestartMatch
                modalQuaternaryRect.contains(uiX, uiY) -> HudAction.ReturnToTitle
                else -> null
            }
            GamePhase.ROUND_SUMMARY -> {
                if (modalPrimaryRect.contains(uiX, uiY)) HudAction.OpenArmory else null
            }
            GamePhase.ARMORY_SHOP -> {
                for (i in ShopTab.entries.indices) {
                    if (shopTabRects[i].contains(uiX, uiY)) {
                        return HudAction.SelectShopTab(ShopTab.entries[i])
                    }
                }
                if (shopAutoEquipRect.contains(uiX, uiY)) return HudAction.AutoEquipShop
                if (shopReadyRect.contains(uiX, uiY)) return HudAction.FinishShopTurn

                if (selectedShopTab == ShopTab.DEFENSE_GEAR) {
                    val gearList = OrdnanceCatalog.gear
                    for (i in gearList.indices) {
                        if (i < shopItemRects.size && shopItemRects[i].contains(uiX, uiY)) {
                            return HudAction.BuyGear(gearList[i].id)
                        }
                    }
                } else {
                    val weaponList = OrdnanceCatalog.weaponsInTab(selectedShopTab)
                    for (i in weaponList.indices) {
                        if (i < shopItemRects.size && shopItemRects[i].contains(uiX, uiY)) {
                            return HudAction.BuyWeapon(weaponList[i].id)
                        }
                    }
                }
                null
            }
            GamePhase.MATCH_OVER -> when {
                modalPrimaryRect.contains(uiX, uiY) -> HudAction.RestartMatch
                modalSecondaryRect.contains(uiX, uiY) -> HudAction.ReturnToTitle
                else -> null
            }
            GamePhase.PLAYING -> {
                if (input.weaponDrawerOpen) {
                    for ((wId, rect) in drawerItemRects) {
                        if (rect.contains(uiX, uiY)) {
                            return HudAction.SelectWeapon(wId)
                        }
                    }
                }
                when {
                    pauseBtnRect.contains(uiX, uiY) -> HudAction.PauseGame
                    camBtnRect.contains(uiX, uiY) -> HudAction.ToggleCameraMode
                    ffBtnRect.contains(uiX, uiY) -> HudAction.ToggleFastForward
                    fitBtnVisible && fitBtnRect.contains(uiX, uiY) -> HudAction.FitCamera
                    fitBtnVisible && zoomOutBtnRect.contains(uiX, uiY) -> HudAction.ZoomOut
                    fitBtnVisible && zoomInBtnRect.contains(uiX, uiY) -> HudAction.ZoomIn
                    modePillClickable && modePillRect.contains(uiX, uiY) -> HudAction.ToggleCameraMode
                    else -> null
                }
            }
            GamePhase.INTRO -> null
        }
    }

    private fun renderPlayingHud(
        batch: SpriteBatch,
        shapes: ShapeRenderer,
        font: BitmapFont,
        worldW: Float,
        worldH: Float,
        safeTop: Float,
        safeBottom: Float,
        safeLeft: Float,
        safeRight: Float,
        engine: CraterEngine,
        input: CraterInputController,
        battlefieldRenderer: BattlefieldRenderer,
    ) {
        val topBarH = topHudGeo.topBarH
        val topBarY = topHudGeo.topBarY
        val railH = safeBottom + 72f

        pauseBtnRect.set(topHudGeo.pauseBtn)
        camBtnRect.set(topHudGeo.camBtn)
        ffBtnRect.set(topHudGeo.ffBtn)
        fitBtnRect.set(topHudGeo.fitBtn)
        zoomOutBtnRect.set(topHudGeo.zoomOutBtn)
        zoomInBtnRect.set(topHudGeo.zoomInBtn)
        modePillRect.set(topHudGeo.modePill)

        val tank = engine.activeTank()
        val humanActive = tank != null && tank.isHuman && tank.alive && engine.projectiles.isEmpty()
        val inMapMode = battlefieldRenderer.swipeMode == ArenaSwipeMode.PAN_MAP
        val zoomedIn = battlefieldRenderer.isZoomedIn(worldW, worldH)
        val cameraModified = battlefieldRenderer.manualCameraView || battlefieldRenderer.isCameraModified(worldW, worldH)
        fitBtnVisible = !input.weaponDrawerOpen && (cameraModified || inMapMode)
        modePillClickable = !input.weaponDrawerOpen && inMapMode
        val showModeBanner = !input.weaponDrawerOpen &&
            (inMapMode || cameraModified || input.isActivelyAiming || input.activeIntent == ActiveSwipeIntent.PINCH_ZOOM)

        GameUiPrimitives.enableAlphaBlend()
        shapes.begin(ShapeRenderer.ShapeType.Filled)

        // Top HUD bar
        shapes.color = GameUiPalette.SURFACE_HUD
        shapes.rect(0f, topBarY, worldW, topBarH + safeTop)
        shapes.color = GameUiPalette.BORDER_SUBTLE
        shapes.rect(0f, topBarY, worldW, 2f)

        // Active tank color chip & HP/Shield
        if (tank != null) {
            rgbToColor(tank.colorRgb, 1f, scratchColor)
            GameUiPrimitives.drawRoundedRectFilled(shapes, safeLeft + 12f, topBarY + (topBarH - 32f) * 0.5f, 14f, 32f, 4f, scratchColor)
        }

        // Top-right HUD buttons (>= 48u height)
        GameUiPrimitives.drawButtonFilled(
            shapes, ffBtnRect,
            if (engine.fastForwardMultiplier > 1) GameUiPalette.ACCENT_WARN else GameUiPalette.SURFACE_ELEVATED,
            GameUiPalette.BORDER_SUBTLE, 8f,
        )
        GameUiPrimitives.drawButtonFilled(
            shapes, camBtnRect,
            if (inMapMode) GameUiPalette.ACCENT_PRIMARY else GameUiPalette.SURFACE_ELEVATED,
            if (inMapMode) GameUiPalette.TEXT_PRIMARY else GameUiPalette.ACCENT_WARN, 8f,
        )
        GameUiPrimitives.drawButtonFilled(shapes, pauseBtnRect, GameUiPalette.SURFACE_ELEVATED, GameUiPalette.BORDER_SUBTLE, 8f)

        // Subtle cyan viewport pan frame brackets + floating mode/FIT pills inside arena
        if (inMapMode && !input.weaponDrawerOpen) {
            val frameX0 = safeLeft + 10f
            val frameX1 = worldW - safeRight - 10f
            val frameY0 = railH + 10f
            val frameY1 = topBarY - 10f
            val bLen = 22f
            val bThick = 3.2f
            shapes.color = scratchColor.set(GameUiPalette.ACCENT_PRIMARY.r, GameUiPalette.ACCENT_PRIMARY.g, GameUiPalette.ACCENT_PRIMARY.b, 0.72f)
            // Top-left
            shapes.rect(frameX0, frameY1 - bThick, bLen, bThick)
            shapes.rect(frameX0, frameY1 - bLen, bThick, bLen)
            // Top-right
            shapes.rect(frameX1 - bLen, frameY1 - bThick, bLen, bThick)
            shapes.rect(frameX1 - bThick, frameY1 - bLen, bThick, bLen)
            // Bottom-left
            shapes.rect(frameX0, frameY0, bLen, bThick)
            shapes.rect(frameX0, frameY0, bThick, bLen)
            // Bottom-right
            shapes.rect(frameX1 - bLen, frameY0, bLen, bThick)
            shapes.rect(frameX1 - bThick, frameY0, bThick, bLen)
        }
        if (showModeBanner) {
            val bannerBorder = when {
                inMapMode || input.activeIntent == ActiveSwipeIntent.PINCH_ZOOM -> GameUiPalette.ACCENT_PRIMARY
                input.isActivelyAiming -> GameUiPalette.ACCENT_WARN
                else -> GameUiPalette.BORDER_SUBTLE
            }
            GameUiPrimitives.drawBorderedCard(
                shapes,
                modePillRect.x,
                modePillRect.y,
                modePillRect.w,
                modePillRect.h,
                10f,
                GameUiPalette.SURFACE_CARD,
                bannerBorder,
            )
        }
        if (fitBtnVisible) {
            GameUiPrimitives.drawButtonFilled(
                shapes,
                fitBtnRect,
                GameUiPalette.SURFACE_CARD,
                GameUiPalette.ACCENT_PRIMARY,
                8f,
            )
            GameUiPrimitives.drawButtonFilled(
                shapes,
                zoomOutBtnRect,
                GameUiPalette.SURFACE_CARD,
                if (battlefieldRenderer.canZoomOut(worldW, worldH)) GameUiPalette.ACCENT_PRIMARY else GameUiPalette.BORDER_SUBTLE,
                8f,
            )
            GameUiPrimitives.drawButtonFilled(
                shapes,
                zoomInBtnRect,
                GameUiPalette.SURFACE_CARD,
                if (battlefieldRenderer.canZoomIn(worldW, worldH)) GameUiPalette.ACCENT_PRIMARY else GameUiPalette.BORDER_SUBTLE,
                8f,
            )
        }

        // Bottom Command Rail
        shapes.color = GameUiPalette.SURFACE_HUD
        shapes.rect(0f, 0f, worldW, railH)
        shapes.color = GameUiPalette.BORDER_SUBTLE
        shapes.rect(0f, railH - 2f, worldW, 2f)

        if (tank != null) {
            GameUiPrimitives.drawButtonFilled(
                shapes, input.ammoRect,
                if (input.weaponDrawerOpen) GameUiPalette.ACCENT_PRIMARY else GameUiPalette.SURFACE_ELEVATED,
                GameUiPalette.BORDER_SUBTLE, 10f,
            )
            if (tank.gearOf(GearId.HEAT_GUIDANCE) > 0) {
                GameUiPrimitives.drawButtonFilled(
                    shapes, input.guideRect,
                    if (tank.guidanceActive) GameUiPalette.ACCENT_SUCCESS else GameUiPalette.SURFACE_ELEVATED,
                    if (tank.guidanceActive) GameUiPalette.TEXT_PRIMARY else GameUiPalette.BORDER_SUBTLE, 8f,
                )
            }
            if (tank.gearOf(GearId.CONTACT_TRIGGER) > 0) {
                GameUiPrimitives.drawButtonFilled(
                    shapes, input.fuseRect,
                    if (tank.contactFuseActive) GameUiPalette.ACCENT_WARN else GameUiPalette.SURFACE_ELEVATED,
                    if (tank.contactFuseActive) GameUiPalette.TEXT_PRIMARY else GameUiPalette.BORDER_SUBTLE, 8f,
                )
            }

            val btnBg = if (humanActive) GameUiPalette.SURFACE_ELEVATED else GameUiPalette.SURFACE_CARD
            // Center Power Slider + persistent ANG / PWR telemetry card
            val sliderBorder = if (input.isScrubbingPower) GameUiPalette.ACCENT_WARN else GameUiPalette.BORDER_SUBTLE
            GameUiPrimitives.drawButtonFilled(shapes, input.powerSliderRect, btnBg, sliderBorder, 10f)

            val trackLeft = input.powerTrackLeftX
            val trackRight = input.powerTrackRightX
            val trackW = (trackRight - trackLeft).coerceAtLeast(1f)
            val trackY = input.powerTrackY
            val trackH = 8f
            val capRatio = (tank.maxAllowedPower.toFloat() / TankState.MAX_POWER.toFloat()).coerceIn(0f, 1f)
            val pwrRatio = (tank.power.toFloat() / TankState.MAX_POWER.toFloat()).coerceIn(0f, 1f)
            val capX = trackLeft + trackW * capRatio
            val knobX = trackLeft + trackW * pwrRatio

            // Full 0..100 track background
            GameUiPrimitives.drawRoundedRectFilled(
                shapes,
                trackLeft,
                trackY - trackH * 0.5f,
                trackW,
                trackH,
                4f,
                GameUiPalette.BG_CANVAS,
            )
            // Damaged HP power-cap locked zone + cap marker
            if (tank.maxAllowedPower < TankState.MAX_POWER) {
                val lockedW = (trackRight - capX).coerceAtLeast(0f)
                if (lockedW > 2f) {
                    scratchColor.set(GameUiPalette.ACCENT_DANGER.r, GameUiPalette.ACCENT_DANGER.g, GameUiPalette.ACCENT_DANGER.b, 0.36f)
                    GameUiPrimitives.drawRoundedRectFilled(shapes, capX, trackY - trackH * 0.5f, lockedW, trackH, 3f, scratchColor)
                }
                shapes.color = GameUiPalette.ACCENT_DANGER
                shapes.rect(capX - 1.5f, trackY - 7f, 3f, 14f)
            }
            // Active power fill
            val fillW = (knobX - trackLeft).coerceAtLeast(4f)
            val fillColor = if (humanActive) {
                GameUiPalette.ACCENT_WARN
            } else {
                scratchColor.set(GameUiPalette.TEXT_SECONDARY.r, GameUiPalette.TEXT_SECONDARY.g, GameUiPalette.TEXT_SECONDARY.b, 0.55f)
            }
            GameUiPrimitives.drawRoundedRectFilled(shapes, trackLeft, trackY - trackH * 0.5f, fillW, trackH, 4f, fillColor)
            // Tactile thumb knob
            val outerR = if (input.isScrubbingPower) 11f else 9.5f
            val innerR = if (input.isScrubbingPower) 8f else 6.5f
            shapes.color = if (humanActive) GameUiPalette.TEXT_PRIMARY else GameUiPalette.TEXT_SECONDARY
            shapes.circle(knobX, trackY, outerR, 18)
            shapes.color = if (humanActive) GameUiPalette.ACCENT_WARN else GameUiPalette.SURFACE_ELEVATED
            shapes.circle(knobX, trackY, innerR, 16)
            shapes.color = GameUiPalette.BG_CANVAS
            shapes.circle(knobX, trackY, 2.4f, 10)

            if (tank.gearOf(GearId.DRIVE_FUEL) > 0) {
                GameUiPrimitives.drawButtonFilled(shapes, input.driveLeftRect, btnBg, GameUiPalette.BORDER_SUBTLE, 8f)
                GameUiPrimitives.drawButtonFilled(shapes, input.driveRightRect, btnBg, GameUiPalette.BORDER_SUBTLE, 8f)
            }

            GameUiPrimitives.drawButtonFilled(
                shapes, input.fireRect,
                if (humanActive) GameUiPalette.ACCENT_WARN else GameUiPalette.SURFACE_ELEVATED,
                if (humanActive) GameUiPalette.TEXT_PRIMARY else GameUiPalette.BORDER_SUBTLE,
                12f,
            )
        }

        // Weapon Quick-Swap Drawer above bottom rail
        drawerItemRects.clear()
        if (input.weaponDrawerOpen && tank != null) {
            val owned = OrdnanceCatalog.weapons.filter { tank.ammoOf(it.id) > 0 }
            val cols = 4
            val cardW = 204f
            val cardH = 48f
            val gap = 8f
            val rows = (owned.size + cols - 1) / cols
            val boxW = cols * cardW + (cols + 1) * gap
            val boxH = rows * cardH + (rows + 1) * gap
            val bx = safeLeft + 12f
            val by = railH + 8f
            GameUiPrimitives.drawBorderedCard(shapes, bx, by, boxW, boxH, 12f, GameUiPalette.SURFACE_CARD, GameUiPalette.ACCENT_PRIMARY)
            owned.forEachIndexed { idx, spec ->
                val r = idx / cols
                val c = idx % cols
                val ix = bx + gap + c * (cardW + gap)
                val iy = by + boxH - gap - (r + 1) * cardH - r * gap
                val rect = HitRect(ix, iy, cardW, cardH)
                drawerItemRects.add(spec.id to rect)
                val selected = tank.selectedWeapon == spec.id
                GameUiPrimitives.drawButtonFilled(
                    shapes, rect,
                    if (selected) GameUiPalette.ACCENT_PRIMARY else GameUiPalette.SURFACE_ELEVATED,
                    GameUiPalette.BORDER_SUBTLE, 8f,
                )
            }
        }
        shapes.end()

        // Text & Icons pass
        batch.begin()
        if (tank != null) {
            val tankHeader = "${tank.name.take(9)} HP:${tank.hp} ${formatCurrency(tank.cash)} R${engine.currentRound}/${engine.config.totalRounds}"
            GameUiPrimitives.drawLeftText(
                batch, font, layout, tankHeader, topHudGeo.tankHeaderX, topBarY + topBarH * 0.5f,
                scale = fontScaleFactor * UiTypography.HUD_TOP_BAR, color = GameUiPalette.TEXT_PRIMARY,
            )
        }

        // Center Wind + Wall Mode (vector arrows replace ASCII ">>" / "<<")
        val windVal = engine.valleyWind.roundToInt()
        val windAbs = abs(windVal)
        val weatherTag = UiTypography.compactWeatherLabel(engine.currentWeather.name)
        val centerText = if (windAbs > 1) {
            "WIND $windAbs [${engine.currentWallMode.shortLabel}]$weatherTag"
        } else {
            "WIND CALM [${engine.currentWallMode.shortLabel}]$weatherTag"
        }
        val windScale = fontScaleFactor * UiTypography.HUD_WIND_BAR
        val windTextW = measureTextWidth(font, centerText, windScale)
        GameUiPrimitives.drawCenteredText(
            batch, font, layout, centerText,
            topHudGeo.windCenterX, topBarY + topBarH * 0.5f,
            scale = windScale, color = GameUiPalette.ACCENT_PRIMARY,
        )

        // Top-right button labels (FF pairs icon + multiplier; AIM/MAP pairs icon + clear mode label; PAUSE is icon-only)
        val ffText = "${engine.fastForwardMultiplier}X"
        val ffScale = fontScaleFactor * UiTypography.HUD_TOP_BTN
        val ffColor = if (engine.fastForwardMultiplier > 1) GameUiPalette.BG_CANVAS else GameUiPalette.TEXT_PRIMARY
        drawCenteredTextWithIconOffset(batch, font, ffText, ffBtnRect, ffScale, ffColor, iconW = 16f, gap = 5f)

        val camText = if (inMapMode) "MAP" else "AIM"
        val camScale = fontScaleFactor * UiTypography.HUD_TOP_BTN
        val camTextColor = if (inMapMode) GameUiPalette.BG_CANVAS else GameUiPalette.TEXT_PRIMARY
        drawCenteredTextWithIconOffset(batch, font, camText, camBtnRect, camScale, camTextColor, iconW = 18f, gap = 6f)

        if (showModeBanner) {
            val bannerText = when {
                inMapMode -> "SWIPE: PAN SKY/MAP  |  TAP TO AIM"
                input.activeIntent == ActiveSwipeIntent.PINCH_ZOOM -> {
                    val zx10 = (battlefieldRenderer.zoomDisplayRatio(worldW, worldH) * 10f).roundToInt()
                    "PINCH ZOOM ${zx10 / 10}.${zx10 % 10}X  |  DRAG TO PAN"
                }
                input.isActivelyAiming -> "AIMING GUN  |  RELEASE & TAP FIRE"
                zoomedIn -> "DRAG RING: AIM  |  OUTSIDE: PAN"
                cameraModified -> "2-FINGER: PAN/ZOOM  |  TAP FIT"
                else -> ""
            }
            val bannerColor = when {
                inMapMode || input.activeIntent == ActiveSwipeIntent.PINCH_ZOOM -> GameUiPalette.ACCENT_PRIMARY
                input.isActivelyAiming -> GameUiPalette.ACCENT_WARN
                else -> GameUiPalette.TEXT_PRIMARY
            }
            if (bannerText.isNotEmpty()) {
                GameUiPrimitives.drawCenteredText(
                    batch, font, layout, bannerText,
                    modePillRect.centerX, modePillRect.centerY,
                    scale = fontScaleFactor * UiTypography.HUD_WIND_BAR,
                    color = bannerColor,
                )
            }
        }
        if (fitBtnVisible) {
            val fitScale = fontScaleFactor * UiTypography.HUD_TOP_BTN
            drawCenteredTextWithIconOffset(
                batch, font, "FIT", fitBtnRect, fitScale, GameUiPalette.ACCENT_PRIMARY, iconW = 18f, gap = 6f,
            )
        }

        // Bottom Command Rail labels
        if (tank != null) {
            val wSpec = OrdnanceCatalog.weapon(tank.selectedWeapon)
            val countStr = if (wSpec.infinite) "INF" else "x${tank.ammoOf(wSpec.id)}"
            val ammoCompact = input.ammoRect.w < 136f
            val iconSize = if (ammoCompact) 20f else 28f
            val iconPad = if (ammoCompact) 3f else 5f
            sprites.iconForWeapon(wSpec.id)?.let { ic ->
                batch.draw(ic, input.ammoRect.x + iconPad, input.ammoRect.y + (input.ammoRect.h - iconSize) * 0.5f, iconSize, iconSize)
            }
            GameUiPrimitives.drawLeftText(
                batch, font, layout, "${wSpec.shortName}\n$countStr",
                input.ammoRect.x + iconPad + iconSize + 3f, input.ammoRect.centerY,
                scale = fontScaleFactor * UiTypography.HUD_AMMO,
                color = if (input.weaponDrawerOpen) GameUiPalette.BG_CANVAS else GameUiPalette.TEXT_PRIMARY,
            )

            val telemetryText = railTelemetryText(tank.angleDeg, tank.power, tank.maxAllowedPower)
            val telemetryColor = when {
                !humanActive -> GameUiPalette.TEXT_SECONDARY
                input.isScrubbingPower || input.isActivelyAiming -> GameUiPalette.ACCENT_WARN
                else -> GameUiPalette.TEXT_PRIMARY
            }
            GameUiPrimitives.drawCenteredText(
                batch, font, layout, telemetryText,
                input.powerSliderRect.centerX, input.powerTelemetryY,
                scale = fontScaleFactor * UiTypography.HUD_WIND_BAR,
                color = telemetryColor,
            )
        }

        // Weapon Drawer text & icons
        if (input.weaponDrawerOpen && tank != null) {
            for ((wId, rect) in drawerItemRects) {
                val spec = OrdnanceCatalog.weapon(wId)
                val selected = tank.selectedWeapon == wId
                sprites.iconForWeapon(wId)?.let { ic ->
                    batch.draw(ic, rect.x + 6f, rect.y + 9f, 30f, 30f)
                }
                val cnt = if (spec.infinite) "INF" else "x${tank.ammoOf(wId)}"
                GameUiPrimitives.drawLeftText(
                    batch, font, layout, "${spec.shortName} ($cnt)",
                    rect.x + 40f, rect.centerY,
                    scale = fontScaleFactor * UiTypography.HUD_DRAWER_ITEM,
                    color = if (selected) GameUiPalette.BG_CANVAS else GameUiPalette.TEXT_PRIMARY,
                )
            }
        }
        batch.end()

        // Vector icons pass on top of top HUD and bottom command rail buttons
        GameUiPrimitives.enableAlphaBlend()
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        if (windAbs > 1) {
            val windArrowColor = if (windAbs >= 40) GameUiPalette.ACCENT_WARN else GameUiPalette.ACCENT_PRIMARY
            if (windVal > 1) {
                UiIcons.drawWindChevronIcon(
                    shapes, topHudGeo.windCenterX + windTextW * 0.5f + 13f, topBarY + topBarH * 0.5f,
                    pointRight = true, color = windArrowColor, scale = 0.92f,
                )
            } else {
                UiIcons.drawWindChevronIcon(
                    shapes, topHudGeo.windCenterX - windTextW * 0.5f - 13f, topBarY + topBarH * 0.5f,
                    pointRight = false, color = windArrowColor, scale = 0.92f,
                )
            }
        }
        val ffIconX = iconCenterXForLabelButton(font, ffText, ffBtnRect, ffScale, iconW = 16f, gap = 5f)
        UiIcons.drawFastForwardIcon(shapes, ffIconX, ffBtnRect.centerY, ffColor, scale = 0.85f)
        val camIconX = iconCenterXForLabelButton(font, camText, camBtnRect, camScale, iconW = 18f, gap = 6f)
        if (inMapMode) {
            UiIcons.drawMovePanIcon(shapes, camIconX, camBtnRect.centerY, GameUiPalette.BG_CANVAS, scale = 0.85f)
        } else {
            UiIcons.drawCrosshairIcon(
                shapes, camIconX, camBtnRect.centerY,
                color = GameUiPalette.ACCENT_WARN, bgCutout = GameUiPalette.SURFACE_ELEVATED, scale = 0.85f,
            )
        }
        if (fitBtnVisible) {
            val fitScale = fontScaleFactor * UiTypography.HUD_TOP_BTN
            val fitIconX = iconCenterXForLabelButton(font, "FIT", fitBtnRect, fitScale, iconW = 18f, gap = 6f)
            UiIcons.drawCameraOrFitIcon(
                shapes, fitIconX, fitBtnRect.centerY,
                color = GameUiPalette.ACCENT_PRIMARY, bgCutout = GameUiPalette.SURFACE_CARD, fitMode = true, scale = 0.80f,
            )
            UiIcons.drawZoomIcon(
                shapes,
                zoomOutBtnRect.centerX,
                zoomOutBtnRect.centerY,
                color = if (battlefieldRenderer.canZoomOut(worldW, worldH)) GameUiPalette.TEXT_PRIMARY else GameUiPalette.TEXT_SECONDARY,
                bgCutout = GameUiPalette.SURFACE_CARD,
                zoomIn = false,
                scale = 1.05f,
            )
            UiIcons.drawZoomIcon(
                shapes,
                zoomInBtnRect.centerX,
                zoomInBtnRect.centerY,
                color = if (battlefieldRenderer.canZoomIn(worldW, worldH)) GameUiPalette.TEXT_PRIMARY else GameUiPalette.TEXT_SECONDARY,
                bgCutout = GameUiPalette.SURFACE_CARD,
                zoomIn = true,
                scale = 1.05f,
            )
        }
        UiIcons.drawPauseIcon(shapes, pauseBtnRect.centerX, pauseBtnRect.centerY, GameUiPalette.TEXT_PRIMARY, scale = 0.95f)
        if (tank != null) {
            if (tank.gearOf(GearId.HEAT_GUIDANCE) > 0) {
                val guideColor = when {
                    tank.guidanceActive -> GameUiPalette.BG_CANVAS
                    humanActive -> GameUiPalette.TEXT_PRIMARY
                    else -> GameUiPalette.TEXT_SECONDARY
                }
                val guideBg = if (tank.guidanceActive) GameUiPalette.ACCENT_SUCCESS else GameUiPalette.SURFACE_ELEVATED
                UiIcons.drawHeatGuidanceIcon(
                    shapes,
                    input.guideRect.centerX,
                    input.guideRect.centerY,
                    color = guideColor,
                    bgCutout = guideBg,
                    scale = 1.05f,
                )
            }
            if (tank.gearOf(GearId.CONTACT_TRIGGER) > 0) {
                val fuseColor = when {
                    tank.contactFuseActive -> GameUiPalette.BG_CANVAS
                    humanActive -> GameUiPalette.TEXT_PRIMARY
                    else -> GameUiPalette.TEXT_SECONDARY
                }
                val fuseBg = if (tank.contactFuseActive) GameUiPalette.ACCENT_WARN else GameUiPalette.SURFACE_ELEVATED
                UiIcons.drawContactFuseIcon(
                    shapes,
                    input.fuseRect.centerX,
                    input.fuseRect.centerY,
                    color = fuseColor,
                    bgCutout = fuseBg,
                    scale = 1.05f,
                )
            }
            if (tank.gearOf(GearId.DRIVE_FUEL) > 0) {
                val arrowColor = if (humanActive) GameUiPalette.TEXT_PRIMARY else GameUiPalette.TEXT_SECONDARY
                UiIcons.drawLeftArrowIcon(shapes, input.driveLeftRect.centerX, input.driveLeftRect.centerY, arrowColor, scale = 0.95f)
                UiIcons.drawRightArrowIcon(shapes, input.driveRightRect.centerX, input.driveRightRect.centerY, arrowColor, scale = 0.95f)
            }
            val fireIconColor = if (humanActive) GameUiPalette.BG_CANVAS else GameUiPalette.TEXT_SECONDARY
            val fireBgCutout = if (humanActive) GameUiPalette.ACCENT_WARN else GameUiPalette.SURFACE_ELEVATED
            UiIcons.drawFireIcon(
                shapes,
                input.fireRect.centerX,
                input.fireRect.centerY,
                color = fireIconColor,
                bgCutout = fireBgCutout,
                scale = 1.60f,
            )
        }
        shapes.end()
    }

    private fun renderTitle(
        batch: SpriteBatch,
        shapes: ShapeRenderer,
        font: BitmapFont,
        worldW: Float,
        worldH: Float,
        save: SaveState,
    ) {
        // Cover-aspect scenic backdrop
        batch.begin()
        val bg = sprites.backdropForBiome(Biome.ALPINE)
        val sc = maxOf(worldW / bg.width, worldH / bg.height)
        batch.setColor(0.85f, 0.85f, 0.90f, 1f)
        batch.draw(bg, (worldW - bg.width * sc) * 0.5f, (worldH - bg.height * sc) * 0.5f, bg.width * sc, bg.height * sc)
        batch.setColor(1f, 1f, 1f, 1f)
        batch.end()

        cardRect.set(titleGeo.card)
        GameUiPrimitives.drawModalBackdropAndCard(shapes, 0f, 0f, worldW, worldH, cardRect, GameUiPalette.ACCENT_PRIMARY)

        val cx = cardRect.centerX
        playBlitzRect.set(titleGeo.playBlitz)
        campaignBtnRect.set(titleGeo.campaign)
        customBtnRect.set(titleGeo.custom)
        settingsBtnRect.set(titleGeo.settings)
        aboutBtnRect.set(titleGeo.about)

        shapes.begin(ShapeRenderer.ShapeType.Filled)
        GameUiPrimitives.drawButtonFilled(shapes, playBlitzRect, GameUiPalette.ACCENT_PRIMARY, GameUiPalette.TEXT_PRIMARY, 12f)
        GameUiPrimitives.drawButtonFilled(shapes, campaignBtnRect, GameUiPalette.ACCENT_WARN, GameUiPalette.BORDER_SUBTLE, 12f)
        GameUiPrimitives.drawButtonFilled(shapes, customBtnRect, GameUiPalette.SURFACE_ELEVATED, GameUiPalette.ACCENT_PRIMARY, 12f)
        GameUiPrimitives.drawButtonFilled(shapes, settingsBtnRect, GameUiPalette.SURFACE_ELEVATED, GameUiPalette.BORDER_SUBTLE, 10f)
        GameUiPrimitives.drawButtonFilled(shapes, aboutBtnRect, GameUiPalette.SURFACE_ELEVATED, GameUiPalette.BORDER_SUBTLE, 10f)
        shapes.end()

        batch.begin()
        GameUiPrimitives.drawCenteredText(
            batch, font, layout, "CRATER COMMAND",
            cx, titleGeo.heroY, scale = fontScaleFactor * UiTypography.HERO_TITLE, color = GameUiPalette.TEXT_PRIMARY,
        )
        GameUiPrimitives.drawCenteredText(
            batch, font, layout, "16-BIT DESTRUCTIBLE ARTILLERY WARFARE",
            cx, titleGeo.subtitleY, scale = fontScaleFactor * UiTypography.SUBTITLE, color = GameUiPalette.ACCENT_PRIMARY,
        )
        val totalStars = save.campaignStars.values.sum()
        val bestBlitz = save.highScoresByMode["BLITZ"] ?: 0
        GameUiPrimitives.drawCenteredText(
            batch, font, layout, "BLITZ BEST: $bestBlitz   |   CAMPAIGN STARS: $totalStars/45",
            cx, titleGeo.statsY, scale = fontScaleFactor * UiTypography.BODY, color = GameUiPalette.TEXT_SECONDARY,
        )

        GameUiPrimitives.drawCenteredText(
            batch, font, layout, "PLAY BLITZ (4-TANK SKIRMISH)",
            playBlitzRect.centerX, playBlitzRect.centerY,
            scale = fontScaleFactor * UiTypography.CTA_PRIMARY, color = GameUiPalette.BG_CANVAS,
        )
        GameUiPrimitives.drawCenteredText(
            batch, font, layout, "CAMPAIGN (15)",
            campaignBtnRect.centerX, campaignBtnRect.centerY,
            scale = fontScaleFactor * UiTypography.BUTTON_SECONDARY, color = GameUiPalette.BG_CANVAS,
        )
        GameUiPrimitives.drawCenteredText(
            batch, font, layout, "CUSTOM / PASS&PLAY",
            customBtnRect.centerX, customBtnRect.centerY,
            scale = fontScaleFactor * UiTypography.BUTTON_COMPACT, color = GameUiPalette.TEXT_PRIMARY,
        )
        drawCenteredTextWithIconOffset(
            batch, font, "SETTINGS", settingsBtnRect,
            fontScaleFactor * UiTypography.BUTTON_SECONDARY, GameUiPalette.TEXT_PRIMARY,
            iconW = 20f, gap = 8f,
        )
        drawCenteredTextWithIconOffset(
            batch, font, "ABOUT", aboutBtnRect,
            fontScaleFactor * UiTypography.BUTTON_SECONDARY, GameUiPalette.TEXT_PRIMARY,
            iconW = 20f, gap = 8f,
        )
        GameUiPrimitives.drawCenteredText(
            batch, font, layout, "100% OFFLINE  -  PASS & PLAY + 8 AI COMMANDERS",
            cx, titleGeo.footerY, scale = fontScaleFactor * UiTypography.BODY, color = GameUiPalette.TEXT_SECONDARY,
        )
        batch.end()

        GameUiPrimitives.enableAlphaBlend()
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        val setIx = iconCenterXForLabelButton(font, "SETTINGS", settingsBtnRect, fontScaleFactor * UiTypography.BUTTON_SECONDARY, iconW = 20f, gap = 8f)
        UiIcons.drawSettingsGearIcon(shapes, setIx, settingsBtnRect.centerY, GameUiPalette.TEXT_PRIMARY, GameUiPalette.SURFACE_ELEVATED, scale = 0.80f)
        val abtIx = iconCenterXForLabelButton(font, "ABOUT", aboutBtnRect, fontScaleFactor * UiTypography.BUTTON_SECONDARY, iconW = 20f, gap = 8f)
        UiIcons.drawInfoIcon(shapes, abtIx, aboutBtnRect.centerY, GameUiPalette.TEXT_PRIMARY, GameUiPalette.SURFACE_ELEVATED, scale = 0.80f)
        shapes.end()
    }

    private fun renderCampaign(
        batch: SpriteBatch,
        shapes: ShapeRenderer,
        font: BitmapFont,
        worldW: Float,
        worldH: Float,
        save: SaveState,
    ) {
        cardRect.set(campaignGeo.card)
        GameUiPrimitives.drawModalBackdropAndCard(shapes, 0f, 0f, worldW, worldH, cardRect, GameUiPalette.ACCENT_WARN)

        modalSecondaryRect.set(campaignGeo.back)

        shapes.begin(ShapeRenderer.ShapeType.Filled)
        for (i in 0 until 15) {
            stageRects[i].set(campaignGeo.stages[i])
            val stars = save.campaignStars[i + 1] ?: 0
            val unlocked = (i + 1) <= save.maxUnlockedStage
            val fill = when {
                stars > 0 -> GameUiPalette.SURFACE_ELEVATED
                unlocked -> scratchColor.set(0.118f, 0.161f, 0.231f, 1f)
                else -> GameUiPalette.SURFACE_CARD
            }
            val border = if (unlocked) GameUiPalette.ACCENT_WARN else GameUiPalette.BORDER_SUBTLE
            GameUiPrimitives.drawButtonFilled(shapes, stageRects[i], fill, border, 10f)
        }
        GameUiPrimitives.drawButtonFilled(shapes, modalSecondaryRect, GameUiPalette.SURFACE_ELEVATED, GameUiPalette.BORDER_SUBTLE, 10f)
        shapes.end()

        batch.begin()
        GameUiPrimitives.drawLeftText(
            batch, font, layout, "IRON RIDGE CAMPAIGN (15 STAGES)",
            campaignGeo.titleX, campaignGeo.titleY,
            scale = fontScaleFactor * UiTypography.TITLE_WIDE, color = GameUiPalette.ACCENT_WARN,
        )
        for (i in 0 until 15) {
            val st = CampaignCatalog.stages[i]
            val unlocked = CampaignCatalog.isStageUnlocked(st.stageNumber, save.maxUnlockedStage)
            val r = stageRects[i]
            GameUiPrimitives.drawCenteredText(
                batch, font, layout, "${st.stageNumber}. ${st.biome.label.split(' ')[0].uppercase()}",
                r.centerX, r.centerY + 14f,
                scale = fontScaleFactor * UiTypography.SUBTITLE,
                color = if (unlocked) GameUiPalette.TEXT_PRIMARY else GameUiPalette.TEXT_SECONDARY,
            )
        }
        drawCenteredTextWithIconOffset(
            batch, font, "BACK", modalSecondaryRect,
            fontScaleFactor * UiTypography.BUTTON_SECONDARY, GameUiPalette.TEXT_PRIMARY,
            iconW = 18f, gap = 8f,
        )
        batch.end()

        // Drawn campaign stars (filled warn for earned, hollow subtle for unearned), locked padlocks + BACK arrow
        GameUiPrimitives.enableAlphaBlend()
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        for (i in 0 until 15) {
            val stars = save.campaignStars[i + 1] ?: 0
            val unlocked = CampaignCatalog.isStageUnlocked(i + 1, save.maxUnlockedStage)
            val r = stageRects[i]
            if (!unlocked) {
                UiIcons.drawPadlockIcon(
                    shapes,
                    r.centerX,
                    r.centerY - 14f,
                    color = GameUiPalette.TEXT_SECONDARY,
                    bgCutout = GameUiPalette.SURFACE_CARD,
                    scale = 0.86f,
                )
                continue
            }
            val tileBg = if (stars > 0) {
                GameUiPalette.SURFACE_ELEVATED
            } else {
                scratchColor.set(0.118f, 0.161f, 0.231f, 1f)
            }
            val starY = r.centerY - 14f
            for (s in 0 until 3) {
                val sx = r.centerX + (s - 1) * 26f
                if (s < stars) {
                    UiIcons.drawStarIcon(shapes, sx, starY, GameUiPalette.ACCENT_WARN, bgCutout = null, scale = 0.88f)
                } else {
                    UiIcons.drawStarIcon(shapes, sx, starY, GameUiPalette.BORDER_SUBTLE, bgCutout = tileBg, scale = 0.84f)
                }
            }
        }
        val backIx = iconCenterXForLabelButton(font, "BACK", modalSecondaryRect, fontScaleFactor * UiTypography.BUTTON_SECONDARY, iconW = 18f, gap = 8f)
        UiIcons.drawBackArrowIcon(shapes, backIx, modalSecondaryRect.centerY, GameUiPalette.TEXT_PRIMARY, scale = 0.80f)
        shapes.end()
    }

    private fun renderMatchSetup(
        batch: SpriteBatch,
        shapes: ShapeRenderer,
        font: BitmapFont,
        worldW: Float,
        worldH: Float,
    ) {
        cardRect.set(setupGeo.card)
        GameUiPrimitives.drawModalBackdropAndCard(shapes, 0f, 0f, worldW, worldH, cardRect, GameUiPalette.ACCENT_PRIMARY)

        for (i in 0 until 5) {
            presetRects[i].set(setupGeo.presets[i])
        }
        minusPlayerRect.set(setupGeo.minusPlayer)
        plusPlayerRect.set(setupGeo.plusPlayer)
        for (i in 0 until 6) {
            slotRects[i].set(setupGeo.slots[i])
        }

        turnModeRect.set(setupGeo.turnMode)
        biomeRect.set(setupGeo.biome)
        wallRect.set(setupGeo.wallMode)
        dirtToggleRect.set(setupGeo.dirtToggle)
        weatherToggleRect.set(setupGeo.weatherToggle)
        marketToggleRect.set(setupGeo.marketToggle)

        modalSecondaryRect.set(setupGeo.back)
        modalPrimaryRect.set(setupGeo.startBattle)

        shapes.begin(ShapeRenderer.ShapeType.Filled)
        for (i in 0 until 5) {
            val active = CampaignCatalog.quickPresets[i].id == setupConfig.presetId
            GameUiPrimitives.drawButtonFilled(
                shapes, presetRects[i],
                if (active) GameUiPalette.ACCENT_PRIMARY else GameUiPalette.SURFACE_ELEVATED,
                GameUiPalette.BORDER_SUBTLE, 8f,
            )
        }
        GameUiPrimitives.drawButtonFilled(shapes, minusPlayerRect, GameUiPalette.SURFACE_ELEVATED, GameUiPalette.BORDER_SUBTLE, 8f)
        GameUiPrimitives.drawButtonFilled(shapes, plusPlayerRect, GameUiPalette.SURFACE_ELEVATED, GameUiPalette.BORDER_SUBTLE, 8f)

        for (i in setupConfig.players.indices) {
            GameUiPrimitives.drawButtonFilled(shapes, slotRects[i], GameUiPalette.SURFACE_ELEVATED, GameUiPalette.BORDER_SUBTLE, 8f)
            rgbToColor(setupConfig.players[i].colorRgb, 1f, scratchColor)
            GameUiPrimitives.drawRoundedRectFilled(shapes, slotRects[i].x + 8f, slotRects[i].y + 10f, 10f, slotRects[i].h - 20f, 4f, scratchColor)
        }

        GameUiPrimitives.drawButtonFilled(shapes, turnModeRect, GameUiPalette.SURFACE_ELEVATED, GameUiPalette.BORDER_SUBTLE, 8f)
        GameUiPrimitives.drawButtonFilled(shapes, biomeRect, GameUiPalette.SURFACE_ELEVATED, GameUiPalette.BORDER_SUBTLE, 8f)
        GameUiPrimitives.drawButtonFilled(shapes, wallRect, GameUiPalette.SURFACE_ELEVATED, GameUiPalette.BORDER_SUBTLE, 8f)
        GameUiPrimitives.drawButtonFilled(
            shapes, dirtToggleRect,
            if (setupConfig.fallingDirtEnabled) GameUiPalette.ACCENT_SUCCESS else GameUiPalette.SURFACE_ELEVATED,
            GameUiPalette.BORDER_SUBTLE, 8f,
        )
        GameUiPrimitives.drawButtonFilled(
            shapes, weatherToggleRect,
            if (setupConfig.weatherFrontsEnabled) GameUiPalette.ACCENT_SUCCESS else GameUiPalette.SURFACE_ELEVATED,
            GameUiPalette.BORDER_SUBTLE, 8f,
        )
        GameUiPrimitives.drawButtonFilled(
            shapes, marketToggleRect,
            if (setupConfig.freeMarketEnabled) GameUiPalette.ACCENT_WARN else GameUiPalette.SURFACE_ELEVATED,
            GameUiPalette.BORDER_SUBTLE, 8f,
        )

        GameUiPrimitives.drawButtonFilled(shapes, modalSecondaryRect, GameUiPalette.SURFACE_ELEVATED, GameUiPalette.BORDER_SUBTLE, 10f)
        GameUiPrimitives.drawButtonFilled(shapes, modalPrimaryRect, GameUiPalette.ACCENT_PRIMARY, GameUiPalette.TEXT_PRIMARY, 10f)
        shapes.end()

        batch.begin()
        GameUiPrimitives.drawLeftText(
            batch, font, layout, "MATCH SETUP & PASS-AND-PLAY",
            setupGeo.titleX, setupGeo.titleY,
            scale = fontScaleFactor * UiTypography.TITLE_WIDE, color = GameUiPalette.TEXT_PRIMARY,
        )
        val presetLabels = arrayOf("1v1 Duel", "4-Tank Blitz", "Pinball Valley", "Earthshaker", "Pass & Play")
        for (i in 0 until 5) {
            val pr = CampaignCatalog.quickPresets[i]
            val active = pr.id == setupConfig.presetId
            GameUiPrimitives.drawCenteredText(
                batch, font, layout, presetLabels[i],
                presetRects[i].centerX, presetRects[i].centerY,
                scale = fontScaleFactor * UiTypography.BUTTON_COMPACT, color = if (active) GameUiPalette.BG_CANVAS else GameUiPalette.TEXT_PRIMARY,
            )
        }
        GameUiPrimitives.drawCenteredText(batch, font, layout, "${setupConfig.players.size} TANKS", setupGeo.countCenterX, minusPlayerRect.centerY, fontScaleFactor * UiTypography.ROW_VALUE)

        for (i in setupConfig.players.indices) {
            val slot = setupConfig.players[i]
            val role = if (slot.isHuman) "HUMAN" else "AI: ${slot.aiPersonality.label.uppercase()}"
            val r = slotRects[i]
            GameUiPrimitives.drawLeftText(
                batch, font, layout, slot.name,
                r.x + 24f, r.y + r.h * 0.67f,
                scale = fontScaleFactor * UiTypography.SUBTITLE, color = GameUiPalette.TEXT_PRIMARY,
            )
            GameUiPrimitives.drawLeftText(
                batch, font, layout, role,
                r.x + 24f, r.y + r.h * 0.30f,
                scale = fontScaleFactor * UiTypography.BODY,
                color = if (slot.isHuman) GameUiPalette.ACCENT_PRIMARY else GameUiPalette.TEXT_SECONDARY,
            )
        }

        GameUiPrimitives.drawCenteredText(batch, font, layout, "TURN MODE: ${setupConfig.turnMode.label.uppercase()}", turnModeRect.centerX, turnModeRect.centerY, fontScaleFactor * UiTypography.BUTTON_COMPACT)
        GameUiPrimitives.drawCenteredText(batch, font, layout, "BIOME: ${setupConfig.biome.label.uppercase()}", biomeRect.centerX, biomeRect.centerY, fontScaleFactor * UiTypography.BUTTON_COMPACT)
        GameUiPrimitives.drawCenteredText(batch, font, layout, "WALLS: ${setupConfig.wallMode.label.uppercase()}", wallRect.centerX, wallRect.centerY, fontScaleFactor * UiTypography.BUTTON_COMPACT)

        val toggleScale = fontScaleFactor * UiTypography.BUTTON_COMPACT
        val dirtText = "DIRT:${if (setupConfig.fallingDirtEnabled) "ON" else "OFF"}"
        val weatherText = "WX:${if (setupConfig.weatherFrontsEnabled) "ON" else "OFF"}"
        val marketText = "MKT:${if (setupConfig.freeMarketEnabled) "ON" else "OFF"}"
        val dirtFg = if (setupConfig.fallingDirtEnabled) GameUiPalette.BG_CANVAS else GameUiPalette.TEXT_PRIMARY
        val weatherFg = if (setupConfig.weatherFrontsEnabled) GameUiPalette.BG_CANVAS else GameUiPalette.TEXT_PRIMARY
        val marketFg = if (setupConfig.freeMarketEnabled) GameUiPalette.BG_CANVAS else GameUiPalette.TEXT_PRIMARY
        drawCenteredTextWithIconOffset(batch, font, dirtText, dirtToggleRect, toggleScale, dirtFg, iconW = 16f, gap = 5f)
        drawCenteredTextWithIconOffset(batch, font, weatherText, weatherToggleRect, toggleScale, weatherFg, iconW = 16f, gap = 5f)
        drawCenteredTextWithIconOffset(batch, font, marketText, marketToggleRect, toggleScale, marketFg, iconW = 16f, gap = 5f)

        drawCenteredTextWithIconOffset(
            batch, font, "BACK", modalSecondaryRect,
            fontScaleFactor * UiTypography.BUTTON_SECONDARY, GameUiPalette.TEXT_PRIMARY,
            iconW = 18f, gap = 8f,
        )
        GameUiPrimitives.drawCenteredText(batch, font, layout, "START BATTLE", modalPrimaryRect.centerX, modalPrimaryRect.centerY, fontScaleFactor * UiTypography.CTA_PRIMARY, GameUiPalette.BG_CANVAS)
        batch.end()

        GameUiPrimitives.enableAlphaBlend()
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        UiIcons.drawMinusIcon(
            shapes,
            minusPlayerRect.centerX,
            minusPlayerRect.centerY,
            if (setupConfig.players.size > 2) GameUiPalette.TEXT_PRIMARY else GameUiPalette.TEXT_SECONDARY,
            scale = 1.0f,
        )
        UiIcons.drawPlusIcon(
            shapes,
            plusPlayerRect.centerX,
            plusPlayerRect.centerY,
            if (setupConfig.players.size < 6) GameUiPalette.TEXT_PRIMARY else GameUiPalette.TEXT_SECONDARY,
            scale = 1.0f,
        )
        val dirtBg = if (setupConfig.fallingDirtEnabled) GameUiPalette.ACCENT_SUCCESS else GameUiPalette.SURFACE_ELEVATED
        val marketBg = if (setupConfig.freeMarketEnabled) GameUiPalette.ACCENT_WARN else GameUiPalette.SURFACE_ELEVATED
        val dirtIx = iconCenterXForLabelButton(font, dirtText, dirtToggleRect, toggleScale, iconW = 16f, gap = 5f)
        UiIcons.drawTerrainMoundIcon(shapes, dirtIx, dirtToggleRect.centerY, dirtFg, dirtBg, scale = 0.72f)
        val weatherIx = iconCenterXForLabelButton(font, weatherText, weatherToggleRect, toggleScale, iconW = 16f, gap = 5f)
        UiIcons.drawWeatherCloudIcon(shapes, weatherIx, weatherToggleRect.centerY, weatherFg, scale = 0.72f)
        val marketIx = iconCenterXForLabelButton(font, marketText, marketToggleRect, toggleScale, iconW = 16f, gap = 5f)
        UiIcons.drawMarketCoinIcon(shapes, marketIx, marketToggleRect.centerY, marketFg, marketBg, scale = 0.72f)

        val backIx = iconCenterXForLabelButton(font, "BACK", modalSecondaryRect, fontScaleFactor * UiTypography.BUTTON_SECONDARY, iconW = 18f, gap = 8f)
        UiIcons.drawBackArrowIcon(shapes, backIx, modalSecondaryRect.centerY, GameUiPalette.TEXT_PRIMARY, scale = 0.80f)
        shapes.end()
    }

    private fun renderPassCurtain(
        batch: SpriteBatch,
        shapes: ShapeRenderer,
        font: BitmapFont,
        worldW: Float,
        worldH: Float,
        engine: CraterEngine,
    ) {
        val tank = engine.activeTank()
        cardRect.set(passGeo.card)
        GameUiPrimitives.enableAlphaBlend()
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = GameUiPalette.BG_CANVAS
        shapes.rect(0f, 0f, worldW, worldH)
        GameUiPrimitives.drawBorderedCard(shapes, cardRect.x, cardRect.y, cardRect.w, cardRect.h, 16f, GameUiPalette.SURFACE_CARD, GameUiPalette.ACCENT_PRIMARY)
        modalPrimaryRect.set(passGeo.ready)
        GameUiPrimitives.drawButtonFilled(shapes, modalPrimaryRect, GameUiPalette.ACCENT_PRIMARY, GameUiPalette.TEXT_PRIMARY, 12f)
        shapes.end()

        batch.begin()
        val cx = cardRect.centerX
        GameUiPrimitives.drawCenteredText(batch, font, layout, "PASS DEVICE TO", cx, passGeo.headerY, fontScaleFactor * UiTypography.SUBTITLE, GameUiPalette.TEXT_SECONDARY)
        GameUiPrimitives.drawCenteredText(batch, font, layout, tank?.name ?: "PLAYER", cx, passGeo.playerY, fontScaleFactor * UiTypography.TITLE_PASS_PLAYER, GameUiPalette.ACCENT_WARN)
        GameUiPrimitives.drawCenteredText(batch, font, layout, "AIM, AMMO & POWER ARE HIDDEN", cx, passGeo.subtitleY, fontScaleFactor * UiTypography.SUBTITLE, GameUiPalette.TEXT_PRIMARY)
        GameUiPrimitives.drawCenteredText(batch, font, layout, "TAP READY TO REVEAL", modalPrimaryRect.centerX, modalPrimaryRect.centerY, fontScaleFactor * UiTypography.CTA_PRIMARY_WIDE, GameUiPalette.BG_CANVAS)
        batch.end()
    }

    private fun renderPauseModal(batch: SpriteBatch, shapes: ShapeRenderer, font: BitmapFont, worldW: Float, worldH: Float) {
        cardRect.set(pauseGeo.card)
        GameUiPrimitives.drawModalBackdropAndCard(shapes, 0f, 0f, worldW, worldH, cardRect, GameUiPalette.ACCENT_PRIMARY)

        modalPrimaryRect.set(pauseGeo.resume)
        modalSecondaryRect.set(pauseGeo.settings)
        modalTertiaryRect.set(pauseGeo.restart)
        modalQuaternaryRect.set(pauseGeo.mainMenu)

        shapes.begin(ShapeRenderer.ShapeType.Filled)
        GameUiPrimitives.drawButtonFilled(shapes, modalPrimaryRect, GameUiPalette.ACCENT_PRIMARY, GameUiPalette.TEXT_PRIMARY, 10f)
        GameUiPrimitives.drawButtonFilled(shapes, modalSecondaryRect, GameUiPalette.SURFACE_ELEVATED, GameUiPalette.BORDER_SUBTLE, 10f)
        GameUiPrimitives.drawButtonFilled(shapes, modalTertiaryRect, GameUiPalette.SURFACE_ELEVATED, GameUiPalette.BORDER_SUBTLE, 10f)
        GameUiPrimitives.drawButtonFilled(shapes, modalQuaternaryRect, GameUiPalette.SURFACE_ELEVATED, GameUiPalette.ACCENT_DANGER, 10f)
        shapes.end()

        batch.begin()
        val cx = cardRect.centerX
        GameUiPrimitives.drawCenteredText(batch, font, layout, "PAUSED", cx, pauseGeo.titleY, fontScaleFactor * UiTypography.TITLE_PAUSE)
        GameUiPrimitives.drawCenteredText(batch, font, layout, "RESUME", cx, modalPrimaryRect.centerY, fontScaleFactor * UiTypography.CTA_PRIMARY, GameUiPalette.BG_CANVAS)
        drawCenteredTextWithIconOffset(batch, font, "SETTINGS", modalSecondaryRect, fontScaleFactor * UiTypography.BUTTON_SECONDARY, GameUiPalette.TEXT_PRIMARY, iconW = 20f, gap = 8f)
        drawCenteredTextWithIconOffset(batch, font, "RESTART MATCH", modalTertiaryRect, fontScaleFactor * UiTypography.BUTTON_SECONDARY, GameUiPalette.TEXT_PRIMARY, iconW = 20f, gap = 8f)
        drawCenteredTextWithIconOffset(batch, font, "MAIN MENU", modalQuaternaryRect, fontScaleFactor * UiTypography.BUTTON_SECONDARY, GameUiPalette.ACCENT_DANGER, iconW = 20f, gap = 8f)
        batch.end()

        GameUiPrimitives.enableAlphaBlend()
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        val setIx = iconCenterXForLabelButton(font, "SETTINGS", modalSecondaryRect, fontScaleFactor * UiTypography.BUTTON_SECONDARY, iconW = 20f, gap = 8f)
        UiIcons.drawSettingsGearIcon(shapes, setIx, modalSecondaryRect.centerY, GameUiPalette.TEXT_PRIMARY, GameUiPalette.SURFACE_ELEVATED, scale = 0.80f)
        val resIx = iconCenterXForLabelButton(font, "RESTART MATCH", modalTertiaryRect, fontScaleFactor * UiTypography.BUTTON_SECONDARY, iconW = 20f, gap = 8f)
        UiIcons.drawRestartIcon(shapes, resIx, modalTertiaryRect.centerY, GameUiPalette.TEXT_PRIMARY, scale = 0.82f)
        val homeIx = iconCenterXForLabelButton(font, "MAIN MENU", modalQuaternaryRect, fontScaleFactor * UiTypography.BUTTON_SECONDARY, iconW = 20f, gap = 8f)
        UiIcons.drawHomeIcon(shapes, homeIx, modalQuaternaryRect.centerY, GameUiPalette.ACCENT_DANGER, GameUiPalette.SURFACE_ELEVATED, scale = 0.78f)
        shapes.end()
    }

    private fun renderRoundSummary(
        batch: SpriteBatch,
        shapes: ShapeRenderer,
        font: BitmapFont,
        worldW: Float,
        worldH: Float,
        engine: CraterEngine,
    ) {
        cardRect.set(roundGeo.card)
        GameUiPrimitives.drawModalBackdropAndCard(shapes, 0f, 0f, worldW, worldH, cardRect, GameUiPalette.ACCENT_SUCCESS)
        modalPrimaryRect.set(roundGeo.openArmory)
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        GameUiPrimitives.drawButtonFilled(shapes, modalPrimaryRect, GameUiPalette.ACCENT_PRIMARY, GameUiPalette.TEXT_PRIMARY, 12f)
        shapes.end()

        batch.begin()
        val cx = cardRect.centerX
        val winner = engine.tanks.getOrNull(engine.roundWinnerIndex)
        GameUiPrimitives.drawCenteredText(batch, font, layout, "ROUND ${engine.currentRound} COMPLETE", cx, roundGeo.titleY, fontScaleFactor * UiTypography.TITLE_SUMMARY, GameUiPalette.ACCENT_SUCCESS)
        GameUiPrimitives.drawCenteredText(batch, font, layout, "WINNER: ${winner?.name ?: "DRAW"}  (+5% INTEREST PAID)", cx, roundGeo.subtitleY, fontScaleFactor * UiTypography.SUBTITLE, GameUiPalette.TEXT_SECONDARY)

        engine.tanks.sortedByDescending { it.score }.forEachIndexed { idx, t ->
            val ry = roundGeo.rowsStartY - idx * roundGeo.rowStep
            rgbToColor(t.colorRgb, 1f, scratchColor)
            val line = "${t.name.take(10)}   K:${t.kills}  DMG:${t.damageDealt}  ${formatCurrency(t.cash)}  PTS:${t.score}"
            GameUiPrimitives.drawLeftText(batch, font, layout, line, roundGeo.rowX, ry, fontScaleFactor * UiTypography.BODY, scratchColor)
        }
        GameUiPrimitives.drawCenteredText(batch, font, layout, "OPEN ARMORY SHOP", modalPrimaryRect.centerX, modalPrimaryRect.centerY, fontScaleFactor * UiTypography.CTA_PRIMARY, GameUiPalette.BG_CANVAS)
        batch.end()
    }

    private fun renderArmoryShop(
        batch: SpriteBatch,
        shapes: ShapeRenderer,
        font: BitmapFont,
        worldW: Float,
        worldH: Float,
        engine: CraterEngine,
    ) {
        val tank = engine.activeShopTank() ?: return
        cardRect.set(shopGeo.card)
        GameUiPrimitives.drawModalBackdropAndCard(shapes, 0f, 0f, worldW, worldH, cardRect, GameUiPalette.ACCENT_WARN)

        val tabs = ShopTab.entries
        for (i in tabs.indices) {
            shopTabRects[i].set(shopGeo.tabs[i])
        }
        for (i in shopGeo.items.indices) {
            shopItemRects[i].set(shopGeo.items[i])
        }
        shopAutoEquipRect.set(shopGeo.autoEquip)
        shopReadyRect.set(shopGeo.ready)

        val itemCount = if (selectedShopTab == ShopTab.DEFENSE_GEAR) {
            OrdnanceCatalog.gear.size.coerceAtMost(shopItemRects.size)
        } else {
            OrdnanceCatalog.weaponsInTab(selectedShopTab).size.coerceAtMost(shopItemRects.size)
        }

        shapes.begin(ShapeRenderer.ShapeType.Filled)
        for (i in tabs.indices) {
            val active = tabs[i] == selectedShopTab
            GameUiPrimitives.drawButtonFilled(
                shapes, shopTabRects[i],
                if (active) GameUiPalette.ACCENT_PRIMARY else GameUiPalette.SURFACE_ELEVATED,
                GameUiPalette.BORDER_SUBTLE, 8f,
            )
        }
        for (i in 0 until itemCount) {
            GameUiPrimitives.drawButtonFilled(shapes, shopItemRects[i], GameUiPalette.SURFACE_ELEVATED, GameUiPalette.BORDER_SUBTLE, 10f)
        }
        val sb = shopGeo.sidebar
        GameUiPrimitives.drawBorderedCard(shapes, sb.x, sb.y, sb.w, sb.h, 12f, GameUiPalette.SURFACE_ELEVATED, GameUiPalette.BORDER_SUBTLE)
        GameUiPrimitives.drawButtonFilled(shapes, shopAutoEquipRect, GameUiPalette.ACCENT_WARN, GameUiPalette.TEXT_PRIMARY, 10f)
        GameUiPrimitives.drawButtonFilled(shapes, shopReadyRect, GameUiPalette.ACCENT_SUCCESS, GameUiPalette.TEXT_PRIMARY, 10f)
        shapes.end()

        batch.begin()
        val marketFlag = if (engine.config.freeMarketEnabled) " | FREE MARKET" else ""
        GameUiPrimitives.drawLeftText(
            batch, font, layout, "ARMORY: ${tank.name}  -  CASH: ${formatCurrency(tank.cash)}$marketFlag",
            shopGeo.titleX, shopGeo.titleY,
            scale = fontScaleFactor * UiTypography.TITLE_SHOP, color = GameUiPalette.ACCENT_WARN,
        )

        for (i in tabs.indices) {
            val active = tabs[i] == selectedShopTab
            val r = shopTabRects[i]
            GameUiPrimitives.drawCenteredText(
                batch, font, layout, tabs[i].label,
                r.centerX, r.y + r.h * 0.28f,
                scale = fontScaleFactor * UiTypography.SHOP_TAB, color = if (active) GameUiPalette.BG_CANVAS else GameUiPalette.TEXT_PRIMARY,
            )
        }

        if (selectedShopTab == ShopTab.DEFENSE_GEAR) {
            val list = OrdnanceCatalog.gear
            for (i in list.indices) {
                if (i >= shopItemRects.size) break
                val g = list[i]
                val rect = shopItemRects[i]
                val price = engine.economy.priceOf(g.id, engine.config.freeMarketEnabled)
                val owned = tank.gearOf(g.id)
                sprites.iconForGear(g.id)?.let { ic ->
                    batch.draw(ic, rect.x + 8f, rect.y + (rect.h - 38f) * 0.5f, 38f, 38f)
                }
                val canAfford = tank.cash >= price
                GameUiPrimitives.drawLeftText(
                    batch, font, layout, "${g.name} (x$owned)",
                    rect.x + 54f, rect.y + shopGeo.itemTitleOffsetY, fontScaleFactor * UiTypography.SHOP_ITEM_TITLE, GameUiPalette.TEXT_PRIMARY,
                )
                GameUiPrimitives.drawLeftText(
                    batch, font, layout, "${formatCurrency(price)} / +${g.packCount} - ${UiTypography.compactShopGearSummary(g.id)}",
                    rect.x + 54f, rect.y + shopGeo.itemSubtitleOffsetY, fontScaleFactor * UiTypography.SHOP_ITEM_SUBTITLE,
                    if (canAfford) GameUiPalette.ACCENT_SUCCESS else GameUiPalette.ACCENT_DANGER,
                )
            }
        } else {
            val list = OrdnanceCatalog.weaponsInTab(selectedShopTab)
            for (i in list.indices) {
                if (i >= shopItemRects.size) break
                val w = list[i]
                val rect = shopItemRects[i]
                val price = engine.economy.priceOf(w.id, engine.config.freeMarketEnabled)
                val ownedStr = if (w.infinite) "INF" else "x${tank.ammoOf(w.id)}"
                sprites.iconForWeapon(w.id)?.let { ic ->
                    batch.draw(ic, rect.x + 8f, rect.y + (rect.h - 38f) * 0.5f, 38f, 38f)
                }
                val canAfford = tank.cash >= price
                GameUiPrimitives.drawLeftText(
                    batch, font, layout, "${w.name} ($ownedStr)",
                    rect.x + 54f, rect.y + shopGeo.itemTitleOffsetY, fontScaleFactor * UiTypography.SHOP_ITEM_TITLE, GameUiPalette.TEXT_PRIMARY,
                )
                val priceLabel = if (w.infinite) "FREE UNLIMITED" else "${formatCurrency(price)} / +${w.packCount}  DMG:${w.maxDamage}"
                GameUiPrimitives.drawLeftText(
                    batch, font, layout, priceLabel,
                    rect.x + 54f, rect.y + shopGeo.itemSubtitleOffsetY, fontScaleFactor * UiTypography.SHOP_ITEM_SUBTITLE,
                    if (canAfford) GameUiPalette.ACCENT_PRIMARY else GameUiPalette.ACCENT_DANGER,
                )
            }
        }

        // Right loadout summary
        GameUiPrimitives.drawCenteredText(batch, font, layout, "LOADOUT SUMMARY", sb.centerX, shopGeo.loadoutHeaderY, fontScaleFactor * UiTypography.SUBTITLE, GameUiPalette.ACCENT_PRIMARY)
        val chuteN = tank.gearOf(GearId.CHUTE_PACK)
        val fuelN = tank.gearOf(GearId.DRIVE_FUEL)
        val mirvN = tank.ammoOf(WeaponId.SPLIT_MIRV)
        val heavyN = tank.ammoOf(WeaponId.HEAVY_SHELL)
        val nukeN = tank.ammoOf(WeaponId.TACTICAL_WARHEAD) + tank.ammoOf(WeaponId.MEGATON_CORE)
        val shieldN = tank.gearOf(GearId.BARRIER_DOME) + tank.gearOf(GearId.MIRROR_DOME) + tank.gearOf(GearId.AEGIS_CORE) + tank.gearOf(GearId.BASTION_DOME)
        val summary = "HEAVY SHELLS: $heavyN\nMIRV: $mirvN | NUKES: $nukeN\nSHIELDS: $shieldN | CHUTES: $chuteN\nFUEL: $fuelN | NEXT: R${engine.currentRound + 1}"
        GameUiPrimitives.drawLeftText(batch, font, layout, summary, shopGeo.loadoutBodyX, shopGeo.loadoutBodyY, fontScaleFactor * UiTypography.SHOP_LOADOUT_BODY, GameUiPalette.TEXT_PRIMARY)

        drawCenteredTextWithIconOffset(
            batch, font, "AUTO-EQUIP", shopAutoEquipRect,
            fontScaleFactor * UiTypography.BUTTON_SECONDARY, GameUiPalette.BG_CANVAS,
            iconW = 20f, gap = 8f,
        )
        GameUiPrimitives.drawCenteredText(batch, font, layout, "READY", shopReadyRect.centerX, shopReadyRect.centerY, fontScaleFactor * UiTypography.CTA_PRIMARY, GameUiPalette.BG_CANVAS)
        batch.end()

        // Category tab icons (stacked cleanly above labels) + AUTO-EQUIP bolt icon
        GameUiPrimitives.enableAlphaBlend()
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        for (i in tabs.indices) {
            val tab = tabs[i]
            val active = tab == selectedShopTab
            val r = shopTabRects[i]
            val fg = if (active) GameUiPalette.BG_CANVAS else GameUiPalette.TEXT_PRIMARY
            val bg = if (active) GameUiPalette.ACCENT_PRIMARY else GameUiPalette.SURFACE_ELEVATED
            val iconY = r.y + r.h * 0.71f
            val iconScale = if (r.h >= 52f) 0.74f else 0.68f
            when (tab) {
                ShopTab.ARTILLERY -> UiIcons.drawShellIcon(shapes, r.centerX, iconY, fg, bg, scale = iconScale)
                ShopTab.CLUSTER_ROLL -> UiIcons.drawClusterIcon(shapes, r.centerX, iconY, fg, scale = iconScale)
                ShopTab.EARTH_ENG -> UiIcons.drawTerrainMoundIcon(shapes, r.centerX, iconY, fg, bg, scale = iconScale)
                ShopTab.ENERGY_RECON -> UiIcons.drawFlameIcon(shapes, r.centerX, iconY, fg, bg, scale = iconScale)
                ShopTab.DEFENSE_GEAR -> UiIcons.drawShieldIcon(shapes, r.centerX, iconY, fg, bg, scale = iconScale)
            }
        }
        val autoIx = iconCenterXForLabelButton(
            font, "AUTO-EQUIP", shopAutoEquipRect,
            fontScaleFactor * UiTypography.BUTTON_SECONDARY, iconW = 20f, gap = 8f,
        )
        UiIcons.drawAutoEquipBoltIcon(shapes, autoIx, shopAutoEquipRect.centerY, GameUiPalette.BG_CANVAS, scale = 0.85f)
        shapes.end()
    }

    private fun renderMatchOver(
        batch: SpriteBatch,
        shapes: ShapeRenderer,
        font: BitmapFont,
        worldW: Float,
        worldH: Float,
        engine: CraterEngine,
    ) {
        cardRect.set(matchOverGeo.card)
        GameUiPrimitives.drawModalBackdropAndCard(shapes, 0f, 0f, worldW, worldH, cardRect, GameUiPalette.ACCENT_WARN)
        modalPrimaryRect.set(matchOverGeo.playAgain)
        modalSecondaryRect.set(matchOverGeo.mainMenu)

        shapes.begin(ShapeRenderer.ShapeType.Filled)
        GameUiPrimitives.drawButtonFilled(shapes, modalPrimaryRect, GameUiPalette.ACCENT_PRIMARY, GameUiPalette.TEXT_PRIMARY, 10f)
        GameUiPrimitives.drawButtonFilled(shapes, modalSecondaryRect, GameUiPalette.SURFACE_ELEVATED, GameUiPalette.BORDER_SUBTLE, 10f)
        shapes.end()

        batch.begin()
        val cx = cardRect.centerX
        val champ = engine.tanks.getOrNull(engine.matchWinnerIndex)
        GameUiPrimitives.drawCenteredText(batch, font, layout, "VICTORY: ${champ?.name ?: "COMMANDER"}", cx, matchOverGeo.titleY, fontScaleFactor * UiTypography.TITLE_SUMMARY, GameUiPalette.ACCENT_WARN)
        var campaignStarsEarned = -1
        var clearedTextWidth = 0f
        if (engine.config.campaignStageId > 0 && champ?.isHuman == true) {
            val st = CampaignCatalog.stage(engine.config.campaignStageId)
            campaignStarsEarned = CampaignCatalog.computeCampaignStars(st, champ, true)
            val clearedText = "STAGE ${st.stageNumber} CLEARED"
            clearedTextWidth = measureTextWidth(font, clearedText, fontScaleFactor * UiTypography.SUBTITLE)
            GameUiPrimitives.drawCenteredText(
                batch, font, layout, clearedText,
                cx - 42f, matchOverGeo.subtitleY, fontScaleFactor * UiTypography.SUBTITLE, GameUiPalette.ACCENT_SUCCESS,
            )
        } else {
            GameUiPrimitives.drawCenteredText(batch, font, layout, "FINAL STANDINGS (${engine.config.scoringMode.label.uppercase()})", cx, matchOverGeo.subtitleY, fontScaleFactor * UiTypography.SUBTITLE, GameUiPalette.TEXT_SECONDARY)
        }

        engine.tanks.sortedByDescending { it.score }.forEachIndexed { idx, t ->
            val ry = matchOverGeo.rowsStartY - idx * matchOverGeo.rowStep
            rgbToColor(t.colorRgb, 1f, scratchColor)
            val aiReveal = if (!t.isHuman && t.aiPersonality == AiPersonality.MYSTERY) " [${t.resolvedAiPersonality.label}]" else ""
            GameUiPrimitives.drawLeftText(
                batch, font, layout,
                "${idx + 1}. ${t.name}$aiReveal  W:${t.roundWins}  K:${t.kills}  PTS:${t.score}",
                matchOverGeo.rowX, ry, fontScaleFactor * UiTypography.BODY, scratchColor,
            )
        }

        GameUiPrimitives.drawCenteredText(batch, font, layout, "PLAY AGAIN", modalPrimaryRect.centerX, modalPrimaryRect.centerY, fontScaleFactor * UiTypography.CTA_PRIMARY, GameUiPalette.BG_CANVAS)
        drawCenteredTextWithIconOffset(batch, font, "MAIN MENU", modalSecondaryRect, fontScaleFactor * UiTypography.BUTTON_SECONDARY, GameUiPalette.TEXT_PRIMARY, iconW = 20f, gap = 8f)
        batch.end()

        GameUiPrimitives.enableAlphaBlend()
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        if (campaignStarsEarned >= 0) {
            val startX = cx - 42f + clearedTextWidth * 0.5f + 22f
            for (s in 0 until 3) {
                val sx = startX + s * 24f
                if (s < campaignStarsEarned) {
                    UiIcons.drawStarIcon(shapes, sx, matchOverGeo.subtitleY, GameUiPalette.ACCENT_WARN, bgCutout = null, scale = 0.80f)
                } else {
                    UiIcons.drawStarIcon(shapes, sx, matchOverGeo.subtitleY, GameUiPalette.BORDER_SUBTLE, bgCutout = GameUiPalette.SURFACE_CARD, scale = 0.76f)
                }
            }
        }
        val homeIx = iconCenterXForLabelButton(font, "MAIN MENU", modalSecondaryRect, fontScaleFactor * UiTypography.BUTTON_SECONDARY, iconW = 20f, gap = 8f)
        UiIcons.drawHomeIcon(shapes, homeIx, modalSecondaryRect.centerY, GameUiPalette.TEXT_PRIMARY, GameUiPalette.SURFACE_ELEVATED, scale = 0.78f)
        shapes.end()
    }

    private fun renderSettings(
        batch: SpriteBatch,
        shapes: ShapeRenderer,
        font: BitmapFont,
        worldW: Float,
        worldH: Float,
        save: SaveState,
    ) {
        cardRect.set(settingsGeo.card)
        GameUiPrimitives.drawModalBackdropAndCard(shapes, 0f, 0f, worldW, worldH, cardRect, GameUiPalette.ACCENT_PRIMARY)

        setMusicRect.set(settingsGeo.music)
        setSoundRect.set(settingsGeo.sound)
        setHapticsRect.set(settingsGeo.haptics)
        setTrajRect.set(settingsGeo.trajectory)
        setGhostRect.set(settingsGeo.ghost)
        setAutoFfRect.set(settingsGeo.autoFf)
        setMotionRect.set(settingsGeo.reducedMotion)
        setContrastRect.set(settingsGeo.highContrast)
        setResetRect.set(settingsGeo.reset)
        setCloseRect.set(settingsGeo.done)
        setCloseXRect.set(settingsGeo.closeX)

        shapes.begin(ShapeRenderer.ShapeType.Filled)
        drawToggleBox(shapes, setMusicRect, save.musicEnabled)
        drawToggleBox(shapes, setSoundRect, save.soundEnabled)
        drawToggleBox(shapes, setHapticsRect, save.hapticsEnabled)
        drawToggleBox(shapes, setTrajRect, save.trajectoryPreview)
        drawToggleBox(shapes, setGhostRect, save.ghostShotEnabled)
        drawToggleBox(shapes, setAutoFfRect, save.autoFastForwardAi)
        drawToggleBox(shapes, setMotionRect, save.reducedMotion)
        drawToggleBox(shapes, setContrastRect, save.highContrastSymbols)
        GameUiPrimitives.drawButtonFilled(shapes, setCloseXRect, GameUiPalette.SURFACE_ELEVATED, GameUiPalette.BORDER_SUBTLE, 10f)
        GameUiPrimitives.drawButtonFilled(shapes, setResetRect, GameUiPalette.SURFACE_ELEVATED, GameUiPalette.ACCENT_DANGER, 10f)
        GameUiPrimitives.drawButtonFilled(shapes, setCloseRect, GameUiPalette.ACCENT_PRIMARY, GameUiPalette.TEXT_PRIMARY, 10f)

        // Leading category icons (muted slash when OFF) + pill toggle switches
        val rowBg = GameUiPalette.SURFACE_ELEVATED
        val onColor = GameUiPalette.ACCENT_PRIMARY
        val offColor = GameUiPalette.TEXT_SECONDARY
        UiIcons.drawMusicNoteIcon(shapes, setMusicRect.x + 26f, setMusicRect.centerY, if (save.musicEnabled) onColor else offColor, muted = !save.musicEnabled, scale = 0.88f)
        UiIcons.drawToggleSwitch(shapes, setMusicRect.x + setMusicRect.w - 14f, setMusicRect.centerY, save.musicEnabled)

        UiIcons.drawSpeakerIcon(shapes, setSoundRect.x + 26f, setSoundRect.centerY, if (save.soundEnabled) onColor else offColor, muted = !save.soundEnabled, scale = 0.88f)
        UiIcons.drawToggleSwitch(shapes, setSoundRect.x + setSoundRect.w - 14f, setSoundRect.centerY, save.soundEnabled)

        UiIcons.drawHapticsIcon(shapes, setHapticsRect.x + 26f, setHapticsRect.centerY, if (save.hapticsEnabled) onColor else offColor, rowBg, muted = !save.hapticsEnabled, scale = 0.88f)
        UiIcons.drawToggleSwitch(shapes, setHapticsRect.x + setHapticsRect.w - 14f, setHapticsRect.centerY, save.hapticsEnabled)

        UiIcons.drawTrajectoryIcon(shapes, setTrajRect.x + 26f, setTrajRect.centerY, if (save.trajectoryPreview) onColor else offColor, muted = !save.trajectoryPreview, scale = 0.88f)
        UiIcons.drawToggleSwitch(shapes, setTrajRect.x + setTrajRect.w - 14f, setTrajRect.centerY, save.trajectoryPreview)

        UiIcons.drawGhostArcIcon(shapes, setGhostRect.x + 26f, setGhostRect.centerY, if (save.ghostShotEnabled) onColor else offColor, rowBg, muted = !save.ghostShotEnabled, scale = 0.88f)
        UiIcons.drawToggleSwitch(shapes, setGhostRect.x + setGhostRect.w - 14f, setGhostRect.centerY, save.ghostShotEnabled)

        UiIcons.drawFastForwardIcon(shapes, setAutoFfRect.x + 26f, setAutoFfRect.centerY, if (save.autoFastForwardAi) onColor else offColor, scale = 0.90f)
        UiIcons.drawToggleSwitch(shapes, setAutoFfRect.x + setAutoFfRect.w - 14f, setAutoFfRect.centerY, save.autoFastForwardAi)

        UiIcons.drawMotionIcon(shapes, setMotionRect.x + 26f, setMotionRect.centerY, if (save.reducedMotion) onColor else offColor, reduced = save.reducedMotion, scale = 0.88f)
        UiIcons.drawToggleSwitch(shapes, setMotionRect.x + setMotionRect.w - 14f, setMotionRect.centerY, save.reducedMotion)

        UiIcons.drawHighContrastIcon(shapes, setContrastRect.x + 26f, setContrastRect.centerY, if (save.highContrastSymbols) onColor else offColor, rowBg, scale = 0.88f)
        UiIcons.drawToggleSwitch(shapes, setContrastRect.x + setContrastRect.w - 14f, setContrastRect.centerY, save.highContrastSymbols)

        UiIcons.drawCloseIcon(shapes, setCloseXRect.centerX, setCloseXRect.centerY, GameUiPalette.TEXT_PRIMARY, scale = 0.86f)
        shapes.end()

        batch.begin()
        GameUiPrimitives.drawCenteredText(batch, font, layout, "SETTINGS", cardRect.centerX, settingsGeo.titleY, fontScaleFactor * UiTypography.TITLE_MODAL)
        drawToggleLabel(batch, font, setMusicRect, "MUSIC")
        drawToggleLabel(batch, font, setSoundRect, "SOUND EFFECTS")
        drawToggleLabel(batch, font, setHapticsRect, "HAPTICS")
        drawToggleLabel(batch, font, setTrajRect, "TRAJECTORY STUB")
        drawToggleLabel(batch, font, setGhostRect, "GHOST LAST SHOT")
        drawToggleLabel(batch, font, setAutoFfRect, "AUTO FAST-FWD AI")
        drawToggleLabel(batch, font, setMotionRect, "REDUCED MOTION")
        drawToggleLabel(batch, font, setContrastRect, "HIGH CONTRAST")

        GameUiPrimitives.drawCenteredText(batch, font, layout, "RESET PROGRESS", setResetRect.centerX, setResetRect.centerY, fontScaleFactor * UiTypography.BUTTON_SECONDARY, GameUiPalette.ACCENT_DANGER)
        GameUiPrimitives.drawCenteredText(batch, font, layout, "DONE", setCloseRect.centerX, setCloseRect.centerY, fontScaleFactor * UiTypography.CTA_PRIMARY, GameUiPalette.BG_CANVAS)
        batch.end()
    }

    private fun drawToggleBox(shapes: ShapeRenderer, rect: HitRect, on: Boolean) {
        GameUiPrimitives.drawButtonFilled(
            shapes, rect,
            GameUiPalette.SURFACE_ELEVATED,
            if (on) GameUiPalette.ACCENT_PRIMARY else GameUiPalette.BORDER_SUBTLE, 10f,
        )
    }

    private fun drawToggleLabel(batch: SpriteBatch, font: BitmapFont, rect: HitRect, label: String) {
        GameUiPrimitives.drawLeftText(batch, font, layout, label, rect.x + 48f, rect.centerY, fontScaleFactor * UiTypography.ROW_LABEL, GameUiPalette.TEXT_PRIMARY)
    }

    private fun renderResetConfirm(batch: SpriteBatch, shapes: ShapeRenderer, font: BitmapFont, worldW: Float, worldH: Float) {
        cardRect.set(resetGeo.card)
        GameUiPrimitives.drawModalBackdropAndCard(shapes, 0f, 0f, worldW, worldH, cardRect, GameUiPalette.ACCENT_DANGER)
        modalPrimaryRect.set(resetGeo.cancel)
        modalSecondaryRect.set(resetGeo.confirm)

        shapes.begin(ShapeRenderer.ShapeType.Filled)
        GameUiPrimitives.drawButtonFilled(shapes, modalPrimaryRect, GameUiPalette.ACCENT_PRIMARY, GameUiPalette.TEXT_PRIMARY, 10f)
        GameUiPrimitives.drawButtonFilled(shapes, modalSecondaryRect, GameUiPalette.ACCENT_DANGER, GameUiPalette.TEXT_PRIMARY, 10f)
        shapes.end()

        batch.begin()
        val cx = cardRect.centerX
        GameUiPrimitives.drawCenteredText(batch, font, layout, "RESET ALL PROGRESS?", cx, resetGeo.titleY, fontScaleFactor * UiTypography.TITLE_WIDE, GameUiPalette.ACCENT_DANGER)
        GameUiPrimitives.drawCenteredText(batch, font, layout, "Clears campaign stars and high scores.", cx, resetGeo.bodyY, fontScaleFactor * UiTypography.SUBTITLE, GameUiPalette.TEXT_SECONDARY)
        GameUiPrimitives.drawCenteredText(batch, font, layout, "CANCEL", modalPrimaryRect.centerX, modalPrimaryRect.centerY, fontScaleFactor * UiTypography.BUTTON_SECONDARY, GameUiPalette.BG_CANVAS)
        GameUiPrimitives.drawCenteredText(batch, font, layout, "RESET", modalSecondaryRect.centerX, modalSecondaryRect.centerY, fontScaleFactor * UiTypography.BUTTON_SECONDARY, GameUiPalette.BG_CANVAS)
        batch.end()
    }

    private fun renderAbout(batch: SpriteBatch, shapes: ShapeRenderer, font: BitmapFont, worldW: Float, worldH: Float) {
        cardRect.set(aboutGeo.card)
        GameUiPrimitives.drawModalBackdropAndCard(shapes, 0f, 0f, worldW, worldH, cardRect, GameUiPalette.ACCENT_PRIMARY)

        modalPrimaryRect.set(aboutGeo.rate)
        modalSecondaryRect.set(aboutGeo.privacy)
        modalTertiaryRect.set(aboutGeo.close)
        aboutCloseXRect.set(aboutGeo.closeX)

        val cx = cardRect.centerX
        val trust = aboutGeo.trustPill

        shapes.begin(ShapeRenderer.ShapeType.Filled)
        GameUiPrimitives.drawRoundedRectFilled(shapes, trust.x, trust.y, trust.w, trust.h, trust.h * 0.5f, GameUiPalette.SURFACE_ELEVATED)
        GameUiPrimitives.drawButtonFilled(shapes, aboutCloseXRect, GameUiPalette.SURFACE_ELEVATED, GameUiPalette.BORDER_SUBTLE, 10f)
        GameUiPrimitives.drawButtonFilled(shapes, modalPrimaryRect, GameUiPalette.ACCENT_WARN, GameUiPalette.BORDER_SUBTLE, 10f)
        GameUiPrimitives.drawButtonFilled(shapes, modalSecondaryRect, GameUiPalette.SURFACE_ELEVATED, GameUiPalette.BORDER_SUBTLE, 10f)
        GameUiPrimitives.drawButtonFilled(shapes, modalTertiaryRect, GameUiPalette.ACCENT_PRIMARY, GameUiPalette.TEXT_PRIMARY, 10f)
        UiIcons.drawCloseIcon(shapes, aboutCloseXRect.centerX, aboutCloseXRect.centerY, GameUiPalette.TEXT_PRIMARY, scale = 0.86f)
        shapes.end()

        batch.begin()
        sprites.happyPuppyLogo?.let { logo ->
            val aspect = logo.width.toFloat() / logo.height.coerceAtLeast(1).toFloat()
            val h = aboutGeo.logoH
            batch.draw(logo, cx - (h * aspect) * 0.5f, aboutGeo.logoBottomY, h * aspect, h)
        }
        GameUiPrimitives.drawCenteredText(batch, font, layout, "CRATER COMMAND", cx, aboutGeo.appNameY, fontScaleFactor * UiTypography.ABOUT_APP_NAME)
        GameUiPrimitives.drawCenteredText(batch, font, layout, "v${bridge.appVersionName} (${bridge.appVersionCode})", cx, aboutGeo.versionY, fontScaleFactor * UiTypography.ABOUT_VERSION, GameUiPalette.TEXT_SECONDARY)
        GameUiPrimitives.drawCenteredText(batch, font, layout, "Offline - Ad-free - No data collected", trust.centerX, trust.centerY, fontScaleFactor * UiTypography.ABOUT_TRUST, GameUiPalette.ACCENT_SUCCESS)
        GameUiPrimitives.drawCenteredText(batch, font, layout, "Happy Puppy Apps  |  MIT License", cx, aboutGeo.footerY, fontScaleFactor * UiTypography.ABOUT_FOOTER, GameUiPalette.TEXT_SECONDARY)

        GameUiPrimitives.drawCenteredText(batch, font, layout, "RATE APP", modalPrimaryRect.centerX, modalPrimaryRect.centerY, fontScaleFactor * UiTypography.BUTTON_SECONDARY, GameUiPalette.BG_CANVAS)
        GameUiPrimitives.drawCenteredText(batch, font, layout, "PRIVACY POLICY", modalSecondaryRect.centerX, modalSecondaryRect.centerY, fontScaleFactor * UiTypography.ROW_LABEL)
        GameUiPrimitives.drawCenteredText(batch, font, layout, "CLOSE", modalTertiaryRect.centerX, modalTertiaryRect.centerY, fontScaleFactor * UiTypography.CTA_PRIMARY, GameUiPalette.BG_CANVAS)
        batch.end()
    }

    private fun rgbToColor(rgb: Int, alpha: Float, out: Color): Color {
        val r = ((rgb ushr 16) and 0xFF) / 255f
        val g = ((rgb ushr 8) and 0xFF) / 255f
        val b = (rgb and 0xFF) / 255f
        return out.set(r, g, b, alpha)
    }

    fun applySetupAction(action: HudAction): MatchConfig {
        when (action) {
            is HudAction.SelectPreset -> {
                setupConfig = CampaignCatalog.quickPresets.first { it.id == action.presetId }.config
            }
            is HudAction.AdjustPlayerCount -> {
                val cur = setupConfig.players.toMutableList()
                val nextCount = (cur.size + action.delta).coerceIn(2, 6)
                while (cur.size < nextCount) {
                    val idx = cur.size
                    cur.add(PlayerSlotConfig(idx, "TANK ${idx + 1}", isHuman = false, aiPersonality = AiPersonality.TACTICIAN))
                }
                while (cur.size > nextCount) {
                    cur.removeAt(cur.lastIndex)
                }
                setupConfig = setupConfig.copy(players = cur)
            }
            is HudAction.CycleSlotRole -> {
                val cur = setupConfig.players.toMutableList()
                val slot = cur.getOrNull(action.slotIndex) ?: return setupConfig
                val updated = if (slot.isHuman) {
                    slot.copy(isHuman = false, aiPersonality = AiPersonality.ROOKIE)
                } else {
                    val nextOrd = slot.aiPersonality.ordinal + 1
                    if (nextOrd >= AiPersonality.entries.size) {
                        slot.copy(isHuman = true)
                    } else {
                        slot.copy(isHuman = false, aiPersonality = AiPersonality.entries[nextOrd])
                    }
                }
                cur[action.slotIndex] = updated
                setupConfig = setupConfig.copy(players = cur)
            }
            HudAction.ToggleTurnMode -> {
                val next = if (setupConfig.turnMode == TurnMode.SEQUENTIAL) TurnMode.SIMULTANEOUS else TurnMode.SEQUENTIAL
                setupConfig = setupConfig.copy(turnMode = next)
            }
            HudAction.CycleBiome -> {
                val next = Biome.entries[(setupConfig.biome.ordinal + 1) % Biome.entries.size]
                setupConfig = setupConfig.copy(biome = next)
            }
            HudAction.CycleWallMode -> {
                val next = WallMode.entries[(setupConfig.wallMode.ordinal + 1) % WallMode.entries.size]
                setupConfig = setupConfig.copy(wallMode = next)
            }
            HudAction.ToggleFallingDirt -> setupConfig = setupConfig.copy(fallingDirtEnabled = !setupConfig.fallingDirtEnabled)
            HudAction.ToggleWeather -> setupConfig = setupConfig.copy(weatherFrontsEnabled = !setupConfig.weatherFrontsEnabled)
            HudAction.ToggleFreeMarket -> setupConfig = setupConfig.copy(freeMarketEnabled = !setupConfig.freeMarketEnabled)
            else -> Unit
        }
        return setupConfig
    }
}
