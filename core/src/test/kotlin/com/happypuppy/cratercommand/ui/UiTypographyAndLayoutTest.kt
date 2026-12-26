package com.happypuppy.cratercommand.ui

import com.badlogic.gdx.files.FileHandle
import com.badlogic.gdx.graphics.g2d.BitmapFont
import com.happypuppy.cratercommand.sim.AiPersonality
import com.happypuppy.cratercommand.sim.Biome
import com.happypuppy.cratercommand.sim.CampaignCatalog
import com.happypuppy.cratercommand.sim.OrdnanceCatalog
import com.happypuppy.cratercommand.sim.ShopTab
import com.happypuppy.cratercommand.sim.TurnMode
import com.happypuppy.cratercommand.sim.WallMode
import com.happypuppy.cratercommand.sim.WeatherFront
import com.happypuppy.cratercommand.sim.formatCurrency
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import javax.imageio.ImageIO
import kotlin.math.abs

/**
 * Guards Crater Command typography, optical vertical centering, glyph fit, non-overlap, and
 * >= 48 virtual-unit touch target floors across all screens using real `arcade_ui.fnt` advances.
 */
class UiTypographyAndLayoutTest {

    private data class ViewportCfg(
        val worldW: Float,
        val worldH: Float,
        val safeTop: Float,
        val safeBottom: Float,
        val safeLeft: Float,
        val safeRight: Float,
    )

    private val viewports = listOf(
        ViewportCfg(960f, 540f, 0f, 0f, 0f, 0f),        // 16:9 base
        ViewportCfg(1212f, 540f, 0f, 0f, 44f, 44f),     // 20:9 Pixel 10 landscape with cutout insets
        ViewportCfg(960f, 720f, 24f, 16f, 0f, 0f),      // 4:3 tablet ExtendViewport
    )

    private class FontMetrics(
        val advances: Map<Char, Int>,
        val fixedDigitAdvance: Int,
        val lineHeightPx: Float,
        val capInkHeightPx: Float,
        val descentInkPx: Float,
    )

    private val fntFile: File by lazy { findAsset("fonts/arcade_ui.fnt") }
    private val pngFile: File by lazy { findAsset("fonts/arcade_ui.png") }

    private val metrics: FontMetrics by lazy { loadMetrics() }

    private fun findAsset(relPath: String): File {
        val candidates = listOf(
            File("app/src/main/assets/$relPath"),
            File("../app/src/main/assets/$relPath"),
            File("src/main/assets/$relPath"),
        )
        return candidates.firstOrNull { it.exists() }
            ?: error("$relPath not found from ${File(".").absolutePath}")
    }

    private fun loadMetrics(): FontMetrics {
        val advances = HashMap<Char, Int>()
        var lineHeight = 44f
        fntFile.readLines().forEach { line ->
            if (line.startsWith("common ")) {
                val fields = parseFields(line)
                lineHeight = fields["lineHeight"]?.toFloatOrNull() ?: 44f
            } else if (line.startsWith("char ")) {
                val fields = parseFields(line)
                val id = fields["id"]?.toIntOrNull() ?: return@forEach
                val adv = fields["xadvance"]?.toIntOrNull() ?: return@forEach
                advances[id.toChar()] = adv
            }
        }
        val fixedDigit = ('0'..'9').maxOf { advances[it] ?: 0 }
        // Measured in arcade_ui.png: caps span rows 11..36 (26px), descenders reach row 43 (+7px).
        return FontMetrics(
            advances = advances,
            fixedDigitAdvance = fixedDigit,
            lineHeightPx = lineHeight,
            capInkHeightPx = 26f,
            descentInkPx = 7f,
        )
    }

    private fun parseFields(line: String): Map<String, String> =
        line.split(Regex("\\s+")).mapNotNull { tok ->
            val parts = tok.split("=")
            if (parts.size == 2) parts[0] to parts[1] else null
        }.toMap()

    /** Rendered GlyphLayout width: sum of advances + 4 atlas px overhang (xoffset=-2, width=xadv+4). */
    private fun textWidth(text: String, scale: Float): Float {
        return text.split('\n').maxOf { line ->
            val px = line.sumOf { ch ->
                if (ch.isDigit()) {
                    metrics.fixedDigitAdvance
                } else {
                    metrics.advances[ch] ?: error("Glyph '$ch' missing from arcade_ui.fnt")
                }
            } + 4
            px * UiTypography.ARCADE_FONT_SCALE_FACTOR * scale
        }
    }

    private fun textHeight(text: String, scale: Float): Float {
        val lines = text.count { it == '\n' } + 1
        val cap = metrics.capInkHeightPx * scale
        val extra = (lines - 1) * metrics.lineHeightPx * scale
        return cap + extra
    }

    private fun centeredInkBox(text: String, cx: Float, cy: Float, scale: Float): HitRect {
        val w = textWidth(text, scale)
        val h = textHeight(text, scale)
        val desc = if (text.any { it in "gjpqy" }) metrics.descentInkPx * scale else 0f
        return HitRect(cx - w * 0.5f, cy - h * 0.5f - desc, w, h + desc)
    }

    private fun leftInkBox(text: String, leftX: Float, cy: Float, scale: Float): HitRect {
        val w = textWidth(text, scale)
        val h = textHeight(text, scale)
        val desc = if (text.any { it in "gjpqy" }) metrics.descentInkPx * scale else 0f
        return HitRect(leftX, cy - h * 0.5f - desc, w, h + desc)
    }

    private fun rightInkBox(text: String, rightX: Float, cy: Float, scale: Float): HitRect {
        val w = textWidth(text, scale)
        val h = textHeight(text, scale)
        val desc = if (text.any { it in "gjpqy" }) metrics.descentInkPx * scale else 0f
        return HitRect(rightX - w, cy - h * 0.5f - desc, w, h + desc)
    }

    private fun overlaps(a: HitRect, b: HitRect): Boolean =
        a.x < b.x + b.w - 0.01f && a.x + a.w > b.x + 0.01f &&
            a.y < b.y + b.h - 0.01f && a.y + a.h > b.y + 0.01f

    private fun inside(inner: HitRect, outer: HitRect, padX: Float = 0f, padY: Float = 0f): Boolean =
        inner.x >= outer.x + padX - 0.01f &&
            inner.x + inner.w <= outer.x + outer.w - padX + 0.01f &&
            inner.y >= outer.y + padY - 0.01f &&
            inner.y + inner.h <= outer.y + outer.h - padY + 0.01f

    private fun assertNoOverlaps(tag: String, boxes: List<Pair<String, HitRect>>) {
        for (i in boxes.indices) {
            for (j in i + 1 until boxes.size) {
                assertFalse(
                    "$tag: '${boxes[i].first}' ${boxes[i].second} overlaps '${boxes[j].first}' ${boxes[j].second}",
                    overlaps(boxes[i].second, boxes[j].second),
                )
            }
        }
    }

