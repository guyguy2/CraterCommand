package com.happypuppy.cratercommand.sim

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * 640x360 destructible pixel terrain (2.0 world units per cell -> 1280x720 battlefield).
 * Zero allocations during falling-dirt slumping and cratering; tracks dirty rectangles
 * so the renderer only updates modified Pixmap regions.
 */
class TerrainField {
    val cells = ByteArray(GRID_W * GRID_H)
    val scorch = ByteArray(GRID_W * GRID_H)

    // Column slump tracking to avoid scanning static columns every tick
    private val activeColumns = BooleanArray(GRID_W)
    private val columnFallSpeed = ByteArray(GRID_W)
    private var slumpTickParity: Int = 0
    var hasActiveSlump: Boolean = false
        private set

    var dirty: Boolean = true
        private set
    var dirtyMinX: Int = 0
        private set
    var dirtyMaxX: Int = GRID_W - 1
        private set
    var dirtyMinY: Int = 0
        private set
    var dirtyMaxY: Int = GRID_H - 1
        private set

    var currentBiome: Biome = Biome.ALPINE
        private set

    fun clearDirty() {
        dirty = false
        dirtyMinX = GRID_W - 1
        dirtyMaxX = 0
        dirtyMinY = GRID_H - 1
        dirtyMaxY = 0
    }

    private fun markDirtyCell(gx: Int, gy: Int) {
        val x = gx.coerceIn(0, GRID_W - 1)
        val y = gy.coerceIn(0, GRID_H - 1)
        if (!dirty) {
            dirty = true
            dirtyMinX = x
            dirtyMaxX = x
            dirtyMinY = y
            dirtyMaxY = y
        } else {
            if (x < dirtyMinX) dirtyMinX = x
            if (x > dirtyMaxX) dirtyMaxX = x
            if (y < dirtyMinY) dirtyMinY = y
            if (y > dirtyMaxY) dirtyMaxY = y
        }
    }

    private fun markDirtyBox(x0: Int, y0: Int, x1: Int, y1: Int) {
        markDirtyCell(x0, y0)
        markDirtyCell(x1, y1)
    }

    fun getCell(gx: Int, gy: Int): Byte {
        if (gx < 0 || gx >= GRID_W || gy < 0 || gy >= GRID_H) return MAT_EMPTY
        return cells[gy * GRID_W + gx]
    }

    fun setCell(gx: Int, gy: Int, mat: Byte) {
        if (gx < 0 || gx >= GRID_W || gy < 0 || gy >= GRID_H) return
        val idx = gy * GRID_W + gx
        if (cells[idx] != mat) {
            cells[idx] = mat
            if (mat == MAT_EMPTY) scorch[idx] = 0
            markDirtyCell(gx, gy)
        }
    }

    fun isSolidCell(gx: Int, gy: Int): Boolean {
        if (gx < 0 || gx >= GRID_W) return false
        if (gy < 0) return true
        if (gy >= GRID_H) return false
        return cells[gy * GRID_W + gx] != MAT_EMPTY
    }

    fun isSolidWorld(wx: Float, wy: Float): Boolean {
        val gx = floor(wx / CELL_SIZE).toInt()
        val gy = floor(wy / CELL_SIZE).toInt()
        return isSolidCell(gx, gy)
    }

