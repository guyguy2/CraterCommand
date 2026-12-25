package com.happypuppy.cratercommand.render

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.graphics.GL20
import com.badlogic.gdx.graphics.Pixmap
import com.badlogic.gdx.graphics.Texture
import com.badlogic.gdx.graphics.TextureData
import com.happypuppy.cratercommand.sim.Biome
import com.happypuppy.cratercommand.sim.TerrainField
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * 16-bit SNES/Neo-Geo dirty-rectangle Pixmap terrain renderer for the 640x360 TerrainField.
 * Features organic warped sedimentary strata with 4x4 Bayer ordered dithering, sunlit surface
 * bevels, under-crust contact shadows, directional cliff relief, faceted bedrock veins,
 * riveted steel truss bridges, hazard-striped buried caches, and multi-zone blast charring.
 * Zero allocations inside syncIfDirty().
 */
class TerrainPixmapRenderer {
    // Blending.None is critical: default SourceOver turns drawPixel(..., 0x00000000) into a no-op
    // and prevents carved craters or falling dirt from ever erasing terrain pixels.
    private val pixmap = Pixmap(TerrainField.GRID_W, TerrainField.GRID_H, Pixmap.Format.RGBA8888).apply {
        blending = Pixmap.Blending.None
    }
    private val textureData = ManagedPixmapTextureData(pixmap)
    val texture: Texture = Texture(textureData).apply {
        setFilter(Texture.TextureFilter.Nearest, Texture.TextureFilter.Nearest)
    }

    /**
     * Re-applies Nearest filtering and reloads the managed Pixmap texture on resume so terrain
     * remains intact across Android EGL context recreation or surface restoration.
     */
    fun onResume() {
        texture.setFilter(Texture.TextureFilter.Nearest, Texture.TextureFilter.Nearest)
        texture.load(textureData)
    }

    /**
     * Uploads updated terrain pixels directly to the live GL texture via glTexSubImage2D.
     * Unlike [Texture.draw], this works on our managed Pixmap texture because [textureData]
     * retains ownership of the same up-to-date [pixmap] across GL context reloads.
     */
    private fun uploadPixmap() {
        texture.bind()
        Gdx.gl.glTexSubImage2D(
            GL20.GL_TEXTURE_2D,
            0,
            0,
            0,
            pixmap.width,
            pixmap.height,
            pixmap.glFormat,
            pixmap.glType,
            pixmap.pixels,
        )
    }

    // Precomputed organic strata vertical warp per column (zero trig inside pixel loop)
    private val strataWarp = IntArray(TerrainField.GRID_W) { gx ->
        val u = gx.toDouble() / TerrainField.GRID_W.toDouble()
        (sin(u * PI * 6.0) * 5.2 + cos(u * PI * 15.0 + 1.1) * 2.4 + sin(u * PI * 29.0) * 1.1).roundToInt()
    }

    // 4x4 Bayer ordered dithering matrix (values 0..15)
    private val bayer4 = intArrayOf(
        0, 8, 2, 10,
        12, 4, 14, 6,
        3, 11, 1, 9,
        15, 7, 13, 5,
    )

    fun syncIfDirty(terrain: TerrainField) {
        if (!terrain.dirty) return

        // Expand slightly downward & horizontally so newly exposed crater lips get fresh bevels
        val x0 = (terrain.dirtyMinX - 1).coerceIn(0, TerrainField.GRID_W - 1)
        val x1 = (terrain.dirtyMaxX + 1).coerceIn(0, TerrainField.GRID_W - 1)
        val y0 = (terrain.dirtyMinY - 5).coerceIn(0, TerrainField.GRID_H - 1)
        val y1 = (terrain.dirtyMaxY + 2).coerceIn(0, TerrainField.GRID_H - 1)
        val biome = terrain.currentBiome

        for (gy in y0..y1) {
            val py = TerrainField.GRID_H - 1 - gy
            val rowOffset = gy * TerrainField.GRID_W
            for (gx in x0..x1) {
                val idx = rowOffset + gx
                val mat = terrain.cells[idx]
                if (mat == TerrainField.MAT_EMPTY) {
                    pixmap.drawPixel(gx, py, 0x00000000)
                    continue
                }
                val scorchLevel = terrain.scorch[idx]
                val rgba = shadeCell(terrain, biome, mat, gx, gy, scorchLevel)
                pixmap.drawPixel(gx, py, rgba)
            }
        }

        uploadPixmap()
        terrain.clearDirty()
    }

