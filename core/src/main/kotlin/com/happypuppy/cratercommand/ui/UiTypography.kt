package com.happypuppy.cratercommand.ui

import com.happypuppy.cratercommand.sim.GearId

/**
 * Pure-Kotlin typography tokens and optical vertical centering for `arcade_ui.fnt` (36px BMFont
 * in 48px cells). With `fontScaleFactor = 1.0f` on the 960x540 ExtendViewport (Pixel 10 renders
 * at ~27.43 eqSp per 1.0 scale unit), every token stays <= 1.00f for crisp downsampling.
 */
object UiTypography {
    const val ARCADE_FONT_SCALE_FACTOR: Float = 1.0f
    const val FALLBACK_FONT_SCALE_FACTOR: Float = 1.5f
    const val ATLAS_EM_SIZE_PX: Float = 36f
    const val ATLAS_CELL_HEIGHT_PX: Float = 48f

    // Hero titles (capped <= 1.00f for crisp downsampling)
    const val HERO_SPLASH: Float = 0.96f
    const val HERO_TITLE: Float = 0.94f

    // Screen and modal titles (0.68..0.84 -> 18.6..23.0 sp)
    const val TITLE_PASS_PLAYER: Float = 0.84f
    const val TITLE_PAUSE: Float = 0.80f
    const val TITLE_MODAL: Float = 0.78f
    const val TITLE_SUMMARY: Float = 0.76f
    const val TITLE_WIDE: Float = 0.70f
    const val TITLE_SHOP: Float = 0.68f
    const val ABOUT_APP_NAME: Float = 0.72f

    // Primary CTAs (0.56..0.62 -> 15.4..17.0 sp)
    const val HUD_FIRE: Float = 0.62f
    const val STEPPER_SIGN: Float = 0.62f
    const val CTA_PRIMARY: Float = 0.60f
    const val CTA_PRIMARY_WIDE: Float = 0.56f

    // Rows and secondary buttons (0.50..0.56 -> 13.7..15.4 sp)
    const val BUTTON_SECONDARY: Float = 0.54f
    const val ROW_LABEL: Float = 0.52f
    const val ROW_VALUE: Float = 0.52f
    const val BUTTON_COMPACT: Float = 0.50f

    // Subtitles, body, trust pill, shop details (0.42..0.48 -> 11.5..13.2 sp)
    const val SHOP_ITEM_TITLE: Float = 0.48f
    const val SUBTITLE: Float = 0.46f
    const val SHOP_TAB: Float = 0.46f
    const val ABOUT_VERSION: Float = 0.46f
    const val ABOUT_TRUST: Float = 0.46f
    const val ABOUT_FOOTER: Float = 0.46f
    const val BODY: Float = 0.44f
    const val SHOP_ITEM_SUBTITLE: Float = 0.44f
    const val SHOP_LOADOUT_BODY: Float = 0.42f

    // HUD & battlefield tags (0.40..0.48 -> 11.0..13.2 sp)
    const val HUD_TOP_BTN: Float = 0.48f
    const val HUD_STEPPER: Float = 0.48f
    const val HUD_TOP_BAR: Float = 0.46f
    const val HUD_WIND_BAR: Float = 0.44f
    const val HUD_GEAR_BTN: Float = 0.44f
    const val HUD_READOUT: Float = 0.44f
    const val HUD_DRAWER_ITEM: Float = 0.42f
    const val HUD_AMMO: Float = 0.40f
    const val BATTLEFIELD_TANK_TAG: Float = 0.50f

    /**
     * `arcade_ui.fnt` packs 26px capital ink inside 48px tall cells (`yoffset=-1`, `base=36`),
     * which causes libGDX `drawY = centerY + layout.height * 0.5f` to render caps below the
     * requested vertical center. Shifting drawY upward by `CAP_OPTICAL_OFFSET * scale` centers
     * capital glyph ink inside buttons, rows, and pills.
     */
    const val CAP_OPTICAL_OFFSET: Float = 10f