    fun generate(biome: Biome, rng: SplitMix64) {
        currentBiome = biome
        cells.fill(MAT_EMPTY)
        scorch.fill(0)
        activeColumns.fill(false)
        columnFallSpeed.fill(0)
        slumpTickParity = 0
        hasActiveSlump = false

        val heights = IntArray(GRID_W)
        val p1 = rng.nextFloat(0f, 6.28f)
        val p2 = rng.nextFloat(0f, 6.28f)
        val p3 = rng.nextFloat(0f, 6.28f)

        for (gx in 0 until GRID_W) {
            val u = gx.toFloat() / GRID_W.toFloat()
            val raw = when (biome) {
                Biome.ALPINE -> {
                    val twin = sin(u * PI * 2.1 + p1) * 52.0 + cos(u * PI * 4.4 + p2) * 26.0
                    val ridge = sin(u * PI * 9.0 + p3) * 11.0
                    148.0 + twin + ridge
                }
                Biome.CANYON -> {
                    val mesa = if (u in 0.38f..0.62f) {
                        72.0 // deep canyon gorge in middle
                    } else {
                        178.0 + sin(u * PI * 3.0 + p1) * 24.0
                    }
                    val step = (sin(u * PI * 14.0 + p2) * 6.0)
                    mesa + step
                }
                Biome.VOLCANO -> {
                    val distCenter = abs(u - 0.5f) * 2.0
                    val cone = (1.0 - distCenter) * 145.0
                    val craterDip = if (distCenter < 0.14) -24.0 else 0.0
                    95.0 + cone + craterDip + sin(u * PI * 7.0 + p1) * 12.0
                }
                Biome.GLACIER -> {
                    val jagged = abs(sin(u * PI * 3.5 + p1)) * 68.0 + sin(u * PI * 11.0 + p2) * 16.0
                    112.0 + jagged
                }
                Biome.NEON -> {
                    val plateauStep = floor(sin(u * PI * 3.2 + p1) * 3.0) * 18.0
                    142.0 + plateauStep + cos(u * PI * 6.0 + p3) * 14.0
                }
            }
            heights[gx] = raw.roundToInt().coerceIn(MIN_HEIGHT_CELL, MAX_HEIGHT_CELL)
        }

        // Smooth sudden steps slightly (except Canyon cliffs)
        if (biome != Biome.CANYON) {
            for (pass in 0 until 2) {
                for (gx in 1 until GRID_W - 1) {
                    heights[gx] = (heights[gx - 1] + heights[gx] * 2 + heights[gx + 1]) / 4
                }
            }
        }

        for (gx in 0 until GRID_W) {
            val h = heights[gx]
            val bedrockTop = max(14, (h * 0.42f).roundToInt())
            val subsoilTop = max(bedrockTop, h - 4)
            for (gy in 0 until h) {
                val mat = when {
                    gy < bedrockTop -> MAT_BEDROCK
                    gy < subsoilTop -> MAT_SUBSOIL
                    else -> MAT_TOPSOIL
                }
                cells[gy * GRID_W + gx] = mat
            }
        }

        // Canyon and Neon biomes feature destructible 3-cell-thick steel truss bridges spanning central chasms
        if (biome == Biome.CANYON || biome == Biome.NEON) {
            val bridgeLeft = (GRID_W * 0.37f).roundToInt()
            val bridgeRight = (GRID_W * 0.63f).roundToInt()
            val bridgeY = (heights[bridgeLeft - 2] + heights[bridgeRight + 2]) / 2
            for (gx in bridgeLeft..bridgeRight) {
                for (dy in 0..2) {
                    val gy = (bridgeY - dy).coerceIn(20, GRID_H - 20)
                    cells[gy * GRID_W + gx] = MAT_BRIDGE
                }
            }
        }

        // Embed 3 subterranean ammo caches away from far edges
        val cacheCount = 3
        for (i in 0 until cacheCount) {
            val cx = rng.nextInt(GRID_W / 5, (GRID_W * 4) / 5)
            val surf = surfaceCellY(cx)
            val cy = (surf - rng.nextInt(12, 28)).coerceIn(18, surf - 8)
            if (cy > 14) {
                for (dx in -1..1) {
                    for (dy in 0..1) {
                        val idx = (cy + dy) * GRID_W + (cx + dx)
                        if (cells[idx] != MAT_EMPTY) {
                            cells[idx] = MAT_CACHE
                        }
                    }
                }
            }
        }

        markDirtyBox(0, 0, GRID_W - 1, GRID_H - 1)
    }