    private fun shadeCell(
        terrain: TerrainField,
        biome: Biome,
        mat: Byte,
        gx: Int,
        gy: Int,
        scorchLevel: Byte,
    ): Int {
        val h = cellHash(gx, gy)
        val bayer = bayer4[((gy and 3) shl 2) or (gx and 3)]

        // Distance from open sky directly above (0 = top exposed pixel, 1..4 = near surface, 5 = deep)
        var depthAbove = 5
        for (d in 1..4) {
            val ny = gy + d
            if (ny >= TerrainField.GRID_H || terrain.cells[ny * TerrainField.GRID_W + gx] == TerrainField.MAT_EMPTY) {
                depthAbove = d - 1
                break
            }
        }
        val leftExposed = gx > 0 && terrain.cells[gy * TerrainField.GRID_W + (gx - 1)] == TerrainField.MAT_EMPTY
        val rightExposed = gx < TerrainField.GRID_W - 1 && terrain.cells[gy * TerrainField.GRID_W + (gx + 1)] == TerrainField.MAT_EMPTY
        val belowExposed = gy > 0 && terrain.cells[(gy - 1) * TerrainField.GRID_W + gx] == TerrainField.MAT_EMPTY

        var rgba = when (mat) {
            TerrainField.MAT_BRIDGE -> shadeBridge(gx, gy, depthAbove, belowExposed)
            TerrainField.MAT_CACHE -> shadeCache(gx, gy, h)
            TerrainField.MAT_TOPSOIL -> shadeTopsoil(biome, gx, gy, depthAbove, h, bayer)
            TerrainField.MAT_SUBSOIL -> shadeSubsoil(biome, gx, gy, depthAbove, h, bayer)
            else -> shadeBedrock(biome, gx, gy, h, bayer)
        }

        // Crisp 16-bit directional beveling on exposed edges & overhangs
        if (mat != TerrainField.MAT_BRIDGE && mat != TerrainField.MAT_CACHE) {
            if (depthAbove == 0 && mat != TerrainField.MAT_TOPSOIL && scorchLevel == TerrainField.SCORCH_NONE) {
                // Freshly exposed unscorched subsoil/bedrock gets subtle sky-light bevel
                rgba = adjustBrightness(rgba, 118)
            } else if (leftExposed && !rightExposed) {
                // Top-left directional sun highlight on left-facing cliffs
                rgba = adjustBrightness(rgba, 114)
            } else if (rightExposed && !leftExposed) {
                // Cool shadow on right-facing cliff walls
                rgba = adjustBrightness(rgba, 78)
            }
            if (belowExposed) {
                // Deep under-lip ambient occlusion on overhangs
                rgba = adjustBrightness(rgba, 66)
            }
        }

        return applyScorch(rgba, scorchLevel, h, bayer)
    }

    private fun shadeBridge(gx: Int, gy: Int, depthAbove: Int, belowExposed: Boolean): Int {
        // 3-cell thick riveted steel truss girder
        if (depthAbove == 0) {
            // Top road deck with bright steel specular + rivet dots
            return if ((gx % 8) == 0) 0xF8FAFCFF.toInt() else 0xCBD5E1FF.toInt()
        }
        if (belowExposed) {
            // Bottom flange with shadow
            return if ((gx % 6) == 0) 0x64748BFF else 0x334155FF
        }
        // Middle truss X-bracing web
        val span = gx % 8
        return when {
            span == 0 || span == 4 -> 0x94A3B8FF.toInt() // vertical strut
            span == 2 || span == 6 -> 0xE2E8F0FF.toInt() // diagonal brace highlight
            else -> 0x475569FF                            // dark recessed girder bay
        }
    }

    private fun shadeCache(gx: Int, gy: Int, h: Int): Int {
        val stripe = ((gx + gy) and 3)
        return when {
            stripe <= 1 -> if ((h and 3) == 0) 0xFEF08AFF.toInt() else 0xF59E0BFF.toInt()
            else -> 0x1E293BFF
        }
    }