    fun opticalYOffset(scale: Float): Float = CAP_OPTICAL_OFFSET * scale

    fun compactShopGearSummary(gearId: GearId): String = when (gearId) {
        GearId.CHUTE_PACK -> "Stops fall dmg"
        GearId.DRIVE_FUEL -> "Move & climb"
        GearId.POWER_CELL -> "+20 power cap"
        GearId.BARRIER_DOME -> "65 HP shield"
        GearId.MAG_DEFLECTOR -> "Curves shells"
        GearId.MIRROR_DOME -> "90 HP ricochet"
        GearId.BASTION_DOME -> "150 HP shield"
        GearId.AEGIS_CORE -> "140 HP + laser"
        GearId.HEAT_GUIDANCE -> "Heat-seeking"
        GearId.CONTACT_TRIGGER -> "Touch trigger"
    }

    fun compactWeatherLabel(weatherName: String): String = when (weatherName) {
        "CLEAR" -> ""
        "CROSSWIND_GUST" -> " | GUST"
        "ION_STATIC" -> " | ION"
        "ASH_FALL" -> " | ASH"
        else -> " | $weatherName"
    }
}

/**
 * Pure-Kotlin layout calculators for every modal and HUD overlay so rendering code and JVM
 * glyph-fit / touch-target tests share a single geometric source of truth.
 */
object CraterUiLayout {

    private fun safeCenterCard(
        desiredW: Float,
        desiredH: Float,
        worldW: Float,
        worldH: Float,
        safeTop: Float,
        safeBottom: Float,
        safeLeft: Float,
        safeRight: Float,
    ): HitRect {
        val availW = (worldW - safeLeft - safeRight).coerceAtLeast(320f)
        val availH = (worldH - safeTop - safeBottom).coerceAtLeast(240f)
        val w = desiredW.coerceAtMost(availW)
        val h = desiredH.coerceAtMost(availH)
        val x = safeLeft + (availW - w) * 0.5f
        val y = safeBottom + (availH - h) * 0.5f
        return HitRect(x, y, w, h)
    }

    data class TitleGeometry(
        val card: HitRect,
        val heroY: Float,
        val subtitleY: Float,
        val statsY: Float,
        val playBlitz: HitRect,
        val campaign: HitRect,
        val custom: HitRect,
        val settings: HitRect,
        val about: HitRect,
        val footerY: Float,
    )

    fun title(
        worldW: Float,
        worldH: Float,
        safeTop: Float = 0f,
        safeBottom: Float = 0f,
        safeLeft: Float = 0f,
        safeRight: Float = 0f,
    ): TitleGeometry {
        val card = safeCenterCard(560f, 468f, worldW, worldH, safeTop, safeBottom, safeLeft, safeRight)
        val cx = card.x + card.w * 0.5f
        return TitleGeometry(
            card = card,
            heroY = card.y + 414f,
            subtitleY = card.y + 368f,
            statsY = card.y + 334f,
            playBlitz = HitRect(cx - 240f, card.y + 244f, 480f, 64f),
            campaign = HitRect(cx - 240f, card.y + 168f, 234f, 64f),
            custom = HitRect(cx + 6f, card.y + 168f, 234f, 64f),
            settings = HitRect(cx - 240f, card.y + 92f, 234f, 64f),
            about = HitRect(cx + 6f, card.y + 92f, 234f, 64f),
            footerY = card.y + 44f,
        )
    }

    data class SettingsGeometry(
        val card: HitRect,
        val titleY: Float,
        val closeX: HitRect,
        val music: HitRect,
        val sound: HitRect,
        val haptics: HitRect,
        val trajectory: HitRect,
        val ghost: HitRect,
        val autoFf: HitRect,
        val reducedMotion: HitRect,
        val highContrast: HitRect,
        val reset: HitRect,
        val done: HitRect,
    )

