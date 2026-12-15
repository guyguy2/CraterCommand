package com.happypuppy.cratercommand.render

import com.badlogic.gdx.graphics.Pixmap
import com.badlogic.gdx.graphics.Texture
import com.happypuppy.cratercommand.sim.Biome
import com.happypuppy.cratercommand.sim.TerrainField

/**
 * Dirty-rectangle Pixmap terrain cache rendering the 640x360 TerrainField with biome-specific
 * stratified pixel palettes, scorch charring, bridges, and glowing buried caches.
 */
class TerrainPixmapRenderer {
    private val pixmap = Pixmap(TerrainField.GRID_W, TerrainField.GRID_H, Pixmap.Format.RGBA8888)
    val texture: Texture = Texture(pixmap).apply {
        setFilter(Texture.TextureFilter.Nearest, Texture.TextureFilter.Nearest)
    }

    fun syncIfDirty(terrain: TerrainField) {
        if (!terrain.dirty) return

        val x0 = terrain.dirtyMinX.coerceIn(0, TerrainField.GRID_W - 1)
        val x1 = terrain.dirtyMaxX.coerceIn(0, TerrainField.GRID_W - 1)
        val y0 = terrain.dirtyMinY.coerceIn(0, TerrainField.GRID_H - 1)
        val y1 = terrain.dirtyMaxY.coerceIn(0, TerrainField.GRID_H - 1)
        val biome = terrain.currentBiome

        for (gy in y0..y1) {
            val py = TerrainField.GRID_H - 1 - gy
            val rowOffset = gy * TerrainField.GRID_W
            for (gx in x0..x1) {
                val idx = rowOffset + gx
                val mat = terrain.cells[idx]
                val scorched = terrain.scorch[idx] != 0.toByte()
                val rgba = colorForCell(biome, mat, gx, gy, scorched)
                pixmap.drawPixel(gx, py, rgba)
            }
        }

        texture.draw(pixmap, 0, 0)
        terrain.clearDirty()
    }

    private fun colorForCell(biome: Biome, mat: Byte, gx: Int, gy: Int, scorched: Boolean): Int {
        if (mat == TerrainField.MAT_EMPTY) return 0x00000000

        val dither = ((gx * 7 + gy * 13) and 3)
        val baseRgba = when (mat) {
            TerrainField.MAT_BRIDGE -> {
                if ((gx % 6) == 0 || (gy and 1) == 0) 0xCBD5E1FF.toInt() else 0x475569FF
            }
            TerrainField.MAT_CACHE -> {
                if (((gx + gy) and 1) == 0) 0xF59E0BFF.toInt() else 0x1E293BFF
            }
            TerrainField.MAT_TOPSOIL -> when (biome) {
                Biome.ALPINE -> if (dither == 0) 0x34D399FF else 0x10B981FF
                Biome.CANYON -> if (dither == 0) 0xF59E0BFF.toInt() else 0xD97706FF.toInt()
                Biome.VOLCANO -> if (dither == 0) 0x475569FF else 0x334155FF
                Biome.GLACIER -> if (dither == 0) 0xF8FAFCFF.toInt() else 0xBAE6FDFF.toInt()
                Biome.NEON -> if (dither == 0) 0x22D3EEFF else 0x0E7490FF
            }
            TerrainField.MAT_SUBSOIL -> {
                val wave = ((gx * 3 + gy * 7) and 1)
                val strata = ((gy / 6 + ((gx / 11) and 1)) and 3)
                when (biome) {
                    Biome.ALPINE -> if (strata == 0) 0x78553AFF else if (wave == 0) 0x5C3F2BFF else 0x533826FF
                    Biome.CANYON -> if (strata == 0) 0xB45309FF.toInt() else if (strata == 1) 0x9A3412FF.toInt() else 0x7C2D12FF
                    Biome.VOLCANO -> if (strata == 0) 0x3F2E2EFF else 0x291E24FF
                    Biome.GLACIER -> if (strata == 0) 0x38BDF8FF else 0x0284C7FF
                    Biome.NEON -> if (strata == 0) 0x1E293BFF else 0x11182CFF
                }
            }
            else -> { // MAT_BEDROCK
                val vein = ((gx * 3 + gy * 5) % 17 == 0)
                when (biome) {
                    Biome.ALPINE -> if (vein) 0x64748BFF else 0x334155FF
                    Biome.CANYON -> if (vein) 0x7C2D12FF else 0x451A03FF
                    Biome.VOLCANO -> if (vein) 0xF97316FF.toInt() else 0x1C1917FF
                    Biome.GLACIER -> if (vein) 0x7DD3FCFF else 0x1E3A5FFF
                    Biome.NEON -> if (vein) 0x06B6D4FF else 0x0B1020FF
                }
            }
        }

        if (!scorched) return baseRgba
        // Darken RGB channels by 55% for crisp blast-charred crater rims
        val r = (((baseRgba ushr 24) and 0xFF) * 45) / 100
        val g = (((baseRgba ushr 16) and 0xFF) * 45) / 100
        val b = (((baseRgba ushr 8) and 0xFF) * 45) / 100
        return (r shl 24) or (g shl 16) or (b shl 8) or 0xFF
    }

    fun dispose() {
        texture.dispose()
        pixmap.dispose()
    }
}