    private fun shadeTopsoil(biome: Biome, gx: Int, gy: Int, depthAbove: Int, h: Int, bayer: Int): Int {
        val tuft = (h and 7)
        return when (biome) {
            Biome.ALPINE -> when {
                depthAbove == 0 -> if (tuft < 3) 0x6EE7B7FF else if (tuft < 6) 0x34D399FF else 0x10B981FF
                depthAbove == 1 -> if (bayer < 8) 0x10B981FF else 0x059669FF
                depthAbove == 2 -> if (tuft == 0) 0x059669FF else 0x047857FF
                else -> 0x064E3BFF // dark mossy root overhang
            }
            Biome.CANYON -> when {
                depthAbove == 0 -> if (tuft < 3) 0xFDE68AFF.toInt() else 0xFBBF24FF.toInt()
                depthAbove == 1 -> if (bayer < 8) 0xF59E0BFF.toInt() else 0xD97706FF.toInt()
                depthAbove == 2 -> 0xB45309FF.toInt()
                else -> 0x92400EFF.toInt()
            }
            Biome.VOLCANO -> when {
                depthAbove == 0 -> if (tuft == 0) 0x94A3B8FF.toInt() else 0x64748BFF
                depthAbove == 1 -> if (bayer < 8) 0x475569FF else 0x334155FF
                else -> if (tuft == 0) 0xEA580CFF.toInt() else 0x1E293BFF
            }
            Biome.GLACIER -> when {
                depthAbove == 0 -> if (tuft < 2) 0xFFFFFFFF.toInt() else 0xF0F9FFFF.toInt()
                depthAbove == 1 -> if (bayer < 9) 0xE0F2FEFF.toInt() else 0xBAE6FDFF.toInt()
                depthAbove == 2 -> 0x7DD3FCFF
                else -> 0x38BDF8FF
            }
            Biome.NEON -> when {
                depthAbove == 0 -> if ((gx % 6) == 0) 0xA5F3FCFF.toInt() else 0x22D3EEFF
                depthAbove == 1 -> if (bayer < 8) 0x06B6D4FF else 0x0891B2FF
                else -> 0x155E75FF
            }
        }
    }

    private fun shadeSubsoil(biome: Biome, gx: Int, gy: Int, depthAbove: Int, h: Int, bayer: Int): Int {
        // Under-crust contact shadow directly beneath topsoil overhang
        val underCrustShadow = depthAbove in 3..4
        val warpedY = gy + strataWarp[gx]
        // Smooth 4-band geological strata with 4x4 Bayer ordered dithered transitions
        val bandPeriod = 14
        val pos = ((warpedY % bandPeriod) + bandPeriod) % bandPeriod
        val bandIdx = ((warpedY / bandPeriod) and 3)
        // Transition into next band near top 3 cells of each stratum using Bayer threshold
        val effectiveBand = if (pos >= bandPeriod - 3 && bayer < (pos - (bandPeriod - 4)) * 5) {
            (bandIdx + 1) and 3
        } else {
            bandIdx
        }
        val pebble = (h and 31) == 0
        val darkSpeck = (h and 31) == 17

        val base = when (biome) {
            Biome.ALPINE -> when {
                pebble -> 0x9C7A5BFF.toInt()
                darkSpeck -> 0x3E291BFF
                effectiveBand == 0 -> 0x855E42FF.toInt()
                effectiveBand == 1 -> 0x6F4B33FF
                effectiveBand == 2 -> 0x5E3E29FF
                else -> 0x4E3221FF
            }
            Biome.CANYON -> when {
                pebble -> 0xEA580CFF.toInt()
                darkSpeck -> 0x5C1D0BFF
                effectiveBand == 0 -> 0xC2591AFF.toInt()
                effectiveBand == 1 -> 0xA83E14FF.toInt()
                effectiveBand == 2 -> 0x8F2D12FF.toInt()
                else -> 0x732210FF
            }
            Biome.VOLCANO -> when {
                pebble -> 0xF97316FF.toInt() // embedded magma ember fleck
                darkSpeck -> 0x181216FF
                effectiveBand == 0 -> 0x463438FF
                effectiveBand == 1 -> 0x38282CFF
                effectiveBand == 2 -> 0x2C1E23FF
                else -> 0x23171BFF
            }
            Biome.GLACIER -> when {
                pebble -> 0xBAE6FDFF.toInt() // frost crystal facet
                darkSpeck -> 0x075985FF
                effectiveBand == 0 -> 0x38BDF8FF
                effectiveBand == 1 -> 0x0EA5E9FF
                effectiveBand == 2 -> 0x0284C7FF
                else -> 0x0369A1FF
            }
            Biome.NEON -> when {
                // Horizontal neon data-bus traces embedded in cyber terrain
                (warpedY % 18 == 0) && ((gx / 8) and 1) == 0 -> 0x0891B2FF
                pebble -> 0x22D3EEFF
                darkSpeck -> 0x0B1020FF
                effectiveBand == 0 -> 0x263552FF
                effectiveBand == 1 -> 0x1E2942FF
                effectiveBand == 2 -> 0x172036FF
                else -> 0x12192BFF
            }
        }
        return if (underCrustShadow) adjustBrightness(base, 80) else base
    }