    fun settings(
        worldW: Float,
        worldH: Float,
        safeTop: Float = 0f,
        safeBottom: Float = 0f,
        safeLeft: Float = 0f,
        safeRight: Float = 0f,
    ): SettingsGeometry {
        val card = safeCenterCard(820f, 496f, worldW, worldH, safeTop, safeBottom, safeLeft, safeRight)
        val lx = card.x + 24f
        val rx = card.x + card.w * 0.5f + 12f
        val w = (card.w - 72f) * 0.5f
        val closeSize = if (card.h >= 480f) 64f else 52f
        val closeX = HitRect(card.x + card.w - 12f - closeSize, card.y + card.h - 10f - closeSize, closeSize, closeSize)
        val reset = HitRect(lx, card.y + 16f, 260f, 64f)
        val done = HitRect(card.x + card.w - 24f - 260f, card.y + 16f, 260f, 64f)
        val rowGap = 8f
        val rowsBottom = reset.y + reset.h + 12f
        val rowsTop = closeX.y - 10f
        val h = (((rowsTop - rowsBottom) - rowGap * 3f) / 4f).coerceIn(48f, 64f)
        val totalRowsH = h * 4f + rowGap * 3f
        val startBottom = rowsBottom + ((rowsTop - rowsBottom) - totalRowsH) * 0.5f
        val y3 = startBottom
        val y2 = y3 + h + rowGap
        val y1 = y2 + h + rowGap
        val y0 = y1 + h + rowGap
        return SettingsGeometry(
            card = card,
            titleY = closeX.centerY,
            closeX = closeX,
            music = HitRect(lx, y0, w, h),
            sound = HitRect(lx, y1, w, h),
            haptics = HitRect(lx, y2, w, h),
            trajectory = HitRect(lx, y3, w, h),
            ghost = HitRect(rx, y0, w, h),
            autoFf = HitRect(rx, y1, w, h),
            reducedMotion = HitRect(rx, y2, w, h),
            highContrast = HitRect(rx, y3, w, h),
            reset = reset,
            done = done,
        )
    }

    data class AboutGeometry(
        val card: HitRect,
        val closeX: HitRect,
        val logoBottomY: Float,
        val logoH: Float,
        val appNameY: Float,
        val versionY: Float,
        val trustPill: HitRect,
        val rate: HitRect,
        val privacy: HitRect,
        val footerY: Float,
        val close: HitRect,
    )

    fun about(
        worldW: Float,
        worldH: Float,
        safeTop: Float = 0f,
        safeBottom: Float = 0f,
        safeLeft: Float = 0f,
        safeRight: Float = 0f,
    ): AboutGeometry {
        val card = safeCenterCard(580f, 480f, worldW, worldH, safeTop, safeBottom, safeLeft, safeRight)
        val cx = card.x + card.w * 0.5f
        val left = cx - 228f
        return AboutGeometry(
            card = card,
            closeX = HitRect(card.x + card.w - 76f, card.y + card.h - 76f, 64f, 64f),
            logoBottomY = card.y + 382f,
            logoH = 72f,
            appNameY = card.y + 354f,
            versionY = card.y + 320f,
            trustPill = HitRect(left, card.y + 260f, 456f, 38f),
            rate = HitRect(left, card.y + 176f, 222f, 64f),
            privacy = HitRect(left + 234f, card.y + 176f, 222f, 64f),
            footerY = card.y + 132f,
            close = HitRect(cx - 120f, card.y + 24f, 240f, 64f),
        )
    }

    data class ResetConfirmGeometry(
        val card: HitRect,
        val titleY: Float,
        val bodyY: Float,
        val cancel: HitRect,
        val confirm: HitRect,
    )

    fun resetConfirm(
        worldW: Float,
        worldH: Float,
        safeTop: Float = 0f,
        safeBottom: Float = 0f,
        safeLeft: Float = 0f,
        safeRight: Float = 0f,
    ): ResetConfirmGeometry {
        val card = safeCenterCard(500f, 280f, worldW, worldH, safeTop, safeBottom, safeLeft, safeRight)
        return ResetConfirmGeometry(
            card = card,
            titleY = card.y + 224f,
            bodyY = card.y + 162f,
            cancel = HitRect(card.x + 32f, card.y + 28f, 208f, 64f),
            confirm = HitRect(card.x + 260f, card.y + 28f, 208f, 64f),
        )
    }

