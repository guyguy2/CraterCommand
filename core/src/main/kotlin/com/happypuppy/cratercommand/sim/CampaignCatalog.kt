package com.happypuppy.cratercommand.sim

/**
 * 15-stage "Iron Ridge" Campaign across 5 biomes plus 5 Quick Presets.
 */
object CampaignCatalog {
    val stages: List<CampaignStage> = listOf(
        // Biome 1: Alpine Peaks (Stages 1-3)
        CampaignStage(1, "Boot Camp Ridge", "Calm skies vs Rookie scout", Biome.ALPINE, WallMode.OPEN_SKY, WeatherFront.CLEAR, listOf(AiPersonality.ROOKIE), rounds = 2, windMax = 15f, gravity = 260f, startingCash = 6000, parCashTarget = 11000),
        CampaignStage(2, "Twin Passes", "Direct gunner across high peaks", Biome.ALPINE, WallMode.OPEN_SKY, WeatherFront.CLEAR, listOf(AiPersonality.DIRECT), rounds = 2, windMax = 30f, gravity = 260f, startingCash = 6500, parCashTarget = 12500),
        CampaignStage(3, "Alpine Crossfire", "2v1 Bracket & Direct squad", Biome.ALPINE, WallMode.CONCRETE, WeatherFront.CROSSWIND_GUST, listOf(AiPersonality.DIRECT, AiPersonality.BRACKET), rounds = 3, windMax = 45f, gravity = 260f, startingCash = 7500, parCashTarget = 15000),

        // Biome 2: Red Canyon (Stages 4-6)
        CampaignStage(4, "Gorge Crossing", "Destructible central canyon bridge", Biome.CANYON, WallMode.OPEN_SKY, WeatherFront.CLEAR, listOf(AiPersonality.BRACKET), rounds = 2, windMax = 40f, gravity = 265f, startingCash = 7000, parCashTarget = 14000),
        CampaignStage(5, "Ricochet Mesa", "Padded walls & Poolshark bank shots", Biome.CANYON, WallMode.PADDED, WeatherFront.CLEAR, listOf(AiPersonality.RICOCHET, AiPersonality.DIRECT), rounds = 3, windMax = 45f, gravity = 265f, startingCash = 8000, parCashTarget = 16500),
        CampaignStage(6, "Red Rock Siege", "Tactician & Bracket on twin mesas", Biome.CANYON, WallMode.RUBBER, WeatherFront.CROSSWIND_GUST, listOf(AiPersonality.TACTICIAN, AiPersonality.BRACKET), rounds = 3, windMax = 55f, gravity = 270f, startingCash = 8500, parCashTarget = 18000),

        // Biome 3: Volcanic Caldera (Stages 7-9)
        CampaignStage(7, "Ash Rim", "Rising ash & buried ammo caches", Biome.VOLCANO, WallMode.OPEN_SKY, WeatherFront.ASH_FALL, listOf(AiPersonality.TACTICIAN), rounds = 2, windMax = 50f, gravity = 275f, startingCash = 8000, parCashTarget = 16000),
        CampaignStage(8, "Magma Bounce", "Spring walls accelerate rebounds", Biome.VOLCANO, WallMode.SPRING, WeatherFront.ASH_FALL, listOf(AiPersonality.RICOCHET, AiPersonality.TACTICIAN), rounds = 3, windMax = 60f, gravity = 275f, startingCash = 9000, parCashTarget = 19500),
        CampaignStage(9, "Caldera Gauntlet", "3-tank volcanic free-for-all", Biome.VOLCANO, WallMode.WRAP, WeatherFront.CROSSWIND_GUST, listOf(AiPersonality.TACTICIAN, AiPersonality.CALCULATOR), rounds = 3, windMax = 65f, gravity = 280f, startingCash = 10000, parCashTarget = 22000),

        // Biome 4: Arctic Glacier (Stages 10-12)
        CampaignStage(10, "Glacier Split", "Wraparound sky & exact Calculator", Biome.GLACIER, WallMode.WRAP, WeatherFront.CLEAR, listOf(AiPersonality.CALCULATOR), rounds = 2, windMax = 60f, gravity = 250f, startingCash = 9500, parCashTarget = 20000),
        CampaignStage(11, "Ion Aurora", "Ion Static disrupts high guidance", Biome.GLACIER, WallMode.RUBBER, WeatherFront.ION_STATIC, listOf(AiPersonality.CALCULATOR, AiPersonality.RICOCHET), rounds = 3, windMax = 70f, gravity = 250f, startingCash = 10500, parCashTarget = 23000),
        CampaignStage(12, "Frozen Citadel", "Random wall shifts every round", Biome.GLACIER, WallMode.RANDOM, WeatherFront.ION_STATIC, listOf(AiPersonality.CALCULATOR, AiPersonality.TACTICIAN, AiPersonality.BRACKET), rounds = 3, windMax = 75f, gravity = 255f, startingCash = 11500, parCashTarget = 26000),

        // Biome 5: Neon Wasteland (Stages 13-15)
        CampaignStage(13, "Sector Nine", "Mystery commander & steel bridges", Biome.NEON, WallMode.SPRING, WeatherFront.CROSSWIND_GUST, listOf(AiPersonality.MYSTERY, AiPersonality.CALCULATOR), rounds = 3, windMax = 80f, gravity = 260f, startingCash = 12000, parCashTarget = 28000),
        CampaignStage(14, "Overlord Protocol", "Apex Overlord duel", Biome.NEON, WallMode.RUBBER, WeatherFront.ION_STATIC, listOf(AiPersonality.OVERLORD), rounds = 3, windMax = 85f, gravity = 260f, startingCash = 13000, parCashTarget = 30000),
        CampaignStage(15, "Iron Ridge Finale", "Overlord + Calculator + Mystery", Biome.NEON, WallMode.RANDOM, WeatherFront.CROSSWIND_GUST, listOf(AiPersonality.OVERLORD, AiPersonality.CALCULATOR, AiPersonality.MYSTERY), rounds = 4, windMax = 90f, gravity = 265f, startingCash = 15000, parCashTarget = 36000),
    )