    fun surfaceCellY(gx: Int): Int {
        val x = gx.coerceIn(0, GRID_W - 1)
        for (gy in GRID_H - 1 downTo 0) {
            if (cells[gy * GRID_W + x] != MAT_EMPTY) {
                return gy + 1
            }
        }
        return 0
    }

    fun surfaceWorldY(wx: Float): Float {
        val gx = floor(wx / CELL_SIZE).toInt().coerceIn(0, GRID_W - 1)
        return surfaceCellY(gx) * CELL_SIZE
    }

    /**
     * Finds the highest solid support at or below [currentY] (+ small step climb),
     * so tanks can drive underneath overhangs or stand atop bridges above chasms.
     */
    fun supportYUnderTank(wx: Float, currentY: Float, maxClimbCells: Int = 5): Float {
        val gx = floor(wx / CELL_SIZE).toInt().coerceIn(0, GRID_W - 1)
        val curCell = floor(currentY / CELL_SIZE).toInt().coerceIn(0, GRID_H - 1)
        val topSearch = min(GRID_H - 1, curCell + maxClimbCells)
        // First check if a small step up/down within climb tolerance lands on solid surface
        for (gy in topSearch downTo 0) {
            if (cells[gy * GRID_W + gx] != MAT_EMPTY) {
                // Only treat as floor if cell above is empty (avoid snapping up through ceilings)
                if (gy == GRID_H - 1 || cells[(gy + 1) * GRID_W + gx] == MAT_EMPTY || gy <= curCell) {
                    return (gy + 1) * CELL_SIZE
                }
            }
        }
        return 0f
    }

    /**
     * Estimates the outward terrain surface normal at world position (wx, wy)
     * from a 5x5 neighborhood solid-cell gradient. Returns (0, 1) if ambiguous.
     */
    fun surfaceNormal(wx: Float, wy: Float): Pair<Float, Float> {
        val cx = floor(wx / CELL_SIZE).toInt()
        val cy = floor(wy / CELL_SIZE).toInt()
        var nx = 0f
        var ny = 0f
        for (dy in -2..2) {
            for (dx in -2..2) {
                if (dx == 0 && dy == 0) continue
                if (isSolidCell(cx + dx, cy + dy)) {
                    nx -= dx.toFloat()
                    ny -= dy.toFloat()
                }
            }
        }
        val len = sqrt(nx * nx + ny * ny)
        return if (len > 0.001f) (nx / len) to (ny / len) else 0f to 1f
    }

    /**
     * Computes terrain hull slope pitch angle in degrees under a tank's left and right treads.
     * Returns 0f if one tread hangs off a sheer cliff (> 20u drop).
     */
    fun terrainSlopeAngleDeg(wx: Float, wy: Float, halfSpanWorld: Float = 11f): Float {
        val lx = (wx - halfSpanWorld).coerceIn(2f, WORLD_W - 2f)
        val rx = (wx + halfSpanWorld).coerceIn(2f, WORLD_W - 2f)
        val ly = supportYUnderTank(lx, wy + 6f, maxClimbCells = 8)
        val ry = supportYUnderTank(rx, wy + 6f, maxClimbCells = 8)
        if (abs(ly - wy) > 20f || abs(ry - wy) > 20f) return 0f
        val deg = atan2(ry - ly, (rx - lx).coerceAtLeast(1f)) * (180f / PI.toFloat())
        return deg.coerceIn(-36f, 36f)
    }

    /**
     * Flattens small pads and returns world (x, y) spawn positions separated fairly across the map.
     */
    fun computeTankSpawns(count: Int, rng: SplitMix64): List<Pair<Float, Float>> {
        val clamped = count.coerceIn(2, 6)
        val margin = 76f
        val usableW = WORLD_W - margin * 2f
        val step = usableW / (clamped - 1).coerceAtLeast(1)
        val result = ArrayList<Pair<Float, Float>>(clamped)
        for (i in 0 until clamped) {
            val baseX = margin + step * i
            val jitter = if (clamped <= 2) rng.nextFloat(-24f, 24f) else rng.nextFloat(-step * 0.18f, step * 0.18f)
            val wx = (baseX + jitter).coerceIn(52f, WORLD_W - 52f)
            flattenPad(wx, halfWidthCells = 4)
            val wy = surfaceWorldY(wx)
            result.add(wx to wy)
        }
        return result
    }

