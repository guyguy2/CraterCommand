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

    fun title(worldW: Float, worldH: Float): TitleGeometry {
        val card = HitRect(worldW * 0.5f - 280f, worldH * 0.5f - 212f, 560f, 424f)
        val cx = card.x + card.w * 0.5f
        return TitleGeometry(
            card = card,
            heroY = card.y + 374f,
            subtitleY = card.y + 332f,
            statsY = card.y + 302f,
            playBlitz = HitRect(cx - 240f, card.y + 226f, 480f, 56f),
            campaign = HitRect(cx - 240f, card.y + 160f, 234f, 52f),
            custom = HitRect(cx + 6f, card.y + 160f, 234f, 52f),
            settings = HitRect(cx - 240f, card.y + 94f, 234f, 52f),
            about = HitRect(cx + 6f, card.y + 94f, 234f, 52f),
            footerY = card.y + 46f,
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

    fun settings(worldW: Float, worldH: Float): SettingsGeometry {
        val card = HitRect(worldW * 0.5f - 410f, worldH * 0.5f - 236f, 820f, 472f)
        val lx = card.x + 24f
        val rx = card.x + 422f
        val w = 374f
        val h = 52f
        return SettingsGeometry(
            card = card,
            titleY = card.y + card.h - 36f,
            closeX = HitRect(card.x + card.w - 60f, card.y + card.h - 60f, 48f, 48f),
            music = HitRect(lx, card.y + 340f, w, h),
            sound = HitRect(lx, card.y + 276f, w, h),
            haptics = HitRect(lx, card.y + 212f, w, h),
            trajectory = HitRect(lx, card.y + 148f, w, h),
            ghost = HitRect(rx, card.y + 340f, w, h),
            autoFf = HitRect(rx, card.y + 276f, w, h),
            reducedMotion = HitRect(rx, card.y + 212f, w, h),
            highContrast = HitRect(rx, card.y + 148f, w, h),
            reset = HitRect(lx, card.y + 32f, 260f, 54f),
            done = HitRect(rx + 114f, card.y + 32f, 260f, 54f),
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

    fun about(worldW: Float, worldH: Float): AboutGeometry {
        val card = HitRect(worldW * 0.5f - 270f, worldH * 0.5f - 218f, 540f, 436f)
        val cx = card.x + card.w * 0.5f
        val left = cx - 228f
        return AboutGeometry(
            card = card,
            closeX = HitRect(card.x + card.w - 60f, card.y + card.h - 60f, 48f, 48f),
            logoBottomY = card.y + 344f,
            logoH = 72f,
            appNameY = card.y + 318f,
            versionY = card.y + 286f,
            trustPill = HitRect(left, card.y + 230f, 456f, 38f),
            rate = HitRect(left, card.y + 158f, 222f, 50f),
            privacy = HitRect(left + 234f, card.y + 158f, 222f, 50f),
            footerY = card.y + 120f,
            close = HitRect(cx - 120f, card.y + 24f, 240f, 52f),
        )
    }

    data class ResetConfirmGeometry(
        val card: HitRect,
        val titleY: Float,
        val bodyY: Float,
        val cancel: HitRect,
        val confirm: HitRect,
    )

    fun resetConfirm(worldW: Float, worldH: Float): ResetConfirmGeometry {
        val card = HitRect(worldW * 0.5f - 250f, worldH * 0.5f - 130f, 500f, 260f)
        return ResetConfirmGeometry(
            card = card,
            titleY = card.y + 206f,
            bodyY = card.y + 148f,
            cancel = HitRect(card.x + 32f, card.y + 30f, 208f, 52f),
            confirm = HitRect(card.x + 260f, card.y + 30f, 208f, 52f),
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

    fun pause(worldW: Float, worldH: Float): PauseGeometry {
        val card = HitRect(worldW * 0.5f - 210f, worldH * 0.5f - 184f, 420f, 368f)
        val bx = card.x + 40f
        val bw = 340f
        return PauseGeometry(
            card = card,
            titleY = card.y + 324f,
            resume = HitRect(bx, card.y + 230f, bw, 52f),
            settings = HitRect(bx, card.y + 166f, bw, 52f),
            restart = HitRect(bx, card.y + 102f, bw, 52f),
            mainMenu = HitRect(bx, card.y + 38f, bw, 52f),
        )
    }

    data class PassCurtainGeometry(
        val card: HitRect,
        val headerY: Float,
        val playerY: Float,
        val subtitleY: Float,
        val ready: HitRect,
    )

    fun passCurtain(worldW: Float, worldH: Float): PassCurtainGeometry {
        val card = HitRect(worldW * 0.5f - 260f, worldH * 0.5f - 152f, 520f, 304f)
        return PassCurtainGeometry(
            card = card,
            headerY = card.y + 252f,
            playerY = card.y + 200f,
            subtitleY = card.y + 144f,
            ready = HitRect(card.x + 90f, card.y + 36f, 340f, 56f),
        )
    }

    data class CampaignGeometry(
        val card: HitRect,
        val titleX: Float,
        val titleY: Float,
        val stages: List<HitRect>,
        val back: HitRect,
    )

    fun campaign(worldW: Float, worldH: Float): CampaignGeometry {
        val card = HitRect(worldW * 0.5f - 420f, worldH * 0.5f - 238f, 840f, 476f)
        val cols = 5
        val btnW = 152f
        val btnH = 84f
        val gap = 10f
        val startX = card.x + 20f
        val topY = card.y + 324f
        val stages = List(15) { i ->
            val r = i / cols
            val c = i % cols
            HitRect(startX + c * (btnW + gap), topY - r * (btnH + gap), btnW, btnH)
        }
        return CampaignGeometry(
            card = card,
            titleX = card.x + 22f,
            titleY = card.y + card.h - 32f,
            stages = stages,
            back = HitRect(card.x + card.w - 170f, card.y + 22f, 150f, 52f),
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

    fun matchSetup(worldW: Float, worldH: Float): MatchSetupGeometry {
        val card = HitRect(worldW * 0.5f - 442f, worldH * 0.5f - 254f, 884f, 508f)
        val lx = card.x + 17f
        val presetY = card.y + 414f
        val presets = List(5) { i -> HitRect(lx + i * 172f, presetY, 162f, 48f) }
        val minusPlayer = HitRect(lx, card.y + 356f, 48f, 48f)
        val plusPlayer = HitRect(lx + 180f, card.y + 356f, 48f, 48f)
        val slots = List(6) { i -> HitRect(lx, card.y + 296f - i * 54f, 408f, 48f) }

        val rx = card.x + 445f
        val rw = 422f
        return MatchSetupGeometry(
            card = card,
            titleX = lx + 2f,
            titleY = card.y + card.h - 26f,
            presets = presets,
            minusPlayer = minusPlayer,
            plusPlayer = plusPlayer,
            countCenterX = lx + 114f,
            slots = slots,
            turnMode = HitRect(rx, card.y + 356f, rw, 48f),
            biome = HitRect(rx, card.y + 296f, rw, 48f),
            wallMode = HitRect(rx, card.y + 236f, rw, 48f),
            dirtToggle = HitRect(rx, card.y + 176f, 134f, 48f),
            weatherToggle = HitRect(rx + 144f, card.y + 176f, 134f, 48f),
            marketToggle = HitRect(rx + 288f, card.y + 176f, 134f, 48f),
            back = HitRect(rx, card.y + 26f, 166f, 54f),
            startBattle = HitRect(rx + 178f, card.y + 26f, 244f, 54f),
        )
    }

    data class ArmoryShopGeometry(
        val card: HitRect,
        val titleX: Float,
        val titleY: Float,
        val tabs: List<HitRect>,
        val items: List<HitRect>,
        val sidebar: HitRect,
        val loadoutHeaderY: Float,
        val loadoutBodyX: Float,
        val loadoutBodyY: Float,
        val autoEquip: HitRect,
        val ready: HitRect,
    )

    fun armoryShop(worldW: Float, worldH: Float): ArmoryShopGeometry {
        val card = HitRect(worldW * 0.5f - 466f, worldH * 0.5f - 252f, 932f, 504f)
        val gx0 = card.x + 14f
        val tabs = List(5) { i -> HitRect(gx0 + i * 134f, card.y + card.h - 94f, 128f, 48f) }

        val itemW = 326f
        val itemH = 84f
        val itemGapX = 12f
        val itemGapY = 10f
        val gy0 = card.y + 314f
        val items = List(8) { i ->
            val r = i / 2
            val c = i % 2
            HitRect(gx0 + c * (itemW + itemGapX), gy0 - r * (itemH + itemGapY), itemW, itemH)
        }

        val rx = card.x + 690f
        val rw = 228f
        return ArmoryShopGeometry(
            card = card,
            titleX = gx0 + 2f,
            titleY = card.y + card.h - 26f,
            tabs = tabs,
            items = items,
            sidebar = HitRect(rx, card.y + 150f, rw, 248f),
            loadoutHeaderY = card.y + 374f,
            loadoutBodyX = rx + 12f,
            loadoutBodyY = card.y + 264f,
            autoEquip = HitRect(rx, card.y + 84f, rw, 54f),
            ready = HitRect(rx, card.y + 18f, rw, 54f),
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

    fun roundSummary(worldW: Float, worldH: Float): RoundSummaryGeometry {
        val card = HitRect(worldW * 0.5f - 310f, worldH * 0.5f - 206f, 620f, 412f)
        return RoundSummaryGeometry(
            card = card,
            titleY = card.y + 372f,
            subtitleY = card.y + 332f,
            rowsStartY = card.y + 286f,
            rowStep = 34f,
            rowX = card.x + 36f,
            openArmory = HitRect(card.x + 140f, card.y + 28f, 340f, 54f),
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

    fun matchOver(worldW: Float, worldH: Float): MatchOverGeometry {
        val card = HitRect(worldW * 0.5f - 320f, worldH * 0.5f - 210f, 640f, 420f)
        return MatchOverGeometry(
            card = card,
            titleY = card.y + 380f,
            subtitleY = card.y + 340f,
            rowsStartY = card.y + 292f,
            rowStep = 34f,
            rowX = card.x + 36f,
            playAgain = HitRect(card.x + 48f, card.y + 28f, 260f, 54f),
            mainMenu = HitRect(card.x + 332f, card.y + 28f, 260f, 54f),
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
        val topBarH = 52f
        val topBarY = worldH - safeTop - topBarH
        val pauseBtn = HitRect(worldW - safeRight - 64f, topBarY + 2f, 52f, 48f)
        val camBtn = HitRect(pauseBtn.x - 98f, topBarY + 2f, 90f, 48f)
        val ffBtn = HitRect(camBtn.x - 76f, topBarY + 2f, 68f, 48f)
        val fitBtn = HitRect(worldW - safeRight - 100f, topBarY - 56f, 88f, 48f)
        val modePillW = 396f
        val modePill = HitRect((worldW - modePillW) * 0.5f, topBarY - 56f, modePillW, 48f)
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
        val baseY = safeBottom + 8f
        val railTopY = baseY + 68f
        val hudBottomY = worldH - safeTop - 52f

        val margin = 12f
        val leftX = safeLeft + margin
        val rightX = worldW - safeRight - margin
        val usableW = (rightX - leftX).coerceAtLeast(480f)
        val btnH = 52f

        val normalRequired = 142f +
            (if (hasGear) 8f + 50f + 6f + 50f + 10f else 14f) +
            (48f * 4 + 6f * 4 + 68f) * 2 + 14f +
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
        val fire = HitRect(rightX - fireW, baseY, fireW, btnH + 2f)
        val driveRight = HitRect(fire.x - sectionGap - stepW, baseY, stepW, btnH)
        val driveLeft = HitRect(driveRight.x - gap - stepW, baseY, stepW, btnH)
        val guide = HitRect(ammo.x + ammo.w + sectionGap, baseY, gearW, btnH)
        val fuse = HitRect(guide.x + guide.w + gap, baseY, gearW, btnH)

        val centerLeft = if (hasGear) {
            fuse.x + fuse.w + sectionGap
        } else {
            ammo.x + ammo.w + deckGap
        }
        val centerRight = if (hasFuel) driveLeft.x - sectionGap else fire.x - sectionGap
        val deckW = stepW * 4 + gap * 4 + readoutW
        val totalDecksW = deckW * 2 + deckGap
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