    val quickPresets: List<QuickPreset> = listOf(
        QuickPreset(
            id = "blitz_duel",
            title = "1v1 Blitz Duel",
            subtitle = "Fast 3-min duel vs Tactician",
            config = MatchConfig(
                presetId = "blitz_duel",
                players = listOf(
                    PlayerSlotConfig(0, "COMMANDER", isHuman = true),
                    PlayerSlotConfig(1, "VANGUARD", isHuman = false, aiPersonality = AiPersonality.TACTICIAN),
                ),
                totalRounds = 3,
                biome = Biome.ALPINE,
                wallMode = WallMode.OPEN_SKY,
                startingCash = 7500,
            ),
        ),
        QuickPreset(
            id = "blitz_4",
            title = "4-Tank Skirmish",
            subtitle = "Default 5-min tactical battle",
            config = MatchConfig(
                presetId = "blitz_4",
                players = listOf(
                    PlayerSlotConfig(0, "ALPHA", isHuman = true),
                    PlayerSlotConfig(1, "TOSSER", isHuman = false, aiPersonality = AiPersonality.BRACKET),
                    PlayerSlotConfig(2, "CHOOSER", isHuman = false, aiPersonality = AiPersonality.TACTICIAN),
                    PlayerSlotConfig(3, "SPOILER", isHuman = false, aiPersonality = AiPersonality.CALCULATOR),
                ),
                totalRounds = 3,
                biome = Biome.CANYON,
                wallMode = WallMode.OPEN_SKY,
                startingCash = 8000,
            ),
        ),
        QuickPreset(
            id = "pinball",
            title = "Pinball Valley",
            subtitle = "Spring bounce walls & bank shots",
            config = MatchConfig(
                presetId = "pinball",
                players = listOf(
                    PlayerSlotConfig(0, "STRIKER", isHuman = true),
                    PlayerSlotConfig(1, "POOLSHARK", isHuman = false, aiPersonality = AiPersonality.RICOCHET),
                    PlayerSlotConfig(2, "CYBORG", isHuman = false, aiPersonality = AiPersonality.OVERLORD),
                ),
                totalRounds = 3,
                biome = Biome.NEON,
                wallMode = WallMode.SPRING,
                startingCash = 9000,
            ),
        ),
        QuickPreset(
            id = "earthshaker",
            title = "Earthshaker",
            subtitle = "Falling dirt, drills & canyon bridges",
            config = MatchConfig(
                presetId = "earthshaker",
                players = listOf(
                    PlayerSlotConfig(0, "SAPPER", isHuman = true),
                    PlayerSlotConfig(1, "DIGGER", isHuman = false, aiPersonality = AiPersonality.TACTICIAN),
                    PlayerSlotConfig(2, "BLASTER", isHuman = false, aiPersonality = AiPersonality.BRACKET),
                ),
                totalRounds = 3,
                biome = Biome.VOLCANO,
                wallMode = WallMode.WRAP,
                fallingDirtEnabled = true,
                startingCash = 10000,
            ),
        ),
        QuickPreset(
            id = "pass_party",
            title = "Pass & Play Party",
            subtitle = "2-6 local humans + privacy curtain",
            config = MatchConfig(
                presetId = "pass_party",
                players = listOf(
                    PlayerSlotConfig(0, "PLAYER 1", isHuman = true),
                    PlayerSlotConfig(1, "PLAYER 2", isHuman = true),
                ),
                totalRounds = 3,
                turnMode = TurnMode.SEQUENTIAL,
                biome = Biome.GLACIER,
                wallMode = WallMode.RUBBER,
                startingCash = 8500,
            ),
        ),
    )