    fun flattenPad(wx: Float, halfWidthCells: Int = 4) {
        val centerGx = floor(wx / CELL_SIZE).toInt().coerceIn(halfWidthCells, GRID_W - 1 - halfWidthCells)
        val targetH = surfaceCellY(centerGx).coerceIn(MIN_HEIGHT_CELL, MAX_HEIGHT_CELL)
        for (gx in centerGx - halfWidthCells..centerGx + halfWidthCells) {
            val cur = surfaceCellY(gx)
            if (cur > targetH) {
                for (gy in targetH until cur) {
                    setCell(gx, gy, MAT_EMPTY)
                }
            } else if (cur < targetH) {
                for (gy in cur until targetH) {
                    val mat = if (gy >= targetH - 2) MAT_TOPSOIL else MAT_SUBSOIL
                    setCell(gx, gy, mat)
                }
            }
        }
    }

    /**
     * Carves an elliptical/circular blast crater. Returns number of cells removed and records
     * any breached subterranean ammo caches into [breachedCaches].
     */
    fun carveCrater(
        wx: Float,
        wy: Float,
        radiusWorld: Float,
        vaporizeBedrock: Boolean,
        breachedCaches: MutableList<Pair<Float, Float>>? = null,
    ): Int {
        val cx = floor(wx / CELL_SIZE).toInt()
        val cy = floor(wy / CELL_SIZE).toInt()
        val rCells = ceilDiv(radiusWorld, CELL_SIZE)
        val rFloat = radiusWorld / CELL_SIZE
        val rSq = rFloat * rFloat
        val innerScorch = rFloat + 2.2f
        val innerScorchSq = innerScorch * innerScorch
        val outerScorch = rFloat + 4.4f
        val outerScorchSq = outerScorch * outerScorch
        val hotBlast = radiusWorld >= 40f

        val x0 = max(0, cx - rCells - 5)
        val x1 = min(GRID_W - 1, cx + rCells + 5)
        val y0 = max(0, cy - rCells - 5)
        val y1 = min(GRID_H - 1, cy + rCells + 5)

        var removed = 0
        var scorched = 0
        var cacheTriggered = false

        for (gy in y0..y1) {
            val dy = (gy - cy).toFloat()
            for (gx in x0..x1) {
                val dx = (gx - cx).toFloat()
                val d2 = dx * dx + dy * dy
                val idx = gy * GRID_W + gx
                val mat = cells[idx]
                if (mat == MAT_EMPTY) continue

                if (d2 <= rSq) {
                    val canDestroy = when (mat) {
                        MAT_BEDROCK -> vaporizeBedrock || d2 <= rSq * 0.25f
                        else -> true
                    }
                    if (canDestroy) {
                        if (mat == MAT_CACHE && !cacheTriggered) {
                            cacheTriggered = true
                            breachedCaches?.add((gx + 0.5f) * CELL_SIZE to (gy + 0.5f) * CELL_SIZE)
                        }
                        cells[idx] = MAT_EMPTY
                        scorch[idx] = 0
                        removed++
                    } else if (d2 <= outerScorchSq) {
                        val level: Byte = if (hotBlast) SCORCH_EMBER else SCORCH_CHAR
                        if (scorch[idx] < level) {
                            scorch[idx] = level
                            scorched++
                        }
                    }
                } else if (d2 <= innerScorchSq) {
                    val level: Byte = if (hotBlast) SCORCH_EMBER else SCORCH_CHAR
                    if (scorch[idx] < level) {
                        scorch[idx] = level
                        scorched++
                    }
                } else if (d2 <= outerScorchSq) {
                    if (scorch[idx] < SCORCH_SINGE) {
                        scorch[idx] = SCORCH_SINGE
                        scorched++
                    }
                }
            }
        }

        if (removed > 0 || scorched > 0) {
            markDirtyBox(x0, y0, x1, y1)
        }
        if (removed > 0) {
            markSlumpColumns(x0, x1)
        }
        return removed
    }