    private fun shadeBedrock(biome: Biome, gx: Int, gy: Int, h: Int, bayer: Int): Int {
        // Diagonal fractured rock facets + mineral/magma/crystal veins
        val diag = ((gx * 2 + gy * 3 + strataWarp[gx]) % 19 + 19) % 19
        val vein = diag == 0 || (diag == 1 && bayer < 6)
        val facetLight = ((gx + gy * 2) % 11 == 0) || ((h and 15) == 0)
        val depthShade = if (gy < 18) 84 else if (gy < 34) 94 else 100

        val base = when (biome) {
            Biome.ALPINE -> when {
                vein -> 0x64748BFF
                facetLight -> 0x475569FF
                else -> 0x2D3748FF
            }
            Biome.CANYON -> when {
                vein -> 0x9A3412FF.toInt()
                facetLight -> 0x5C240BFF
                else -> 0x3B1506FF
            }
            Biome.VOLCANO -> when {
                vein -> if (bayer < 9) 0xFB923CFF.toInt() else 0xEA580CFF.toInt()
                facetLight -> 0x292224FF
                else -> 0x171314FF
            }
            Biome.GLACIER -> when {
                vein -> 0x7DD3FCFF
                facetLight -> 0x1D4ED8FF
                else -> 0x172554FF
            }
            Biome.NEON -> when {
                vein -> 0x06B6D4FF
                facetLight -> 0x1E293BFF
                else -> 0x090E1AFF
            }
        }
        return if (depthShade < 100) adjustBrightness(base, depthShade) else base
    }

    private fun applyScorch(rgba: Int, scorchLevel: Byte, h: Int, bayer: Int): Int {
        if (scorchLevel == TerrainField.SCORCH_NONE) return rgba
        val r = (rgba ushr 24) and 0xFF
        val g = (rgba ushr 16) and 0xFF
        val b = (rgba ushr 8) and 0xFF

        return when (scorchLevel) {
            TerrainField.SCORCH_SINGE -> {
                val nr = (r * 62) / 100
                val ng = (g * 56) / 100
                val nb = (b * 50) / 100
                (nr shl 24) or (ng shl 16) or (nb shl 8) or 0xFF
            }
            TerrainField.SCORCH_EMBER -> {
                // Incandescent ember specks embedded inside charred black soot rim
                if (bayer < 5 && (h and 3) == 0) {
                    0xF97316FF.toInt()
                } else if (bayer < 2) {
                    0xFACC15FF.toInt()
                } else {
                    val nr = (r * 28 + 24).coerceAtMost(255)
                    val ng = (g * 20 + 8).coerceAtMost(255)
                    val nb = (b * 18).coerceAtMost(255)
                    (nr shl 24) or (ng shl 16) or (nb shl 8) or 0xFF
                }
            }
            else -> { // SCORCH_CHAR
                val factor = if (bayer < 6) 22 else 32
                val nr = (r * factor) / 100
                val ng = (g * (factor - 4).coerceAtLeast(14)) / 100
                val nb = (b * (factor - 7).coerceAtLeast(10)) / 100
                (nr shl 24) or (ng shl 16) or (nb shl 8) or 0xFF
            }
        }
    }

    private fun adjustBrightness(rgba: Int, percent: Int): Int {
        val r = (((rgba ushr 24) and 0xFF) * percent / 100).coerceIn(0, 255)
        val g = (((rgba ushr 16) and 0xFF) * percent / 100).coerceIn(0, 255)
        val b = (((rgba ushr 8) and 0xFF) * percent / 100).coerceIn(0, 255)
        return (r shl 24) or (g shl 16) or (b shl 8) or 0xFF
    }

    private fun cellHash(gx: Int, gy: Int): Int {
        var x = gx * 374761393 + gy * 668265263
        x = (x xor (x ushr 13)) * 1274126177
        return x xor (x ushr 16)
    }

    fun dispose() {
        texture.dispose()
        pixmap.dispose()
    }
}

/**
 * Managed Pixmap-backed [TextureData] so libGDX tracks the destructible terrain texture in
 * `Texture.managedTextures` and re-uploads [pixmap] automatically on Android GL context loss.
 */
internal class ManagedPixmapTextureData(
    private val pixmap: Pixmap,
) : TextureData {
    override fun getType(): TextureData.TextureDataType = TextureData.TextureDataType.Pixmap
    override fun isPrepared(): Boolean = true
    override fun prepare() = Unit
    override fun consumePixmap(): Pixmap = pixmap
    override fun disposePixmap(): Boolean = false
    override fun consumeCustomData(target: Int) {
        throw UnsupportedOperationException("Pixmap TextureData does not use custom GL upload")
    }
    override fun getWidth(): Int = pixmap.width
    override fun getHeight(): Int = pixmap.height
    override fun getFormat(): Pixmap.Format = pixmap.format
    override fun useMipMaps(): Boolean = false
    override fun isManaged(): Boolean = true
}