    data class PauseGeometry(
        val card: HitRect,
        val titleY: Float,
        val resume: HitRect,
        val settings: HitRect,
        val restart: HitRect,
        val mainMenu: HitRect,
    )

    fun pause(
        worldW: Float,
        worldH: Float,
        safeTop: Float = 0f,
        safeBottom: Float = 0f,
        safeLeft: Float = 0f,
        safeRight: Float = 0f,
    ): PauseGeometry {
        val card = safeCenterCard(420f, 428f, worldW, worldH, safeTop, safeBottom, safeLeft, safeRight)
        val bx = card.x + 40f
        val bw = 340f
        return PauseGeometry(
            card = card,
            titleY = card.y + 374f,
            resume = HitRect(bx, card.y + 260f, bw, 64f),
            settings = HitRect(bx, card.y + 184f, bw, 64f),
            restart = HitRect(bx, card.y + 108f, bw, 64f),
            mainMenu = HitRect(bx, card.y + 32f, bw, 64f),
        )
    }

    data class PassCurtainGeometry(
        val card: HitRect,
        val headerY: Float,
        val playerY: Float,
        val subtitleY: Float,
        val ready: HitRect,
    )

    fun passCurtain(
        worldW: Float,
        worldH: Float,
        safeTop: Float = 0f,
        safeBottom: Float = 0f,
        safeLeft: Float = 0f,
        safeRight: Float = 0f,
    ): PassCurtainGeometry {
        val card = safeCenterCard(520f, 320f, worldW, worldH, safeTop, safeBottom, safeLeft, safeRight)
        return PassCurtainGeometry(
            card = card,
            headerY = card.y + 268f,
            playerY = card.y + 214f,
            subtitleY = card.y + 156f,
            ready = HitRect(card.x + 90f, card.y + 34f, 340f, 64f),
        )
    }

    data class CampaignGeometry(
        val card: HitRect,
        val titleX: Float,
        val titleY: Float,
        val stages: List<HitRect>,
        val back: HitRect,
    )

    fun campaign(
        worldW: Float,
        worldH: Float,
        safeTop: Float = 0f,
        safeBottom: Float = 0f,
        safeLeft: Float = 0f,
        safeRight: Float = 0f,
    ): CampaignGeometry {
        val card = safeCenterCard(840f, 492f, worldW, worldH, safeTop, safeBottom, safeLeft, safeRight)
        val cols = 5
        val gap = 10f
        val padX = 20f
        val btnW = (card.w - padX * 2f - gap * (cols - 1)) / cols
        val titleY = card.y + card.h - 28f
        val back = HitRect(card.x + card.w - 176f, card.y + 16f, 156f, 64f)
        val gridTop = card.y + card.h - 54f
        val gridBottom = back.y + back.h + 14f
        val btnH = (((gridTop - gridBottom) - gap * 2f) / 3f).coerceIn(64f, 84f)
        val startX = card.x + padX
        val topY = gridTop - btnH
        val stages = List(15) { i ->
            val r = i / cols
            val c = i % cols
            HitRect(startX + c * (btnW + gap), topY - r * (btnH + gap), btnW, btnH)
        }
        return CampaignGeometry(
            card = card,
            titleX = card.x + 22f,
            titleY = titleY,
            stages = stages,
            back = back,
        )
    }

    data class MatchSetupGeometry(
        val card: HitRect,
        val titleX: Float,
        val titleY: Float,
        val presets: List<HitRect>,
        val minusPlayer: HitRect,
        val plusPlayer: HitRect,
        val countCenterX: Float,
        val slots: List<HitRect>,
        val turnMode: HitRect,
        val biome: HitRect,
        val wallMode: HitRect,
        val dirtToggle: HitRect,
        val weatherToggle: HitRect,
        val marketToggle: HitRect,
        val back: HitRect,
        val startBattle: HitRect,
    )

