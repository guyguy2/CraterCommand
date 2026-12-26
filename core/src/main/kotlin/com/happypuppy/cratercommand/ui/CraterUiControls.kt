package com.happypuppy.cratercommand.ui

/**
 * Pure-Kotlin icon button registry for Crater Command (zero libGDX / Android imports).
 * Aligns with games/common_ui/STANDARDS.md Section 2.4 so JVM unit tests verify
 * presentation tiers, unique IDs, accessible descriptions, touch targets, and clearances.
 */
enum class ControlPresentationTier {
    ICON_ONLY,
    ICON_AND_LABEL,
}

data class IconControlSpec(
    val id: String,
    val contentDescription: String,
    val tier: ControlPresentationTier,
    val minSize: Float = 48f,
)

object CraterUiControls {
    const val MIN_TOUCH_TARGET: Float = 48f
    const val MIN_CONTROL_GAP: Float = 8f

    val HUD_FAST_FORWARD = IconControlSpec("hud_fast_forward", "Toggle simulation speed", ControlPresentationTier.ICON_AND_LABEL)
    val HUD_CAMERA_MODE = IconControlSpec("hud_camera_mode", "Toggle swipe mode between aim gun and move map", ControlPresentationTier.ICON_AND_LABEL)
    val HUD_CAMERA_FIT = IconControlSpec("hud_camera_fit", "Reset camera to fit full battlefield", ControlPresentationTier.ICON_AND_LABEL)
    val HUD_ZOOM_OUT = IconControlSpec("hud_zoom_out", "Zoom out to view upper sky and trajectory", ControlPresentationTier.ICON_ONLY, minSize = 64f)
    val HUD_ZOOM_IN = IconControlSpec("hud_zoom_in", "Zoom in on battlefield", ControlPresentationTier.ICON_ONLY, minSize = 64f)
    val HUD_PAUSE = IconControlSpec("hud_pause", "Pause match", ControlPresentationTier.ICON_ONLY)
    val RAIL_GUIDE = IconControlSpec("rail_guide", "Toggle heat-seeking missile guidance", ControlPresentationTier.ICON_ONLY)
    val RAIL_FUSE = IconControlSpec("rail_fuse", "Toggle contact impact fuse", ControlPresentationTier.ICON_ONLY)
    val RAIL_POWER_SLIDER = IconControlSpec("rail_power_slider", "Adjust firing power slider", ControlPresentationTier.ICON_AND_LABEL, minSize = 60f)
    val RAIL_DRIVE_LEFT = IconControlSpec("rail_drive_left", "Drive tank left", ControlPresentationTier.ICON_ONLY)
    val RAIL_DRIVE_RIGHT = IconControlSpec("rail_drive_right", "Drive tank right", ControlPresentationTier.ICON_ONLY)
    val RAIL_FIRE = IconControlSpec("rail_fire", "Fire selected weapon", ControlPresentationTier.ICON_ONLY, minSize = 64f)

    val TITLE_SETTINGS = IconControlSpec("title_settings", "Open settings", ControlPresentationTier.ICON_AND_LABEL)
    val TITLE_ABOUT = IconControlSpec("title_about", "About Crater Command", ControlPresentationTier.ICON_AND_LABEL)

    val CAMPAIGN_BACK = IconControlSpec("campaign_back", "Back to title", ControlPresentationTier.ICON_AND_LABEL)
    val CAMPAIGN_STAGE_LOCKED = IconControlSpec("campaign_stage_locked", "Locked campaign stage", ControlPresentationTier.ICON_ONLY, minSize = 64f)
    val SETUP_BACK = IconControlSpec("setup_back", "Back to title", ControlPresentationTier.ICON_AND_LABEL)
    val SETUP_PLAYERS_MINUS = IconControlSpec("setup_players_minus", "Decrease player count", ControlPresentationTier.ICON_ONLY)
    val SETUP_PLAYERS_PLUS = IconControlSpec("setup_players_plus", "Increase player count", ControlPresentationTier.ICON_ONLY)
    val SETUP_TOGGLE_DIRT = IconControlSpec("setup_toggle_dirt", "Toggle falling dirt physics", ControlPresentationTier.ICON_AND_LABEL)
    val SETUP_TOGGLE_WEATHER = IconControlSpec("setup_toggle_weather", "Toggle dynamic weather fronts", ControlPresentationTier.ICON_AND_LABEL)
    val SETUP_TOGGLE_MARKET = IconControlSpec("setup_toggle_market", "Toggle free market pricing", ControlPresentationTier.ICON_AND_LABEL)