    private fun assertTouchFloor(tag: String, rects: List<Pair<String, HitRect>>) {
        for ((name, rect) in rects) {
            assertTrue("$tag '$name' width ${rect.w} must be >= 48", rect.w >= 48f)
            assertTrue("$tag '$name' height ${rect.h} must be >= 48", rect.h >= 48f)
        }
    }

    @Test
    fun opticalCenteringCentersCapitalInkInArcadeUiFont() {
        val data = BitmapFont.BitmapFontData(FileHandle(fntFile), false)
        val image = ImageIO.read(pngFile)
        assertNotNull("arcade_ui.png must be readable", image)

        val centerY = 100f
        val drawY = centerY + data.capHeight * 0.5f + UiTypography.opticalYOffset(1f)
        val yAfterAscent = drawY + data.ascent

        for (ch in ('A'..'Z') + ('0'..'9')) {
            val g = data.getGlyph(ch)
            assertNotNull("Missing glyph '$ch'", g)
            val solidRows = (0 until g.height).filter { ry ->
                (0 until g.width).any { rx ->
                    val argb = image.getRGB(g.srcX + rx, g.srcY + ry)
                    ((argb ushr 24) and 0xFF) >= 128
                }
            }
            assertTrue("Glyph '$ch' must have ink", solidRows.isNotEmpty())
            val inkTopOffset = solidRows.first().toFloat()
            val inkBotOffset = (solidRows.last() + 1).toFloat()

            val quadBot = yAfterAscent + g.yoffset
            val quadTop = quadBot + g.height
            val inkTopY = quadTop - inkTopOffset
            val inkBotY = quadTop - inkBotOffset
            val inkMidY = (inkTopY + inkBotY) * 0.5f

            assertTrue(
                "Cap '$ch' ink mid ($inkMidY) must be within 1.5 atlas px of centerY ($centerY); " +
                    "error=${inkMidY - centerY} (capHeight=${data.capHeight}, ascent=${data.ascent}, yoffset=${g.yoffset}, offset=${UiTypography.CAP_OPTICAL_OFFSET})",
                abs(inkMidY - centerY) <= 1.5f,
            )
        }
    }

    @Test
    fun allTypographyTokensStayCrispAndMeetTargetRanges() {
        assertTrue("fontScaleFactor must remove 0.72 drag", UiTypography.ARCADE_FONT_SCALE_FACTOR == 1.0f)

        val allTokens = listOf(
            "HERO_SPLASH" to UiTypography.HERO_SPLASH,
            "HERO_TITLE" to UiTypography.HERO_TITLE,
            "TITLE_PASS_PLAYER" to UiTypography.TITLE_PASS_PLAYER,
            "TITLE_PAUSE" to UiTypography.TITLE_PAUSE,
            "TITLE_MODAL" to UiTypography.TITLE_MODAL,
            "TITLE_SUMMARY" to UiTypography.TITLE_SUMMARY,
            "TITLE_WIDE" to UiTypography.TITLE_WIDE,
            "TITLE_SHOP" to UiTypography.TITLE_SHOP,
            "ABOUT_APP_NAME" to UiTypography.ABOUT_APP_NAME,
            "STEPPER_SIGN" to UiTypography.STEPPER_SIGN,
            "CTA_PRIMARY" to UiTypography.CTA_PRIMARY,
            "CTA_PRIMARY_WIDE" to UiTypography.CTA_PRIMARY_WIDE,
            "BUTTON_SECONDARY" to UiTypography.BUTTON_SECONDARY,
            "ROW_LABEL" to UiTypography.ROW_LABEL,
            "ROW_VALUE" to UiTypography.ROW_VALUE,
            "BUTTON_COMPACT" to UiTypography.BUTTON_COMPACT,
            "SHOP_ITEM_TITLE" to UiTypography.SHOP_ITEM_TITLE,
            "SUBTITLE" to UiTypography.SUBTITLE,
            "SHOP_TAB" to UiTypography.SHOP_TAB,
            "ABOUT_VERSION" to UiTypography.ABOUT_VERSION,
            "ABOUT_TRUST" to UiTypography.ABOUT_TRUST,
            "ABOUT_FOOTER" to UiTypography.ABOUT_FOOTER,
            "BODY" to UiTypography.BODY,
            "SHOP_ITEM_SUBTITLE" to UiTypography.SHOP_ITEM_SUBTITLE,
            "SHOP_LOADOUT_BODY" to UiTypography.SHOP_LOADOUT_BODY,
            "HUD_TOP_BTN" to UiTypography.HUD_TOP_BTN,
            "HUD_TOP_BAR" to UiTypography.HUD_TOP_BAR,
            "HUD_WIND_BAR" to UiTypography.HUD_WIND_BAR,
            "HUD_GEAR_BTN" to UiTypography.HUD_GEAR_BTN,
            "HUD_DRAWER_ITEM" to UiTypography.HUD_DRAWER_ITEM,
            "HUD_AMMO" to UiTypography.HUD_AMMO,
            "BATTLEFIELD_TANK_TAG" to UiTypography.BATTLEFIELD_TANK_TAG,
        )
        for ((name, scale) in allTokens) {
            assertTrue("$name ($scale) must be <= 1.00f for crisp downsampling", scale <= 1.00f)
            assertTrue("$name ($scale) must be >= 0.40f", scale >= 0.40f)
        }

        // Verify target tier bands from ticket #253
        assertTrue(UiTypography.TITLE_SHOP in 0.68f..0.84f)
        assertTrue(UiTypography.TITLE_MODAL in 0.68f..0.84f)
        assertTrue(UiTypography.TITLE_PAUSE in 0.68f..0.84f)
        assertTrue(UiTypography.TITLE_PASS_PLAYER in 0.68f..0.84f)
        assertTrue(UiTypography.ABOUT_APP_NAME in 0.66f..0.74f)
        assertTrue(UiTypography.ROW_LABEL in 0.50f..0.56f)
        assertTrue(UiTypography.BUTTON_SECONDARY in 0.50f..0.56f)
        assertTrue(UiTypography.BUTTON_COMPACT in 0.50f..0.56f)
        assertTrue(UiTypography.CTA_PRIMARY in 0.56f..0.62f)
        assertTrue(UiTypography.CTA_PRIMARY_WIDE in 0.56f..0.62f)
        assertTrue(UiTypography.SUBTITLE in 0.42f..0.48f)
        assertTrue(UiTypography.ABOUT_TRUST in 0.42f..0.48f)
        assertTrue(UiTypography.SHOP_ITEM_SUBTITLE in 0.42f..0.48f)
        assertTrue(UiTypography.HUD_AMMO in 0.40f..0.48f)
        assertTrue(UiTypography.HUD_TOP_BAR in 0.40f..0.48f)
    }