    fun matchSetup(
        worldW: Float,
        worldH: Float,
        safeTop: Float = 0f,
        safeBottom: Float = 0f,
        safeLeft: Float = 0f,
        safeRight: Float = 0f,
    ): MatchSetupGeometry {
        val card = safeCenterCard(860f, 504f, worldW, worldH, safeTop, safeBottom, safeLeft, safeRight)
        val padX = 16f
        val innerW = card.w - padX * 2f
        val lx = card.x + padX
        val titleY = card.y + card.h - 24f
        val presetGap = 8f
        val presetW = (innerW - presetGap * 4f) / 5f
        val presetH = if (card.h >= 496f) 64f else 52f
        val presetY = card.y + card.h - 46f - presetH
        val presets = List(5) { i -> HitRect(lx + i * (presetW + presetGap), presetY, presetW, presetH) }

        val colGap = 16f
        val leftColW = (innerW - colGap) * 0.5f
        val countH = if (card.h >= 496f) 64f else 52f
        val countY = presetY - 12f - countH
        val minusPlayer = HitRect(lx, countY, countH, countH)
        val plusPlayer = HitRect(lx + 212f, countY, countH, countH)

        val slotGapX = 8f
        val slotGapY = if (card.h >= 496f) 10f else 8f
        val slotW = (leftColW - slotGapX) * 0.5f
        val slotsAvailH = (countY - 10f) - (card.y + 16f)
        val slotH = ((slotsAvailH - slotGapY * 2f) / 3f).coerceIn(56f, 64f)
        val slotsTopY = countY - 10f - slotH
        val slots = List(6) { i ->
            val r = i / 2
            val c = i % 2
            HitRect(lx + c * (slotW + slotGapX), slotsTopY - r * (slotH + slotGapY), slotW, slotH)
        }

        val rx = lx + leftColW + colGap
        val rw = card.x + card.w - padX - rx
        val toggleGap = 8f
        val toggleW = (rw - toggleGap * 2f) / 3f
        val backW = (rw * 0.40f).coerceAtLeast(148f)
        val startGap = 10f
        val startW = rw - backW - startGap
        val back = HitRect(rx, card.y + 16f, backW, 64f)
        val startBattle = HitRect(rx + backW + startGap, card.y + 16f, startW, 64f)

        val optGap = 8f
        val optBottom = back.y + back.h + 10f
        val optTop = presetY - 12f
        val optH = (((optTop - optBottom) - optGap * 3f) / 4f).coerceIn(48f, 60f)
        val togglesY = optBottom
        val wallY = togglesY + optH + optGap
        val biomeY = wallY + optH + optGap
        val turnY = biomeY + optH + optGap

        return MatchSetupGeometry(
            card = card,
            titleX = lx + 2f,
            titleY = titleY,
            presets = presets,
            minusPlayer = minusPlayer,
            plusPlayer = plusPlayer,
            countCenterX = lx + countH + (212f - countH) * 0.5f,
            slots = slots,
            turnMode = HitRect(rx, turnY, rw, optH),
            biome = HitRect(rx, biomeY, rw, optH),
            wallMode = HitRect(rx, wallY, rw, optH),
            dirtToggle = HitRect(rx, togglesY, toggleW, optH),
            weatherToggle = HitRect(rx + toggleW + toggleGap, togglesY, toggleW, optH),
            marketToggle = HitRect(rx + (toggleW + toggleGap) * 2f, togglesY, toggleW, optH),
            back = back,
            startBattle = startBattle,
        )
    }

    data class ArmoryShopGeometry(
        val card: HitRect,
        val titleX: Float,
        val titleY: Float,
        val tabs: List<HitRect>,
        val items: List<HitRect>,
        val itemTitleOffsetY: Float,
        val itemSubtitleOffsetY: Float,
        val sidebar: HitRect,
        val loadoutHeaderY: Float,
        val loadoutBodyX: Float,
        val loadoutBodyY: Float,
        val autoEquip: HitRect,
        val ready: HitRect,
    )