    val SHOP_AUTO_EQUIP = IconControlSpec("shop_auto_equip", "Auto-equip recommended loadout", ControlPresentationTier.ICON_AND_LABEL, minSize = 64f)
    val SHOP_TAB_ARTILLERY = IconControlSpec("shop_tab_artillery", "Artillery weapons category", ControlPresentationTier.ICON_AND_LABEL)
    val SHOP_TAB_CLUSTER = IconControlSpec("shop_tab_cluster", "Cluster and roller weapons category", ControlPresentationTier.ICON_AND_LABEL)
    val SHOP_TAB_EARTH = IconControlSpec("shop_tab_earth", "Earth and engineering weapons category", ControlPresentationTier.ICON_AND_LABEL)
    val SHOP_TAB_ENERGY = IconControlSpec("shop_tab_energy", "Energy, fire, and recon weapons category", ControlPresentationTier.ICON_AND_LABEL)
    val SHOP_TAB_DEFENSE = IconControlSpec("shop_tab_defense", "Defense and utility gear category", ControlPresentationTier.ICON_AND_LABEL)

    val PAUSE_SETTINGS = IconControlSpec("pause_settings", "Open settings", ControlPresentationTier.ICON_AND_LABEL)
    val PAUSE_RESTART = IconControlSpec("pause_restart", "Restart match", ControlPresentationTier.ICON_AND_LABEL)
    val PAUSE_MAIN_MENU = IconControlSpec("pause_main_menu", "Return to main menu", ControlPresentationTier.ICON_AND_LABEL)

    val MATCH_OVER_MAIN_MENU = IconControlSpec("match_over_main_menu", "Return to main menu", ControlPresentationTier.ICON_AND_LABEL)

    val SETTINGS_CLOSE = IconControlSpec("settings_close", "Close settings", ControlPresentationTier.ICON_ONLY)
    val SETTINGS_MUSIC = IconControlSpec("settings_music", "Toggle music", ControlPresentationTier.ICON_AND_LABEL)
    val SETTINGS_SOUND = IconControlSpec("settings_sound", "Toggle sound effects", ControlPresentationTier.ICON_AND_LABEL)
    val SETTINGS_HAPTICS = IconControlSpec("settings_haptics", "Toggle haptics", ControlPresentationTier.ICON_AND_LABEL)
    val SETTINGS_TRAJECTORY = IconControlSpec("settings_trajectory", "Toggle trajectory preview stub", ControlPresentationTier.ICON_AND_LABEL)
    val SETTINGS_GHOST = IconControlSpec("settings_ghost", "Toggle ghost last shot arc", ControlPresentationTier.ICON_AND_LABEL)
    val SETTINGS_AUTO_FF = IconControlSpec("settings_auto_ff", "Toggle auto fast-forward for AI turns", ControlPresentationTier.ICON_AND_LABEL)
    val SETTINGS_MOTION = IconControlSpec("settings_motion", "Toggle reduced motion", ControlPresentationTier.ICON_AND_LABEL)
    val SETTINGS_HIGH_CONTRAST = IconControlSpec("settings_high_contrast", "Toggle high contrast symbols", ControlPresentationTier.ICON_AND_LABEL)

    val ABOUT_CLOSE = IconControlSpec("about_close", "Close about", ControlPresentationTier.ICON_ONLY)

    val ALL: List<IconControlSpec> = listOf(
        HUD_FAST_FORWARD,
        HUD_CAMERA_MODE,
        HUD_CAMERA_FIT,
        HUD_ZOOM_OUT,
        HUD_ZOOM_IN,
        HUD_PAUSE,
        RAIL_GUIDE,
        RAIL_FUSE,
        RAIL_POWER_SLIDER,
        RAIL_DRIVE_LEFT,
        RAIL_DRIVE_RIGHT,
        RAIL_FIRE,
        TITLE_SETTINGS,
        TITLE_ABOUT,
        CAMPAIGN_BACK,
        CAMPAIGN_STAGE_LOCKED,
        SETUP_BACK,
        SETUP_PLAYERS_MINUS,
        SETUP_PLAYERS_PLUS,
        SETUP_TOGGLE_DIRT,
        SETUP_TOGGLE_WEATHER,
        SETUP_TOGGLE_MARKET,
        SHOP_AUTO_EQUIP,
        SHOP_TAB_ARTILLERY,
        SHOP_TAB_CLUSTER,
        SHOP_TAB_EARTH,
        SHOP_TAB_ENERGY,
        SHOP_TAB_DEFENSE,
        PAUSE_SETTINGS,
        PAUSE_RESTART,
        PAUSE_MAIN_MENU,
        MATCH_OVER_MAIN_MENU,
        SETTINGS_CLOSE,
        SETTINGS_MUSIC,
        SETTINGS_SOUND,
        SETTINGS_HAPTICS,
        SETTINGS_TRAJECTORY,
        SETTINGS_GHOST,
        SETTINGS_AUTO_FF,
        SETTINGS_MOTION,
        SETTINGS_HIGH_CONTRAST,
        ABOUT_CLOSE,
    )
}