    @Test
    fun titleSettingsAboutAndResetScreensFitWithoutOverlap() {
        for (vp in viewports) {
            val tag = "${vp.worldW}x${vp.worldH}"

            // Title screen
            val t = CraterUiLayout.title(vp.worldW, vp.worldH)
            assertTouchFloor("$tag Title", listOf(
                "playBlitz" to t.playBlitz,
                "campaign" to t.campaign,
                "custom" to t.custom,
                "settings" to t.settings,
                "about" to t.about,
            ))
            val tCx = t.card.centerX
            val titleBoxes = listOf(
                "hero" to centeredInkBox("CRATER COMMAND", tCx, t.heroY, UiTypography.HERO_TITLE),
                "sub" to centeredInkBox("16-BIT DESTRUCTIBLE ARTILLERY WARFARE", tCx, t.subtitleY, UiTypography.SUBTITLE),
                "stats" to centeredInkBox("BLITZ BEST: 99999   |   CAMPAIGN STARS: 45/45", tCx, t.statsY, UiTypography.BODY),
                "playBlitz" to t.playBlitz,
                "campaign" to t.campaign,
                "custom" to t.custom,
                "settings" to t.settings,
                "about" to t.about,
                "footer" to centeredInkBox("100% OFFLINE  -  PASS & PLAY + 8 AI COMMANDERS", tCx, t.footerY, UiTypography.BODY),
            )
            titleBoxes.forEach { (n, b) -> assertTrue("$tag Title '$n' fits card", inside(b, t.card, 8f, 6f)) }
            assertNoOverlaps("$tag Title", titleBoxes)
            assertTrue("$tag Play CTA fits", inside(centeredInkBox("PLAY BLITZ (4-TANK SKIRMISH)", t.playBlitz.centerX, t.playBlitz.centerY, UiTypography.CTA_PRIMARY), t.playBlitz, 8f, 4f))
            assertTrue("$tag Campaign fits", inside(centeredInkBox("CAMPAIGN (15)", t.campaign.centerX, t.campaign.centerY, UiTypography.BUTTON_SECONDARY), t.campaign, 8f, 4f))
            assertTrue("$tag Custom fits", inside(centeredInkBox("CUSTOM / PASS&PLAY", t.custom.centerX, t.custom.centerY, UiTypography.BUTTON_COMPACT), t.custom, 8f, 4f))

            // Settings modal
            val s = CraterUiLayout.settings(vp.worldW, vp.worldH)
            val sRows = listOf(
                "MUSIC" to s.music,
                "SOUND EFFECTS" to s.sound,
                "HAPTICS" to s.haptics,
                "TRAJECTORY STUB" to s.trajectory,
                "GHOST LAST SHOT" to s.ghost,
                "AUTO FAST-FWD AI" to s.autoFf,
                "REDUCED MOTION" to s.reducedMotion,
                "HIGH CONTRAST" to s.highContrast,
            )
            assertTouchFloor("$tag Settings", sRows + listOf("closeX" to s.closeX, "reset" to s.reset, "done" to s.done))
            val sBoxes = mutableListOf<Pair<String, HitRect>>(
                "title" to centeredInkBox("SETTINGS", s.card.centerX, s.titleY, UiTypography.TITLE_MODAL),
                "closeX" to s.closeX,
                "reset" to s.reset,
                "done" to s.done,
            )
            for ((label, rect) in sRows) {
                val lbl = leftInkBox(label, rect.x + 48f, rect.centerY, UiTypography.ROW_LABEL)
                val switchBox = HitRect(rect.x + rect.w - 14f - 48f, rect.centerY - 13f, 48f, 26f)
                assertTrue("$tag Settings '$label' fits row", inside(lbl, rect, 8f, 4f))
                assertTrue("$tag Settings '$label' clears toggle pill", lbl.x + lbl.w <= switchBox.x - 10f)
                sBoxes += label to rect
            }
            assertTrue("$tag Settings closeX inside card", inside(s.closeX, s.card, 8f, 8f))
            assertTrue("$tag Settings RESET fits", inside(centeredInkBox("RESET PROGRESS", s.reset.centerX, s.reset.centerY, UiTypography.BUTTON_SECONDARY), s.reset, 8f, 4f))
            assertTrue("$tag Settings DONE fits", inside(centeredInkBox("DONE", s.done.centerX, s.done.centerY, UiTypography.CTA_PRIMARY), s.done, 8f, 4f))
            assertNoOverlaps("$tag Settings", sBoxes)

            // About modal
            val a = CraterUiLayout.about(vp.worldW, vp.worldH)
            assertTouchFloor("$tag About", listOf("closeX" to a.closeX, "rate" to a.rate, "privacy" to a.privacy, "close" to a.close))
            assertTrue("$tag About trust pill widened", a.trustPill.w >= 420f && a.trustPill.h >= 36f)
            val aCx = a.card.centerX
            val logoBox = HitRect(aCx - 40f, a.logoBottomY, 80f, a.logoH)
            val appNameBox = centeredInkBox("CRATER COMMAND", aCx, a.appNameY, UiTypography.ABOUT_APP_NAME)
            val versionBox = centeredInkBox("v10.10.10 (1000)", aCx, a.versionY, UiTypography.ABOUT_VERSION)
            val trustBox = centeredInkBox("Offline - Ad-free - No data collected", a.trustPill.centerX, a.trustPill.centerY, UiTypography.ABOUT_TRUST)
            val footerBox = centeredInkBox("Happy Puppy Apps  |  MIT License", aCx, a.footerY, UiTypography.ABOUT_FOOTER)
            assertTrue("$tag About trust text fits pill", inside(trustBox, a.trustPill, 12f, 4f))
            assertTrue("$tag About RATE fits", inside(centeredInkBox("RATE APP", a.rate.centerX, a.rate.centerY, UiTypography.BUTTON_SECONDARY), a.rate, 8f, 4f))
            assertTrue("$tag About PRIVACY fits", inside(centeredInkBox("PRIVACY POLICY", a.privacy.centerX, a.privacy.centerY, UiTypography.ROW_LABEL), a.privacy, 8f, 4f))
            assertTrue("$tag About CLOSE fits", inside(centeredInkBox("CLOSE", a.close.centerX, a.close.centerY, UiTypography.CTA_PRIMARY), a.close, 8f, 4f))
            val aboutBoxes = listOf(
                "closeX" to a.closeX,
                "logo" to logoBox,
                "name" to appNameBox,
                "version" to versionBox,
                "trustPill" to a.trustPill,
                "rate" to a.rate,
                "privacy" to a.privacy,
                "footer" to footerBox,
                "close" to a.close,
            )
            aboutBoxes.forEach { (n, b) -> assertTrue("$tag About '$n' fits card", inside(b, a.card, 8f, 6f)) }
            assertNoOverlaps("$tag About", aboutBoxes)

            // Reset Confirm modal
            val rc = CraterUiLayout.resetConfirm(vp.worldW, vp.worldH)
            assertTouchFloor("$tag ResetConfirm", listOf("cancel" to rc.cancel, "confirm" to rc.confirm))
            assertNoOverlaps("$tag ResetConfirm", listOf(
                "title" to centeredInkBox("RESET ALL PROGRESS?", rc.card.centerX, rc.titleY, UiTypography.TITLE_WIDE),
                "body" to centeredInkBox("Clears campaign stars and high scores.", rc.card.centerX, rc.bodyY, UiTypography.SUBTITLE),
                "cancel" to rc.cancel,
                "confirm" to rc.confirm,
            ))
        }
    }