    fun armoryShop(
        worldW: Float,
        worldH: Float,
        safeTop: Float = 0f,
        safeBottom: Float = 0f,
        safeLeft: Float = 0f,
        safeRight: Float = 0f,
    ): ArmoryShopGeometry {
        val card = safeCenterCard(928f, 504f, worldW, worldH, safeTop, safeBottom, safeLeft, safeRight)
        val padX = 14f
        val gx0 = card.x + padX
        val sidebarW = if (card.w >= 900f) 224f else 206f
        val sidebarGap = 14f
        val gridW = card.w - padX * 2f - sidebarW - sidebarGap

        val titleY = card.y + card.h - 22f
        val tabGap = 6f
        val tabW = (gridW - tabGap * 4f) / 5f
        val tabH = if (card.h >= 496f) 52f else 48f
        val tabY = card.y + card.h - 42f - tabH
        val tabs = List(5) { i -> HitRect(gx0 + i * (tabW + tabGap), tabY, tabW, tabH) }

        val itemGapX = 10f
        val itemW = (gridW - itemGapX) * 0.5f
        val itemsTop = tabY - 8f
        val itemsBottom = card.y + 14f
        val itemsAvailH = itemsTop - itemsBottom
        val itemGapY = if (itemsAvailH >= 384f) 8f else 6f
        val itemH = ((itemsAvailH - itemGapY * 4f) / 5f).coerceIn(56f, 70f)
        val gy0 = itemsTop - itemH
        val items = List(10) { i ->
            val r = i / 2
            val c = i % 2
            HitRect(gx0 + c * (itemW + itemGapX), gy0 - r * (itemH + itemGapY), itemW, itemH)
        }

        val rx = gx0 + gridW + sidebarGap
        val ready = HitRect(rx, card.y + 14f, sidebarW, 64f)
        val autoEquip = HitRect(rx, ready.y + ready.h + 10f, sidebarW, 64f)
        val sidebarY = autoEquip.y + autoEquip.h + 10f
        val sidebarH = (itemsTop - sidebarY).coerceAtLeast(160f)
        return ArmoryShopGeometry(
            card = card,
            titleX = gx0 + 2f,
            titleY = titleY,
            tabs = tabs,
            items = items,
            itemTitleOffsetY = itemH * 0.70f,
            itemSubtitleOffsetY = itemH * 0.30f,
            sidebar = HitRect(rx, sidebarY, sidebarW, sidebarH),
            loadoutHeaderY = sidebarY + sidebarH - 26f,
            loadoutBodyX = rx + 10f,
            loadoutBodyY = sidebarY + sidebarH * 0.44f,
            autoEquip = autoEquip,
            ready = ready,
        )
    }

    data class RoundSummaryGeometry(
        val card: HitRect,
        val titleY: Float,
        val subtitleY: Float,
        val rowsStartY: Float,
        val rowStep: Float,
        val rowX: Float,
        val openArmory: HitRect,
    )

    fun roundSummary(
        worldW: Float,
        worldH: Float,
        safeTop: Float = 0f,
        safeBottom: Float = 0f,
        safeLeft: Float = 0f,
        safeRight: Float = 0f,
    ): RoundSummaryGeometry {
        val card = safeCenterCard(620f, 432f, worldW, worldH, safeTop, safeBottom, safeLeft, safeRight)
        return RoundSummaryGeometry(
            card = card,
            titleY = card.y + 390f,
            subtitleY = card.y + 348f,
            rowsStartY = card.y + 300f,
            rowStep = 34f,
            rowX = card.x + 36f,
            openArmory = HitRect(card.x + 140f, card.y + 24f, 340f, 64f),
        )
    }

    data class MatchOverGeometry(
        val card: HitRect,
        val titleY: Float,
        val subtitleY: Float,
        val rowsStartY: Float,
        val rowStep: Float,
        val rowX: Float,
        val playAgain: HitRect,
        val mainMenu: HitRect,
    )

