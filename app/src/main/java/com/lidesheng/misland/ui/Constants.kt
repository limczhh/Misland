package com.lidesheng.misland.ui

object Constants {
    const val PREF_NAME = "misland_prefs"
    
    const val KEY_ISLAND_WIDTH = "island_width"
    const val KEY_ISLAND_HEIGHT = "island_height"
    const val KEY_SETTINGS_ICON = "prefs_key_settings_icon"
    
    const val DEFAULT_ISLAND_WIDTH = 100f
    const val DEFAULT_ISLAND_HEIGHT = 40f
    const val DEFAULT_SETTINGS_ICON = false

    // 焦点通知管理专用广播
    const val ACTION_FOCUS_GET_APPS = "com.lidesheng.misland.ACTION_FOCUS_GET_APPS"
    const val ACTION_FOCUS_SET_STATE = "com.lidesheng.misland.ACTION_FOCUS_SET_STATE"
    const val ACTION_FOCUS_RESPONSE_APPS = "com.lidesheng.misland.ACTION_FOCUS_RESPONSE_APPS"
    const val ACTION_FOCUS_CHANGED = "com.lidesheng.misland.ACTION_FOCUS_CHANGED"

    // 缓存相关的 Key
    const val KEY_FOCUS_APPS_CACHE = "focus_apps_cache"
}