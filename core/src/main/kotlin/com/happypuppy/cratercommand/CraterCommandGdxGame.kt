package com.happypuppy.cratercommand

import com.badlogic.gdx.ApplicationAdapter
import com.badlogic.gdx.Gdx
import com.badlogic.gdx.Input
import com.badlogic.gdx.InputAdapter
import com.badlogic.gdx.graphics.GL20
import com.badlogic.gdx.graphics.OrthographicCamera
import com.badlogic.gdx.graphics.Texture
import com.badlogic.gdx.graphics.g2d.BitmapFont
import com.badlogic.gdx.graphics.g2d.SpriteBatch
import com.badlogic.gdx.graphics.glutils.ShapeRenderer
import com.badlogic.gdx.math.Vector2
import com.badlogic.gdx.utils.viewport.ExtendViewport
import com.happypuppy.cratercommand.audio.CraterAudioController
import com.happypuppy.cratercommand.input.CraterInputController
import com.happypuppy.cratercommand.render.BattlefieldRenderer
import com.happypuppy.cratercommand.render.CraterSprites
import com.happypuppy.cratercommand.sim.ArenaSwipeMode
import com.happypuppy.cratercommand.sim.CampaignCatalog
import com.happypuppy.cratercommand.sim.CraterEngine
import com.happypuppy.cratercommand.sim.CraterSaveCodec
import com.happypuppy.cratercommand.sim.GamePhase
import com.happypuppy.cratercommand.sim.SaveState
import com.happypuppy.cratercommand.sim.SimEvent
import com.happypuppy.cratercommand.sim.WeaponId
import com.happypuppy.cratercommand.ui.CraterHudAndModals
import com.happypuppy.cratercommand.ui.GameUiPalette
import com.happypuppy.cratercommand.ui.HudAction
import com.happypuppy.cratercommand.ui.StartupSplashController
import com.happypuppy.cratercommand.ui.UiTypography