    fun addDirtMound(wx: Float, wy: Float, radiusWorld: Float, mat: Byte = MAT_TOPSOIL): Int {
        val cx = floor(wx / CELL_SIZE).toInt()
        val cy = floor(wy / CELL_SIZE).toInt()
        val rCells = ceilDiv(radiusWorld, CELL_SIZE)
        val rSq = (radiusWorld / CELL_SIZE) * (radiusWorld / CELL_SIZE)

        val x0 = max(0, cx - rCells)
        val x1 = min(GRID_W - 1, cx + rCells)
        val y0 = max(0, cy - rCells)
        val y1 = min(GRID_H - 16, cy + rCells)

        var added = 0
        for (gy in y0..y1) {
            val dy = (gy - cy).toFloat()
            for (gx in x0..x1) {
                val dx = (gx - cx).toFloat()
                if (dx * dx + dy * dy <= rSq) {
                    val idx = gy * GRID_W + gx
                    if (cells[idx] == MAT_EMPTY) {
                        cells[idx] = if (gy > cy + rCells * 0.45f) MAT_TOPSOIL else mat
                        scorch[idx] = 0
                        added++
                    }
                }
            }
        }
        if (added > 0) {
            markDirtyBox(x0, y0, x1, y1)
            markSlumpColumns(x0, x1)
        }
        return added
    }

    /**
     * Pours liquid dirt that flows downhill and settles into craters and valleys.
     */
    fun pourLiquidDirt(wx: Float, wy: Float, particleCount: Int, rng: SplitMix64): Int {
        val startGx = floor(wx / CELL_SIZE).toInt().coerceIn(2, GRID_W - 3)
        val startGy = floor(wy / CELL_SIZE).toInt().coerceIn(4, GRID_H - 20)
        var minX = startGx
        var maxX = startGx
        var minY = startGy
        var maxY = startGy
        var placed = 0

        for (i in 0 until particleCount) {
            var gx = (startGx + rng.nextInt(-3, 3)).coerceIn(1, GRID_W - 2)
            var gy = (startGy + rng.nextInt(0, 6)).coerceIn(1, GRID_H - 18)
            // Flow downward & sideways to lowest neighbor
            for (step in 0 until 220) {
                if (gy > 0 && cells[(gy - 1) * GRID_W + gx] == MAT_EMPTY) {
                    gy--
                    continue
                }
                val leftOpen = gx > 1 && cells[gy * GRID_W + (gx - 1)] == MAT_EMPTY &&
                    (gy == 0 || cells[(gy - 1) * GRID_W + (gx - 1)] == MAT_EMPTY)
                val rightOpen = gx < GRID_W - 2 && cells[gy * GRID_W + (gx + 1)] == MAT_EMPTY &&
                    (gy == 0 || cells[(gy - 1) * GRID_W + (gx + 1)] == MAT_EMPTY)
                if (leftOpen && rightOpen) {
                    gx += if (rng.nextBool()) 1 else -1
                } else if (leftOpen) {
                    gx--
                } else if (rightOpen) {
                    gx++
                } else {
                    break
                }
            }
            // Place at first empty cell above settled position
            while (gy < GRID_H - 16 && cells[gy * GRID_W + gx] != MAT_EMPTY) {
                gy++
            }
            if (gy < GRID_H - 16 && cells[gy * GRID_W + gx] == MAT_EMPTY) {
                cells[gy * GRID_W + gx] = MAT_SUBSOIL
                scorch[gy * GRID_W + gx] = 0
                placed++
                if (gx < minX) minX = gx
                if (gx > maxX) maxX = gx
                if (gy < minY) minY = gy
                if (gy > maxY) maxY = gy
            }
        }
        if (placed > 0) {
            markDirtyBox(minX, minY, maxX, maxY)
            markSlumpColumns(minX, maxX)
        }
        return placed
    }