    @Test
    fun matchSetupCampaignArmoryAndFlowModalsFitAndMeetTouchFloor() {
        for (vp in viewports) {
            val tag = "${vp.worldW}x${vp.worldH}"

            // Match Setup (all 6 slots must be >= 48 tall!)
            val ms = CraterUiLayout.matchSetup(vp.worldW, vp.worldH)
            val msTouch = mutableListOf<Pair<String, HitRect>>()
            ms.presets.forEachIndexed { i, r -> msTouch += "preset$i" to r }
            msTouch += "minus" to ms.minusPlayer
            msTouch += "plus" to ms.plusPlayer
            ms.slots.forEachIndexed { i, r -> msTouch += "slot$i" to r }
            msTouch += listOf(
                "turnMode" to ms.turnMode,
                "biome" to ms.biome,
                "wallMode" to ms.wallMode,
                "dirt" to ms.dirtToggle,
                "weather" to ms.weatherToggle,
                "market" to ms.marketToggle,
                "back" to ms.back,
                "start" to ms.startBattle,
            )
            assertTouchFloor("$tag MatchSetup", msTouch)
            val msBoxes = msTouch + listOf(
                "title" to leftInkBox("MATCH SETUP & PASS-AND-PLAY", ms.titleX, ms.titleY, UiTypography.TITLE_WIDE),
                "count" to centeredInkBox("6 TANKS", ms.countCenterX, ms.minusPlayer.centerY, UiTypography.ROW_VALUE),
            )
            msBoxes.forEach { (n, b) -> assertTrue("$tag MatchSetup '$n' fits card", inside(b, ms.card, 6f, 6f)) }
            assertNoOverlaps("$tag MatchSetup", msBoxes)
            for (presetLabel in listOf("1v1 Duel", "4-Tank Blitz", "Pinball Valley", "Earthshaker", "Pass & Play")) {
                assertTrue("$tag preset '$presetLabel' fits", inside(centeredInkBox(presetLabel, ms.presets[0].centerX, ms.presets[0].centerY, UiTypography.BUTTON_COMPACT), ms.presets[0], 6f, 4f))
            }
            for (ai in AiPersonality.entries) {
                val nameBox = leftInkBox("COMMANDER", ms.slots[0].x + 24f, ms.slots[0].y + ms.slots[0].h * 0.67f, UiTypography.SUBTITLE)
                val roleText = "AI: ${ai.label.uppercase()}"
                val roleBox = leftInkBox(roleText, ms.slots[0].x + 24f, ms.slots[0].y + ms.slots[0].h * 0.30f, UiTypography.BODY)
                assertTrue("$tag slot name fits", inside(nameBox, ms.slots[0], 4f, 4f))
                assertTrue("$tag slot role '$roleText' fits", inside(roleBox, ms.slots[0], 4f, 4f))
                assertFalse("$tag slot name/role overlap", overlaps(nameBox, roleBox))
            }
            for (tm in TurnMode.entries) {
                assertTrue("$tag turnMode fits", inside(centeredInkBox("TURN MODE: ${tm.label.uppercase()}", ms.turnMode.centerX, ms.turnMode.centerY, UiTypography.BUTTON_COMPACT), ms.turnMode, 8f, 4f))
            }
            for (b in Biome.entries) {
                assertTrue("$tag biome fits", inside(centeredInkBox("BIOME: ${b.label.uppercase()}", ms.biome.centerX, ms.biome.centerY, UiTypography.BUTTON_COMPACT), ms.biome, 8f, 4f))
            }
            for (wm in WallMode.entries) {
                assertTrue("$tag wall fits", inside(centeredInkBox("WALLS: ${wm.label.uppercase()}", ms.wallMode.centerX, ms.wallMode.centerY, UiTypography.BUTTON_COMPACT), ms.wallMode, 8f, 4f))
            }

            // Armory Shop (all 22 weapons + all 10 gear items + all 5 tabs)
            val sh = CraterUiLayout.armoryShop(vp.worldW, vp.worldH)
            assertTrue(
                "$tag ArmoryShop must have slots for all ${OrdnanceCatalog.gear.size} gear items (got ${sh.items.size})",
                sh.items.size >= OrdnanceCatalog.gear.size,
            )
            val shTouch = mutableListOf<Pair<String, HitRect>>()
            sh.tabs.forEachIndexed { i, r -> shTouch += "tab$i" to r }
            sh.items.forEachIndexed { i, r -> shTouch += "item$i" to r }
            shTouch += listOf("autoEquip" to sh.autoEquip, "ready" to sh.ready)
            assertTouchFloor("$tag ArmoryShop", shTouch)
            val shBoxes = shTouch + listOf(
                "title" to leftInkBox("ARMORY: COMMANDER  -  CASH: $99,999 | FREE MARKET", sh.titleX, sh.titleY, UiTypography.TITLE_SHOP),
                "sidebar" to sh.sidebar,
            )
            shBoxes.forEach { (n, b) -> assertTrue("$tag ArmoryShop '$n' fits card", inside(b, sh.card, 6f, 6f)) }
            assertNoOverlaps("$tag ArmoryShop", shBoxes)

            ShopTab.entries.forEachIndexed { i, tab ->
                val tb = centeredInkBox(tab.label, sh.tabs[i].centerX, sh.tabs[i].centerY, UiTypography.SHOP_TAB)
                assertTrue("$tag Shop tab '${tab.label}' fits", inside(tb, sh.tabs[i], 4f, 4f))
            }
            val sampleCard = sh.items[0]
            for (w in OrdnanceCatalog.weapons) {
                val ownedStr = if (w.infinite) "INF" else "x99"
                val t1 = leftInkBox("${w.name} ($ownedStr)", sampleCard.x + 54f, sampleCard.y + sh.itemTitleOffsetY, UiTypography.SHOP_ITEM_TITLE)
                val priceLabel = if (w.infinite) "FREE UNLIMITED" else "${formatCurrency(w.basePrice * 2)} / +${w.packCount}  DMG:${w.maxDamage}"
                val t2 = leftInkBox(priceLabel, sampleCard.x + 54f, sampleCard.y + sh.itemSubtitleOffsetY, UiTypography.SHOP_ITEM_SUBTITLE)
                assertTrue("$tag Weapon '${w.name}' title fits", inside(t1, sampleCard, 4f, 4f))
                assertTrue("$tag Weapon '${w.name}' subtitle fits", inside(t2, sampleCard, 4f, 4f))
                assertFalse("$tag Weapon '${w.name}' lines overlap", overlaps(t1, t2))
            }
            for (g in OrdnanceCatalog.gear) {
                val t1 = leftInkBox("${g.name} (x99)", sampleCard.x + 54f, sampleCard.y + sh.itemTitleOffsetY, UiTypography.SHOP_ITEM_TITLE)
                val priceLabel = "${formatCurrency(g.basePrice * 2)} / +${g.packCount} - ${UiTypography.compactShopGearSummary(g.id)}"
                val t2 = leftInkBox(priceLabel, sampleCard.x + 54f, sampleCard.y + sh.itemSubtitleOffsetY, UiTypography.SHOP_ITEM_SUBTITLE)
                assertTrue("$tag Gear '${g.name}' title fits", inside(t1, sampleCard, 4f, 4f))
                assertTrue("$tag Gear '${g.name}' subtitle fits ($priceLabel)", inside(t2, sampleCard, 4f, 4f))
                assertFalse("$tag Gear '${g.name}' lines overlap", overlaps(t1, t2))
            }
            val loadHdr = centeredInkBox("LOADOUT SUMMARY", sh.sidebar.centerX, sh.loadoutHeaderY, UiTypography.SUBTITLE)
            val loadBody = leftInkBox(
                "HEAVY SHELLS: 99\nMIRV: 99 | NUKES: 99\nSHIELDS: 99 | CHUTES: 99\nFUEL: 99 | NEXT: R10",
                sh.loadoutBodyX, sh.loadoutBodyY, UiTypography.SHOP_LOADOUT_BODY,
            )
            assertTrue("$tag Shop loadout header fits sidebar", inside(loadHdr, sh.sidebar, 6f, 6f))
            assertTrue("$tag Shop loadout body fits sidebar", inside(loadBody, sh.sidebar, 6f, 6f))
            assertFalse("$tag Shop loadout header overlaps body", overlaps(loadHdr, loadBody))

            // Campaign
            val c = CraterUiLayout.campaign(vp.worldW, vp.worldH)
            assertTouchFloor("$tag Campaign", c.stages.mapIndexed { i, r -> "stage$i" to r } + ("back" to c.back))
            for (st in CampaignCatalog.stages) {
                val r = c.stages[st.stageNumber - 1]
                val lbl = centeredInkBox("${st.stageNumber}. ${st.biome.label.split(' ')[0].uppercase()}\n***", r.centerX, r.centerY, UiTypography.SUBTITLE)
                assertTrue("$tag Campaign stage ${st.stageNumber} fits", inside(lbl, r, 6f, 6f))
                val lockedLbl = centeredInkBox("LOCKED", r.centerX, r.centerY - 14f, UiTypography.BODY)
                assertTrue("$tag Campaign LOCKED label fits stage ${st.stageNumber}", inside(lockedLbl, r, 6f, 6f))
            }

            // Pause, Pass Curtain, Round Summary, Match Over
            val p = CraterUiLayout.pause(vp.worldW, vp.worldH)
            assertTouchFloor("$tag Pause", listOf("resume" to p.resume, "settings" to p.settings, "restart" to p.restart, "menu" to p.mainMenu))
            assertNoOverlaps("$tag Pause", listOf(
                "title" to centeredInkBox("PAUSED", p.card.centerX, p.titleY, UiTypography.TITLE_PAUSE),
                "resume" to p.resume,
                "settings" to p.settings,
                "restart" to p.restart,
                "menu" to p.mainMenu,
            ))

            val pc = CraterUiLayout.passCurtain(vp.worldW, vp.worldH)
            assertTouchFloor("$tag PassCurtain", listOf("ready" to pc.ready))
            assertNoOverlaps("$tag PassCurtain", listOf(
                "hdr" to centeredInkBox("PASS DEVICE TO", pc.card.centerX, pc.headerY, UiTypography.SUBTITLE),
                "player" to centeredInkBox("COMMANDER", pc.card.centerX, pc.playerY, UiTypography.TITLE_PASS_PLAYER),
                "sub" to centeredInkBox("AIM, AMMO & POWER ARE HIDDEN", pc.card.centerX, pc.subtitleY, UiTypography.SUBTITLE),
                "ready" to pc.ready,
            ))

            val rs = CraterUiLayout.roundSummary(vp.worldW, vp.worldH)
            assertTouchFloor("$tag RoundSummary", listOf("openArmory" to rs.openArmory))
            val rsBoxes = mutableListOf(
                "title" to centeredInkBox("ROUND 10 COMPLETE", rs.card.centerX, rs.titleY, UiTypography.TITLE_SUMMARY),
                "sub" to centeredInkBox("WINNER: COMMANDER  (+5% INTEREST PAID)", rs.card.centerX, rs.subtitleY, UiTypography.SUBTITLE),
                "cta" to rs.openArmory,
            )
            repeat(6) { idx ->
                rsBoxes += "row$idx" to leftInkBox(
                    "COMMANDER   K:9  DMG:999  $99,999  PTS:9999",
                    rs.rowX, rs.rowsStartY - idx * rs.rowStep, UiTypography.BODY,
                )
            }
            rsBoxes.forEach { (n, b) -> assertTrue("$tag RoundSummary '$n' fits", inside(b, rs.card, 8f, 6f)) }
            assertNoOverlaps("$tag RoundSummary", rsBoxes)

            val mo = CraterUiLayout.matchOver(vp.worldW, vp.worldH)
            assertTouchFloor("$tag MatchOver", listOf("playAgain" to mo.playAgain, "mainMenu" to mo.mainMenu))
            val moBoxes = mutableListOf(
                "title" to centeredInkBox("VICTORY: COMMANDER", mo.card.centerX, mo.titleY, UiTypography.TITLE_SUMMARY),
                "sub" to centeredInkBox("STAGE 15 CLEARED  -  STARS: ***", mo.card.centerX, mo.subtitleY, UiTypography.SUBTITLE),
                "playAgain" to mo.playAgain,
                "mainMenu" to mo.mainMenu,
            )
            repeat(6) { idx ->
                moBoxes += "row$idx" to leftInkBox(
                    "${idx + 1}. COMMANDER [Calculator]  W:9  K:9  PTS:9999",
                    mo.rowX, mo.rowsStartY - idx * mo.rowStep, UiTypography.BODY,
                )
            }
            moBoxes.forEach { (n, b) -> assertTrue("$tag MatchOver '$n' fits", inside(b, mo.card, 8f, 6f)) }
            assertNoOverlaps("$tag MatchOver", moBoxes)
        }
    }

