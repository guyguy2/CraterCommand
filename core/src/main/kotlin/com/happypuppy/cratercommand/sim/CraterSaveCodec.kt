package com.happypuppy.cratercommand.sim

/**
 * Pure-Kotlin corruption-safe persistence codec for Crater Command save data & preferences.
 * Zero android.* or com.badlogic.gdx.* imports.
 */
object CraterSaveCodec {
    private const val HEADER = "CCSAVE1"

    fun encode(state: SaveState): String {
        val sb = StringBuilder()
        sb.append(HEADER).append('\n')
        sb.append("maxStage=").append(state.maxUnlockedStage).append('\n')
        sb.append("sound=").append(state.soundEnabled).append('\n')
        sb.append("music=").append(state.musicEnabled).append('\n')
        sb.append("haptics=").append(state.hapticsEnabled).append('\n')
        sb.append("traj=").append(state.trajectoryPreview).append('\n')
        sb.append("ghost=").append(state.ghostShotEnabled).append('\n')
        sb.append("ffAi=").append(state.autoFastForwardAi).append('\n')
        sb.append("redMotion=").append(state.reducedMotion).append('\n')
        sb.append("hcSymbols=").append(state.highContrastSymbols).append('\n')

        val scoresStr = state.highScoresByMode.entries.joinToString(",") { "${it.key}:${it.value}" }
        sb.append("scores=").append(scoresStr).append('\n')

        val starsStr = state.campaignStars.entries.joinToString(",") { "${it.key}:${it.value}" }
        sb.append("stars=").append(starsStr).append('\n')
        return sb.toString()
    }

    fun decode(raw: String?): SaveState {
        if (raw.isNullOrBlank()) return SaveState()
        val lines = raw.lineSequence().toList()
        if (lines.firstOrNull()?.trim() != HEADER) return SaveState()

        var maxStage = 1
        var sound = true
        var music = true
        var haptics = true
        var traj = true
        var ghost = true
        var ffAi = true
        var redMotion = false
        var hcSymbols = true
        val scores = mutableMapOf<String, Int>()
        val stars = mutableMapOf<Int, Int>()

        for (line in lines.drop(1)) {
            val eq = line.indexOf('=')
            if (eq <= 0) continue
            val k = line.substring(0, eq).trim()
            val v = line.substring(eq + 1).trim()
            when (k) {
                "maxStage" -> maxStage = v.toIntOrNull()?.coerceIn(1, 15) ?: 1
                "sound" -> sound = v.toBooleanStrictOrNull() ?: true
                "music" -> music = v.toBooleanStrictOrNull() ?: true
                "haptics" -> haptics = v.toBooleanStrictOrNull() ?: true
                "traj" -> traj = v.toBooleanStrictOrNull() ?: true
                "ghost" -> ghost = v.toBooleanStrictOrNull() ?: true
                "ffAi" -> ffAi = v.toBooleanStrictOrNull() ?: true
                "redMotion" -> redMotion = v.toBooleanStrictOrNull() ?: false
                "hcSymbols" -> hcSymbols = v.toBooleanStrictOrNull() ?: true
                "scores" -> if (v.isNotEmpty()) {
                    for (entry in v.split(',')) {
                        val parts = entry.split(':')
                        if (parts.size == 2) {
                            val mode = parts[0].trim()
                            val s = parts[1].trim().toIntOrNull()
                            if (mode.isNotEmpty() && s != null && s >= 0) {
                                scores[mode] = s
                            }
                        }
                    }
                }
                "stars" -> if (v.isNotEmpty()) {
                    for (entry in v.split(',')) {
                        val parts = entry.split(':')
                        if (parts.size == 2) {
                            val st = parts[0].trim().toIntOrNull()
                            val count = parts[1].trim().toIntOrNull()
                            if (st != null && st in 1..15 && count != null && count in 0..3) {
                                stars[st] = count
                            }
                        }
                    }
                }
            }
        }

        return SaveState(
            highScoresByMode = scores,
            campaignStars = stars,
            maxUnlockedStage = maxStage,
            soundEnabled = sound,
            musicEnabled = music,
            hapticsEnabled = haptics,
            trajectoryPreview = traj,
            ghostShotEnabled = ghost,
            autoFastForwardAi = ffAi,
            reducedMotion = redMotion,
            highContrastSymbols = hcSymbols,
        )
    }
}
