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
import com.happypuppy.cratercommand.sim.AiPersonality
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
    private val shopItemRects = Array(8) { HitRect() }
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
            val primaryC = scratchColor.set(1f, 1f, 1f, contentAlpha)
            GameUiPrimitives.drawCenteredText(
                batch, font, layout, "HAPPY PUPPY APPS PRESENTS",
                worldW * 0.5f, worldH * 0.43f,
                scale = fontScaleFactor * 0.55f, color = GameUiPalette.TEXT_SECONDARY.cpy().apply { a = contentAlpha },
            )
            GameUiPrimitives.drawCenteredText(
                batch, font, layout, "CRATER COMMAND",
                worldW * 0.5f, worldH * 0.33f,
                scale = fontScaleFactor * 1.15f, color = primaryC,
            )
            GameUiPrimitives.drawCenteredText(
                batch, font, layout, "TAP TO SKIP",
                worldW * 0.5f, worldH * 0.10f,
                scale = fontScaleFactor * 0.48f, color = GameUiPalette.ACCENT_PRIMARY.cpy().apply { a = contentAlpha },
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
    ): HudAction? {
        if (resetConfirmOpen) {
            if (modalPrimaryRect.contains(uiX, uiY)) return HudAction.CancelResetProgress
            if (modalSecondaryRect.contains(uiX, uiY)) return HudAction.ConfirmResetProgress
            return null
        }
        if (aboutOpen) {
            if (modalPrimaryRect.contains(uiX, uiY)) return HudAction.RateApp
            if (modalSecondaryRect.contains(uiX, uiY)) return HudAction.OpenPrivacy
            if (modalTertiaryRect.contains(uiX, uiY)) return HudAction.CloseAbout
            return null
        }
        if (settingsOpen) {
            return when {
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
                    selectedCampaignStage = i + 1
                    return HudAction.LaunchCampaignStage(i + 1)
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
                    val gearList = OrdnanceCatalog.gear.take(8)
                    for (i in gearList.indices) {
                        if (shopItemRects[i].contains(uiX, uiY)) {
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
        val topBarH = 50f
        val topBarY = worldH - safeTop - topBarH
        val railH = safeBottom + 66f

        pauseBtnRect.set(worldW - safeRight - 80f, topBarY + 1f, 68f, 48f)
        camBtnRect.set(pauseBtnRect.x - 74f, topBarY + 1f, 66f, 48f)
        ffBtnRect.set(camBtnRect.x - 62f, topBarY + 1f, 54f, 48f)

        val tank = engine.activeTank()
        val humanActive = tank != null && tank.isHuman && tank.alive && engine.projectiles.isEmpty()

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
            GameUiPrimitives.drawRoundedRectFilled(shapes, safeLeft + 12f, topBarY + 11f, 14f, 28f, 4f, scratchColor)
        }

        // Top-right HUD buttons (>= 48u height)
        GameUiPrimitives.drawButtonFilled(
            shapes, ffBtnRect,
            if (engine.fastForwardMultiplier > 1) GameUiPalette.ACCENT_WARN else GameUiPalette.SURFACE_ELEVATED,
            GameUiPalette.BORDER_SUBTLE, 8f,
        )
        GameUiPrimitives.drawButtonFilled(
            shapes, camBtnRect,
            if (battlefieldRenderer.manualCameraMode) GameUiPalette.ACCENT_PRIMARY else GameUiPalette.SURFACE_ELEVATED,
            GameUiPalette.BORDER_SUBTLE, 8f,
        )
        GameUiPrimitives.drawButtonFilled(shapes, pauseBtnRect, GameUiPalette.SURFACE_ELEVATED, GameUiPalette.BORDER_SUBTLE, 8f)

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
                    GameUiPalette.BORDER_SUBTLE, 8f,
                )
            }
            if (tank.gearOf(GearId.CONTACT_TRIGGER) > 0) {
                GameUiPrimitives.drawButtonFilled(
                    shapes, input.fuseRect,
                    if (tank.contactFuseActive) GameUiPalette.ACCENT_WARN else GameUiPalette.SURFACE_ELEVATED,
                    GameUiPalette.BORDER_SUBTLE, 8f,
                )
            }

            val btnBg = if (humanActive) GameUiPalette.SURFACE_ELEVATED else GameUiPalette.SURFACE_CARD
            for (r in listOf(
                input.angMinus5Rect, input.angMinus1Rect, input.angPlus1Rect, input.angPlus5Rect,
                input.pwrMinus25Rect, input.pwrMinus5Rect, input.pwrPlus5Rect, input.pwrPlus25Rect,
            )) {
                GameUiPrimitives.drawButtonFilled(shapes, r, btnBg, GameUiPalette.BORDER_SUBTLE, 8f)
            }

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
            val cardW = 186f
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
            val tankHeader = "${tank.name.take(9)}  HP:${tank.hp}  ${formatCurrency(tank.cash)}  R${engine.currentRound}/${engine.config.totalRounds}"
            GameUiPrimitives.drawLeftText(
                batch, font, layout, tankHeader, safeLeft + 34f, topBarY + topBarH * 0.5f,
                scale = fontScaleFactor * 0.46f, color = GameUiPalette.TEXT_PRIMARY,
            )
        }

        // Center Wind + Wall Mode
        val windVal = engine.valleyWind.roundToInt()
        val windDir = if (windVal > 1) ">> ${abs(windVal)}" else if (windVal < -1) "${abs(windVal)} <<" else "CALM"
        val weatherTag = if (engine.currentWeather.name == "CLEAR") "" else " | ${engine.currentWeather.label.uppercase()}"
        val centerText = "WIND $windDir  [${engine.currentWallMode.shortLabel}]$weatherTag"
        GameUiPrimitives.drawCenteredText(
            batch, font, layout, centerText,
            (worldW * 0.52f).coerceAtMost(ffBtnRect.x - 120f), topBarY + topBarH * 0.5f,
            scale = fontScaleFactor * 0.44f, color = GameUiPalette.ACCENT_PRIMARY,
        )

        // Top-right button labels
        GameUiPrimitives.drawCenteredText(
            batch, font, layout, "${engine.fastForwardMultiplier}X",
            ffBtnRect.x + ffBtnRect.w * 0.5f, ffBtnRect.y + ffBtnRect.h * 0.5f,
            scale = fontScaleFactor * 0.48f,
            color = if (engine.fastForwardMultiplier > 1) GameUiPalette.BG_CANVAS else GameUiPalette.TEXT_PRIMARY,
        )
        GameUiPrimitives.drawCenteredText(
            batch, font, layout, if (battlefieldRenderer.manualCameraMode) "FIT" else "CAM",
            camBtnRect.x + camBtnRect.w * 0.5f, camBtnRect.y + camBtnRect.h * 0.5f,
            scale = fontScaleFactor * 0.46f,
            color = if (battlefieldRenderer.manualCameraMode) GameUiPalette.BG_CANVAS else GameUiPalette.TEXT_PRIMARY,
        )
        GameUiPrimitives.drawCenteredText(
            batch, font, layout, "PAUSE",
            pauseBtnRect.x + pauseBtnRect.w * 0.5f, pauseBtnRect.y + pauseBtnRect.h * 0.5f,
            scale = fontScaleFactor * 0.44f, color = GameUiPalette.TEXT_PRIMARY,
        )

        // Bottom Command Rail labels
        if (tank != null) {
            val wSpec = OrdnanceCatalog.weapon(tank.selectedWeapon)
            val countStr = if (wSpec.infinite) "INF" else "x${tank.ammoOf(wSpec.id)}"
            val ammoCompact = input.ammoRect.w < 120f
            val iconSize = if (ammoCompact) 26f else 30f
            val iconPad = if (ammoCompact) 4f else 6f
            sprites.iconForWeapon(wSpec.id)?.let { ic ->
                batch.draw(ic, input.ammoRect.x + iconPad, input.ammoRect.y + (input.ammoRect.h - iconSize) * 0.5f, iconSize, iconSize)
            }
            GameUiPrimitives.drawLeftText(
                batch, font, layout, "${wSpec.shortName}\n$countStr",
                input.ammoRect.x + iconPad + iconSize + 4f, input.ammoRect.y + input.ammoRect.h * 0.5f,
                scale = fontScaleFactor * 0.36f,
                color = if (input.weaponDrawerOpen) GameUiPalette.BG_CANVAS else GameUiPalette.TEXT_PRIMARY,
            )

            if (tank.gearOf(GearId.HEAT_GUIDANCE) > 0) {
                GameUiPrimitives.drawCenteredText(
                    batch, font, layout, "GDE",
                    input.guideRect.x + input.guideRect.w * 0.5f, input.guideRect.y + input.guideRect.h * 0.5f,
                    scale = fontScaleFactor * 0.40f,
                    color = if (tank.guidanceActive) GameUiPalette.BG_CANVAS else GameUiPalette.TEXT_PRIMARY,
                )
            }
            if (tank.gearOf(GearId.CONTACT_TRIGGER) > 0) {
                GameUiPrimitives.drawCenteredText(
                    batch, font, layout, "FSE",
                    input.fuseRect.x + input.fuseRect.w * 0.5f, input.fuseRect.y + input.fuseRect.h * 0.5f,
                    scale = fontScaleFactor * 0.40f,
                    color = if (tank.contactFuseActive) GameUiPalette.BG_CANVAS else GameUiPalette.TEXT_PRIMARY,
                )
            }

            drawStepLabel(batch, font, input.angMinus5Rect, "-5")
            drawStepLabel(batch, font, input.angMinus1Rect, "-1")
            val angMidX = (input.angMinus1Rect.x + input.angMinus1Rect.w + input.angPlus1Rect.x) * 0.5f
            GameUiPrimitives.drawCenteredText(
                batch, font, layout, "ANG\n${tank.angleDeg.toString().padStart(3, '0')}",
                angMidX, input.angMinus1Rect.y + input.angMinus1Rect.h * 0.5f,
                scale = fontScaleFactor * 0.42f, color = GameUiPalette.ACCENT_PRIMARY,
            )
            drawStepLabel(batch, font, input.angPlus1Rect, "+1")
            drawStepLabel(batch, font, input.angPlus5Rect, "+5")

            drawStepLabel(batch, font, input.pwrMinus25Rect, "-25")
            drawStepLabel(batch, font, input.pwrMinus5Rect, "-5")
            val pwrMidX = (input.pwrMinus5Rect.x + input.pwrMinus5Rect.w + input.pwrPlus5Rect.x) * 0.5f
            GameUiPrimitives.drawCenteredText(
                batch, font, layout, "PWR\n${tank.power.toString().padStart(3, '0')}",
                pwrMidX, input.pwrMinus5Rect.y + input.pwrMinus5Rect.h * 0.5f,
                scale = fontScaleFactor * 0.42f, color = GameUiPalette.ACCENT_WARN,
            )
            drawStepLabel(batch, font, input.pwrPlus5Rect, "+5")
            drawStepLabel(batch, font, input.pwrPlus25Rect, "+25")

            if (tank.gearOf(GearId.DRIVE_FUEL) > 0) {
                drawStepLabel(batch, font, input.driveLeftRect, "<")
                drawStepLabel(batch, font, input.driveRightRect, ">")
            }

            GameUiPrimitives.drawCenteredText(
                batch, font, layout, if (humanActive) "FIRE" else "WAIT",
                input.fireRect.x + input.fireRect.w * 0.5f, input.fireRect.y + input.fireRect.h * 0.5f,
                scale = fontScaleFactor * 0.62f,
                color = if (humanActive) GameUiPalette.BG_CANVAS else GameUiPalette.TEXT_SECONDARY,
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
                    rect.x + 40f, rect.y + rect.h * 0.5f,
                    scale = fontScaleFactor * 0.36f,
                    color = if (selected) GameUiPalette.BG_CANVAS else GameUiPalette.TEXT_PRIMARY,
                )
            }
        }
        batch.end()
    }

    private fun drawStepLabel(batch: SpriteBatch, font: BitmapFont, rect: HitRect, text: String) {
        GameUiPrimitives.drawCenteredText(
            batch, font, layout, text,
            rect.x + rect.w * 0.5f, rect.y + rect.h * 0.5f,
            scale = fontScaleFactor * 0.44f, color = GameUiPalette.TEXT_PRIMARY,
        )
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

        cardRect.set(worldW * 0.5f - 250f, worldH * 0.5f - 196f, 500f, 392f)
        GameUiPrimitives.drawModalBackdropAndCard(shapes, 0f, 0f, worldW, worldH, cardRect, GameUiPalette.ACCENT_PRIMARY)

        val cx = cardRect.x + cardRect.w * 0.5f
        playBlitzRect.set(cx - 210f, cardRect.y + 206f, 420f, 54f)
        campaignBtnRect.set(cx - 210f, cardRect.y + 140f, 204f, 52f)
        customBtnRect.set(cx + 6f, cardRect.y + 140f, 204f, 52f)
        settingsBtnRect.set(cx - 210f, cardRect.y + 74f, 204f, 50f)
        aboutBtnRect.set(cx + 6f, cardRect.y + 74f, 204f, 50f)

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
            cx, cardRect.y + 344f, scale = fontScaleFactor * 1.10f, color = GameUiPalette.TEXT_PRIMARY,
        )
        GameUiPrimitives.drawCenteredText(
            batch, font, layout, "16-BIT DESTRUCTIBLE ARTILLERY WARFARE",
            cx, cardRect.y + 304f, scale = fontScaleFactor * 0.44f, color = GameUiPalette.ACCENT_PRIMARY,
        )
        val totalStars = save.campaignStars.values.sum()
        val bestBlitz = save.highScoresByMode["BLITZ"] ?: 0
        GameUiPrimitives.drawCenteredText(
            batch, font, layout, "BLITZ BEST: $bestBlitz   |   CAMPAIGN STARS: $totalStars/45",
            cx, cardRect.y + 276f, scale = fontScaleFactor * 0.42f, color = GameUiPalette.TEXT_SECONDARY,
        )

        GameUiPrimitives.drawCenteredText(
            batch, font, layout, "PLAY BLITZ (4-TANK SKIRMISH)",
            playBlitzRect.x + playBlitzRect.w * 0.5f, playBlitzRect.y + 27f,
            scale = fontScaleFactor * 0.56f, color = GameUiPalette.BG_CANVAS,
        )
        GameUiPrimitives.drawCenteredText(
            batch, font, layout, "CAMPAIGN (15)",
            campaignBtnRect.x + campaignBtnRect.w * 0.5f, campaignBtnRect.y + 26f,
            scale = fontScaleFactor * 0.48f, color = GameUiPalette.BG_CANVAS,
        )
        GameUiPrimitives.drawCenteredText(
            batch, font, layout, "CUSTOM / PASS&PLAY",
            customBtnRect.x + customBtnRect.w * 0.5f, customBtnRect.y + 26f,
            scale = fontScaleFactor * 0.44f, color = GameUiPalette.TEXT_PRIMARY,
        )
        GameUiPrimitives.drawCenteredText(
            batch, font, layout, "SETTINGS",
            settingsBtnRect.x + settingsBtnRect.w * 0.5f, settingsBtnRect.y + 25f,
            scale = fontScaleFactor * 0.46f, color = GameUiPalette.TEXT_PRIMARY,
        )
        GameUiPrimitives.drawCenteredText(
            batch, font, layout, "ABOUT",
            aboutBtnRect.x + aboutBtnRect.w * 0.5f, aboutBtnRect.y + 25f,
            scale = fontScaleFactor * 0.46f, color = GameUiPalette.TEXT_PRIMARY,
        )
        GameUiPrimitives.drawCenteredText(
            batch, font, layout, "100% OFFLINE  -  PASS & PLAY + 8 AI COMMANDERS",
            cx, cardRect.y + 34f, scale = fontScaleFactor * 0.38f, color = GameUiPalette.TEXT_SECONDARY,
        )
        batch.end()
    }

    private fun renderCampaign(
        batch: SpriteBatch,
        shapes: ShapeRenderer,
        font: BitmapFont,
        worldW: Float,
        worldH: Float,
        save: SaveState,
    ) {
        cardRect.set(worldW * 0.5f - 410f, worldH * 0.5f - 230f, 820f, 460f)
        GameUiPrimitives.drawModalBackdropAndCard(shapes, 0f, 0f, worldW, worldH, cardRect, GameUiPalette.ACCENT_WARN)

        val cols = 5
        val btnW = 148f
        val btnH = 82f
        val gap = 10f
        val startX = cardRect.x + 20f
        val topY = cardRect.y + cardRect.h - 140f

        modalSecondaryRect.set(cardRect.x + cardRect.w - 160f, cardRect.y + 18f, 140f, 48f)

        shapes.begin(ShapeRenderer.ShapeType.Filled)
        for (i in 0 until 15) {
            val r = i / cols
            val c = i % cols
            val sx = startX + c * (btnW + gap)
            val sy = topY - r * (btnH + gap)
            stageRects[i].set(sx, sy, btnW, btnH)
            val stars = save.campaignStars[i + 1] ?: 0
            val unlocked = (i + 1) <= save.maxUnlockedStage
            val fill = when {
                stars > 0 -> GameUiPalette.SURFACE_ELEVATED
                unlocked -> Color.valueOf("1E293B")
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
            cardRect.x + 22f, cardRect.y + cardRect.h - 34f,
            scale = fontScaleFactor * 0.66f, color = GameUiPalette.ACCENT_WARN,
        )
        for (i in 0 until 15) {
            val st = CampaignCatalog.stages[i]
            val stars = save.campaignStars[st.stageNumber] ?: 0
            val starStr = "*".repeat(stars) + "-".repeat(3 - stars)
            val r = stageRects[i]
            GameUiPrimitives.drawCenteredText(
                batch, font, layout, "${st.stageNumber}. ${st.biome.label.split(' ')[0].uppercase()}\n$starStr",
                r.x + r.w * 0.5f, r.y + r.h * 0.5f,
                scale = fontScaleFactor * 0.38f, color = GameUiPalette.TEXT_PRIMARY,
            )
        }
        GameUiPrimitives.drawCenteredText(
            batch, font, layout, "BACK",
            modalSecondaryRect.x + 70f, modalSecondaryRect.y + 24f,
            scale = fontScaleFactor * 0.48f, color = GameUiPalette.TEXT_PRIMARY,
        )
        batch.end()
    }

    private fun renderMatchSetup(
        batch: SpriteBatch,
        shapes: ShapeRenderer,
        font: BitmapFont,
        worldW: Float,
        worldH: Float,
    ) {
        cardRect.set(worldW * 0.5f - 430f, worldH * 0.5f - 236f, 860f, 472f)
        GameUiPrimitives.drawModalBackdropAndCard(shapes, 0f, 0f, worldW, worldH, cardRect, GameUiPalette.ACCENT_PRIMARY)

        // Presets row
        val presetY = cardRect.y + cardRect.h - 98f
        for (i in 0 until 5) {
            presetRects[i].set(cardRect.x + 18f + i * 166f, presetY, 158f, 48f)
        }

        // Left: 2-6 Tank slots
        minusPlayerRect.set(cardRect.x + 18f, cardRect.y + 308f, 48f, 48f)
        plusPlayerRect.set(cardRect.x + 164f, cardRect.y + 308f, 48f, 48f)
        for (i in 0 until 6) {
            slotRects[i].set(cardRect.x + 18f, cardRect.y + 250f - i * 44f, 390f, 40f)
        }

        // Right: Physics & Environment toggles
        val rx = cardRect.x + 432f
        val rw = 408f
        turnModeRect.set(rx, cardRect.y + 308f, rw, 48f)
        biomeRect.set(rx, cardRect.y + 252f, rw, 48f)
        wallRect.set(rx, cardRect.y + 196f, rw, 48f)
        dirtToggleRect.set(rx, cardRect.y + 140f, 130f, 48f)
        weatherToggleRect.set(rx + 139f, cardRect.y + 140f, 130f, 48f)
        marketToggleRect.set(rx + 278f, cardRect.y + 140f, 130f, 48f)

        modalSecondaryRect.set(rx, cardRect.y + 24f, 160f, 52f)
        modalPrimaryRect.set(rx + 172f, cardRect.y + 24f, 236f, 52f)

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
            GameUiPrimitives.drawRoundedRectFilled(shapes, slotRects[i].x + 8f, slotRects[i].y + 8f, 14f, 24f, 4f, scratchColor)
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
            cardRect.x + 20f, cardRect.y + cardRect.h - 26f,
            scale = fontScaleFactor * 0.62f, color = GameUiPalette.TEXT_PRIMARY,
        )
        val presetLabels = arrayOf("1v1 Duel", "4-Tank Blitz", "Pinball Valley", "Earthshaker", "Pass & Play")
        for (i in 0 until 5) {
            val pr = CampaignCatalog.quickPresets[i]
            val active = pr.id == setupConfig.presetId
            GameUiPrimitives.drawCenteredText(
                batch, font, layout, presetLabels[i],
                presetRects[i].x + presetRects[i].w * 0.5f, presetRects[i].y + 24f,
                scale = fontScaleFactor * 0.36f, color = if (active) GameUiPalette.BG_CANVAS else GameUiPalette.TEXT_PRIMARY,
            )
        }
        GameUiPrimitives.drawCenteredText(batch, font, layout, "-", minusPlayerRect.x + 24f, minusPlayerRect.y + 24f, fontScaleFactor * 0.6f)
        GameUiPrimitives.drawCenteredText(batch, font, layout, "${setupConfig.players.size} TANKS", cardRect.x + 115f, minusPlayerRect.y + 24f, fontScaleFactor * 0.45f)
        GameUiPrimitives.drawCenteredText(batch, font, layout, "+", plusPlayerRect.x + 24f, plusPlayerRect.y + 24f, fontScaleFactor * 0.6f)

        for (i in setupConfig.players.indices) {
            val slot = setupConfig.players[i]
            val role = if (slot.isHuman) "HUMAN" else "AI: ${slot.aiPersonality.label.uppercase()}"
            GameUiPrimitives.drawLeftText(
                batch, font, layout, "${slot.name}  [$role]",
                slotRects[i].x + 30f, slotRects[i].y + 20f,
                scale = fontScaleFactor * 0.39f, color = GameUiPalette.TEXT_PRIMARY,
            )
        }

        GameUiPrimitives.drawCenteredText(batch, font, layout, "TURN MODE: ${setupConfig.turnMode.label.uppercase()}", turnModeRect.x + turnModeRect.w * 0.5f, turnModeRect.y + 24f, fontScaleFactor * 0.44f)
        GameUiPrimitives.drawCenteredText(batch, font, layout, "BIOME: ${setupConfig.biome.label.uppercase()}", biomeRect.x + biomeRect.w * 0.5f, biomeRect.y + 24f, fontScaleFactor * 0.44f)
        GameUiPrimitives.drawCenteredText(batch, font, layout, "WALLS: ${setupConfig.wallMode.label.uppercase()}", wallRect.x + wallRect.w * 0.5f, wallRect.y + 24f, fontScaleFactor * 0.44f)

        GameUiPrimitives.drawCenteredText(
            batch, font, layout, "DIRT:${if (setupConfig.fallingDirtEnabled) "ON" else "OFF"}",
            dirtToggleRect.x + 65f, dirtToggleRect.y + 24f, fontScaleFactor * 0.38f,
            if (setupConfig.fallingDirtEnabled) GameUiPalette.BG_CANVAS else GameUiPalette.TEXT_PRIMARY,
        )
        GameUiPrimitives.drawCenteredText(
            batch, font, layout, "WX:${if (setupConfig.weatherFrontsEnabled) "ON" else "OFF"}",
            weatherToggleRect.x + 65f, weatherToggleRect.y + 24f, fontScaleFactor * 0.38f,
            if (setupConfig.weatherFrontsEnabled) GameUiPalette.BG_CANVAS else GameUiPalette.TEXT_PRIMARY,
        )
        GameUiPrimitives.drawCenteredText(
            batch, font, layout, "MKT:${if (setupConfig.freeMarketEnabled) "ON" else "OFF"}",
            marketToggleRect.x + 65f, marketToggleRect.y + 24f, fontScaleFactor * 0.38f,
            if (setupConfig.freeMarketEnabled) GameUiPalette.BG_CANVAS else GameUiPalette.TEXT_PRIMARY,
        )

        GameUiPrimitives.drawCenteredText(batch, font, layout, "BACK", modalSecondaryRect.x + 80f, modalSecondaryRect.y + 26f, fontScaleFactor * 0.48f)
        GameUiPrimitives.drawCenteredText(batch, font, layout, "START BATTLE", modalPrimaryRect.x + 118f, modalPrimaryRect.y + 26f, fontScaleFactor * 0.52f, GameUiPalette.BG_CANVAS)
        batch.end()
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
        cardRect.set(worldW * 0.5f - 240f, worldH * 0.5f - 140f, 480f, 280f)
        GameUiPrimitives.enableAlphaBlend()
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = GameUiPalette.BG_CANVAS
        shapes.rect(0f, 0f, worldW, worldH)
        GameUiPrimitives.drawBorderedCard(shapes, cardRect.x, cardRect.y, cardRect.w, cardRect.h, 16f, GameUiPalette.SURFACE_CARD, GameUiPalette.ACCENT_PRIMARY)
        modalPrimaryRect.set(cardRect.x + 90f, cardRect.y + 34f, 300f, 56f)
        GameUiPrimitives.drawButtonFilled(shapes, modalPrimaryRect, GameUiPalette.ACCENT_PRIMARY, GameUiPalette.TEXT_PRIMARY, 12f)
        shapes.end()

        batch.begin()
        val cx = cardRect.x + cardRect.w * 0.5f
        GameUiPrimitives.drawCenteredText(batch, font, layout, "PASS DEVICE TO", cx, cardRect.y + 224f, fontScaleFactor * 0.52f, GameUiPalette.TEXT_SECONDARY)
        GameUiPrimitives.drawCenteredText(batch, font, layout, tank?.name ?: "PLAYER", cx, cardRect.y + 172f, fontScaleFactor * 0.92f, GameUiPalette.ACCENT_WARN)
        GameUiPrimitives.drawCenteredText(batch, font, layout, "AIM, AMMO & POWER ARE HIDDEN", cx, cardRect.y + 124f, fontScaleFactor * 0.42f, GameUiPalette.TEXT_PRIMARY)
        GameUiPrimitives.drawCenteredText(batch, font, layout, "TAP READY TO REVEAL", modalPrimaryRect.x + 150f, modalPrimaryRect.y + 28f, fontScaleFactor * 0.52f, GameUiPalette.BG_CANVAS)
        batch.end()
    }

    private fun renderPauseModal(batch: SpriteBatch, shapes: ShapeRenderer, font: BitmapFont, worldW: Float, worldH: Float) {
        cardRect.set(worldW * 0.5f - 190f, worldH * 0.5f - 170f, 380f, 340f)
        GameUiPrimitives.drawModalBackdropAndCard(shapes, 0f, 0f, worldW, worldH, cardRect, GameUiPalette.ACCENT_PRIMARY)

        val bx = cardRect.x + 40f
        val bw = 300f
        modalPrimaryRect.set(bx, cardRect.y + 216f, bw, 50f)
        modalSecondaryRect.set(bx, cardRect.y + 154f, bw, 50f)
        modalTertiaryRect.set(bx, cardRect.y + 92f, bw, 50f)
        modalQuaternaryRect.set(bx, cardRect.y + 30f, bw, 50f)

        shapes.begin(ShapeRenderer.ShapeType.Filled)
        GameUiPrimitives.drawButtonFilled(shapes, modalPrimaryRect, GameUiPalette.ACCENT_PRIMARY, GameUiPalette.TEXT_PRIMARY, 10f)
        GameUiPrimitives.drawButtonFilled(shapes, modalSecondaryRect, GameUiPalette.SURFACE_ELEVATED, GameUiPalette.BORDER_SUBTLE, 10f)
        GameUiPrimitives.drawButtonFilled(shapes, modalTertiaryRect, GameUiPalette.SURFACE_ELEVATED, GameUiPalette.BORDER_SUBTLE, 10f)
        GameUiPrimitives.drawButtonFilled(shapes, modalQuaternaryRect, GameUiPalette.SURFACE_ELEVATED, GameUiPalette.ACCENT_DANGER, 10f)
        shapes.end()

        batch.begin()
        val cx = cardRect.x + cardRect.w * 0.5f
        GameUiPrimitives.drawCenteredText(batch, font, layout, "PAUSED", cx, cardRect.y + 300f, fontScaleFactor * 0.80f)
        GameUiPrimitives.drawCenteredText(batch, font, layout, "RESUME", cx, modalPrimaryRect.y + 25f, fontScaleFactor * 0.52f, GameUiPalette.BG_CANVAS)
        GameUiPrimitives.drawCenteredText(batch, font, layout, "SETTINGS", cx, modalSecondaryRect.y + 25f, fontScaleFactor * 0.48f)
        GameUiPrimitives.drawCenteredText(batch, font, layout, "RESTART MATCH", cx, modalTertiaryRect.y + 25f, fontScaleFactor * 0.48f)
        GameUiPrimitives.drawCenteredText(batch, font, layout, "MAIN MENU", cx, modalQuaternaryRect.y + 25f, fontScaleFactor * 0.48f, GameUiPalette.ACCENT_DANGER)
        batch.end()
    }

    private fun renderRoundSummary(
        batch: SpriteBatch,
        shapes: ShapeRenderer,
        font: BitmapFont,
        worldW: Float,
        worldH: Float,
        engine: CraterEngine,
    ) {
        cardRect.set(worldW * 0.5f - 280f, worldH * 0.5f - 190f, 560f, 380f)
        GameUiPrimitives.drawModalBackdropAndCard(shapes, 0f, 0f, worldW, worldH, cardRect, GameUiPalette.ACCENT_SUCCESS)
        modalPrimaryRect.set(cardRect.x + 130f, cardRect.y + 24f, 300f, 52f)
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        GameUiPrimitives.drawButtonFilled(shapes, modalPrimaryRect, GameUiPalette.ACCENT_PRIMARY, GameUiPalette.TEXT_PRIMARY, 12f)
        shapes.end()

        batch.begin()
        val cx = cardRect.x + cardRect.w * 0.5f
        val winner = engine.tanks.getOrNull(engine.roundWinnerIndex)
        GameUiPrimitives.drawCenteredText(batch, font, layout, "ROUND ${engine.currentRound} COMPLETE", cx, cardRect.y + 344f, fontScaleFactor * 0.72f, GameUiPalette.ACCENT_SUCCESS)
        GameUiPrimitives.drawCenteredText(batch, font, layout, "WINNER: ${winner?.name ?: "DRAW"}  (+5% INTEREST PAID)", cx, cardRect.y + 306f, fontScaleFactor * 0.44f, GameUiPalette.TEXT_SECONDARY)

        engine.tanks.sortedByDescending { it.score }.forEachIndexed { idx, t ->
            val ry = cardRect.y + 260f - idx * 32f
            rgbToColor(t.colorRgb, 1f, scratchColor)
            val line = "${t.name.take(10)}   K:${t.kills}  DMG:${t.damageDealt}  ${formatCurrency(t.cash)}  PTS:${t.score}"
            GameUiPrimitives.drawLeftText(batch, font, layout, line, cardRect.x + 36f, ry, fontScaleFactor * 0.40f, scratchColor)
        }
        GameUiPrimitives.drawCenteredText(batch, font, layout, "OPEN ARMORY SHOP", modalPrimaryRect.x + 150f, modalPrimaryRect.y + 26f, fontScaleFactor * 0.52f, GameUiPalette.BG_CANVAS)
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
        cardRect.set(worldW * 0.5f - 450f, worldH * 0.5f - 242f, 900f, 484f)
        GameUiPrimitives.drawModalBackdropAndCard(shapes, 0f, 0f, worldW, worldH, cardRect, GameUiPalette.ACCENT_WARN)

        // 5 category tabs along top-left
        val tabs = ShopTab.entries
        for (i in tabs.indices) {
            shopTabRects[i].set(cardRect.x + 18f + i * 124f, cardRect.y + cardRect.h - 96f, 118f, 48f)
        }

        // 2-column grid of up to 8 cards on left (width ~620)
        val itemW = 298f
        val itemH = 74f
        val gx0 = cardRect.x + 18f
        val gy0 = cardRect.y + cardRect.h - 182f
        for (i in 0 until 8) {
            val r = i / 2
            val c = i % 2
            shopItemRects[i].set(gx0 + c * (itemW + 10f), gy0 - r * (itemH + 8f), itemW, itemH)
        }

        // Right summary column
        val rx = cardRect.x + 644f
        val rw = 238f
        shopAutoEquipRect.set(rx, cardRect.y + 92f, rw, 52f)
        shopReadyRect.set(rx, cardRect.y + 26f, rw, 54f)

        val itemCount = if (selectedShopTab == ShopTab.DEFENSE_GEAR) {
            OrdnanceCatalog.gear.size.coerceAtMost(8)
        } else {
            OrdnanceCatalog.weaponsInTab(selectedShopTab).size.coerceAtMost(8)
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
        // Right sidebar card
        GameUiPrimitives.drawBorderedCard(shapes, rx, cardRect.y + 158f, rw, 224f, 12f, GameUiPalette.SURFACE_ELEVATED, GameUiPalette.BORDER_SUBTLE)
        GameUiPrimitives.drawButtonFilled(shapes, shopAutoEquipRect, GameUiPalette.ACCENT_WARN, GameUiPalette.TEXT_PRIMARY, 10f)
        GameUiPrimitives.drawButtonFilled(shapes, shopReadyRect, GameUiPalette.ACCENT_SUCCESS, GameUiPalette.TEXT_PRIMARY, 10f)
        shapes.end()

        batch.begin()
        val marketFlag = if (engine.config.freeMarketEnabled) " | FREE MARKET" else ""
        GameUiPrimitives.drawLeftText(
            batch, font, layout, "ARMORY: ${tank.name}  -  CASH: ${formatCurrency(tank.cash)}$marketFlag",
            cardRect.x + 20f, cardRect.y + cardRect.h - 24f,
            scale = fontScaleFactor * 0.56f, color = GameUiPalette.ACCENT_WARN,
        )

        for (i in tabs.indices) {
            val active = tabs[i] == selectedShopTab
            GameUiPrimitives.drawCenteredText(
                batch, font, layout, tabs[i].label,
                shopTabRects[i].x + 59f, shopTabRects[i].y + 24f,
                scale = fontScaleFactor * 0.36f, color = if (active) GameUiPalette.BG_CANVAS else GameUiPalette.TEXT_PRIMARY,
            )
        }

        if (selectedShopTab == ShopTab.DEFENSE_GEAR) {
            val list = OrdnanceCatalog.gear.take(8)
            for (i in list.indices) {
                val g = list[i]
                val rect = shopItemRects[i]
                val price = engine.economy.priceOf(g.id, engine.config.freeMarketEnabled)
                val owned = tank.gearOf(g.id)
                sprites.iconForGear(g.id)?.let { ic -> batch.draw(ic, rect.x + 8f, rect.y + 15f, 44f, 44f) }
                val canAfford = tank.cash >= price
                GameUiPrimitives.drawLeftText(
                    batch, font, layout, "${g.name} (x$owned)",
                    rect.x + 60f, rect.y + 50f, fontScaleFactor * 0.38f, GameUiPalette.TEXT_PRIMARY,
                )
                GameUiPrimitives.drawLeftText(
                    batch, font, layout, "${formatCurrency(price)} / +${g.packCount}  - ${g.description.take(22)}",
                    rect.x + 60f, rect.y + 24f, fontScaleFactor * 0.31f,
                    if (canAfford) GameUiPalette.ACCENT_SUCCESS else GameUiPalette.ACCENT_DANGER,
                )
            }
        } else {
            val list = OrdnanceCatalog.weaponsInTab(selectedShopTab).take(8)
            for (i in list.indices) {
                val w = list[i]
                val rect = shopItemRects[i]
                val price = engine.economy.priceOf(w.id, engine.config.freeMarketEnabled)
                val ownedStr = if (w.infinite) "INF" else "x${tank.ammoOf(w.id)}"
                sprites.iconForWeapon(w.id)?.let { ic -> batch.draw(ic, rect.x + 8f, rect.y + 15f, 44f, 44f) }
                val canAfford = tank.cash >= price
                GameUiPrimitives.drawLeftText(
                    batch, font, layout, "${w.name} ($ownedStr)",
                    rect.x + 60f, rect.y + 50f, fontScaleFactor * 0.38f, GameUiPalette.TEXT_PRIMARY,
                )
                val priceLabel = if (w.infinite) "FREE UNLIMITED" else "${formatCurrency(price)} / +${w.packCount}  DMG:${w.maxDamage}"
                GameUiPrimitives.drawLeftText(
                    batch, font, layout, priceLabel,
                    rect.x + 60f, rect.y + 24f, fontScaleFactor * 0.32f,
                    if (canAfford) GameUiPalette.ACCENT_PRIMARY else GameUiPalette.ACCENT_DANGER,
                )
            }
        }

        // Right loadout summary
        GameUiPrimitives.drawCenteredText(batch, font, layout, "LOADOUT SUMMARY", rx + rw * 0.5f, cardRect.y + 362f, fontScaleFactor * 0.42f, GameUiPalette.ACCENT_PRIMARY)
        val chuteN = tank.gearOf(GearId.CHUTE_PACK)
        val fuelN = tank.gearOf(GearId.DRIVE_FUEL)
        val mirvN = tank.ammoOf(WeaponId.SPLIT_MIRV)
        val heavyN = tank.ammoOf(WeaponId.HEAVY_SHELL)
        val nukeN = tank.ammoOf(WeaponId.TACTICAL_WARHEAD) + tank.ammoOf(WeaponId.MEGATON_CORE)
        val shieldN = tank.gearOf(GearId.BARRIER_DOME) + tank.gearOf(GearId.MIRROR_DOME) + tank.gearOf(GearId.AEGIS_CORE) + tank.gearOf(GearId.BASTION_DOME)
        val summary = "HEAVY SHELLS: $heavyN\nMIRV: $mirvN  |  NUKES: $nukeN\nSHIELDS: $shieldN  |  CHUTES: $chuteN\nFUEL: $fuelN  |  NEXT: R${engine.currentRound + 1}"
        GameUiPrimitives.drawLeftText(batch, font, layout, summary, rx + 14f, cardRect.y + 266f, fontScaleFactor * 0.38f, GameUiPalette.TEXT_PRIMARY)

        GameUiPrimitives.drawCenteredText(batch, font, layout, "AUTO-EQUIP", shopAutoEquipRect.x + rw * 0.5f, shopAutoEquipRect.y + 26f, fontScaleFactor * 0.48f, GameUiPalette.BG_CANVAS)
        GameUiPrimitives.drawCenteredText(batch, font, layout, "READY", shopReadyRect.x + rw * 0.5f, shopReadyRect.y + 27f, fontScaleFactor * 0.54f, GameUiPalette.BG_CANVAS)
        batch.end()
    }

    private fun renderMatchOver(
        batch: SpriteBatch,
        shapes: ShapeRenderer,
        font: BitmapFont,
        worldW: Float,
        worldH: Float,
        engine: CraterEngine,
    ) {
        cardRect.set(worldW * 0.5f - 280f, worldH * 0.5f - 196f, 560f, 392f)
        GameUiPrimitives.drawModalBackdropAndCard(shapes, 0f, 0f, worldW, worldH, cardRect, GameUiPalette.ACCENT_WARN)
        modalPrimaryRect.set(cardRect.x + 40f, cardRect.y + 24f, 230f, 52f)
        modalSecondaryRect.set(cardRect.x + 290f, cardRect.y + 24f, 230f, 52f)

        shapes.begin(ShapeRenderer.ShapeType.Filled)
        GameUiPrimitives.drawButtonFilled(shapes, modalPrimaryRect, GameUiPalette.ACCENT_PRIMARY, GameUiPalette.TEXT_PRIMARY, 10f)
        GameUiPrimitives.drawButtonFilled(shapes, modalSecondaryRect, GameUiPalette.SURFACE_ELEVATED, GameUiPalette.BORDER_SUBTLE, 10f)
        shapes.end()

        batch.begin()
        val cx = cardRect.x + cardRect.w * 0.5f
        val champ = engine.tanks.getOrNull(engine.matchWinnerIndex)
        GameUiPrimitives.drawCenteredText(batch, font, layout, "VICTORY: ${champ?.name ?: "COMMANDER"}", cx, cardRect.y + 354f, fontScaleFactor * 0.78f, GameUiPalette.ACCENT_WARN)
        if (engine.config.campaignStageId > 0 && champ?.isHuman == true) {
            val st = CampaignCatalog.stage(engine.config.campaignStageId)
            val stars = CampaignCatalog.computeCampaignStars(st, champ, true)
            GameUiPrimitives.drawCenteredText(batch, font, layout, "STAGE ${st.stageNumber} CLEARED  -  STARS: ${"*".repeat(stars)}", cx, cardRect.y + 314f, fontScaleFactor * 0.46f, GameUiPalette.ACCENT_SUCCESS)
        } else {
            GameUiPrimitives.drawCenteredText(batch, font, layout, "FINAL STANDINGS (${engine.config.scoringMode.label.uppercase()})", cx, cardRect.y + 314f, fontScaleFactor * 0.44f, GameUiPalette.TEXT_SECONDARY)
        }

        engine.tanks.sortedByDescending { it.score }.forEachIndexed { idx, t ->
            val ry = cardRect.y + 266f - idx * 32f
            rgbToColor(t.colorRgb, 1f, scratchColor)
            val aiReveal = if (!t.isHuman && t.aiPersonality == AiPersonality.MYSTERY) " [${t.resolvedAiPersonality.label}]" else ""
            GameUiPrimitives.drawLeftText(
                batch, font, layout,
                "${idx + 1}. ${t.name}$aiReveal  W:${t.roundWins}  K:${t.kills}  PTS:${t.score}",
                cardRect.x + 36f, ry, fontScaleFactor * 0.39f, scratchColor,
            )
        }

        GameUiPrimitives.drawCenteredText(batch, font, layout, "PLAY AGAIN", modalPrimaryRect.x + 115f, modalPrimaryRect.y + 26f, fontScaleFactor * 0.50f, GameUiPalette.BG_CANVAS)
        GameUiPrimitives.drawCenteredText(batch, font, layout, "MAIN MENU", modalSecondaryRect.x + 115f, modalSecondaryRect.y + 26f, fontScaleFactor * 0.50f)
        batch.end()
    }

    private fun renderSettings(
        batch: SpriteBatch,
        shapes: ShapeRenderer,
        font: BitmapFont,
        worldW: Float,
        worldH: Float,
        save: SaveState,
    ) {
        cardRect.set(worldW * 0.5f - 390f, worldH * 0.5f - 226f, 780f, 452f)
        GameUiPrimitives.drawModalBackdropAndCard(shapes, 0f, 0f, worldW, worldH, cardRect, GameUiPalette.ACCENT_PRIMARY)

        val lx = cardRect.x + 24f
        val rx = cardRect.x + 402f
        val w = 354f
        val h = 48f
        setMusicRect.set(lx, cardRect.y + 324f, w, h)
        setSoundRect.set(lx, cardRect.y + 268f, w, h)
        setHapticsRect.set(lx, cardRect.y + 212f, w, h)
        setTrajRect.set(lx, cardRect.y + 156f, w, h)

        setGhostRect.set(rx, cardRect.y + 324f, w, h)
        setAutoFfRect.set(rx, cardRect.y + 268f, w, h)
        setMotionRect.set(rx, cardRect.y + 212f, w, h)
        setContrastRect.set(rx, cardRect.y + 156f, w, h)

        setResetRect.set(lx, cardRect.y + 32f, 240f, 50f)
        setCloseRect.set(rx + 114f, cardRect.y + 32f, 240f, 50f)

        val pairs = listOf(
            setMusicRect to save.musicEnabled,
            setSoundRect to save.soundEnabled,
            setHapticsRect to save.hapticsEnabled,
            setTrajRect to save.trajectoryPreview,
            setGhostRect to save.ghostShotEnabled,
            setAutoFfRect to save.autoFastForwardAi,
            setMotionRect to save.reducedMotion,
            setContrastRect to save.highContrastSymbols,
        )

        shapes.begin(ShapeRenderer.ShapeType.Filled)
        for ((rect, on) in pairs) {
            GameUiPrimitives.drawButtonFilled(
                shapes, rect,
                GameUiPalette.SURFACE_ELEVATED,
                if (on) GameUiPalette.ACCENT_PRIMARY else GameUiPalette.BORDER_SUBTLE, 10f,
            )
        }
        GameUiPrimitives.drawButtonFilled(shapes, setResetRect, GameUiPalette.SURFACE_ELEVATED, GameUiPalette.ACCENT_DANGER, 10f)
        GameUiPrimitives.drawButtonFilled(shapes, setCloseRect, GameUiPalette.ACCENT_PRIMARY, GameUiPalette.TEXT_PRIMARY, 10f)
        shapes.end()

        batch.begin()
        GameUiPrimitives.drawCenteredText(batch, font, layout, "SETTINGS", cardRect.x + cardRect.w * 0.5f, cardRect.y + cardRect.h - 32f, fontScaleFactor * 0.72f)
        drawToggleText(batch, font, setMusicRect, "MUSIC", save.musicEnabled)
        drawToggleText(batch, font, setSoundRect, "SOUND EFFECTS", save.soundEnabled)
        drawToggleText(batch, font, setHapticsRect, "HAPTICS", save.hapticsEnabled)
        drawToggleText(batch, font, setTrajRect, "TRAJECTORY STUB", save.trajectoryPreview)
        drawToggleText(batch, font, setGhostRect, "GHOST LAST SHOT", save.ghostShotEnabled)
        drawToggleText(batch, font, setAutoFfRect, "AUTO FAST-FWD AI", save.autoFastForwardAi)
        drawToggleText(batch, font, setMotionRect, "REDUCED MOTION", save.reducedMotion)
        drawToggleText(batch, font, setContrastRect, "HIGH CONTRAST", save.highContrastSymbols)

        GameUiPrimitives.drawCenteredText(batch, font, layout, "RESET PROGRESS", setResetRect.x + 120f, setResetRect.y + 25f, fontScaleFactor * 0.44f, GameUiPalette.ACCENT_DANGER)
        GameUiPrimitives.drawCenteredText(batch, font, layout, "DONE", setCloseRect.x + 120f, setCloseRect.y + 25f, fontScaleFactor * 0.50f, GameUiPalette.BG_CANVAS)
        batch.end()
    }

    private fun drawToggleText(batch: SpriteBatch, font: BitmapFont, rect: HitRect, label: String, on: Boolean) {
        GameUiPrimitives.drawLeftText(batch, font, layout, label, rect.x + 16f, rect.y + 24f, fontScaleFactor * 0.42f, GameUiPalette.TEXT_PRIMARY)
        GameUiPrimitives.drawRightText(
            batch, font, layout, if (on) "ON" else "OFF",
            rect.x + rect.w - 16f, rect.y + 24f, fontScaleFactor * 0.44f,
            if (on) GameUiPalette.ACCENT_SUCCESS else GameUiPalette.TEXT_SECONDARY,
        )
    }

    private fun renderResetConfirm(batch: SpriteBatch, shapes: ShapeRenderer, font: BitmapFont, worldW: Float, worldH: Float) {
        cardRect.set(worldW * 0.5f - 230f, worldH * 0.5f - 120f, 460f, 240f)
        GameUiPrimitives.drawModalBackdropAndCard(shapes, 0f, 0f, worldW, worldH, cardRect, GameUiPalette.ACCENT_DANGER)
        modalPrimaryRect.set(cardRect.x + 28f, cardRect.y + 26f, 194f, 50f)
        modalSecondaryRect.set(cardRect.x + 238f, cardRect.y + 26f, 194f, 50f)

        shapes.begin(ShapeRenderer.ShapeType.Filled)
        GameUiPrimitives.drawButtonFilled(shapes, modalPrimaryRect, GameUiPalette.ACCENT_PRIMARY, GameUiPalette.TEXT_PRIMARY, 10f)
        GameUiPrimitives.drawButtonFilled(shapes, modalSecondaryRect, GameUiPalette.ACCENT_DANGER, GameUiPalette.TEXT_PRIMARY, 10f)
        shapes.end()

        batch.begin()
        val cx = cardRect.x + cardRect.w * 0.5f
        GameUiPrimitives.drawCenteredText(batch, font, layout, "RESET ALL PROGRESS?", cx, cardRect.y + 188f, fontScaleFactor * 0.62f, GameUiPalette.ACCENT_DANGER)
        GameUiPrimitives.drawCenteredText(batch, font, layout, "Clears campaign stars and high scores.", cx, cardRect.y + 132f, fontScaleFactor * 0.42f, GameUiPalette.TEXT_SECONDARY)
        GameUiPrimitives.drawCenteredText(batch, font, layout, "CANCEL", modalPrimaryRect.x + 97f, modalPrimaryRect.y + 25f, fontScaleFactor * 0.48f, GameUiPalette.BG_CANVAS)
        GameUiPrimitives.drawCenteredText(batch, font, layout, "RESET", modalSecondaryRect.x + 97f, modalSecondaryRect.y + 25f, fontScaleFactor * 0.48f, GameUiPalette.BG_CANVAS)
        batch.end()
    }

    private fun renderAbout(batch: SpriteBatch, shapes: ShapeRenderer, font: BitmapFont, worldW: Float, worldH: Float) {
        cardRect.set(worldW * 0.5f - 250f, worldH * 0.5f - 196f, 500f, 392f)
        GameUiPrimitives.drawModalBackdropAndCard(shapes, 0f, 0f, worldW, worldH, cardRect, GameUiPalette.ACCENT_PRIMARY)

        val bx = cardRect.x + 40f
        modalPrimaryRect.set(bx, cardRect.y + 146f, 200f, 48f)
        modalSecondaryRect.set(bx + 220f, cardRect.y + 146f, 200f, 48f)
        modalTertiaryRect.set(cardRect.x + 150f, cardRect.y + 26f, 200f, 50f)

        val cx = cardRect.x + cardRect.w * 0.5f

        shapes.begin(ShapeRenderer.ShapeType.Filled)
        GameUiPrimitives.drawRoundedRectFilled(shapes, cx - 132f, cardRect.y + 223f, 264f, 26f, 13f, GameUiPalette.SURFACE_ELEVATED)
        GameUiPrimitives.drawButtonFilled(shapes, modalPrimaryRect, GameUiPalette.ACCENT_WARN, GameUiPalette.BORDER_SUBTLE, 10f)
        GameUiPrimitives.drawButtonFilled(shapes, modalSecondaryRect, GameUiPalette.SURFACE_ELEVATED, GameUiPalette.BORDER_SUBTLE, 10f)
        GameUiPrimitives.drawButtonFilled(shapes, modalTertiaryRect, GameUiPalette.ACCENT_PRIMARY, GameUiPalette.TEXT_PRIMARY, 10f)
        shapes.end()

        batch.begin()
        sprites.happyPuppyLogo?.let { logo ->
            val aspect = logo.width.toFloat() / logo.height.coerceAtLeast(1).toFloat()
            val h = 72f
            batch.draw(logo, cx - (h * aspect) * 0.5f, cardRect.y + 300f, h * aspect, h)
        }
        GameUiPrimitives.drawCenteredText(batch, font, layout, "CRATER COMMAND  v${bridge.appVersionName} (${bridge.appVersionCode})", cx, cardRect.y + 274f, fontScaleFactor * 0.52f)
        GameUiPrimitives.drawCenteredText(batch, font, layout, "Offline - Ad-free - No data collected", cx, cardRect.y + 236f, fontScaleFactor * 0.40f, GameUiPalette.ACCENT_SUCCESS)
        GameUiPrimitives.drawCenteredText(batch, font, layout, "Happy Puppy Apps  |  MIT License", cx, cardRect.y + 114f, fontScaleFactor * 0.44f, GameUiPalette.TEXT_SECONDARY)

        GameUiPrimitives.drawCenteredText(batch, font, layout, "RATE APP", modalPrimaryRect.x + 100f, modalPrimaryRect.y + 24f, fontScaleFactor * 0.44f, GameUiPalette.BG_CANVAS)
        GameUiPrimitives.drawCenteredText(batch, font, layout, "PRIVACY POLICY", modalSecondaryRect.x + 100f, modalSecondaryRect.y + 24f, fontScaleFactor * 0.42f)
        GameUiPrimitives.drawCenteredText(batch, font, layout, "CLOSE", modalTertiaryRect.x + 100f, modalTertiaryRect.y + 25f, fontScaleFactor * 0.48f, GameUiPalette.BG_CANVAS)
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