    fun matchOver(
        worldW: Float,
        worldH: Float,
        safeTop: Float = 0f,
        safeBottom: Float = 0f,
        safeLeft: Float = 0f,
        safeRight: Float = 0f,
    ): MatchOverGeometry {
        val card = safeCenterCard(640f, 440f, worldW, worldH, safeTop, safeBottom, safeLeft, safeRight)
        return MatchOverGeometry(
            card = card,
            titleY = card.y + 398f,
            subtitleY = card.y + 356f,
            rowsStartY = card.y + 306f,
            rowStep = 34f,
            rowX = card.x + 36f,
            playAgain = HitRect(card.x + 48f, card.y + 24f, 260f, 64f),
            mainMenu = HitRect(card.x + 332f, card.y + 24f, 260f, 64f),
        )
    }

    data class TopHudGeometry(
        val topBarY: Float,
        val topBarH: Float,
        val ffBtn: HitRect,
        val camBtn: HitRect,
        val pauseBtn: HitRect,
        val fitBtn: HitRect,
        val modePill: HitRect,
        val tankHeaderX: Float,
        val windCenterX: Float,
    )

    fun topHud(
        worldW: Float,
        worldH: Float,
        safeTop: Float,
        safeLeft: Float,
        safeRight: Float,
    ): TopHudGeometry {
        val topBarH = 68f
        val topBarY = worldH - safeTop - topBarH
        val pauseBtn = HitRect(worldW - safeRight - 76f, topBarY + 2f, 64f, 64f)
        val camBtn = HitRect(pauseBtn.x - 102f, topBarY + 2f, 94f, 64f)
        val ffBtn = HitRect(camBtn.x - 82f, topBarY + 2f, 74f, 64f)
        val fitBtn = HitRect(worldW - safeRight - 104f, topBarY - 72f, 92f, 64f)
        val modePillW = 396f
        val modePill = HitRect((worldW - modePillW) * 0.5f, topBarY - 72f, modePillW, 64f)
        val tankHeaderX = safeLeft + 34f
        val leftZoneEnd = tankHeaderX + 318f
        val rightZoneStart = ffBtn.x - 10f
        val windCenterX = ((leftZoneEnd + rightZoneStart) * 0.5f)
            .coerceIn(leftZoneEnd + 90f, rightZoneStart - 90f)
        return TopHudGeometry(
            topBarY = topBarY,
            topBarH = topBarH,
            ffBtn = ffBtn,
            camBtn = camBtn,
            pauseBtn = pauseBtn,
            fitBtn = fitBtn,
            modePill = modePill,
            tankHeaderX = tankHeaderX,
            windCenterX = windCenterX,
        )
    }

    data class BottomRailGeometry(
        val railTopY: Float,
        val hudBottomY: Float,
        val compact: Boolean,
        val gearElevated: Boolean,
        val fuelElevated: Boolean,
        val ammo: HitRect,
        val guide: HitRect,
        val fuse: HitRect,
        val angMinus5: HitRect,
        val angMinus1: HitRect,
        val angPlus1: HitRect,
        val angPlus5: HitRect,
        val pwrMinus25: HitRect,
        val pwrMinus5: HitRect,
        val pwrPlus5: HitRect,
        val pwrPlus25: HitRect,
        val driveLeft: HitRect,
        val driveRight: HitRect,
        val fire: HitRect,
    )