    @Test
    fun playingHudTopBarAndBottomRailFitWithZeroOverlap() {
        for (vp in viewports) {
            val tag = "${vp.worldW}x${vp.worldH}"
            val top = CraterUiLayout.topHud(vp.worldW, vp.worldH, vp.safeTop, vp.safeLeft, vp.safeRight)
            assertTouchFloor("$tag TopHUD", listOf(
                "ff" to top.ffBtn,
                "cam" to top.camBtn,
                "pause" to top.pauseBtn,
                "fit" to top.fitBtn,
                "zoomOut" to top.zoomOutBtn,
                "zoomIn" to top.zoomInBtn,
                "modePill" to top.modePill,
            ))
            val headerBox = leftInkBox("COMMANDER HP:100 $99,999 R10/10", top.tankHeaderX, top.topBarY + top.topBarH * 0.5f, UiTypography.HUD_TOP_BAR)
            for (wf in WeatherFront.entries) {
                val windText = "WIND 90 [CONCRETE]${UiTypography.compactWeatherLabel(wf.name)}"
                val windBox = centeredInkBox(windText, top.windCenterX, top.topBarY + top.topBarH * 0.5f, UiTypography.HUD_WIND_BAR)
                assertNoOverlaps("$tag TopHUD-$wf", listOf(
                    "header" to headerBox,
                    "wind" to windBox,
                    "ff" to top.ffBtn,
                    "cam" to top.camBtn,
                    "pause" to top.pauseBtn,
                ))
            }
            assertNoOverlaps("$tag TopHUD-Floating", listOf(
                "modePill" to top.modePill,
                "fit" to top.fitBtn,
                "zoomOut" to top.zoomOutBtn,
                "zoomIn" to top.zoomInBtn,
            ))
            assertTrue("$tag FF icon+label fits", inside(centeredInkBox("4X", top.ffBtn.centerX + 10.5f, top.ffBtn.centerY, UiTypography.HUD_TOP_BTN), top.ffBtn, 4f, 4f))
            assertTrue("$tag AIM icon+label fits", inside(centeredInkBox("AIM", top.camBtn.centerX + 12f, top.camBtn.centerY, UiTypography.HUD_TOP_BTN), top.camBtn, 4f, 4f))
            assertTrue("$tag MAP icon+label fits", inside(centeredInkBox("MAP", top.camBtn.centerX + 12f, top.camBtn.centerY, UiTypography.HUD_TOP_BTN), top.camBtn, 4f, 4f))
            assertTrue("$tag FIT icon+label fits", inside(centeredInkBox("FIT", top.fitBtn.centerX + 12f, top.fitBtn.centerY, UiTypography.HUD_TOP_BTN), top.fitBtn, 4f, 4f))
            for (banner in listOf(
                "SWIPE: PAN SKY/MAP  |  TAP TO AIM",
                "PINCH ZOOM 0.6X  |  DRAG TO PAN",
                "PINCH ZOOM 2.5X  |  DRAG TO PAN",
                "AIMING GUN  |  RELEASE & TAP FIRE",
                "DRAG RING: AIM  |  OUTSIDE: PAN",
                "2-FINGER: PAN/ZOOM  |  TAP FIT",
            )) {
                assertTrue(
                    "$tag ModeBanner '$banner' fits modePill ${top.modePill}",
                    inside(centeredInkBox(banner, top.modePill.centerX, top.modePill.centerY, UiTypography.HUD_WIND_BAR), top.modePill, 8f, 4f),
                )
            }

            // Bottom Command Rail with all optional gear + fuel equipped (no angle/power steppers; icon-only fire)
            val rail = CraterUiLayout.bottomRail(
                worldW = vp.worldW,
                worldH = vp.worldH,
                safeTop = vp.safeTop,
                safeBottom = vp.safeBottom,
                safeLeft = vp.safeLeft,
                safeRight = vp.safeRight,
            )
            val targets = listOf(
                "ammo" to rail.ammo,
                "guide" to rail.guide,
                "fuse" to rail.fuse,
                "powerSlider" to rail.powerSlider,
                "driveL" to rail.driveLeft,
                "driveR" to rail.driveRight,
                "fire" to rail.fire,
            )
            assertTouchFloor("$tag BottomRail", targets)
            assertNoOverlaps("$tag BottomRail", targets)
            assertTrue("$tag zoomIn clears bottom rail", top.zoomInBtn.y >= rail.railTopY + 8f)
            val telemetryBox = centeredInkBox(
                "ANG 180  |  PWR 100/100",
                rail.powerSlider.centerX,
                rail.powerTelemetryY,
                UiTypography.HUD_WIND_BAR,
            )
            assertTrue("$tag Power telemetry fits slider card", inside(telemetryBox, rail.powerSlider, 8f, 3f))
            assertTrue(
                "$tag Power telemetry clears slider knob (textBottom=${telemetryBox.y}, knobTop=${rail.powerTrackY + 11f})",
                telemetryBox.y >= rail.powerTrackY + 11f + 2f,
            )

            val ammo = rail.ammo
            val ammoCompact = ammo.w < 136f
            val iconSize = if (ammoCompact) 20f else 28f
            val iconPad = if (ammoCompact) 3f else 5f
            for (w in OrdnanceCatalog.weapons) {
                val ammoBox = leftInkBox("${w.shortName}\nINF", ammo.x + iconPad + iconSize + 3f, ammo.centerY, UiTypography.HUD_AMMO)
                assertTrue("$tag Ammo '${w.shortName}' fits ammoRect $ammo (box=$ammoBox)", inside(ammoBox, ammo, 2f, 2f))
                val drawerCard = HitRect(0f, 0f, 204f, 48f)
                val drawerBox = leftInkBox("${w.shortName} (x99)", 40f, 24f, UiTypography.HUD_DRAWER_ITEM)
                assertTrue("$tag Drawer '${w.shortName}' fits 204x48 card", inside(drawerBox, drawerCard, 4f, 4f))
            }
            assertTrue("$tag Fire icon button >= 64x64", rail.fire.w >= 64f && rail.fire.h >= 64f)
        }
    }