    fun isStageUnlocked(stageNumber: Int, maxUnlockedStage: Int): Boolean =
        stageNumber in 1..stages.size && stageNumber <= maxUnlockedStage.coerceIn(1, stages.size)

    fun stage(stageNumber: Int): CampaignStage =
        stages.first { it.stageNumber == stageNumber.coerceIn(1, stages.size) }

    fun configForStage(stageNumber: Int, seed: Long = 1991_0000L + stageNumber): MatchConfig {
        val st = stage(stageNumber)
        val players = ArrayList<PlayerSlotConfig>(1 + st.aiOpponents.size)
        players.add(PlayerSlotConfig(0, "COMMANDER", isHuman = true))
        st.aiOpponents.forEachIndexed { idx, ai ->
            val name = "${ai.label.uppercase()} ${idx + 1}"
            players.add(PlayerSlotConfig(idx + 1, name, isHuman = false, aiPersonality = ai))
        }
        return MatchConfig(
            presetId = "campaign_${st.stageNumber}",
            players = players,
            totalRounds = st.rounds,
            turnMode = TurnMode.SEQUENTIAL,
            biome = st.biome,
            wallMode = st.wallMode,
            fallingDirtEnabled = st.fallingDirt,
            weatherFrontsEnabled = true,
            freeMarketEnabled = st.stageNumber >= 7,
            gravity = st.gravity,
            maxWind = st.windMax,
            startingCash = st.startingCash,
            campaignStageId = st.stageNumber,
            seed = seed,
        )
    }

    fun computeCampaignStars(stage: CampaignStage, playerTank: TankState, wonMatch: Boolean): Int {
        if (!wonMatch) return 0
        var stars = 1
        if (playerTank.hp >= 50 || playerTank.kills >= stage.aiOpponents.size) stars++
        if (playerTank.cash >= stage.parCashTarget) stars++
        return stars.coerceIn(1, 3)
    }
}