    fun deployBridge(wx: Float, wy: Float, halfWidthWorld: Float = 32f): Int {
        val cx = floor(wx / CELL_SIZE).toInt()
        val cy = floor(wy / CELL_SIZE).toInt().coerceIn(10, GRID_H - 24)
        val halfCells = ceilDiv(halfWidthWorld, CELL_SIZE)
        val x0 = max(1, cx - halfCells)
        val x1 = min(GRID_W - 2, cx + halfCells)
        var placed = 0
        for (gx in x0..x1) {
            for (dy in 0..2) {
                val gy = cy - dy
                if (gy >= 4) {
                    val idx = gy * GRID_W + gx
                    if (cells[idx] == MAT_EMPTY) {
                        cells[idx] = MAT_BRIDGE
                        scorch[idx] = 0
                        placed++
                    }
                }
            }
        }
        if (placed > 0) {
            markDirtyBox(x0, max(0, cy - 2), x1, cy)
        }
        return placed
    }

    /**
     * Carves a narrow beam line (used by Beam Cannon / Laser).
     */
    fun carveLine(x1: Float, y1: Float, x2: Float, y2: Float, halfThicknessWorld: Float = 4f): Int {
        val dx = x2 - x1
        val dy = y2 - y1
        val dist = sqrt(dx * dx + dy * dy).coerceAtLeast(1f)
        val steps = (dist / CELL_SIZE).roundToInt().coerceAtLeast(1)
        var removed = 0
        for (s in 0..steps) {
            val t = s.toFloat() / steps.toFloat()
            val wx = x1 + dx * t
            val wy = y1 + dy * t
            removed += carveCrater(wx, wy, halfThicknessWorld, vaporizeBedrock = true, breachedCaches = null)
        }
        return removed
    }

    fun markSlumpColumns(minGx: Int, maxGx: Int) {
        val x0 = max(0, minGx)
        val x1 = min(GRID_W - 1, maxGx)
        for (gx in x0..x1) {
            activeColumns[gx] = true
            if (columnFallSpeed[gx] < 1) columnFallSpeed[gx] = 1
        }
        hasActiveSlump = true
    }