    @Test
    fun bottomRailHasZeroOverlapAcrossNarrowAndCutoutWidthsWithGearAndFuel() {
        val widths = listOf(960f, 1080f, 1200f)
        val insetPairs = listOf(0f to 0f, 48f to 0f, 48f to 48f, 54f to 54f)
        for (w in widths) {
            for ((sL, sR) in insetPairs) {
                val tag = "${w}x540(L=$sL,R=$sR)"
                val rail = CraterUiLayout.bottomRail(
                    worldW = w,
                    worldH = 540f,
                    safeTop = 0f,
                    safeBottom = 0f,
                    safeLeft = sL,
                    safeRight = sR,
                )
                val all = listOf(
                    "ammo" to rail.ammo,
                    "guide" to rail.guide,
                    "fuse" to rail.fuse,
                    "powerSlider" to rail.powerSlider,
                    "driveL" to rail.driveLeft,
                    "driveR" to rail.driveRight,
                    "fire" to rail.fire,
                )
                assertTouchFloor(tag, all)
                for ((name, rect) in all) {
                    assertTrue("$tag '$name' left ${rect.x} >= safeLeft $sL", rect.x >= sL - 0.01f)
                    assertTrue("$tag '$name' right ${rect.x + rect.w} <= ${w - sR}", rect.x + rect.w <= w - sR + 0.01f)
                }
                assertNoOverlaps(tag, all)
            }
        }
    }