    fun bottomRail(
        worldW: Float,
        worldH: Float,
        safeTop: Float,
        safeBottom: Float,
        safeLeft: Float,
        safeRight: Float,
        hasGear: Boolean,
        hasFuel: Boolean,
    ): BottomRailGeometry {
        val baseY = safeBottom + 6f
        val btnH = 60f
        val railTopY = baseY + 68f
        val hudBottomY = worldH - safeTop - 68f

        val margin = 12f
        val leftX = safeLeft + margin
        val rightX = worldW - safeRight - margin
        val usableW = (rightX - leftX).coerceAtLeast(480f)

        val normalRequired = 142f +
            (if (hasGear) 10f + 50f + 6f + 50f + 10f else 14f) +
            (48f * 4 + 6f * 2 + 68f) * 2 + 14f +
            (if (hasFuel) 48f * 2 + 6f + 10f else 10f) +
            100f
        val compact = usableW < normalRequired

        val ammoW = if (compact) 124f else 142f
        val fireW = if (compact) 82f else 100f
        val gearW = if (compact) 48f else 50f
        val stepW = 48f
        val readoutW = if (compact) 50f else 68f
        val gap = if (compact) 2f else 6f
        val sectionGap = if (compact) 4f else 10f
        val deckGap = if (compact) 6f else 14f

        val ammo = HitRect(leftX, baseY, ammoW, btnH)
        val fire = HitRect(rightX - fireW, baseY, fireW, 64f)
        var driveRight = HitRect(fire.x - sectionGap - stepW, baseY, stepW, btnH)
        var driveLeft = HitRect(driveRight.x - gap - stepW, baseY, stepW, btnH)
        var guide = HitRect(ammo.x + ammo.w + sectionGap, baseY, gearW, btnH)
        var fuse = HitRect(guide.x + guide.w + gap, baseY, gearW, btnH)

        val deckW = stepW * 4 + gap * 2 + readoutW
        val totalDecksW = deckW * 2 + deckGap

        var gearElevated = false
        var fuelElevated = false
        var centerLeft = if (hasGear) fuse.x + fuse.w + sectionGap else ammo.x + ammo.w + deckGap
        var centerRight = if (hasFuel) driveLeft.x - sectionGap else fire.x - sectionGap

        val secondaryY = railTopY + 8f
        if (hasGear && totalDecksW > (centerRight - centerLeft)) {
            gearElevated = true
            guide = HitRect(ammo.x, secondaryY, gearW, btnH)
            fuse = HitRect(guide.x + gearW + gap, secondaryY, gearW, btnH)
            centerLeft = ammo.x + ammo.w + deckGap
        }
        if (hasFuel && totalDecksW > (centerRight - centerLeft)) {
            fuelElevated = true
            driveRight = HitRect(fire.x + fire.w - stepW, secondaryY, stepW, btnH)
            driveLeft = HitRect(driveRight.x - gap - stepW, secondaryY, stepW, btnH)
            centerRight = fire.x - sectionGap
        }

        val decksStart = (centerLeft + (centerRight - centerLeft - totalDecksW) * 0.5f)
            .coerceAtLeast(centerLeft)

        val angMinus5 = HitRect(decksStart, baseY, stepW, btnH)
        val angMinus1 = HitRect(angMinus5.x + stepW + gap, baseY, stepW, btnH)
        val angPlus1 = HitRect(angMinus1.x + stepW + readoutW, baseY, stepW, btnH)
        val angPlus5 = HitRect(angPlus1.x + stepW + gap, baseY, stepW, btnH)

        val pwrMinus25 = HitRect(angPlus5.x + stepW + deckGap, baseY, stepW, btnH)
        val pwrMinus5 = HitRect(pwrMinus25.x + stepW + gap, baseY, stepW, btnH)
        val pwrPlus5 = HitRect(pwrMinus5.x + stepW + readoutW, baseY, stepW, btnH)
        val pwrPlus25 = HitRect(pwrPlus5.x + stepW + gap, baseY, stepW, btnH)

        return BottomRailGeometry(
            railTopY = railTopY,
            hudBottomY = hudBottomY,
            compact = compact,
            gearElevated = gearElevated,
            fuelElevated = fuelElevated,
            ammo = ammo,
            guide = guide,
            fuse = fuse,
            angMinus5 = angMinus5,
            angMinus1 = angMinus1,
            angPlus1 = angPlus1,
            angPlus5 = angPlus5,
            pwrMinus25 = pwrMinus25,
            pwrMinus5 = pwrMinus5,
            pwrPlus5 = pwrPlus5,
            pwrPlus25 = pwrPlus25,
            driveLeft = driveLeft,
            driveRight = driveRight,
            fire = fire,
        )
    }
}