    /**
     * Zero-allocation accelerating cellular avalanche & angle-of-repose slumping.
     * Unsupported TOPSOIL and SUBSOIL cells accelerate downward onto solid support,
     * and overly steep 1-cell spires (> 3-cell vertical drop) cascade diagonally into
     * natural 16-bit crater slopes while strictly conserving 100% of dirt cell mass.
     */
    fun stepFallingDirt(cellsPerTick: Int = 2): Int {
        if (!hasActiveSlump) return 0
        var totalMoved = 0
        var anyColumnStillMoving = false
        slumpTickParity = slumpTickParity xor 1
        val maxPasses = (cellsPerTick * 2).coerceIn(2, 5)

        for (gx in 0 until GRID_W) {
            if (!activeColumns[gx]) continue
            var movedInCol = 0
            val colPasses = min(maxPasses, max(cellsPerTick, columnFallSpeed[gx].toInt()))

            // 1. Accelerating vertical gravity fall
            for (pass in 0 until colPasses) {
                var passMoved = 0
                for (gy in 1 until GRID_H) {
                    val idx = gy * GRID_W + gx
                    val mat = cells[idx]
                    if (mat == MAT_TOPSOIL || mat == MAT_SUBSOIL) {
                        val belowIdx = (gy - 1) * GRID_W + gx
                        if (cells[belowIdx] == MAT_EMPTY) {
                            cells[belowIdx] = mat
                            scorch[belowIdx] = scorch[idx]
                            cells[idx] = MAT_EMPTY
                            scorch[idx] = 0
                            markDirtyCell(gx, gy - 1)
                            markDirtyCell(gx, gy)
                            passMoved++
                            movedInCol++
                        }
                    }
                }
                if (passMoved == 0) break
            }

            // 2. Angle-of-repose diagonal cascade for unsupported sheer spires (drop >= 3 cells)
            if (movedInCol == 0 && gx in 1 until GRID_W - 1) {
                val topY = surfaceCellY(gx) - 1
                if (topY >= 3) {
                    val idx = topY * GRID_W + gx
                    val mat = cells[idx]
                    if (mat == MAT_TOPSOIL || mat == MAT_SUBSOIL) {
                        val firstDir = if (((gx + slumpTickParity) and 1) == 0) -1 else 1
                        var slid = false
                        for (attempt in 0..1) {
                            val dir = if (attempt == 0) firstDir else -firstDir
                            val nx = gx + dir
                            // Cascade only when adjacent column has a sheer >= 3-cell cliff drop
                            if (cells[topY * GRID_W + nx] == MAT_EMPTY &&
                                cells[(topY - 1) * GRID_W + nx] == MAT_EMPTY &&
                                cells[(topY - 2) * GRID_W + nx] == MAT_EMPTY &&
                                cells[(topY - 3) * GRID_W + nx] == MAT_EMPTY
                            ) {
                                val dstIdx = (topY - 1) * GRID_W + nx
                                cells[dstIdx] = mat
                                scorch[dstIdx] = scorch[idx]
                                cells[idx] = MAT_EMPTY
                                scorch[idx] = 0
                                markDirtyCell(gx, topY)
                                markDirtyCell(nx, topY - 1)
                                activeColumns[nx] = true
                                if (columnFallSpeed[nx] < 1) columnFallSpeed[nx] = 1
                                movedInCol++
                                slid = true
                                break
                            }
                        }
                        if (slid && gx > 1) activeColumns[gx - 1] = true
                        if (slid && gx < GRID_W - 2) activeColumns[gx + 1] = true
                    }
                }
            }

            if (movedInCol > 0) {
                totalMoved += movedInCol
                anyColumnStillMoving = true
                if (columnFallSpeed[gx] < maxPasses.toByte()) {
                    columnFallSpeed[gx] = (columnFallSpeed[gx] + 1).toByte()
                }
                // Wake adjacent columns so steep rims/spires continue cascading once falling cells clear
                if (gx > 0) activeColumns[gx - 1] = true
                if (gx < GRID_W - 1) activeColumns[gx + 1] = true
            } else {
                activeColumns[gx] = false
                columnFallSpeed[gx] = 0
            }
        }
        hasActiveSlump = anyColumnStillMoving
        return totalMoved
    }

    fun countMaterial(mat: Byte): Int {
        var count = 0
        for (c in cells) {
            if (c == mat) count++
        }
        return count
    }

    fun countSlumpableDirt(): Int {
        var count = 0
        for (c in cells) {
            if (c == MAT_TOPSOIL || c == MAT_SUBSOIL) count++
        }
        return count
    }

    private fun ceilDiv(v: Float, step: Float): Int =
        kotlin.math.ceil((v / step).toDouble()).toInt()

    companion object {
        const val GRID_W = 640
        const val GRID_H = 360
        const val CELL_SIZE = 2.0f
        const val WORLD_W = GRID_W * CELL_SIZE // 1280f
        const val WORLD_H = GRID_H * CELL_SIZE // 720f

        const val MIN_HEIGHT_CELL = 36   // 72 u
        const val MAX_HEIGHT_CELL = 165  // 330 u

        const val MAT_EMPTY: Byte = 0
        const val MAT_TOPSOIL: Byte = 1
        const val MAT_SUBSOIL: Byte = 2
        const val MAT_BEDROCK: Byte = 3
        const val MAT_BRIDGE: Byte = 4
        const val MAT_CACHE: Byte = 5

        const val SCORCH_NONE: Byte = 0
        const val SCORCH_SINGE: Byte = 1
        const val SCORCH_CHAR: Byte = 2
        const val SCORCH_EMBER: Byte = 3
    }
}