    @Test
    fun standaloneModalAndTopHudTargetsMeetSixtyFourUnitFloor() {
        val t = CraterUiLayout.title(960f, 540f)
        val s = CraterUiLayout.settings(960f, 540f)
        val a = CraterUiLayout.about(960f, 540f)
        val rc = CraterUiLayout.resetConfirm(960f, 540f)
        val p = CraterUiLayout.pause(960f, 540f)
        val pc = CraterUiLayout.passCurtain(960f, 540f)
        val c = CraterUiLayout.campaign(960f, 540f)
        val ms = CraterUiLayout.matchSetup(960f, 540f)
        val sh = CraterUiLayout.armoryShop(960f, 540f)
        val rs = CraterUiLayout.roundSummary(960f, 540f)
        val mo = CraterUiLayout.matchOver(960f, 540f)
        val top = CraterUiLayout.topHud(960f, 540f, 0f, 0f, 0f)
        val rail = CraterUiLayout.bottomRail(960f, 540f, 0f, 0f, 0f, 0f)

        val standaloneTargets = listOf(
            "title.playBlitz" to t.playBlitz, "title.campaign" to t.campaign, "title.custom" to t.custom,
            "title.settings" to t.settings, "title.about" to t.about,
            "settings.closeX" to s.closeX, "settings.music" to s.music, "settings.highContrast" to s.highContrast,
            "settings.reset" to s.reset, "settings.done" to s.done,
            "about.closeX" to a.closeX, "about.rate" to a.rate, "about.privacy" to a.privacy, "about.close" to a.close,
            "reset.cancel" to rc.cancel, "reset.confirm" to rc.confirm,
            "pause.resume" to p.resume, "pause.settings" to p.settings, "pause.restart" to p.restart, "pause.mainMenu" to p.mainMenu,
            "pass.ready" to pc.ready,
            "campaign.back" to c.back,
            "setup.minus" to ms.minusPlayer, "setup.plus" to ms.plusPlayer, "setup.back" to ms.back, "setup.start" to ms.startBattle,
            "shop.autoEquip" to sh.autoEquip, "shop.ready" to sh.ready,
            "round.openArmory" to rs.openArmory,
            "matchOver.playAgain" to mo.playAgain, "matchOver.mainMenu" to mo.mainMenu,
            "top.ff" to top.ffBtn, "top.cam" to top.camBtn, "top.pause" to top.pauseBtn,
            "top.fit" to top.fitBtn, "top.zoomOut" to top.zoomOutBtn, "top.zoomIn" to top.zoomInBtn,
            "rail.fire" to rail.fire,
        ) + c.stages.mapIndexed { i, r -> "campaign.stage$i" to r } +
            ms.slots.mapIndexed { i, r -> "setup.slot$i" to r } +
            sh.items.mapIndexed { i, r -> "shop.item$i" to r }

        for ((name, rect) in standaloneTargets) {
            assertTrue("$name width (${rect.w}) must be >= 64u", rect.w >= 64f)
            assertTrue("$name height (${rect.h}) must be >= 64u", rect.h >= 64f)
        }
        assertTrue("rail ammo height (${rail.ammo.h}) must be >= 60u", rail.ammo.h >= 60f)
    }

    @Test
    fun allModalCardsClampInsideSafeHorizontalAndVerticalInsets() {
        val configs = listOf(
            ViewportCfg(960f, 540f, 0f, 12f, 48f, 0f),
            ViewportCfg(960f, 540f, 12f, 12f, 48f, 48f),
            ViewportCfg(1212f, 540f, 16f, 16f, 44f, 44f),
            ViewportCfg(1212f, 540f, 34f, 34f, 48f, 48f),
            ViewportCfg(960f, 720f, 24f, 16f, 24f, 24f),
        )
        for (vp in configs) {
            val tag = "${vp.worldW}x${vp.worldH}(T=${vp.safeTop},B=${vp.safeBottom},L=${vp.safeLeft},R=${vp.safeRight})"
            val safeBounds = HitRect(
                vp.safeLeft,
                vp.safeBottom,
                vp.worldW - vp.safeLeft - vp.safeRight,
                vp.worldH - vp.safeTop - vp.safeBottom,
            )
            val cards = listOf(
                "title" to CraterUiLayout.title(vp.worldW, vp.worldH, vp.safeTop, vp.safeBottom, vp.safeLeft, vp.safeRight).card,
                "settings" to CraterUiLayout.settings(vp.worldW, vp.worldH, vp.safeTop, vp.safeBottom, vp.safeLeft, vp.safeRight).card,
                "about" to CraterUiLayout.about(vp.worldW, vp.worldH, vp.safeTop, vp.safeBottom, vp.safeLeft, vp.safeRight).card,
                "resetConfirm" to CraterUiLayout.resetConfirm(vp.worldW, vp.worldH, vp.safeTop, vp.safeBottom, vp.safeLeft, vp.safeRight).card,
                "pause" to CraterUiLayout.pause(vp.worldW, vp.worldH, vp.safeTop, vp.safeBottom, vp.safeLeft, vp.safeRight).card,
                "passCurtain" to CraterUiLayout.passCurtain(vp.worldW, vp.worldH, vp.safeTop, vp.safeBottom, vp.safeLeft, vp.safeRight).card,
                "campaign" to CraterUiLayout.campaign(vp.worldW, vp.worldH, vp.safeTop, vp.safeBottom, vp.safeLeft, vp.safeRight).card,
                "matchSetup" to CraterUiLayout.matchSetup(vp.worldW, vp.worldH, vp.safeTop, vp.safeBottom, vp.safeLeft, vp.safeRight).card,
                "armoryShop" to CraterUiLayout.armoryShop(vp.worldW, vp.worldH, vp.safeTop, vp.safeBottom, vp.safeLeft, vp.safeRight).card,
                "roundSummary" to CraterUiLayout.roundSummary(vp.worldW, vp.worldH, vp.safeTop, vp.safeBottom, vp.safeLeft, vp.safeRight).card,
                "matchOver" to CraterUiLayout.matchOver(vp.worldW, vp.worldH, vp.safeTop, vp.safeBottom, vp.safeLeft, vp.safeRight).card,
            )
            for ((name, card) in cards) {
                assertTrue("$tag modal '$name' $card must stay inside safeBounds $safeBounds", inside(card, safeBounds))
            }
            // Verify Armory Shop, Match Setup, Campaign, and Settings interior controls stay inside clamped card with zero overlap
            val sh = CraterUiLayout.armoryShop(vp.worldW, vp.worldH, vp.safeTop, vp.safeBottom, vp.safeLeft, vp.safeRight)
            val shBoxes = sh.tabs.mapIndexed { i, r -> "tab$i" to r } +
                sh.items.mapIndexed { i, r -> "item$i" to r } +
                listOf(
                    "title" to leftInkBox("ARMORY: COMMANDER  -  CASH: $99,999", sh.titleX, sh.titleY, UiTypography.TITLE_SHOP),
                    "sidebar" to sh.sidebar, "autoEquip" to sh.autoEquip, "ready" to sh.ready,
                )
            shBoxes.forEach { (n, b) -> assertTrue("$tag ArmoryShop '$n' fits clamped card ${sh.card}", inside(b, sh.card, 4f, 4f)) }
            assertNoOverlaps("$tag ArmoryShop-clamped", shBoxes)

            val ms = CraterUiLayout.matchSetup(vp.worldW, vp.worldH, vp.safeTop, vp.safeBottom, vp.safeLeft, vp.safeRight)
            val msBoxes = ms.presets.mapIndexed { i, r -> "preset$i" to r } +
                ms.slots.mapIndexed { i, r -> "slot$i" to r } +
                listOf(
                    "title" to leftInkBox("MATCH SETUP & PASS-AND-PLAY", ms.titleX, ms.titleY, UiTypography.TITLE_WIDE),
                    "minus" to ms.minusPlayer, "plus" to ms.plusPlayer,
                    "turnMode" to ms.turnMode, "biome" to ms.biome, "wall" to ms.wallMode,
                    "dirt" to ms.dirtToggle, "weather" to ms.weatherToggle, "market" to ms.marketToggle,
                    "back" to ms.back, "start" to ms.startBattle,
                )
            msBoxes.forEach { (n, b) -> assertTrue("$tag MatchSetup '$n' fits clamped card ${ms.card}", inside(b, ms.card, 4f, 4f)) }
            assertNoOverlaps("$tag MatchSetup-clamped", msBoxes)

            val camp = CraterUiLayout.campaign(vp.worldW, vp.worldH, vp.safeTop, vp.safeBottom, vp.safeLeft, vp.safeRight)
            val campBoxes = camp.stages.mapIndexed { i, r -> "stage$i" to r } +
                listOf(
                    "title" to leftInkBox("IRON RIDGE CAMPAIGN (15 STAGES)", camp.titleX, camp.titleY, UiTypography.TITLE_WIDE),
                    "back" to camp.back,
                )
            campBoxes.forEach { (n, b) -> assertTrue("$tag Campaign '$n' fits clamped card ${camp.card}", inside(b, camp.card, 4f, 4f)) }
            assertNoOverlaps("$tag Campaign-clamped", campBoxes)

            val set = CraterUiLayout.settings(vp.worldW, vp.worldH, vp.safeTop, vp.safeBottom, vp.safeLeft, vp.safeRight)
            val setBoxes = listOf(
                "title" to centeredInkBox("SETTINGS", set.card.centerX, set.titleY, UiTypography.TITLE_MODAL),
                "closeX" to set.closeX,
                "music" to set.music, "sound" to set.sound, "haptics" to set.haptics, "traj" to set.trajectory,
                "ghost" to set.ghost, "autoFf" to set.autoFf, "motion" to set.reducedMotion, "hc" to set.highContrast,
                "reset" to set.reset, "done" to set.done,
            )
            setBoxes.forEach { (n, b) -> assertTrue("$tag Settings '$n' fits clamped card ${set.card}", inside(b, set.card, 4f, 4f)) }
            assertNoOverlaps("$tag Settings-clamped", setBoxes)
        }
    }