class CraterCommandGdxGame(
    private val bridge: PlatformBridge = PlatformBridge(),
    private val storeFactory: () -> PreferencesStore = { GdxPreferencesStore() },
) : ApplicationAdapter() {

    private lateinit var battleCamera: OrthographicCamera
    private lateinit var battleViewport: ExtendViewport
    private lateinit var uiCamera: OrthographicCamera
    private lateinit var uiViewport: ExtendViewport
    private lateinit var batch: SpriteBatch
    private lateinit var shapes: ShapeRenderer
    private lateinit var font: BitmapFont
    private var fontScaleFactor: Float = UiTypography.ARCADE_FONT_SCALE_FACTOR

    private lateinit var store: PreferencesStore
    private lateinit var save: SaveState
    private lateinit var engine: CraterEngine
    private lateinit var sprites: CraterSprites
    private lateinit var battlefieldRenderer: BattlefieldRenderer
    private lateinit var audio: CraterAudioController
    private lateinit var inputController: CraterInputController
    private lateinit var hud: CraterHudAndModals

    private val splash = StartupSplashController()
    private val uiTouch = Vector2()
    private val battleTouch = Vector2()
    private val frameEvents = ArrayList<SimEvent>(24)

    private var systemReducedMotion = false
    private var firstFrameNotified = false
    private var lastCatchBack: Boolean? = null
    private var matchEndRecorded = false
    private var initialized = false

    override fun create() {
        battleCamera = OrthographicCamera()
        battleViewport = ExtendViewport(WORLD_BASE_W, WORLD_BASE_H, battleCamera)
        uiCamera = OrthographicCamera()
        uiViewport = ExtendViewport(WORLD_BASE_W, WORLD_BASE_H, uiCamera)
        battleViewport.apply(true)
        uiViewport.apply(true)

        batch = SpriteBatch()
        shapes = ShapeRenderer()
        val fontFile = Gdx.files.internal("fonts/arcade_ui.fnt")
        if (fontFile.exists()) {
            font = BitmapFont(fontFile).apply {
                region.texture.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear)
                setUseIntegerPositions(false)
                setFixedWidthGlyphs("0123456789")
            }
            fontScaleFactor = UiTypography.ARCADE_FONT_SCALE_FACTOR
        } else {
            font = BitmapFont().apply {
                region.texture.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear)
                setFixedWidthGlyphs("0123456789")
            }
            fontScaleFactor = UiTypography.FALLBACK_FONT_SCALE_FACTOR
        }

        store = storeFactory()
        save = CraterSaveCodec.decode(store.getString(SAVE_KEY, ""))
        systemReducedMotion = bridge.systemReducedMotionProvider()

        engine = CraterEngine()
        sprites = CraterSprites()
        battlefieldRenderer = BattlefieldRenderer(sprites, fontScaleFactor)
        battlefieldRenderer.resetCamera(battleViewport.worldWidth, battleViewport.worldHeight)
        audio = CraterAudioController(bridge.hapticDriver).apply {
            applySettings(save)
        }
        inputController = CraterInputController(
            engine = engine,
            battlefieldRenderer = battlefieldRenderer,
            onTapAudio = { audio.playUiTap() },
            onAimDetent = { audio.playAimDetent() },
            onTreadMove = { audio.playTreadPulse() },
            onOpenWeaponDrawer = { },
        )
        hud = CraterHudAndModals(sprites, fontScaleFactor, bridge)

        syncBackKey()

        Gdx.input.inputProcessor = object : InputAdapter() {
            override fun touchDown(screenX: Int, screenY: Int, pointer: Int, button: Int): Boolean {
                if (splash.isActive) {
                    if (splash.skip()) audio.playUiTap()
                    return true
                }
                uiViewport.unproject(uiTouch.set(screenX.toFloat(), screenY.toFloat()))
                val action = hud.handleTouchDown(uiTouch.x, uiTouch.y, engine, inputController, save.maxUnlockedStage)
                if (action != null) {
                    handleHudAction(action)
                    return true
                }
                if (!hud.isBlockingModalOpen(engine.phase)) {
                    battleViewport.unproject(battleTouch.set(screenX.toFloat(), screenY.toFloat()))
                    return inputController.onTouchDown(pointer, uiTouch.x, uiTouch.y, battleTouch.x, battleTouch.y)
                }
                return true
            }

            override fun touchDragged(screenX: Int, screenY: Int, pointer: Int): Boolean {
                if (splash.isActive || hud.isBlockingModalOpen(engine.phase)) return true
                uiViewport.unproject(uiTouch.set(screenX.toFloat(), screenY.toFloat()))
                battleViewport.unproject(battleTouch.set(screenX.toFloat(), screenY.toFloat()))
                return inputController.onTouchDragged(pointer, uiTouch.x, uiTouch.y, battleTouch.x, battleTouch.y)
            }

            override fun touchUp(screenX: Int, screenY: Int, pointer: Int, button: Int): Boolean {
                if (splash.isActive) return true
                uiViewport.unproject(uiTouch.set(screenX.toFloat(), screenY.toFloat()))
                return inputController.onTouchUp(pointer, uiTouch.x, uiTouch.y)
            }

            override fun scrolled(amountX: Float, amountY: Float): Boolean {
                if (splash.isActive ||
                    hud.isBlockingModalOpen(engine.phase) ||
                    engine.phase != GamePhase.PLAYING ||
                    inputController.weaponDrawerOpen
                ) {
                    return false
                }
                if (amountX == 0f && amountY == 0f) return false
                // Scroll up (amountY < 0) pans up into the sky; with Ctrl held, amountY > 0 zooms out and amountY < 0 zooms in.
                if (amountY != 0f &&
                    (Gdx.input.isKeyPressed(Input.Keys.CONTROL_LEFT) || Gdx.input.isKeyPressed(Input.Keys.CONTROL_RIGHT))
                ) {
                    val factor = (1f + amountY.coerceIn(-2f, 2f) * 0.10f).coerceIn(0.82f, 1.22f)
                    battlefieldRenderer.adjustCamera(factor, 0f, 0f, battleViewport.worldWidth, battleViewport.worldHeight)
                } else {
                    battlefieldRenderer.adjustCamera(
                        deltaZoom = 0f,
                        deltaWorldX = amountX * 42f * battlefieldRenderer.cameraZoom,
                        deltaWorldY = -amountY * 48f * battlefieldRenderer.cameraZoom,
                        viewW = battleViewport.worldWidth,
                        viewH = battleViewport.worldHeight,
                    )
                }
                return true
            }

            override fun keyDown(keycode: Int): Boolean {
                if (splash.isActive) {
                    if (keycode == Input.Keys.ENTER || keycode == Input.Keys.SPACE) {
                        splash.skip()
                        return true
                    }
                    return keycode != Input.Keys.BACK && keycode != Input.Keys.ESCAPE
                }
                if (keycode == Input.Keys.BACK || keycode == Input.Keys.ESCAPE) {
                    return handleBackPressed()
                }
                if (!hud.isBlockingModalOpen(engine.phase) && engine.phase == GamePhase.PLAYING) {
                    when (keycode) {
                        Input.Keys.LEFT -> { engine.adjustActiveAim(+2, 0); audio.playAimDetent(); return true }
                        Input.Keys.RIGHT -> { engine.adjustActiveAim(-2, 0); audio.playAimDetent(); return true }
                        Input.Keys.UP -> { engine.adjustActiveAim(0, +2); audio.playAimDetent(); return true }
                        Input.Keys.DOWN -> { engine.adjustActiveAim(0, -2); audio.playAimDetent(); return true }
                        Input.Keys.A -> { if (engine.driveActiveTank(-1)) audio.playTreadPulse(); return true }
                        Input.Keys.D -> { if (engine.driveActiveTank(+1)) audio.playTreadPulse(); return true }
                        Input.Keys.TAB, Input.Keys.E -> { cycleOwnedWeapon(+1); return true }
                        Input.Keys.Q -> { cycleOwnedWeapon(-1); return true }
                        Input.Keys.SPACE, Input.Keys.ENTER -> {
                            if (engine.fireCurrentTank()) {
                                battlefieldRenderer.onShotFired(battleViewport.worldWidth, battleViewport.worldHeight)
                            }
                            return true
                        }
                        Input.Keys.MINUS -> {
                            battlefieldRenderer.zoomStep(zoomOut = true, battleViewport.worldWidth, battleViewport.worldHeight)
                            return true
                        }
                        Input.Keys.EQUALS, Input.Keys.PLUS -> {
                            battlefieldRenderer.zoomStep(zoomOut = false, battleViewport.worldWidth, battleViewport.worldHeight)
                            return true
                        }
                        Input.Keys.NUM_0 -> {
                            battlefieldRenderer.resetCamera(battleViewport.worldWidth, battleViewport.worldHeight, lowestAliveTankY())
                            return true
                        }
                        Input.Keys.P -> { engine.pause(); return true }
                    }
                }
                return false
            }
        }
        initialized = true
    }

    override fun resize(width: Int, height: Int) {
        if (!initialized || width <= 0 || height <= 0) return
        battleViewport.update(width, height, true)
        uiViewport.update(width, height, true)
        val (safeTop, safeBottom) = computeSafeWorldInsets()
        val (safeLeft, safeRight) = computeSafeHorizontalWorldInsets()
        inputController.updateLayout(uiViewport.worldWidth, uiViewport.worldHeight, safeTop, safeBottom, safeLeft, safeRight)
        battlefieldRenderer.resetCamera(battleViewport.worldWidth, battleViewport.worldHeight, lowestAliveTankY())
    }

    override fun render() {
        val rawDt = Gdx.graphics.deltaTime
        val reducedMotion = save.reducedMotion || systemReducedMotion

        if (splash.isActive) {
            splash.step(rawDt, reducedMotion)
            frameEvents.clear()
        } else if (!hud.settingsOpen && !hud.aboutOpen && !hud.campaignOpen && !hud.resetConfirmOpen) {
            if (save.autoFastForwardAi && engine.activeTank()?.isHuman == false && engine.fastForwardMultiplier == 1) {
                engine.setFastForward(2)
            }
            engine.stepFrame(rawDt)
            frameEvents.clear()
            engine.drainEvents(frameEvents)
            if (frameEvents.isNotEmpty()) {
                audio.onEvents(frameEvents)
                battlefieldRenderer.onSimEvents(frameEvents, reducedMotion)
                for (ev in frameEvents) {
                    if (ev is SimEvent.TurnChanged) {
                        battlefieldRenderer.onTurnChanged(
                            battleViewport.worldWidth,
                            battleViewport.worldHeight,
                            lowestAliveTankY(),
                        )
                    } else if (ev is SimEvent.MatchEnded) {
                        recordMatchOutcome()
                    }
                }
            }
        } else {
            frameEvents.clear()
        }

        val (safeTop, safeBottom) = computeSafeWorldInsets()
        val (safeLeft, safeRight) = computeSafeHorizontalWorldInsets()
        inputController.inputEnabled = !splash.isActive && !hud.isBlockingModalOpen(engine.phase)
        inputController.updateLayout(uiViewport.worldWidth, uiViewport.worldHeight, safeTop, safeBottom, safeLeft, safeRight)
        syncBackKey()

        val effectivePhase = if (splash.isActive) GamePhase.INTRO else engine.phase
        audio.updateLoopsAndMusic(
            phase = effectivePhase,
            aliveCount = engine.tanks.count { it.alive },
            windStrength = engine.valleyWind,
        )

        Gdx.gl.glClearColor(GameUiPalette.BG_CANVAS.r, GameUiPalette.BG_CANVAS.g, GameUiPalette.BG_CANVAS.b, 1f)
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT)

        if (!splash.isActive || splash.isRevealingUnderlying) {
            if (engine.phase != GamePhase.READY && engine.phase != GamePhase.MATCH_SETUP) {
                battlefieldRenderer.stepVisuals(rawDt, engine, battleViewport.worldWidth, battleViewport.worldHeight, reducedMotion)
                battleViewport.apply()
                battlefieldRenderer.render(
                    batch = batch,
                    shapes = shapes,
                    font = font,
                    battleCamera = battleCamera,
                    viewW = battleViewport.worldWidth,
                    viewH = battleViewport.worldHeight,
                    engine = engine,
                    showTrajectoryStub = save.trajectoryPreview,
                    showGhostArc = save.ghostShotEnabled,
                    reducedMotion = reducedMotion,
                    isActivelyAiming = inputController.isActivelyAiming || inputController.isScrubbingPower,
                    highContrastSymbols = save.highContrastSymbols,
                    safeTop = safeTop,
                )
            }

            uiViewport.apply()
            uiCamera.position.set(uiViewport.worldWidth * 0.5f, uiViewport.worldHeight * 0.5f, 0f)
            uiCamera.update()
            shapes.projectionMatrix = uiCamera.combined
            batch.projectionMatrix = uiCamera.combined

            hud.render(
                batch = batch,
                shapes = shapes,
                font = font,
                worldW = uiViewport.worldWidth,
                worldH = uiViewport.worldHeight,
                safeTop = safeTop,
                safeBottom = safeBottom,
                safeLeft = safeLeft,
                safeRight = safeRight,
                engine = engine,
                input = inputController,
                battlefieldRenderer = battlefieldRenderer,
                save = save,
            )
        }

        if (splash.isActive) {
            uiViewport.apply()
            uiCamera.position.set(uiViewport.worldWidth * 0.5f, uiViewport.worldHeight * 0.5f, 0f)
            uiCamera.update()
            shapes.projectionMatrix = uiCamera.combined
            batch.projectionMatrix = uiCamera.combined
            hud.renderStartupSplash(
                batch = batch,
                shapes = shapes,
                font = font,
                worldW = uiViewport.worldWidth,
                worldH = uiViewport.worldHeight,
                backdropAlpha = splash.backdropAlpha,
                contentAlpha = splash.contentAlpha,
                contentScale = splash.contentScale,
                progress = splash.progress,
            )
        }

        if (!firstFrameNotified) {
            firstFrameNotified = true
            bridge.onFirstFrameRendered()
        }
    }

    override fun pause() {
        if (!initialized) return
        if (engine.phase == GamePhase.PLAYING || engine.phase == GamePhase.PASS_CURTAIN) {
            engine.pause()
        }
        inputController.reset()
        audio.onPause()
        persistSave()
    }

    override fun resume() {
        if (!initialized) return
        systemReducedMotion = bridge.systemReducedMotionProvider()
        battlefieldRenderer.onResume()
        inputController.reset()
    }

    override fun dispose() {
        if (!initialized) return
        persistSave()
        battlefieldRenderer.dispose()
        sprites.dispose()
        audio.dispose()
        font.dispose()
        shapes.dispose()
        batch.dispose()
    }

    private fun handleBackPressed(): Boolean {
        return when {
            hud.resetConfirmOpen -> { hud.resetConfirmOpen = false; true }
            hud.aboutOpen -> { hud.aboutOpen = false; true }
            hud.settingsOpen -> { hud.settingsOpen = false; true }
            hud.campaignOpen -> { hud.campaignOpen = false; true }
            engine.phase == GamePhase.MATCH_SETUP -> { engine.setPhase(GamePhase.READY); true }
            engine.phase == GamePhase.PLAYING || engine.phase == GamePhase.PASS_CURTAIN -> {
                engine.pause()
                inputController.reset()
                true
            }
            engine.phase == GamePhase.PAUSED -> {
                engine.resume()
                true
            }
            engine.phase == GamePhase.ROUND_SUMMARY || engine.phase == GamePhase.ARMORY_SHOP || engine.phase == GamePhase.MATCH_OVER -> {
                engine.setPhase(GamePhase.READY)
                true
            }
            else -> false
        }
    }

    private fun handleHudAction(action: HudAction) {
        when (action) {
            HudAction.PlayBlitz -> {
                audio.playUiTap()
                startMatch(CampaignCatalog.quickPresets[1].config)
            }
            HudAction.OpenCampaign -> {
                audio.playUiTap()
                hud.campaignOpen = true
            }
            HudAction.CloseCampaign -> {
                audio.playUiTap()
                hud.campaignOpen = false
            }
            is HudAction.LaunchCampaignStage -> {
                if (!CampaignCatalog.isStageUnlocked(action.stageNumber, save.maxUnlockedStage)) return
                audio.playUiTap()
                hud.campaignOpen = false
                startMatch(CampaignCatalog.configForStage(action.stageNumber))
            }
            HudAction.OpenMatchSetup -> {
                audio.playUiTap()
                engine.setPhase(GamePhase.MATCH_SETUP)
            }
            HudAction.CloseMatchSetup -> {
                audio.playUiTap()
                engine.setPhase(GamePhase.READY)
            }
            is HudAction.SelectPreset,
            is HudAction.AdjustPlayerCount,
            is HudAction.CycleSlotRole,
            HudAction.ToggleTurnMode,
            HudAction.CycleBiome,
            HudAction.CycleWallMode,
            HudAction.ToggleFallingDirt,
            HudAction.ToggleWeather,
            HudAction.ToggleFreeMarket -> {
                audio.playUiTap()
                hud.applySetupAction(action)
            }
            HudAction.StartCustomMatch -> {
                audio.playUiTap()
                startMatch(hud.setupConfig)
            }
            HudAction.DismissPassCurtain -> {
                audio.playUiTap()
                engine.dismissPassCurtain()
            }
            HudAction.PauseGame -> {
                audio.playUiTap()
                engine.pause()
                inputController.reset()
            }
            HudAction.ResumeGame -> {
                audio.playUiTap()
                engine.resume()
            }
            HudAction.RestartMatch -> {
                audio.playUiTap()
                startMatch(engine.config)
            }
            HudAction.ReturnToTitle -> {
                audio.playUiTap()
                inputController.reset()
                engine.setPhase(GamePhase.READY)
            }
            HudAction.ToggleFastForward -> {
                audio.playUiTap()
                engine.toggleFastForward()
            }
            HudAction.ToggleCameraMode -> {
                audio.playUiTap()
                val tank = engine.activeTank()
                battlefieldRenderer.toggleSwipeMode(
                    activeTankX = tank?.x,
                    activeTankY = tank?.y,
                    viewW = battleViewport.worldWidth,
                    viewH = battleViewport.worldHeight,
                    lowestAliveTankY = lowestAliveTankY(),
                )
            }
            HudAction.FitCamera -> {
                audio.playUiTap()
                battlefieldRenderer.resetCamera(battleViewport.worldWidth, battleViewport.worldHeight, lowestAliveTankY())
            }
            HudAction.ZoomOut -> {
                audio.playUiTap()
                battlefieldRenderer.zoomStep(zoomOut = true, battleViewport.worldWidth, battleViewport.worldHeight)
            }
            HudAction.ZoomIn -> {
                audio.playUiTap()
                battlefieldRenderer.zoomStep(zoomOut = false, battleViewport.worldWidth, battleViewport.worldHeight)
            }
            is HudAction.SelectWeapon -> {
                audio.playUiTap()
                engine.selectActiveWeapon(action.weaponId)
                inputController.weaponDrawerOpen = false
            }
            HudAction.OpenArmory -> {
                audio.playUiTap()
                engine.openArmoryFromRoundSummary()
                if (engine.phase == GamePhase.PLAYING) {
                    battlefieldRenderer.resetCamera(battleViewport.worldWidth, battleViewport.worldHeight, lowestAliveTankY())
                }
            }
            is HudAction.SelectShopTab -> {
                audio.playUiTap()
                hud.selectedShopTab = action.tab
            }
            is HudAction.BuyWeapon -> {
                if (engine.buyWeaponInShop(action.weaponId)) audio.playShopBuy() else audio.playUiTap()
            }
            is HudAction.BuyGear -> {
                if (engine.buyGearInShop(action.gearId)) audio.playShopBuy() else audio.playUiTap()
            }
            HudAction.AutoEquipShop -> {
                if (engine.autoEquipInShop() > 0) audio.playShopBuy() else audio.playUiTap()
            }
            HudAction.FinishShopTurn -> {
                audio.playUiTap()
                engine.finishArmoryForCurrentHuman()
                battlefieldRenderer.resetCamera(battleViewport.worldWidth, battleViewport.worldHeight, lowestAliveTankY())
            }
            HudAction.OpenSettings -> {
                audio.playUiTap()
                hud.settingsOpen = true
            }
            HudAction.CloseSettings -> {
                audio.playUiTap()
                hud.settingsOpen = false
                persistSave()
            }
            HudAction.ToggleMusic -> {
                save = save.copy(musicEnabled = !save.musicEnabled)
                audio.applySettings(save)
                audio.playUiTap()
                persistSave()
            }
            HudAction.ToggleSound -> {
                save = save.copy(soundEnabled = !save.soundEnabled)
                audio.applySettings(save)
                audio.playUiTap()
                persistSave()
            }
            HudAction.ToggleHaptics -> {
                save = save.copy(hapticsEnabled = !save.hapticsEnabled)
                audio.applySettings(save)
                audio.playUiTap()
                persistSave()
            }
            HudAction.ToggleTrajectory -> {
                save = save.copy(trajectoryPreview = !save.trajectoryPreview)
                audio.playUiTap()
                persistSave()
            }
            HudAction.ToggleGhostShot -> {
                save = save.copy(ghostShotEnabled = !save.ghostShotEnabled)
                audio.playUiTap()
                persistSave()
            }
            HudAction.ToggleAutoFf -> {
                save = save.copy(autoFastForwardAi = !save.autoFastForwardAi)
                audio.playUiTap()
                persistSave()
            }
            HudAction.ToggleReducedMotion -> {
                save = save.copy(reducedMotion = !save.reducedMotion)
                audio.playUiTap()
                persistSave()
            }
            HudAction.ToggleHighContrast -> {
                save = save.copy(highContrastSymbols = !save.highContrastSymbols)
                audio.playUiTap()
                persistSave()
            }
            HudAction.RequestResetProgress -> {
                audio.playUiTap()
                hud.resetConfirmOpen = true
            }
            HudAction.CancelResetProgress -> {
                audio.playUiTap()
                hud.resetConfirmOpen = false
            }
            HudAction.ConfirmResetProgress -> {
                audio.playUiTap()
                save = SaveState(
                    soundEnabled = save.soundEnabled,
                    musicEnabled = save.musicEnabled,
                    hapticsEnabled = save.hapticsEnabled,
                )
                persistSave()
                hud.resetConfirmOpen = false
            }
            HudAction.OpenAbout -> {
                audio.playUiTap()
                hud.aboutOpen = true
            }
            HudAction.CloseAbout -> {
                audio.playUiTap()
                hud.aboutOpen = false
            }
            HudAction.RateApp -> {
                audio.playUiTap()
                bridge.onRateApp()
            }
            HudAction.OpenPrivacy -> {
                audio.playUiTap()
                bridge.onOpenPrivacyPolicy()
            }
        }
    }

    private fun lowestAliveTankY(): Float {
        var lowest = Float.MAX_VALUE
        var found = false
        for (i in 0 until engine.tanks.size) {
            val tank = engine.tanks[i]
            if (tank.alive) {
                found = true
                if (tank.y < lowest) lowest = tank.y
            }
        }
        return if (found) lowest else com.happypuppy.cratercommand.sim.BattlefieldCameraState.NO_TANK_Y
    }

    private fun startMatch(matchConfig: com.happypuppy.cratercommand.sim.MatchConfig) {
        matchEndRecorded = false
        inputController.reset()
        inputController.weaponDrawerOpen = false
        engine.startNewMatch(matchConfig.copy(seed = System.currentTimeMillis() xor 19910515L))
        battlefieldRenderer.resetCamera(battleViewport.worldWidth, battleViewport.worldHeight, lowestAliveTankY())
    }

    private fun cycleOwnedWeapon(delta: Int) {
        val tank = engine.activeTank() ?: return
        val owned = WeaponId.entries.filter { tank.ammoOf(it) > 0 }
        if (owned.isEmpty()) return
        val idx = owned.indexOf(tank.selectedWeapon).coerceAtLeast(0)
        val next = owned[(idx + delta + owned.size) % owned.size]
        engine.selectActiveWeapon(next)
        audio.playUiTap()
    }

    private fun recordMatchOutcome() {
        if (matchEndRecorded) return
        matchEndRecorded = true
        val winner = engine.tanks.getOrNull(engine.matchWinnerIndex) ?: return
        val modeKey = if (engine.config.campaignStageId > 0) "CAMPAIGN" else if (engine.config.totalRounds <= 5) "BLITZ" else "CLASSIC"
        val scores = save.highScoresByMode.toMutableMap()
        if (winner.isHuman && winner.score > (scores[modeKey] ?: 0)) {
            scores[modeKey] = winner.score
        }
        val starsMap = save.campaignStars.toMutableMap()
        var maxStage = save.maxUnlockedStage
        if (engine.config.campaignStageId > 0 && winner.isHuman) {
            val st = CampaignCatalog.stage(engine.config.campaignStageId)
            val earned = CampaignCatalog.computeCampaignStars(st, winner, true)
            starsMap[st.stageNumber] = maxOf(starsMap[st.stageNumber] ?: 0, earned)
            if (st.stageNumber >= maxStage && st.stageNumber < 15) {
                maxStage = st.stageNumber + 1
            }
        }
        save = save.copy(
            highScoresByMode = scores,
            campaignStars = starsMap,
            maxUnlockedStage = maxStage,
        )
        persistSave()
    }

    private fun persistSave() {
        store.putString(SAVE_KEY, CraterSaveCodec.encode(save))
        store.flush()
    }

    private fun computeSafeWorldInsets(): Pair<Float, Float> {
        val (providerTopPx, providerBottomPx) = bridge.safeInsetsPxProvider()
        val topPx = maxOf(providerTopPx, Gdx.graphics.safeInsetTop.toFloat())
        val bottomPx = maxOf(providerBottomPx, Gdx.graphics.safeInsetBottom.toFloat())
        val screenH = Gdx.graphics.height.coerceAtLeast(1).toFloat()
        val scaleY = uiViewport.worldHeight / screenH
        return (topPx * scaleY) to (bottomPx * scaleY)
    }

    private fun computeSafeHorizontalWorldInsets(): Pair<Float, Float> {
        val (providerLeftPx, providerRightPx) = bridge.safeHorizontalInsetsPxProvider()
        val leftPx = maxOf(providerLeftPx, Gdx.graphics.safeInsetLeft.toFloat())
        val rightPx = maxOf(providerRightPx, Gdx.graphics.safeInsetRight.toFloat())
        val screenW = Gdx.graphics.width.coerceAtLeast(1).toFloat()
        val scaleX = uiViewport.worldWidth / screenW
        return (leftPx * scaleX) to (rightPx * scaleX)
    }

    private fun syncBackKey() {
        val catchBack = engine.phase != GamePhase.READY || hud.settingsOpen || hud.aboutOpen || hud.campaignOpen || hud.resetConfirmOpen
        if (lastCatchBack != catchBack) {
            Gdx.input?.setCatchKey(Input.Keys.BACK, catchBack)
            lastCatchBack = catchBack
        }
    }

    companion object {
        const val WORLD_BASE_W = 960f
        const val WORLD_BASE_H = 540f
        private const val SAVE_KEY = "crater_save_v1"
    }
}

class GdxPreferencesStore : PreferencesStore {
    private val prefs by lazy { Gdx.app.getPreferences("crater_command_prefs") }
    override fun getString(key: String, default: String): String = prefs.getString(key, default)
    override fun putString(key: String, value: String) {
        prefs.putString(key, value)
    }
    override fun flush() {
        prefs.flush()
    }
}