    @Test
    fun iconAnnotatedModalTogglesTabsAndAutoEquipFitWithoutOverlap() {
        for (vp in viewports) {
            val tag = "${vp.worldW}x${vp.worldH}"

            // Match Setup toggle pills with leading 16u icon + 5u gap
            val ms = CraterUiLayout.matchSetup(vp.worldW, vp.worldH, vp.safeTop, vp.safeBottom, vp.safeLeft, vp.safeRight)
            for ((label, rect) in listOf(
                "DIRT:OFF" to ms.dirtToggle,
                "WX:OFF" to ms.weatherToggle,
                "MKT:OFF" to ms.marketToggle,
            )) {
                val lblW = textWidth(label, UiTypography.BUTTON_COMPACT)
                val totalW = 16f + 5f + lblW
                val contentBox = HitRect(rect.centerX - totalW * 0.5f, rect.centerY - 8f, totalW, 16f)
                assertTrue("$tag MatchSetup '$label' + icon fits toggle pill $rect", inside(contentBox, rect, 4f, 4f))
            }

            // Armory Shop stacked icon + label on 5 category tabs + AUTO-EQUIP leading icon
            val sh = CraterUiLayout.armoryShop(vp.worldW, vp.worldH, vp.safeTop, vp.safeBottom, vp.safeLeft, vp.safeRight)
            ShopTab.entries.forEachIndexed { i, tab ->
                val r = sh.tabs[i]
                val lblBox = centeredInkBox(tab.label, r.centerX, r.y + r.h * 0.28f, UiTypography.SHOP_TAB)
                val iconScale = if (r.h >= 52f) 0.74f else 0.68f
                val iconHalf = 10f * iconScale
                val iconBox = HitRect(r.centerX - iconHalf, r.y + r.h * 0.71f - iconHalf, iconHalf * 2f, iconHalf * 2f)
                assertTrue("$tag Shop tab '${tab.label}' stacked label fits $r", inside(lblBox, r, 4f, 3f))
                assertTrue("$tag Shop tab '${tab.label}' stacked icon fits $r", inside(iconBox, r, 4f, 3f))
                assertFalse("$tag Shop tab '${tab.label}' icon and label must not overlap", overlaps(lblBox, iconBox))
            }
            val autoW = 20f + 8f + textWidth("AUTO-EQUIP", UiTypography.BUTTON_SECONDARY)
            val autoBox = HitRect(sh.autoEquip.centerX - autoW * 0.5f, sh.autoEquip.centerY - 10f, autoW, 20f)
            assertTrue("$tag Armory AUTO-EQUIP + icon fits ${sh.autoEquip}", inside(autoBox, sh.autoEquip, 6f, 4f))

            // Campaign locked stage padlock clears stage title
            val camp = CraterUiLayout.campaign(vp.worldW, vp.worldH, vp.safeTop, vp.safeBottom, vp.safeLeft, vp.safeRight)
            for (st in CampaignCatalog.stages) {
                val r = camp.stages[st.stageNumber - 1]
                val titleBox = centeredInkBox("${st.stageNumber}. ${st.biome.label.split(' ')[0].uppercase()}", r.centerX, r.centerY + 14f, UiTypography.SUBTITLE)
                val lockBox = HitRect(r.centerX - 8f, r.centerY - 14f - 9f, 16f, 19f)
                assertTrue("$tag Campaign stage ${st.stageNumber} padlock fits $r", inside(lockBox, r, 4f, 4f))
                assertFalse("$tag Campaign stage ${st.stageNumber} padlock clears title", overlaps(titleBox, lockBox))
            }
        }
    }
}
